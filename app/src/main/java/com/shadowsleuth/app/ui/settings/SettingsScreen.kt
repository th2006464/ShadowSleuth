package com.shadowsleuth.app.ui.settings

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhotoSizeSelectSmall
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.shadowsleuth.app.BuildConfig
import com.shadowsleuth.app.data.UpdateChecker
import com.shadowsleuth.app.data.engine.Matcher
import com.shadowsleuth.app.ui.components.AppleAlertDialog
import com.shadowsleuth.app.ui.components.AppleListRow
import com.shadowsleuth.app.ui.components.AppleListSection
import com.shadowsleuth.app.ui.components.AppleNavAction
import com.shadowsleuth.app.ui.components.AppleScrollScreen
import com.shadowsleuth.app.ui.components.AppleSegmented
import com.shadowsleuth.app.ui.components.AppleSwitch
import com.shadowsleuth.app.ui.theme.IosText
import com.shadowsleuth.app.ui.theme.LocalAppleColors
import com.shadowsleuth.app.ui.theme.ThemeMode
import com.shadowsleuth.app.ui.theme.ThemeViewModel
import com.shadowsleuth.app.viewmodel.ScanViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 设置页:外观 / 匹配 / 缓存 / 删除权限 / 关于。
 * 遵循 settings.md:不常改的通用选项集中于此,分组呈现。
 */
