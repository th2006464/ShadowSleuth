package com.shadowsleuth.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.shadowsleuth.app.data.model.ImageMetadata
import com.shadowsleuth.app.ui.theme.IosText
import com.shadowsleuth.app.ui.theme.LocalAppleColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 时间上下文九宫格:结果图居中,按保存时间展示它前后各 4 张的邻近照片。
 * 阅读顺序即时间顺序 —— 左上最早,右下最晚;缺失槽位显示"无照片"。
 */
@Composable
fun TimeContextGridDialog(
    target: ImageMetadata,
    neighbors: List<ImageMetadata>,
    onImageClick: (ImageMetadata) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalAppleColors.current
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    val cellDateFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }
    val cellTimeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    // 拆分前后邻居:neighbors 为时间升序且必含 target
    val centerIdx = neighbors.indexOfFirst { it.id == target.id }.coerceAtLeast(0)
    val before = neighbors.subList(0, centerIdx)
    val after = neighbors.subList(
        (centerIdx + 1).coerceAtMost(neighbors.size),
        neighbors.size
    )
    val slots: List<ImageMetadata?> = listOf(
        before.getOrNull(0), before.getOrNull(1), before.getOrNull(2), before.getOrNull(3),
        target,
        after.getOrNull(0), after.getOrNull(1), after.getOrNull(2), after.getOrNull(3)
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            // 三列等宽:屏幕宽 - 页边距 40 - 卡片内边距 28 - 列间距 20
            val cell = (maxWidth - 88.dp) / 3

            Column {
                // 标题行
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "时间上下文",
                            style = IosText.headline,
                            color = c.label
                        )
                        Text(
                            text = "结果图 ${dateFmt.format(Date(target.savedDateMs))} 前后的照片",
                            style = IosText.footnote,
                            color = c.label2,
                            maxLines = 1
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "关闭",
                        tint = c.label2,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss)
                            .padding(8.dp)
                            .size(22.dp)
                    )
                }

                Spacer(Modifier.height(10.dp))

                // 时间方向提示
                Row(Modifier.fillMaxWidth()) {
                    Text(text = "← 更早", style = IosText.caption2, color = c.label3)
                    Spacer(Modifier.weight(1f))
                    Text(text = "更晚 →", style = IosText.caption2, color = c.label3)
                }

                Spacer(Modifier.height(8.dp))

                // 九宫格卡片
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(c.bgCell)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    slots.chunked(3).forEach { rowSlots ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            rowSlots.forEachIndexed { i, image ->
                                GridCell(
                                    image = image,
                                    isCenter = image != null && image.id == target.id,
                                    cellSize = cell,
                                    dateFmt = cellDateFmt,
                                    timeFmt = cellTimeFmt,
                                    onClick = image?.let { img -> { onImageClick(img) } }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GridCell(
    image: ImageMetadata?,
    isCenter: Boolean,
    cellSize: Dp,
    dateFmt: SimpleDateFormat,
    timeFmt: SimpleDateFormat,
    onClick: (() -> Unit)?
) {
    val c = LocalAppleColors.current
    Column(
        modifier = Modifier.width(cellSize),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(cellSize)
                .clip(RoundedCornerShape(12.dp))
                .border(
                    width = if (isCenter) 2.dp else 1.dp,
                    color = if (isCenter) c.green else c.separator,
                    shape = RoundedCornerShape(12.dp)
                )
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            if (image != null) {
                ThumbnailImage(
                    image = image,
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = 12.dp
                )
                if (isCenter) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(c.accentText)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "结果",
                            style = IosText.caption2.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                    }
                }
            } else {
                Text(
                    text = "无照片",
                    style = IosText.caption2,
                    color = c.label3
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        if (image != null && image.savedDateMs > 0) {
            Text(
                text = dateFmt.format(Date(image.savedDateMs)),
                style = IosText.caption2,
                color = if (isCenter) c.label else c.label2,
                maxLines = 1
            )
            Text(
                text = timeFmt.format(Date(image.savedDateMs)),
                style = IosText.caption2.copy(
                    fontWeight = if (isCenter) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (isCenter) c.label else c.label2,
                maxLines = 1
            )
        }
    }
}
