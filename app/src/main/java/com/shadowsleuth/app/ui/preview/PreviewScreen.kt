package com.shadowsleuth.app.ui.preview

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
 */
@Composable
fun PreviewScreen(
    image: ImageMetadata,
    onBack: () -> Unit
) {
    val c = LocalAppleColors.current
    val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bgGrouped)
    ) {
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
                    model = image.uri,
                    contentDescription = image.displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // 文件信息
            AppleListSection(header = "文件") {
                AppleListRow("名称", value = image.displayName, showDivider = true)
                AppleListRow(
                    "拍摄时间(EXIF)",
                    value = if (image.dateTakenMs > 0) dateFmt.format(Date(image.dateTakenMs)) else "—",
                    showDivider = true
                )
                AppleListRow("大小", value = image.formattedSize, showDivider = true)
                AppleListRow("尺寸", value = image.formattedDimensions, showDivider = true)
                AppleListRow("格式", value = image.mimeType, showDivider = true)
                AppleListRow(
                    "入库时间",
                    value = if (image.dateAdded > 0) dateFmt.format(Date(image.dateAdded)) else "—",
                    showDivider = false
                )
            }

            if (image.path.isNotBlank()) {
                AppleListSection(header = "路径") {
                    PathRow(image.path)
                }
            }
            Spacer(Modifier.height(24.dp))
        }

        // 顶部返回(悬浮在图片上方)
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
