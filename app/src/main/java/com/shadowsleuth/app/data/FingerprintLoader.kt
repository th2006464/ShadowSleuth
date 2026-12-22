package com.shadowsleuth.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.shadowsleuth.app.data.engine.Fingerprint
import com.shadowsleuth.app.data.engine.PerceptualHasher
import com.shadowsleuth.app.data.model.ImageMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

/**
 * 指纹加载器:Android 解码层 → 纯 Kotlin 哈希引擎。
 *
 * 解码策略与 v1 相同(inSampleSize 一步缩样,RGB_565,复用 MediaStore 宽高),
 * 目标尺寸略提高到 96px,给 32×32 pHash 留出余量。
 * 灰度提取 + 重采样 + 全部哈希运算都在纯 Kotlin 引擎中完成,
 * 保证跨设备结果一致(缓存可比对)且可单元测试。
 */
class FingerprintLoader(private val context: Context) {

    companion object {
        /** 解码目标边长(像素)。 */
        const val DECODE_TARGET = 96

        /** 像素复核用的灰度尺寸。 */
        const val VERIFY_SIZE = 32

        /** 并发解码上限。 */
        const val PARALLELISM = 6
    }

    /** 解码单张图片并计算指纹;失败返回 null。 */
    suspend fun compute(uri: Uri, imgWidth: Int, imgHeight: Int): Fingerprint? =
        withContext(Dispatchers.IO) {
            val gray = decodeGray(uri, imgWidth, imgHeight, DECODE_TARGET)
                ?: return@withContext null
            PerceptualHasher.computeFingerprint(-1L, gray.buffer, gray.width, gray.height)
        }

    /**
     * 批量计算指纹。优先命中 [cache] 的有效条目,只对缺失/过期的图片解码。
     * @param onCheckpoint 每个并发批次(50 张)完成后回调该批成功算出的指纹,
     *   供调用方增量持久化 —— 中断(暂停/进程被杀)后可从缓存断点续算。
     * @return (指纹列表, 与图片列表下标对齐,未算出的项为 null;缓存命中数)
     */
    suspend fun computeBatch(
        images: List<ImageMetadata>,
        cache: Map<Long, HashCacheStore.CacheEntry>,
        onProgress: (computed: Int, total: Int) -> Unit = { _, _ -> },
        onCheckpoint: suspend (chunk: List<Pair<ImageMetadata, Fingerprint>>) -> Unit = { _ -> }
    ): Pair<List<Fingerprint?>, Int> = withContext(Dispatchers.IO) {
        val total = images.size
        val results = arrayOfNulls<Fingerprint>(total)
        var cacheHits = 0
        val semaphore = Semaphore(PARALLELISM)
        val pending = mutableListOf<Int>()

        images.forEachIndexed { i, img ->
            val entry = cache[img.id]
            if (entry != null &&
                entry.sizeBytes == img.sizeBytes &&
                entry.dateModifiedSec == img.dateModifiedSec
            ) {
                results[i] = entry.fingerprint
                cacheHits++
            } else {
                pending.add(i)
            }
        }

        coroutineScope {
            pending.chunked(50).forEach { batch ->
                yield()
                val deferred = batch.map { idx ->
                    async {
                        semaphore.withPermit {
                            val img = images[idx]
                            compute(img.uri, img.width, img.height)
                                ?.copy(imageId = img.id)
                        }
                    }
                }
                val chunkOk = ArrayList<Pair<ImageMetadata, Fingerprint>>(batch.size)
                deferred.forEachIndexed { k, d ->
                    val fp = d.await()
                    results[batch[k]] = fp
                    if (fp != null) chunkOk.add(images[batch[k]] to fp)
                }
                if (chunkOk.isNotEmpty()) onCheckpoint(chunkOk)
                withContext(Dispatchers.Main) {
                    onProgress(cacheHits + pending.indexOf(batch.last()) + 1, total)
                }
            }
        }

        results.toList() to cacheHits
    }

    /**
     * 解码并缩样为灰度图。用于指纹计算与像素复核。
     */
    suspend fun decodeGray(
        uri: Uri,
        imgWidth: Int,
        imgHeight: Int,
        targetSize: Int
    ): GrayImage? = withContext(Dispatchers.IO) {
        try {
            var sample = 1
            var w = imgWidth
            var h = imgHeight
            if (w > 0 && h > 0) {
                while (w / 2 >= targetSize && h / 2 >= targetSize) {
                    w /= 2
                    h /= 2
                    sample *= 2
                }
            } else {
                // 宽高未知(相册选择器拿到的 URI):先探测
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                w = bounds.outWidth
                h = bounds.outHeight
                if (w <= 0 || h <= 0) return@withContext null
                while (w / 2 >= targetSize && h / 2 >= targetSize) {
                    w /= 2
                    h /= 2
                    sample *= 2
                }
            }

            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            } ?: return@withContext null

            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            bitmap.recycle()

            val gray = ByteArray(pixels.size)
            for (i in pixels.indices) {
                val p = pixels[i]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                gray[i] = (0.299 * r + 0.587 * g + 0.114 * b).toInt().coerceIn(0, 255).toByte()
            }
            GrayImage(gray, bitmap.width, bitmap.height)
        } catch (_: Exception) {
            null
        }
    }

    /** 解码到固定尺寸的复核灰度图(32×32)。 */
    suspend fun decodeForVerification(
        uri: Uri,
        imgWidth: Int,
        imgHeight: Int
    ): ByteArray? {
        val gray = decodeGray(uri, imgWidth, imgHeight, VERIFY_SIZE) ?: return null
        return PerceptualHasher.resampleBox(gray.buffer, gray.width, gray.height, VERIFY_SIZE, VERIFY_SIZE)
    }

    data class GrayImage(val buffer: ByteArray, val width: Int, val height: Int)
}
