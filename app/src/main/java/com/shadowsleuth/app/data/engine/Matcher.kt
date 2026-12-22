package com.shadowsleuth.app.data.engine

/**
 * 匹配判定:多特征交叉验证 + 分级 + 评分 + 变换容忍(镜像/旋转)。
 *
 * 设计要点:
 * - 候选召回走 [LshIndex](dHash 与 pHash 各建一份,任一命中即为候选),
 *   召回保证距离 ≤ 15,所有分级阈值都 ≤ 15,不存在静默漏报。
 * - 分级必须同时满足多个特征的距离约束 —— 单一哈希的"天花板效应"
 *   (平坦图片、带噪截图互相都像)被有效抑制。
 * - 文件名与字节大小不再参与判定,只作为结果上的辅助标签,
 *   修复"文件名不同时同一张图识别不到"的问题。
 */
object Matcher {

    /** 匹配灵敏度。 */
    enum class Sensitivity(val label: String) {
        LOOSE("宽松"), BALANCED("均衡"), STRICT("严格")
    }

    /** EXACT:内容逐像素等价(解码抖动容差内)。 */
    const val EXACT_A = 4
    const val EXACT_D = 6
    const val EXACT_P = 8

    /** NEAR:压缩/缩放/色调调整后仍视为同一张。 */
    const val NEAR_D = 8
    const val NEAR_P = 9
    const val NEAR_A = 10

    /** SIMILAR 阈值按灵敏度分档,全部 ≤ 15(索引召回上界)。 */
    data class SimilarThresholds(val d: Int, val p: Int, val a: Int)

    val SIMILAR_THRESHOLDS = mapOf(
        Sensitivity.LOOSE to SimilarThresholds(d = 14, p = 15, a = 14),
        Sensitivity.BALANCED to SimilarThresholds(d = 12, p = 13, a = 12),
        Sensitivity.STRICT to SimilarThresholds(d = 9, p = 10, a = 10)
    )

    // ── 两指纹判定 ────────────────────────────────────────────────────────────

    /**
     * 评估两张指纹是否匹配。不匹配返回 null。
     * 依次尝试:原方向 → 水平镜像 → 90° 旋转(近似信号)。
     */
    fun evaluate(
        fa: Fingerprint,
        fb: Fingerprint,
        imagesById: Map<Long, EngineImage>,
        sensitivity: Sensitivity
    ): PairMatch? {
        evaluateOrientation(fa, fb, MatchTransform.NONE, imagesById, sensitivity)?.let { return it }
        evaluateOrientation(fa, fb, MatchTransform.MIRROR, imagesById, sensitivity)?.let { return it }
        evaluateOrientation(fa, fb, MatchTransform.ROTATION, imagesById, sensitivity)?.let { return it }
        return null
    }

    private fun evaluateOrientation(
        fa: Fingerprint,
        fb: Fingerprint,
        transform: MatchTransform,
        imagesById: Map<Long, EngineImage>,
        sensitivity: Sensitivity
    ): PairMatch? {
        val dEff: Int
        val grade: MatchGrade
        val t = SIMILAR_THRESHOLDS.getValue(sensitivity)

        when (transform) {
            MatchTransform.NONE -> {
                val d = PerceptualHasher.hamming(fa.dHash, fb.dHash)
                val p = PerceptualHasher.hamming(fa.pHash, fb.pHash)
                val a = PerceptualHasher.hamming(fa.aHash, fb.aHash)
                val dv = PerceptualHasher.hamming(fa.dHashV, fb.dHashV)
                grade = gradeOf(d, p, a, t, dvCheck = dv) ?: return null
                dEff = maxOf(d, p, a, dv)
            }

            MatchTransform.MIRROR -> {
                // 水平镜像:dHash 行内反序后取反、aHash/dHashV 行内反序;
                // pHash 已在构造时水平折叠,镜像下逐位不变,p 距离即为原值
                val d = PerceptualHasher.hamming(fa.dHash, PerceptualHasher.mirrorDHash(fb.dHash))
                val a = PerceptualHasher.hamming(fa.aHash, PerceptualHasher.mirrorAHash(fb.aHash))
                val dv = PerceptualHasher.hamming(fa.dHashV, PerceptualHasher.mirrorDHashV(fb.dHashV))
                val p = PerceptualHasher.hamming(fa.pHash, fb.pHash)
                grade = gradeOf(d, minOf(p + 2, LshIndex.GUARANTEED_RECALL_DISTANCE), a, t, dvCheck = dv)
                    ?: return null
                dEff = maxOf(d, a, dv)
            }

            MatchTransform.ROTATION -> {
                // 90° 旋转:dHash ↔ 转置后的 dHashV(顺/逆时针差一次按位取反,两者取小)
                val tDv = PerceptualHasher.transposeBits8x8(fb.dHashV)
                val dCross = minOf(
                    PerceptualHasher.hamming(fa.dHash, tDv),
                    PerceptualHasher.hamming(fa.dHash, tDv.inv())
                )
                val tD = PerceptualHasher.transposeBits8x8(fb.dHash)
                val dvCross = minOf(
                    PerceptualHasher.hamming(fa.dHashV, tD),
                    PerceptualHasher.hamming(fa.dHashV, tD.inv())
                )
                // aHash 是均值网格,旋转 ≈ 转置(±行/列反转),取多候选最小值
                val aT0 = PerceptualHasher.transposeBits8x8(fb.aHash)
                val aT = minOf(
                    PerceptualHasher.hamming(fa.aHash, aT0),
                    PerceptualHasher.hamming(fa.aHash, PerceptualHasher.mirrorAHash(aT0)),
                    PerceptualHasher.hamming(fa.aHash, PerceptualHasher.flipVerticalAHash(aT0))
                )
                // 旋转只有近似信号,最高判为 SIMILAR,由像素复核(搜索流程)负责升级
                grade = when {
                    dCross <= t.d && dvCross <= t.d && aT <= t.a -> MatchGrade.SIMILAR
                    else -> return null
                }
                dEff = maxOf(dCross, dvCross, aT)
            }
        }

        val ia = imagesById[fa.imageId]
        val ib = imagesById[fb.imageId]
        val score = scoreOf(dEff)
        return PairMatch(
            aId = fa.imageId,
            bId = fb.imageId,
            grade = grade,
            score = score,
            transform = transform,
            sameSizeBytes = ia != null && ib != null && ia.sizeBytes == ib.sizeBytes,
            sameName = ia != null && ib != null && ia.displayNameLower == ib.displayNameLower
        )
    }

