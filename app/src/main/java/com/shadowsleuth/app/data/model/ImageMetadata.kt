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
     * 默认展示用的"保存时间":照片保存到手机的时间(入库时间优先,退回文件修改时间)。
     * 这是列表/缩略图/排序的默认时间;EXIF 拍摄时间在点击图片后的详情中单独显示。
     */
    val savedDateMs: Long
        get() = when {
            dateAdded > 0 -> dateAdded
            dateModifiedSec > 0 -> dateModifiedSec * 1000
            else -> 0L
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
