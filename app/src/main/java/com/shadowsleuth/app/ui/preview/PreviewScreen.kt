package com.shadowsleuth.app.ui.preview

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.shadowsleuth.app.data.model.ImageMetadata
import com.shadowsleuth.app.ui.components.AppleListRow
import com.shadowsleuth.app.ui.components.AppleListSection
import com.shadowsleuth.app.ui.components.AppleNavAction
import com.shadowsleuth.app.ui.theme.IosText
import com.shadowsleuth.app.ui.theme.LocalAppleColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 预览页:大图 + iOS 分组信息列表。
 * 支持左右滑动切换照片 —— 滑动序列为 [images](保存时间升序):
 * 左滑看更早的照片,右滑看更晚的,与九宫格的时间心智一致。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PreviewScreen(
    image: ImageMetadata,
    images: List<ImageMetadata> = emptyList(),
    onBack: () -> Unit
) {
    val c = LocalAppleColors.current
    val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

    // 滑动序列:目标不在列表中(或列表为空)时退化为单张,不滑也不崩
    val pages = remember(image.id, images) {
        if (images.isEmpty() || images.none { it.id == image.id }) listOf(image) else images
    }
    val pagerState = rememberPagerState(
        initialPage = pages.indexOfFirst { it.id == image.id }.coerceAtLeast(0)
    ) { pages.size }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bgGrouped)
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val current = pages[page]
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                // 图片
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .height(330.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(c.bgCell2),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = current.uri,
                        contentDescription = current.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // 文件信息
                AppleListSection(header = "文件") {
                    AppleListRow("名称", value = current.displayName, showDivider = true)
                    AppleListRow(
                        "拍摄时间(EXIF)",
                        value = if (current.dateTakenMs > 0) dateFmt.format(Date(current.dateTakenMs)) else "—",
                        showDivider = true
                    )
                    AppleListRow("大小", value = current.formattedSize, showDivider = true)
                    AppleListRow("尺寸", value = current.formattedDimensions, showDivider = true)
                    AppleListRow("格式", value = current.mimeType, showDivider = true)
                    AppleListRow(
                        "入库时间",
                        value = if (current.dateAdded > 0) dateFmt.format(Date(current.dateAdded)) else "—",
                        showDivider = false
                    )
                }

                if (current.path.isNotBlank()) {
                    AppleListSection(header = "路径") {
                        PathRow(current.path)
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }

        // 顶部返回(悬浮在图片上方)+ 位置指示
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppleNavAction(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
                onClick = onBack
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = "预览",
                style = IosText.headline,
                color = c.label
            )
            if (pages.size > 1) {
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${pagerState.currentPage + 1} / ${pages.size}",
                    style = IosText.footnote.copy(fontWeight = FontWeight.Medium),
                    color = c.label2,
                    modifier = Modifier.padding(end = 16.dp)
                )
            }
        }
    }
}

@Composable
private fun PathRow(path: String) {
    val c = LocalAppleColors.current
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp)) {
        Text(
            text = path,
            style = IosText.footnote,
            color = c.label2,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}
