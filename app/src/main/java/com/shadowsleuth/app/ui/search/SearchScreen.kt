package com.shadowsleuth.app.ui.search

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shadowsleuth.app.data.ImageScanner
import com.shadowsleuth.app.data.engine.MatchTransform
import com.shadowsleuth.app.data.model.ImageMetadata
import com.shadowsleuth.app.data.model.SearchMatch
import com.shadowsleuth.app.ui.components.AppleBadge
import com.shadowsleuth.app.ui.components.AppleButton
import com.shadowsleuth.app.ui.components.AppleEmptyState
import com.shadowsleuth.app.ui.components.AppleLinearProgress
import com.shadowsleuth.app.ui.components.AppleScrollScreen
import com.shadowsleuth.app.ui.components.DeleteConfirmDialog
import com.shadowsleuth.app.ui.components.GradeBadge
import com.shadowsleuth.app.ui.components.ImageActionSheet
import com.shadowsleuth.app.ui.components.ImageDetailDialog
import com.shadowsleuth.app.ui.components.ThumbnailImage
import com.shadowsleuth.app.ui.components.TimeContextGridDialog
import com.shadowsleuth.app.ui.theme.IosText
import com.shadowsleuth.app.ui.theme.LocalAppleColors
import com.shadowsleuth.app.viewmodel.ScanState
import com.shadowsleuth.app.viewmodel.ScanViewModel
import com.shadowsleuth.app.viewmodel.SearchState
import androidx.compose.material3.Scaffold
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 搜索页:选一张样本图,按内容在全库查找。
 * 匹配完全基于感知指纹(文件名/大小只作为辅助标签显示),
 * 因此同一张图即使被重命名、重新压缩也能被找到。
 */
