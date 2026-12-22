package com.shadowsleuth.app.data

import com.shadowsleuth.app.data.engine.ClusterBuilder
import com.shadowsleuth.app.data.engine.EngineImage
import com.shadowsleuth.app.data.engine.Fingerprint
import com.shadowsleuth.app.data.engine.LshIndex
import com.shadowsleuth.app.data.engine.Matcher
import com.shadowsleuth.app.data.engine.PairMatch
import com.shadowsleuth.app.data.engine.PerceptualHasher
import com.shadowsleuth.app.data.model.DuplicateGroup
import com.shadowsleuth.app.data.model.ImageMetadata
import com.shadowsleuth.app.data.model.SearchMatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.util.concurrent.atomic.AtomicInteger

/**
 * 重复图片查找编排器:LSH 候选召回 → 多特征交叉验证 → 连通分量聚类。
 *
 * 与 v1 的关键差异:
 * - 文件名/字节大小不再作为独立判定条件(噪声大),只作为结果辅助标签;
 * - dHash + pHash 双索引召回,漏报上界从"距离 > 7 即可能漏"收紧到"距离 ≤ 15 保证不漏";
 * - 三特征分级(EXACT/NEAR/SIMILAR)+ 0-100 相似度分数;
 * - 并查集聚类替代顺序依赖的贪心聚合。
 */
class DuplicateFinder {

    /**
     * 全库查重。
     *
     * @param fingerprints 每张图片的指纹(与 images 按 id 对应)
     * @param images       图片元数据
     * @param sensitivity  匹配灵敏度
     */
    suspend fun findDuplicateGroups(
        fingerprints: List<Fingerprint>,
        images: List<ImageMetadata>,
        sensitivity: Matcher.Sensitivity,
        onProgress: (checked: Int, total: Int) -> Unit = { _, _ -> }
    ): List<DuplicateGroup> = withContext(Dispatchers.Default) {
        val engineImages = images.map { it.toEngineImage() }
        val imagesById = engineImages.associateBy { it.id }

        val matches = collectMatches(fingerprints, imagesById, sensitivity, onProgress)
        val engineGroups = ClusterBuilder.cluster(matches, engineImages)

        val metaById = images.associateBy { it.id }
        engineGroups.mapNotNull { DuplicateGroup.fromEngine(it, metaById) }
    }

    /**
     * 单图搜索:返回与样本指纹匹配的全部结果(已按分数降序)。
     *
     * 内容匹配优先 —— 文件名不同、大小不同都不影响识别,
     * 修复 v1 "默认只按文件名/大小匹配导致同一张图找不到"的问题。
     */
    suspend fun findMatchesForSample(
        sample: Fingerprint,
        sampleImage: ImageMetadata?,
        fingerprints: List<Fingerprint>,
        images: List<ImageMetadata>,
        sensitivity: Matcher.Sensitivity
    ): List<SearchMatch> = withContext(Dispatchers.Default) {
        val sampleEngine = sampleImage?.toEngineImage()
        val imagesById = buildMap {
            images.forEach { put(it.id, it.toEngineImage()) }
            if (sampleEngine != null) put(sampleEngine.id, sampleEngine)
        }

        val results = mutableListOf<SearchMatch>()
        val metaById = images.associateBy { it.id }
        for (fp in fingerprints) {
            yield()
            // 样本如果也在库里(id ≥ 0),跳过它自身
            if (sample.imageId >= 0 && fp.imageId == sample.imageId) continue
            val m = Matcher.evaluate(sample, fp, imagesById, sensitivity) ?: continue
            val meta = metaById[fp.imageId] ?: continue
            val sameSize = sampleImage != null && sampleImage.sizeBytes == meta.sizeBytes
            val sameName = sampleImage != null &&
                sampleImage.displayName.lowercase() == meta.displayName.lowercase()
            results.add(
                SearchMatch(
                    image = meta,
                    grade = m.grade,
                    score = m.score,
                    transform = m.transform,
                    sameSizeBytes = sameSize,
                    sameName = sameName
                )
            )
        }
        results.sortedWith(
            compareByDescending<SearchMatch> { it.grade }
                .thenByDescending { it.score }
        )
    }

