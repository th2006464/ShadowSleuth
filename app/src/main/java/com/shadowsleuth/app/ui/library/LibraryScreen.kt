package com.shadowsleuth.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.shadowsleuth.app.data.engine.Matcher
import com.shadowsleuth.app.ui.components.AppleButton
import com.shadowsleuth.app.ui.components.AppleEmptyState
import com.shadowsleuth.app.ui.components.AppleListRow
import com.shadowsleuth.app.ui.components.AppleListSection
import com.shadowsleuth.app.ui.components.AppleLinearProgress
import com.shadowsleuth.app.ui.components.AppleNavAction
import com.shadowsleuth.app.ui.components.AppleScrollScreen
import com.shadowsleuth.app.ui.components.AppleSegmented
import com.shadowsleuth.app.ui.theme.IosText
import com.shadowsleuth.app.ui.theme.LocalAppleColors
import com.shadowsleuth.app.viewmodel.ScanState
import com.shadowsleuth.app.viewmodel.ScanViewModel

/**
 * 相册页(首页):大标题 + 分组设置 + 扫描进度 + 结果入口。
 * 扫描是一键式的:读取相册 → 建指纹(带缓存)→ 匹配聚类。
 */
@Composable
fun LibraryScreen(
    viewModel: ScanViewModel,
    onOpenSettings: () -> Unit
) {
    val scanState = viewModel.scanState.collectAsState().value
    val minSizeKb by viewModel.minSizeKb.collectAsState()
    val sensitivity by viewModel.sensitivity.collectAsState()
    val cacheSize by viewModel.cacheSize.collectAsState()
    val c = LocalAppleColors.current

    AppleScrollScreen(
        title = "双影密探",
        navTrailing = {
            AppleNavAction(
                icon = Icons.Filled.Settings,
                contentDescription = "设置",
                onClick = onOpenSettings
            )
        }
    ) {
        item(key = "subtitle") {
            Text(
                text = "本地重复照片查重 · 不联网 · 不上传",
                style = IosText.footnote,
                color = c.label2,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)
            )
        }

        // 扫描卡
        item(key = "scanCard") {
            ScanCard(
                scanState = scanState,
                sensitivity = sensitivity,
                minSizeKb = minSizeKb,
                cacheSize = cacheSize,
                onStartScan = { viewModel.startScan() },
                onCancelScan = { viewModel.cancelScan() }
            )
        }

        // 匹配设置
        item(key = "sensitivity") {
            AppleListSection(
                header = "匹配灵敏度",
                footer = "灵敏度只影响「相似」档的下限:宽松 ≈78 分 · 均衡 ≈81 分 · 严格 ≈86 分。「完全重复」与「高度相似」两档(≥87 分)各灵敏度下相同。更改后重新扫描生效(指纹有缓存,重扫很快)。"
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 11.dp)) {
                    AppleSegmented(
                        items = listOf(
                            Matcher.Sensitivity.LOOSE to "宽松",
                            Matcher.Sensitivity.BALANCED to "均衡",
                            Matcher.Sensitivity.STRICT to "严格"
                        ),
                        selected = sensitivity,
                        onSelect = { viewModel.setSensitivity(it) }
                    )
                }
            }
        }

        item(key = "minSize") {
            AppleListSection(
                header = "扫描范围",
                footer = "忽略小于该大小的图片可以加快扫描,避免把缩略图/图标算进来。"
            ) {
                AppleListRow(
                    title = "忽略小图",
                    value = if (minSizeKb <= 0) "不过滤" else "小于 ${minSizeKb}KB",
                    icon = Icons.Outlined.PhotoLibrary,
                    onClick = null
                )
            }
        }
    }
}

@Composable
private fun ScanCard(
    scanState: ScanState,
    sensitivity: Matcher.Sensitivity,
    minSizeKb: Int,
    cacheSize: Int,
    onStartScan: () -> Unit,
    onCancelScan: () -> Unit
) {
    val c = LocalAppleColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(c.bgCell)
            .padding(20.dp)
    ) {
        when (scanState) {
            is ScanState.Idle, is ScanState.Complete -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.fill2),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.PhotoLibrary,
                            contentDescription = null,
                            tint = c.accentText,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(
                            text = when (scanState) {
                                is ScanState.Complete ->
                                    "发现 ${scanState.groups.size} 组重复 · ${scanState.images.size} 张已索引"
                                else -> "扫描整个相册"
                            },
                            style = IosText.headline,
                            color = c.label
                        )
                        Text(
                            text = if (cacheSize > 0) {
                                "指纹缓存 $cacheSize 条 · 增量扫描"
                            } else {
                                "首次扫描会为每张图建立指纹,之后秒级完成"
                            },
                            style = IosText.footnote,
                            color = c.label2
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                AppleButton(
                    text = when (scanState) {
                        is ScanState.Complete -> "重新扫描"
                        else -> "开始扫描"
                    },
                    onClick = onStartScan,
                    icon = Icons.Filled.AutoFixHigh,
                    fullWidth = true
                )
            }

            is ScanState.Scanning -> {
                val (phaseText, progressText) = when (scanState.phase) {
                    "query" -> "正在读取相册…" to scanState.progress.toString()
                    "fingerprint" -> "正在计算指纹…" to
                        if (scanState.total > 0) "${scanState.progress}/${scanState.total}" else ""
                    "match" -> "正在匹配聚类…" to
                        if (scanState.total > 0) "${scanState.progress}/${scanState.total}" else ""
                    else -> "处理中…" to ""
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.AutoFixHigh,
                        contentDescription = null,
                        tint = c.accentText,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(phaseText, style = IosText.headline, color = c.label)
                        if (progressText.isNotEmpty()) {
                            Text(progressText, style = IosText.footnote, color = c.label2)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                val progress = if (scanState.total > 0) {
                    scanState.progress.toFloat() / scanState.total
                } else 0f
                AppleLinearProgress(progress = progress)
                Spacer(Modifier.height(14.dp))
                AppleButton(
                    text = "暂停",
                    onClick = onCancelScan,
                    style = com.shadowsleuth.app.ui.components.AppleButtonStyle.PLAIN,
                    fullWidth = true
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "暂停后进度自动保存,重新扫描会从断点继续,已算好的指纹不会重算。",
                    style = IosText.caption1,
                    color = c.label3,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            is ScanState.Error -> {
                AppleEmptyState(
                    icon = Icons.Filled.Close,
                    title = "扫描失败",
                    subtitle = scanState.message,
                    action = {
                        AppleButton(text = "重试", onClick = onStartScan, fullWidth = true)
                    }
                )
            }
        }
    }
}
