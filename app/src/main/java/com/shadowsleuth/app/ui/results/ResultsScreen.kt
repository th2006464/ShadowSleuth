package com.shadowsleuth.app.ui.results

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shadowsleuth.app.data.GroupSortKey
import com.shadowsleuth.app.data.engine.MatchGrade
import com.shadowsleuth.app.data.model.DuplicateGroup
import com.shadowsleuth.app.data.model.ImageMetadata
import com.shadowsleuth.app.ui.components.AppleEmptyState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.MaterialTheme
import com.shadowsleuth.app.ui.components.AppleScrollScreen
import com.shadowsleuth.app.ui.components.AppleScrollTopButton
import com.shadowsleuth.app.ui.components.AppleSegmented
import com.shadowsleuth.app.ui.components.AppleSortMenu
import com.shadowsleuth.app.ui.components.DeleteConfirmDialog
import com.shadowsleuth.app.ui.components.DuplicateGroupCard
import com.shadowsleuth.app.ui.components.ImageActionSheet
import com.shadowsleuth.app.ui.components.ImageDetailDialog
import com.shadowsleuth.app.ui.components.SortOption
import com.shadowsleuth.app.ui.theme.IosText
import com.shadowsleuth.app.ui.theme.LocalAppleColors
import com.shadowsleuth.app.viewmodel.ScanState
import com.shadowsleuth.app.viewmodel.ScanViewModel
import kotlinx.coroutines.launch

private enum class ResultFilter(val label: String) {
    ALL("全部"), EXACT("完全"), NEAR("近似"), SIMILAR("相似")
}

/**
 * 结果页:摘要头 + 等级筛选 + 排序(键 × 方向)+ 分组卡片流。
 * 排序与筛选状态即时生效并持久化排序偏好。
 */
@Composable
fun ResultsScreen(
    viewModel: ScanViewModel,
    onImageClick: (ImageMetadata) -> Unit
) {
    val state = viewModel.scanState.collectAsState().value
    val allGroups = (state as? ScanState.Complete)?.groups ?: emptyList()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val c = LocalAppleColors.current

    val sortKey by viewModel.sortKey.collectAsState()
    val sortAscending by viewModel.sortAscending.collectAsState()

    var currentFilter by remember { mutableStateOf(ResultFilter.ALL) }

    val groups by remember(allGroups, currentFilter, sortKey, sortAscending) {
        derivedStateOf {
            val filtered = when (currentFilter) {
                ResultFilter.ALL -> allGroups
                ResultFilter.EXACT -> allGroups.filter { it.grade == MatchGrade.EXACT }
                ResultFilter.NEAR -> allGroups.filter { it.grade == MatchGrade.NEAR }
                ResultFilter.SIMILAR -> allGroups.filter { it.grade == MatchGrade.SIMILAR }
            }
            val comparator = when (sortKey) {
                GroupSortKey.SIMILARITY -> compareBy<DuplicateGroup> { it.avgScore }
                GroupSortKey.WASTED_SPACE -> compareBy { it.wastedBytes }
                GroupSortKey.NEWEST -> compareBy { it.newestDateMs }
                GroupSortKey.GROUP_SIZE -> compareBy { it.size }
            }
            val directed = if (sortAscending) comparator else comparator.reversed()
            filtered.sortedWith(directed)
        }
    }

    val showScrollTop by remember { derivedStateOf { listState.firstVisibleItemIndex > 3 } }

    LaunchedEffect(Unit) {
        viewModel.scrollToTopResults.collect { _ ->
            listState.animateScrollToItem(0)
        }
    }

    var selectedImage by remember { mutableStateOf<ImageMetadata?>(null) }
    var showActionSheet by remember { mutableStateOf(false) }
    var showDetailDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = c.bgGrouped
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            AppleScrollScreen(
                title = "结果",
                listState = listState
            ) {
                if (allGroups.isEmpty()) {
                    item(key = "empty") {
                        AppleEmptyState(
                            icon = Icons.Filled.SearchOff,
                            title = "还没有结果",
                            subtitle = "先到「相册」页执行一次扫描,重复组会出现在这里。"
                        )
                    }
                } else {
                    item(key = "summary") {
                        SummaryHeader(groups = groups, totalGroups = allGroups.size)
                    }
                    item(key = "controls") {
                        Column(Modifier.padding(vertical = 10.dp)) {
                            AppleSegmented(
                                items = ResultFilter.entries.map { it to it.label },
                                selected = currentFilter,
                                onSelect = { currentFilter = it }
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AppleSortMenu(
                                    options = listOf(
                                        SortOption(GroupSortKey.SIMILARITY, "相似度"),
                                        SortOption(GroupSortKey.WASTED_SPACE, "可释放空间"),
                                        SortOption(GroupSortKey.NEWEST, "时间"),
                                        SortOption(GroupSortKey.GROUP_SIZE, "图片数量")
                                    ),
                                    selected = sortKey,
                                    ascending = sortAscending,
                                    onSelect = { key, asc -> viewModel.setSort(key, asc) }
                                )
                            }
                        }
                    }
                    itemsIndexed(groups, key = { _, g -> g.id }) { _, group ->
                        DuplicateGroupCard(
                            group = group,
                            onImageClick = onImageClick,
                            onImageLongClick = { image ->
                                selectedImage = image
                                showActionSheet = true
                            }
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    if (groups.isEmpty()) {
                        item(key = "emptyFiltered") {
                            AppleEmptyState(
                                icon = Icons.Filled.SearchOff,
                                title = "该筛选下没有分组",
                                subtitle = "试试切换到「全部」。"
                            )
                        }
                    }
                }
            }

            if (showScrollTop) {
                AppleScrollTopButton(
                    listState = listState,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 20.dp, bottom = 24.dp)
                )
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
        ImageDetailDialog(
            image = selectedImage!!,
            onDismiss = { showDetailDialog = false }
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
private fun SummaryHeader(groups: List<DuplicateGroup>, totalGroups: Int) {
    val c = LocalAppleColors.current
    val wastedTotal = groups.sumOf { it.wastedBytes }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(c.bgCell)
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = "${groups.size}",
                style = IosText.largeTitle.copy(fontWeight = FontWeight.Bold),
                color = c.label
            )
            Spacer(Modifier.padding(2.dp))
            Text(
                text = "组重复",
                style = IosText.subhead,
                color = c.label2,
                modifier = Modifier.padding(bottom = 5.dp)
            )
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = com.shadowsleuth.app.data.model.ImageMetadata.formatBytes(wastedTotal),
                    style = IosText.title3.copy(fontWeight = FontWeight.SemiBold),
                    color = c.accentText
                )
                Text(
                    text = "可释放空间",
                    style = IosText.caption1,
                    color = c.label2
                )
            }
        }
    }
}
