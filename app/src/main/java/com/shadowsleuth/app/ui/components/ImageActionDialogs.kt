package com.shadowsleuth.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shadowsleuth.app.data.model.ImageMetadata
import com.shadowsleuth.app.ui.theme.IosText
import com.shadowsleuth.app.ui.theme.LocalAppleColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 长按图片的动作面板:查看详情 / 删除。 */
@Composable
fun ImageActionSheet(
    image: ImageMetadata,
    onViewDetails: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AppleActionSheet(
        onDismiss = onDismiss,
        title = image.displayName
    ) {
        AppleActionSheetItem(
            icon = Icons.Filled.Info,
            text = "查看详情",
            onClick = onViewDetails
        )
        AppleActionSheetItem(
            icon = Icons.Filled.Delete,
            text = "删除这张图片",
            onClick = onDelete,
            destructive = true
        )
    }
}

/** 图片详情(iOS 分组列表式弹层)。 */
@Composable
fun ImageDetailDialog(
    image: ImageMetadata,
    onDismiss: () -> Unit
) {
    val c = LocalAppleColors.current
    val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

    AppleAlertDialog(
        onDismiss = onDismiss,
        title = "图片详情",
        confirmText = "好",
        onConfirm = onDismiss
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            DetailRow("名称", image.displayName)
            // 仅真实 EXIF 时间才称"拍摄时间";否则不显示该行,避免与入库时间重复误导
            if (image.dateTakenMs > 0) {
                DetailRow("拍摄时间(EXIF)", dateFmt.format(Date(image.dateTakenMs)))
            }
            DetailRow("大小", image.formattedSize)
            DetailRow("尺寸", image.formattedDimensions)
            DetailRow("格式", image.mimeType)
            if (image.dateAdded > 0) {
                DetailRow("入库时间", dateFmt.format(Date(image.dateAdded)))
            }
        }
    }
}

/** 删除确认警示框(破坏性行为须警示 + 取消,feedback.md)。 */
@Composable
fun DeleteConfirmDialog(
    image: ImageMetadata,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AppleAlertDialog(
        onDismiss = onDismiss,
        title = "删除图片",
        message = "“${image.displayName}”将被移入系统回收站(若设备支持),此操作需二次确认。",
        confirmText = "删除",
        onConfirm = onConfirm,
        confirmDestructive = true,
        dismissText = "取消"
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    val c = LocalAppleColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = IosText.footnote,
            color = c.label2,
            modifier = Modifier.width(64.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = IosText.footnote.copy(fontWeight = FontWeight.Medium),
            color = c.label
        )
    }
}
