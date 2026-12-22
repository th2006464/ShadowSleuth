package com.shadowsleuth.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shadowsleuth.app.data.engine.MatchTransform
import com.shadowsleuth.app.data.model.DuplicateGroup
import com.shadowsleuth.app.data.model.GroupImage
import com.shadowsleuth.app.data.model.ImageMetadata
import com.shadowsleuth.app.ui.theme.IosText
import com.shadowsleuth.app.ui.theme.LocalAppleColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 重复组卡片:
 * - 等级徽章 + 组内数量 + 平均相似度;
 * - 横向缩略图,每张覆盖相似度百分比与变换标签;
 * - 建议保留的图片带绿色对勾标记(craft:一个视觉锚点,不堆装饰);
 * - 底部数据行:组保存时间范围 + 可释放空间。
 */
@Composable
fun DuplicateGroupCard(
    group: DuplicateGroup,
    onImageClick: (ImageMetadata) -> Unit,
    onImageLongClick: (ImageMetadata) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppleColors.current
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(c.bgCell)
            .padding(14.dp)
    ) {
        // 头部:等级 + 数量 + 平均相似度
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GradeBadge(group.grade)
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${group.size} 张",
                style = IosText.footnote,
                color = c.label2
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "平均 ${group.avgScore}%",
                style = IosText.footnote.copy(fontWeight = FontWeight.SemiBold),
                color = c.label2
            )
        }

        Spacer(Modifier.height(12.dp))

        // 缩略图行
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(group.images, key = { it.image.id }) { gi ->
                GroupThumb(
                    groupImage = gi,
                    onClick = { onImageClick(gi.image) },
                    onLongClick = { onImageLongClick(gi.image) }
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // 底部数据行:保存时间范围(每张图的具体时间在缩略图下方)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val range = if (group.oldestDateMs == group.newestDateMs) {
                dateFmt.format(Date(group.oldestDateMs))
            } else {
                "${dateFmt.format(Date(group.oldestDateMs))} ~ ${dateFmt.format(Date(group.newestDateMs))}"
            }
            Text(
                text = range,
                style = IosText.footnote,
                color = c.label
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "可释放 ${group.wastedSpaceText}",
                style = IosText.caption1,
                color = c.label2
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupThumb(
    groupImage: GroupImage,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val c = LocalAppleColors.current
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    // 每张图的具体保存时间直接可见;EXIF 拍摄时间点击后在详情中查看
    Column(
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(108.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(
                    width = if (groupImage.isRecommended) 2.dp else 1.dp,
                    color = if (groupImage.isRecommended) c.green else c.separator,
                    shape = RoundedCornerShape(12.dp)
                )
        ) {
            ThumbnailImage(
                image = groupImage.image,
                modifier = Modifier.size(108.dp),
                cornerRadius = 12.dp
            )
            // 底部渐变 + 分数
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))
                        )
                    )
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                contentAlignment = Alignment.BottomStart
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${groupImage.score}%",
                        style = IosText.caption1.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White
                    )
                    if (groupImage.transform != MatchTransform.NONE) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = groupImage.transform.label,
                            style = IosText.caption2,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
            // 建议保留标记
            if (groupImage.isRecommended) {
                Box(
                    modifier = Modifier
                        .padding(6.dp)
                        .size(20.dp)
                        .align(Alignment.TopEnd)
                        .clip(CircleShape)
                        .background(c.green),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = "建议保留",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        val saved = groupImage.image.savedDateMs
        if (saved > 0) {
            Text(
                text = dateFmt.format(Date(saved)),
                style = IosText.caption2,
                color = c.label,
                maxLines = 1
            )
            Text(
                text = timeFmt.format(Date(saved)),
                style = IosText.caption2.copy(fontWeight = FontWeight.SemiBold),
                color = c.label2,
                maxLines = 1
            )
        } else {
            Text(
                text = "时间未知",
                style = IosText.caption2,
                color = c.label3,
                maxLines = 1
            )
        }
    }
}