@Composable
fun SettingsScreen(
    viewModel: ScanViewModel,
    themeViewModel: ThemeViewModel,
    onBack: () -> Unit
) {
    val themeMode by themeViewModel.themeMode.collectAsState()
    val sensitivity by viewModel.sensitivity.collectAsState()
    val minSizeKb by viewModel.minSizeKb.collectAsState()
    val cacheSize by viewModel.cacheSize.collectAsState()
    val cacheBytes by viewModel.cacheBytes.collectAsState()
    val cacheSavedAt by viewModel.cacheSavedAt.collectAsState()
    val deleteEnabled by viewModel.deletePermissionEnabled.collectAsState()

    var showClearCache by remember { mutableStateOf(false) }
    var updateState by remember { mutableStateOf<UpdateUiState>(UpdateUiState.Idle) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val c = LocalAppleColors.current
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }

    fun checkForUpdate() {
        if (updateState == UpdateUiState.Checking) return
        updateState = UpdateUiState.Checking
        scope.launch {
            val release = UpdateChecker.fetchLatest()
            updateState = when {
                release == null -> UpdateUiState.Failed
                UpdateChecker.isNewer(BuildConfig.VERSION_NAME, release.tagName) ->
                    UpdateUiState.Available(release)
                else -> UpdateUiState.UpToDate
            }
        }
    }

    fun downloadApk(release: UpdateChecker.ReleaseInfo) {
        runCatching {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val request = DownloadManager.Request(Uri.parse(release.apkUrl))
                .setTitle("双影密探 ${release.tagName}")
                .setDescription("下载完成后点击通知安装")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS,
                    "ShadowSleuth-${release.tagName}.apk"
                )
            dm.enqueue(request)
        }
    }

    fun openUrl(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    AppleScrollScreen(
        title = "设置",
        bottomExtraPadding = false,
        navLeading = {
            AppleNavAction(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
                onClick = onBack
            )
        }
    ) {
        // 外观
        item(key = "appearance") {
            AppleListSection(
                header = "外观",
                footer = "跟随系统时自动适配浅色/深色。"
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 11.dp)) {
                    AppleSegmented(
                        items = listOf(
                            ThemeMode.LIGHT to "浅色",
                            ThemeMode.DARK to "深色",
                            ThemeMode.SYSTEM to "跟随系统"
                        ),
                        selected = themeMode,
                        onSelect = { themeViewModel.setThemeMode(it) }
                    )
                }
            }
        }

        // 匹配
        item(key = "matching") {
            AppleListSection(
                header = "匹配",
                footer = "宽松:更多结果,可能含误报;严格:只保留几乎一致的图。更改后重新扫描生效。"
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
                AppleListRow(
                    title = "忽略小图",
                    value = if (minSizeKb <= 0) "不过滤" else "小于 ${minSizeKb}KB",
                    icon = Icons.Filled.PhotoSizeSelectSmall,
                    onClick = { viewModel.setMinSizeKb(nextMinSize(minSizeKb)) }
                )
            }
        }

        // 缓存
        item(key = "cache") {
            AppleListSection(
                header = "指纹缓存",
                footer = if (cacheSize > 0 && cacheSavedAt > 0) {
                    "更新于 ${dateFmt.format(Date(cacheSavedAt))}。缓存与相册增量同步,图片变化会自动重算。"
                } else {
                    "首次扫描后自动建立;缓存让后续扫描只需处理新增或变化的图片。"
                }
            ) {
                AppleListRow(
                    title = "已缓存",
                    value = "$cacheSize 条 · ${formatBytes(cacheBytes)}",
                    icon = Icons.Filled.Memory
                )
                AppleListRow(
                    title = "清除缓存",
                    icon = Icons.Filled.CleaningServices,
                    destructive = cacheSize > 0,
                    showDivider = false,
                    onClick = { if (cacheSize > 0) showClearCache = true }
                )
            }
        }

        // 删除权限
        item(key = "delete") {
            AppleListSection(
                header = "删除权限",
                footer = "默认关闭。开启后长按图片可以删除;Android 10+ 首次删除时系统会再次向你要一次授权。"
            ) {
                AppleListRow(
                    title = "允许删除图片",
                    icon = Icons.Filled.Info,
                    showDivider = false,
                    trailing = {
                        AppleSwitch(
                            checked = deleteEnabled,
                            onCheckedChange = { viewModel.setDeletePermissionEnabled(it) }
                        )
                    }
                )
            }
        }

        // 关于
        item(key = "about") {
            AppleListSection(
                header = "关于",
                footer = "检查更新仅在你点击时联网(GitHub);其余时间应用完全离线。"
            ) {
                AppleListRow("版本", value = BuildConfig.VERSION_NAME)
                AppleListRow(
                    title = "检查更新",
                    icon = Icons.Filled.SystemUpdateAlt,
                    value = when (val s = updateState) {
                        UpdateUiState.Checking -> "检查中…"
                        UpdateUiState.UpToDate -> "已是最新"
                        UpdateUiState.Downloading -> "下载中…"
                        is UpdateUiState.Available -> "有新版本 ${s.release.tagName}"
                        UpdateUiState.Failed -> "失败,点击重试"
                        UpdateUiState.Idle -> null
                    },
                    onClick = { checkForUpdate() }
                )
                AppleListRow(
                    "项目主页",
                    value = "GitHub",
                    onClick = { openUrl("https://github.com/th2006464/ShadowSleuth") }
                )
                AppleListRow("联系方式", value = "微信 Fox_Tang", showDivider = false)
            }
            Spacer(Modifier.height(8.dp))
            Column(Modifier.padding(horizontal = 32.dp)) {
                Text(
                    text = "双影密探是一款纯本地、离线、无网络上传的 Android 重复图片查找工具。所有分析均在本机完成,不会上传、分析或删除你的图片;删除操作需要你手动开启权限并二次确认。",
                    style = IosText.caption1,
                    color = c.label2
                )
            }
        }
    }

    if (showClearCache) {
        AppleAlertDialog(
            onDismiss = { showClearCache = false },
            title = "清除指纹缓存",
            message = "将删除 $cacheSize 条指纹记录。下次扫描会为全部图片重新计算指纹。",
            confirmText = "清除",
            onConfirm = {
                viewModel.clearCache()
                showClearCache = false
            },
            confirmDestructive = true,
            dismissText = "取消"
        )
    }

    // 发现新版本:展示更新说明,确认后经系统下载管理器下载 APK
    val available = updateState as? UpdateUiState.Available
    if (available != null) {
        AppleAlertDialog(
            onDismiss = { updateState = UpdateUiState.Idle },
            title = "发现新版本 ${available.release.tagName}",
            confirmText = "下载更新",
            dismissText = "稍后再说",
            onConfirm = {
                downloadApk(available.release)
                updateState = UpdateUiState.Downloading
            }
        ) {
            Column(
                modifier = Modifier
                    .heightIn(max = 240.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = available.release.notes.ifBlank { available.release.name },
                    style = IosText.footnote,
                    color = c.label2
                )
            }
        }
    }
}

/** 更新检查的 UI 状态。 */
private sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data object UpToDate : UpdateUiState
    data object Downloading : UpdateUiState
    data object Failed : UpdateUiState
    data class Available(val release: UpdateChecker.ReleaseInfo) : UpdateUiState
}

private fun nextMinSize(currentKb: Int): Int {
    val steps = listOf(0, 30, 50, 100, 200, 500)
    val idx = steps.indexOf(currentKb)
    return if (idx < 0 || idx >= steps.size - 1) steps.first() else steps[idx + 1]
}

/** 字节数 → 人类可读(KB / MB,一位小数)。 */
private fun formatBytes(bytes: Long): String = when {
    bytes <= 0 -> "0 KB"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
}