@Composable
fun SearchScreen(
    viewModel: ScanViewModel,
    onImageClick: (ImageMetadata) -> Unit
) {
    val state = viewModel.searchState.collectAsState().value
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val c = LocalAppleColors.current

    var selectedImage by remember { mutableStateOf<ImageMetadata?>(null) }
    var showActionSheet by remember { mutableStateOf(false) }
    var showDetailDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var gridTarget by remember { mutableStateOf<ImageMetadata?>(null) }

    val pickImage = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let {
            try {
                val metadata = ImageScanner.uriToImageMetadata(context, it)
                viewModel.searchSample(metadata)
            } catch (e: Exception) {
                viewModel.setSearchError(e.message ?: "无法读取所选图片")
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = c.bgGrouped
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            AppleScrollScreen(title = "搜索") {
                when (state) {
                    is SearchState.Idle -> {
                        item(key = "idle") {
                            AppleEmptyState(
                                icon = Icons.Filled.ImageSearch,
                                title = "以图搜图",
                                subtitle = "选择一张照片作为样本,在相册中找出与它相同或相似的照片。\n按内容匹配,不依赖文件名。",
                                action = {
                                    AppleButton(
                                        text = "选择样本图片",
                                        onClick = {
                                            pickImage.launch(
                                                PickVisualMediaRequest(
                                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                                )
                                            )
                                        },
                                        icon = Icons.Filled.AddPhotoAlternate,
                                        fullWidth = true
                                    )
                                }
                            )
                        }
                    }

                    is SearchState.Computing -> {
                        item(key = "computing") {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(c.bgCell)
                                    .padding(20.dp)
                            ) {
                                Text(
                                    text = state.message,
                                    style = IosText.headline,
                                    color = c.label
                                )
                                if (state.total > 0) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "${state.progress}/${state.total}",
                                        style = IosText.footnote,
                                        color = c.label2
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    AppleLinearProgress(
                                        progress = state.progress.toFloat() / state.total
                                    )
                                }
                                Spacer(Modifier.height(14.dp))
                                AppleButton(
                                    text = "取消",
                                    onClick = { viewModel.clearSearchSample() },
                                    style = com.shadowsleuth.app.ui.components.AppleButtonStyle.PLAIN,
                                    fullWidth = true
                                )
                            }
                        }
                    }

                    is SearchState.Ready -> {
                        // 独立的更换按钮:置顶,不再挤在样本卡右上角
                        item(key = "replaceSample") {
                            AppleButton(
                                text = "更换样本图片",
                                onClick = {
                                    pickImage.launch(
                                        PickVisualMediaRequest(
                                            ActivityResultContracts.PickVisualMedia.ImageOnly
                                        )
                                    )
                                },
                                icon = Icons.Filled.AddPhotoAlternate,
                                fullWidth = true,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        item(key = "sample") {
                            SampleCard(
                                sample = state.sample,
                                onClear = { viewModel.clearSearchSample() }
                            )
                        }
                        if (state.matches.isEmpty()) {
                            item(key = "noResults") {
                                AppleEmptyState(
                                    icon = Icons.Filled.ImageSearch,
                                    title = "没有找到相似照片",
                                    subtitle = "相册中没有与这张样本相同或相似的照片。可以换一张试试。"
                                )
                            }
                        } else {
                            item(key = "resultHeader") {
                                Text(
                                    text = "找到 ${state.matches.size} 张",
                                    style = IosText.headline,
                                    color = c.label,
                                    modifier = Modifier.padding(
                                        start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp
                                    )
                                )
                            }
                            items(
                                state.matches,
                                key = { it.image.id }
                            ) { match ->
                                SearchMatchRow(
                                    match = match,
                                    onClick = { onImageClick(match.image) },
                                    onLongClick = {
                                        selectedImage = match.image
                                        showActionSheet = true
                                    },
                                    onShowTimeContext = { gridTarget = match.image }
                                )
                            }
                        }
                    }

                    is SearchState.Error -> {
                        item(key = "error") {
                            AppleEmptyState(
                                icon = Icons.Filled.Close,
                                title = "搜索失败",
                                subtitle = state.message,
                                action = {
                                    AppleButton(
                                        text = "重新选择",
                                        onClick = {
                                            pickImage.launch(
                                                PickVisualMediaRequest(
                                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                                )
                                            )
                                        },
                                        fullWidth = true
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showActionSheet && selectedImage != null) {
        ImageActionSheet(
            image = selectedImage!!,
            onViewDetails = {
                showActionSheet = false
                showDetailDialog = true
            },
            onDelete = {
                showActionSheet = false
                showDeleteDialog = true
            },
            onDismiss = { showActionSheet = false }
        )
    }
    if (showDetailDialog && selectedImage != null) {
        ImageDetailDialog(image = selectedImage!!, onDismiss = { showDetailDialog = false })
    }
    // 时间上下文九宫格:结果图居中,前后各 4 张邻近照片
    gridTarget?.let { target ->
        TimeContextGridDialog(
            target = target,
            neighbors = viewModel.timeNeighborsOf(target),
            onImageClick = onImageClick,
            onDismiss = { gridTarget = null }
        )
    }
    if (showDeleteDialog && selectedImage != null) {
        DeleteConfirmDialog(
            image = selectedImage!!,
            onConfirm = {
                showDeleteDialog = false
                viewModel.deleteImage(
                    selectedImage!!,
                    onSuccess = {
                        selectedImage = null
                        scope.launch { snackbarHostState.showSnackbar("图片已删除") }
                    },
                    onError = { message ->
                        selectedImage = null
                        scope.launch { snackbarHostState.showSnackbar(message) }
                    }
                )
            },
            onDismiss = { showDeleteDialog = false }
        )
    }
}

@Composable
private fun SampleCard(
    sample: ImageMetadata,
    onClear: () -> Unit
) {
    val c = LocalAppleColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(c.bgCell)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ThumbnailImage(
            image = sample,
            modifier = Modifier.size(64.dp),
            cornerRadius = 12.dp
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = "样本",
                style = IosText.caption1,
                color = c.label2
            )
            Text(
                text = sample.displayName,
                style = IosText.subhead.copy(fontWeight = FontWeight.SemiBold),
                color = c.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "清除",
                style = IosText.footnote,
                color = c.label2,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onClear)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchMatchRow(
    match: SearchMatch,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onShowTimeContext: () -> Unit
) {
    val c = LocalAppleColors.current
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.bgCell)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ThumbnailImage(
            image = match.image,
            modifier = Modifier.size(64.dp),
            cornerRadius = 12.dp
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GradeBadge(match.grade)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "${match.score}%",
                    style = IosText.footnote.copy(fontWeight = FontWeight.SemiBold),
                    color = c.gradeColor(match.grade)
                )
                if (match.transform != MatchTransform.NONE) {
                    Spacer(Modifier.width(6.dp))
                    AppleBadge(text = match.transform.label, color = c.gray)
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = match.image.displayName,
                style = IosText.footnote,
                color = c.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildString {
                    val d = match.image.savedDateMs
                    if (d > 0) {
                        append("保存 ")
                        append(dateFmt.format(Date(d)))
                        append(" · ")
                    }
                    append(match.image.formattedSize)
                    if (match.sameSizeBytes) append(" · 字节相同")
                    if (match.sameName) append(" · 同名")
                },
                style = IosText.caption1,
                color = c.label2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        // 时间上下文入口:九宫格查看该图保存时间前后的照片
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = Icons.Outlined.GridView,
            contentDescription = "时间上下文",
            tint = c.accentText,
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(c.gray)
                .clickable(onClick = onShowTimeContext)
                .padding(8.dp)
        )
    }
}
