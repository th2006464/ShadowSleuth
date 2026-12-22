package com.shadowsleuth.app.data.model

import android.net.Uri

/**
 * 图片元数据模型
 */
data class ImageMetadata(
    val id: Long,
    val uri: Uri,
    val path: String,
    val displayName: String,
    val sizeBytes: Long,
    val dateAdded: Long,
    val width: Int,
    val height: Int,
    val mimeType: String,
    /** MediaStore DATE_MODIFIED(秒)。用于指纹缓存失效判断。 */
    val dateModifiedSec: Long = 0L,
    /** MediaStore DATE_TAKEN(毫秒,来自 EXIF 拍摄时间;部分图片来源可能缺失为 0)。 */
    val dateTakenMs: Long = 0L
) {
    val formattedSize: String
        get() = formatBytes(sizeBytes)

    val formattedDimensions: String
        get() = "${width} × $height"

    /**
     * 展示用的"照片时间":拍摄时间优先,缺失时退回入库时间,再退回文件修改时间。
     * 本应用的定位是以时间为核心的检索工具,该值贯穿搜索结果/分组/排序。
     */
    val bestDateMs: Long
        get() = when {
            dateTakenMs > 0 -> dateTakenMs
            dateAdded > 0 -> dateAdded
            dateModifiedSec > 0 -> dateModifiedSec * 1000
            else -> 0L
        }

    /** 时间是否来自 EXIF(可信度最高,建库时优先采信)。 */
    val hasExifTime: Boolean
        get() = dateTakenMs > 0

    /** [bestDateMs] 的时间来源标签:拍摄(EXIF)/ 入库 / 文件。 */
    val timeSourceLabel: String
        get() = when {
            dateTakenMs > 0 -> "拍摄"
            dateAdded > 0 -> "入库"
            else -> "文件"
        }

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes < 1024) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024) return "%.1f KB".format(kb)
            val mb = kb / 1024.0
            if (mb < 1024) return "%.1f MB".format(mb)
            val gb = mb / 1024.0
            return "%.2f GB".format(gb)
        }
    }
}