    /**
     * 建双索引并收集匹配对。
     * 候选 = dHash 索引命中 ∪ pHash 索引命中(两索引各自保证距离 ≤ 15 不漏),
     * 且只处理 j > i 的有序对,避免重复比较。
     *
     * 大库(2 万张级)两个针对性优化:
     * 1. dHash 门控 —— 三条匹配路径(原向/镜像/旋转)都要求各自的 d 特征距离
     *    ≤ 当前灵敏度的 SIMILAR 阈值,先用 1~3 次汉明(镜像/转置哈希预计算)
     *    滤掉 99.99% 的无关候选,再进完整四特征评估;
     * 2. i 维并行 —— 每张图的候选查询与评估相互独立,按步长分片到多核。
     */
    private suspend fun collectMatches(
        fingerprints: List<Fingerprint>,
        imagesById: Map<Long, EngineImage>,
        sensitivity: Matcher.Sensitivity,
        onProgress: (checked: Int, total: Int) -> Unit
    ): List<PairMatch> = coroutineScope {
        val n = fingerprints.size
        if (n < 2) return@coroutineScope emptyList()

        val dIndex = LshIndex(n)
        val pIndex = LshIndex(n)
        fingerprints.forEachIndexed { i, fp ->
            dIndex.add(i, fp.dHash)
            pIndex.add(i, fp.pHash)
        }

        // 门控用的预计算变换(不在内层循环做位变换)
        val gate = Matcher.SIMILAR_THRESHOLDS.getValue(sensitivity).d
        val dMirror = LongArray(n) { PerceptualHasher.mirrorDHash(fingerprints[it].dHash) }
        val dvTransposed = LongArray(n) { PerceptualHasher.transposeBits8x8(fingerprints[it].dHashV) }

        val workers = Runtime.getRuntime().availableProcessors().coerceIn(2, 8)
        val progress = AtomicInteger()

        val parts = (0 until workers).map { w ->
            async(Dispatchers.Default) {
                val bufD = IntArray(n)
                val bufP = IntArray(n)
                val candidates = IntArray(n)
                val seen = BooleanArray(n)
                val local = ArrayList<PairMatch>()

                var i = w
                while (i < n) {
                    val fa = fingerprints[i]
                    var candCount = 0

                    val countD = dIndex.query(fa.dHash, bufD)
                    for (k in 0 until countD) {
                        val j = bufD[k]
                        if (j > i && !seen[j]) {
                            seen[j] = true
                            candidates[candCount++] = j
                        }
                    }
                    val countP = pIndex.query(fa.pHash, bufP)
                    for (k in 0 until countP) {
                        val j = bufP[k]
                        if (j > i && !seen[j]) {
                            seen[j] = true
                            candidates[candCount++] = j
                        }
                    }

                    for (k in 0 until candCount) {
                        val j = candidates[k]
                        seen[j] = false
                        val fb = fingerprints[j]
                        // dHash 门控:原向 / 镜像 / 旋转三条路径的 d 特征全部超阈值 → 必不匹配
                        if (PerceptualHasher.hamming(fa.dHash, fb.dHash) > gate &&
                            PerceptualHasher.hamming(fa.dHash, dMirror[j]) > gate
                        ) {
                            // H(x, ~y) = 64 - H(x, y),一次汉明覆盖旋转的 ±两种方向
                            val hT = PerceptualHasher.hamming(fa.dHash, dvTransposed[j])
                            if (minOf(hT, 64 - hT) > gate) continue
                        }
                        Matcher.evaluate(fa, fb, imagesById, sensitivity)
                            ?.let { local.add(it) }
                    }

                    val done = progress.incrementAndGet()
                    if (done % 500 == 0) onProgress(done, n)
                    i += workers
                }
                local
            }
        }

        val matches = parts.flatMap { it.await() }
        onProgress(n, n)
        matches
    }

    private fun ImageMetadata.toEngineImage() = EngineImage(
        id = id,
        displayNameLower = displayName.lowercase(),
        sizeBytes = sizeBytes,
        width = width,
        height = height,
        dateAddedMs = dateAdded
    )

    /** 供 UI 显示的调试信息(汉明距离),保留给预览页扩展使用。 */
    fun debugDistance(a: Fingerprint, b: Fingerprint): String {
        return "a=${PerceptualHasher.hamming(a.aHash, b.aHash)} " +
            "d=${PerceptualHasher.hamming(a.dHash, b.dHash)} " +
            "dv=${PerceptualHasher.hamming(a.dHashV, b.dHashV)} " +
            "p=${PerceptualHasher.hamming(a.pHash, b.pHash)}"
    }
}