    private fun gradeOf(
        d: Int,
        p: Int,
        a: Int,
        t: SimilarThresholds,
        dvCheck: Int
    ): MatchGrade? = when {
        a <= EXACT_A && d <= EXACT_D && p <= EXACT_P && dvCheck <= NEAR_D -> MatchGrade.EXACT
        d <= NEAR_D && p <= NEAR_P && a <= NEAR_A && dvCheck <= NEAR_D -> MatchGrade.NEAR
        d <= t.d && p <= t.p && a <= t.a && dvCheck <= t.d -> MatchGrade.SIMILAR
        else -> null
    }

    /** 距离 → 0-100 分数。dEff=0 → 100,dEff=8 → 88,dEff=15 → 77。 */
    fun scoreOf(dEff: Int): Int =
        (100 - (dEff * 100L + 32) / 64).toInt().coerceIn(1, 100)

    // ── 像素级复核(仅单图搜索流程使用) ─────────────────────────────────────

    /**
     * 32×32 灰度归一化互相关(NCC)→ 0-100。
     * 逐像素相同的图 ≈ 100;不相关内容 ≈ 50;负相关 < 50。
     * 用于剔除哈希层面的平坦图片误报。
     */
    fun pixelSimilarity(g1: ByteArray, g2: ByteArray): Int {
        require(g1.size == g2.size && g1.isNotEmpty())
        val n = g1.size
        var m1 = 0.0
        var m2 = 0.0
        for (i in 0 until n) {
            m1 += g1[i].toInt() and 0xFF
            m2 += g2[i].toInt() and 0xFF
        }
        m1 /= n
        m2 /= n
        var num = 0.0
        var s1 = 0.0
        var s2 = 0.0
        for (i in 0 until n) {
            val x = (g1[i].toInt() and 0xFF) - m1
            val y = (g2[i].toInt() and 0xFF) - m2
            num += x * y
            s1 += x * x
            s2 += y * y
        }
        val denom = Math.sqrt(s1) * Math.sqrt(s2)
        if (denom < 1e-9) {
            // 两者都完全平坦:要么同色(视为一致),要么无法区分
            return if (Math.abs(m1 - m2) < 1.0) 100 else 0
        }
        val ncc = (num / denom).coerceIn(-1.0, 1.0)
        return ((ncc + 1.0) * 50.0).toInt()
    }

    /** 像素复核后修正结论:误报剔除、真重复升级、分数融合。 */
    fun refineWithPixels(base: PairMatch, pixelScore: Int): PairMatch? {
        if (pixelScore < 80) return null // 哈希撞车但像素无关 → 剔除
        val fusedScore = ((base.score * 55 + pixelScore * 45) + 50) / 100
        val grade = when {
            pixelScore >= 99 && base.transform == MatchTransform.NONE -> MatchGrade.EXACT
            pixelScore >= 93 && base.grade == MatchGrade.SIMILAR -> MatchGrade.NEAR
            else -> base.grade
        }
        return base.copy(grade = grade, score = fusedScore.coerceIn(1, 100))
    }
}
