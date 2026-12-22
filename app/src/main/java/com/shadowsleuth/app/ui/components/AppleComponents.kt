package com.shadowsleuth.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.shadowsleuth.app.data.engine.MatchGrade
import com.shadowsleuth.app.ui.theme.IosText
import com.shadowsleuth.app.ui.theme.LocalAppleColors
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

/**
 * iOS 风格基础组件库(Apple HIG → Compose 翻译)。
 *
 * 依据 apple-design-skill:
 * - tokens.md:字号 17pt 正文默认 / 最小 11pt;触控目标 44pt;半径 10/14/22;
 *   间距 4/8/12/16/20/24/32;动效 0.3s、cubic-bezier(0.32, 0.72, 0, 1)。
 * - buttons.md:prominent/tinted/plain 三档按钮样式。
 * - lists-and-tables.md:inset grouped 列表。
 * - color.md:单一强调色,语义色明暗双套,一色一义。
 */

/** iOS sheet 曲线。 */
val AppleEase = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

private const val MOTION_MS = 300

// ── 大标题滚动屏幕 ────────────────────────────────────────────────────────────

/**
 * iOS 大标题屏幕:顶部常驻导航条(动作始终可达),
 * 未滚动时标题以 34pt 大字出现在内容区,滚动后收入导航条(layout.md › Layout)。
 */
@Composable
fun AppleScrollScreen(
    title: String,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    navLeading: @Composable RowScope.() -> Unit = {},
    navTrailing: @Composable RowScope.() -> Unit = {},
    bottomExtraPadding: Boolean = true,
    content: LazyListScope.() -> Unit
) {
    val c = LocalAppleColors.current
    val collapsed by remember { androidx.compose.runtime.derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    val barAlpha by animateFloatAsState(
        targetValue = if (collapsed) 1f else 0f,
        animationSpec = tween(MOTION_MS), label = "barAlpha"
    )

    Box(modifier = modifier.fillMaxSize().background(c.bgGrouped)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                bottom = if (bottomExtraPadding) 110.dp else 24.dp
            )
        ) {
            item(key = "__largeTitle") {
                Text(
                    text = title,
                    style = IosText.largeTitle,
                    color = c.label,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 10.dp)
                )
            }
            content()
        }

        // 导航条覆盖层
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(c.bgGrouped.copy(alpha = barAlpha))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(44.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                navLeading()
                Text(
                    text = title,
                    style = IosText.headline,
                    color = c.label.copy(alpha = barAlpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp, end = 8.dp)
                )
                navTrailing()
            }
            HorizontalDivider(
                color = c.separator.copy(alpha = barAlpha),
                thickness = 0.5.dp
            )
        }
    }
}

/** 导航条动作按钮(44pt 触控目标,accessibility.md › Mobility)。 */
@Composable
fun AppleNavAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = LocalAppleColors.current.accentText
) {
    Box(
        modifier = Modifier
            .size(width = 44.dp, height = 44.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}

// ── 按钮 ─────────────────────────────────────────────────────────────────────

enum class AppleButtonStyle { PROMINENT, TINTED, PLAIN, DESTRUCTIVE }

/**
 * iOS 按钮(buttons.md › Style)。
 * PROMINENT:强调色填充 + 白字(主行动);
 * TINTED:fill2 底 + 蓝字(次级行动);
 * PLAIN:无底色蓝字(轻量行动);
 * DESTRUCTIVE:红字(危险行动)。
 */
@Composable
fun AppleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: AppleButtonStyle = AppleButtonStyle.PROMINENT,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    fullWidth: Boolean = false
) {
    val c = LocalAppleColors.current
    val (container, content) = when (style) {
        AppleButtonStyle.PROMINENT -> c.accentFill to Color.White
        AppleButtonStyle.TINTED -> c.fill2 to c.accentText
        AppleButtonStyle.PLAIN -> Color.Transparent to c.accentText
        AppleButtonStyle.DESTRUCTIVE -> Color.Transparent to c.red
    }

    Row(
        modifier = modifier
            .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
            .clip(RoundedCornerShape(14.dp))
            .background(container)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = IosText.headline,
            color = content
        )
    }
}

// ── 分段控件 ─────────────────────────────────────────────────────────────────

/**
 * iOS 分段控件:滑动选中块(segmented-controls 风格,等宽分段的滑块动画)。
 */
@Composable
fun <T> AppleSegmented(
    items: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppleColors.current
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val segmentWidth = maxWidth / items.size
        val selectedIndex = items.indexOfFirst { it.first == selected }.coerceAtLeast(0)
        val thumbOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = tween(MOTION_MS, easing = AppleEase),
            label = "segmentThumb"
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(c.segmentTrack)
                .padding(2.dp)
        ) {
            // 滑块
            Box(
                modifier = Modifier
                    .width(segmentWidth)
                    .height(30.dp)
                    .padding(vertical = 0.dp)
                    .offset(x = thumbOffset)
                    .clip(RoundedCornerShape(7.dp))
                    .background(c.segmentSelected)
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                items.forEach { (value, label) ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(30.dp)
                            .clickable { onSelect(value) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = IosText.subhead.copy(fontWeight = FontWeight.Medium),
                            color = c.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

// ── 开关 ─────────────────────────────────────────────────────────────────────

/** iOS 开关:51×31 胶囊 + 27 白色圆钮,开启为 systemGreen。 */
@Composable
fun AppleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppleColors.current
    val knobOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = tween(250, easing = AppleEase),
        label = "switchKnob"
    )
    Box(
        modifier = modifier
            .size(width = 51.dp, height = 31.dp)
            .clip(RoundedCornerShape(50))
            .background(if (checked) c.green else c.switchOff)
            .clickable { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .padding(start = 2.dp)
                .offset(x = knobOffset)
                .size(27.dp)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

// ── 分组列表 ─────────────────────────────────────────────────────────────────

/** iOS inset grouped 列表分节(lists-and-tables.md)。 */
@Composable
fun AppleListSection(
    header: String? = null,
    footer: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalAppleColors.current
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        if (header != null) {
            Text(
                text = header,
                style = IosText.footnote,
                color = c.label2,
                modifier = Modifier.padding(start = 16.dp, bottom = 7.dp, top = 22.dp)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(c.bgCell),
            content = content
        )
        if (footer != null) {
            Text(
                text = footer,
                style = IosText.footnote,
                color = c.label2,
                modifier = Modifier.padding(start = 16.dp, top = 7.dp, end = 8.dp)
            )
        }
    }
}

/** 分组列表行:44pt 最小高度、内嵌分隔线、可选图标/值/chevron。 */
@Composable
fun AppleListRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    destructive: Boolean = false,
    showDivider: Boolean = true,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    val c = LocalAppleColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null) Modifier.clickable(onClick = onClick)
                    else Modifier
                )
                .padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint ?: c.accentText,
                    modifier = Modifier.size(23.dp)
                )
                Spacer(Modifier.width(12.dp))
            }
            Text(
                text = title,
                style = IosText.body,
                color = if (destructive) c.red else c.label,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (value != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = value,
                    style = IosText.subhead,
                    color = c.label2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (trailing != null) {
                Spacer(Modifier.width(8.dp))
                trailing()
            }
            if (onClick != null) {
                Spacer(Modifier.width(4.dp))
                Text("›", style = IosText.body, color = c.label3)
            }
        }
        if (showDivider) {
            HorizontalDivider(
                color = c.separator,
                thickness = 0.5.dp,
                modifier = Modifier.padding(start = if (icon != null) 51.dp else 16.dp)
            )
        }
    }
}

// ── 徽章 ─────────────────────────────────────────────────────────────────────

/** 胶囊徽章:语义色 14% 底 + 同色文字。 */
@Composable
fun AppleBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = IosText.caption1.copy(fontWeight = FontWeight.SemiBold),
        color = color,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

/** 匹配等级徽章。 */
@Composable
fun GradeBadge(grade: MatchGrade, modifier: Modifier = Modifier) {
    val c = LocalAppleColors.current
    AppleBadge(text = grade.label, color = c.gradeColor(grade), modifier = modifier)
}

// ── 进度 ─────────────────────────────────────────────────────────────────────

/** 4pt 线性进度条(确定值)。 */
@Composable
fun AppleLinearProgress(
    progress: Float,
    modifier: Modifier = Modifier
) {
    val c = LocalAppleColors.current
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(200),
        label = "progress"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(c.fill2)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animated)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(c.accentFill)
        )
    }
}

// ── 空状态 ───────────────────────────────────────────────────────────────────

@Composable
fun AppleEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    val c = LocalAppleColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(c.fill2),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = c.label3, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text(title, style = IosText.title3, color = c.label, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            subtitle,
            style = IosText.subhead,
            color = c.label2,
            textAlign = TextAlign.Center
        )
        if (action != null) {
            Spacer(Modifier.height(20.dp))
            action()
        }
    }
}

// ── 警示框(iOS Alert) ───────────────────────────────────────────────────────

/**
 * iOS 警示框:圆角 22 单元格、居中标题/正文、
 * 按钮间细分隔线(modality.md:临时任务,必须有明确出口)。
 */
@Composable
fun AppleAlertDialog(
    onDismiss: () -> Unit,
    title: String,
    message: String? = null,
    confirmText: String,
    onConfirm: () -> Unit,
    confirmDestructive: Boolean = false,
    dismissText: String? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null
) {
    val c = LocalAppleColors.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .width(280.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(c.bgCell)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    title,
                    style = IosText.headline,
                    color = c.label,
                    textAlign = TextAlign.Center
                )
                if (message != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        message,
                        style = IosText.footnote,
                        color = c.label2,
                        textAlign = TextAlign.Center
                    )
                }
                if (content != null) {
                    Spacer(Modifier.height(12.dp))
                    content()
                }
            }
            HorizontalDivider(color = c.separator, thickness = 0.5.dp)
            Row(modifier = Modifier.fillMaxWidth().height(46.dp)) {
                if (dismissText != null) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(dismissText, style = IosText.headline, color = c.accentText)
                    }
                    Box(Modifier.width(0.5.dp).fillMaxSize().background(c.separator))
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable(onClick = { onConfirm() }),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        confirmText,
                        style = IosText.headline,
                        color = if (confirmDestructive) c.red else c.accentText
                    )
                }
            }
        }
    }
}

// ── 动作面板(iOS Sheet + grabber) ──────────────────────────────────────────

/** 底部动作面板:圆角 22 顶部 + grabber,点击遮罩关闭。 */
@Composable
fun AppleActionSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalAppleColors.current
    Dialog(onDismissRequest = onDismiss) {
        Box(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    .background(c.bgCell)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                // grabber
                Box(
                    modifier = Modifier
                        .padding(top = 8.dp, bottom = 8.dp)
                        .size(width = 36.dp, height = 5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(c.separator)
                        .align(Alignment.CenterHorizontally)
                )
                if (title != null) {
                    Text(
                        title,
                        style = IosText.headline,
                        color = c.label,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                }
                content()
            }
        }
    }
}

@Composable
fun AppleActionSheetItem(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    destructive: Boolean = false
) {
    val c = LocalAppleColors.current
    val tint = if (destructive) c.red else c.accentText
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text,
            style = IosText.body,
            color = if (destructive) c.red else c.label
        )
    }
}

// ── 排序菜单(iOS pull-down menu 简化版) ────────────────────────────────────

/** 排序选项的数据。 */
data class SortOption<T>(val key: T, val label: String)

/**
 * 排序按钮 + 下拉菜单:键选择 + 升降序切换(menus.md)。
 */
@Composable
fun <T> AppleSortMenu(
    options: List<SortOption<T>>,
    selected: T,
    ascending: Boolean,
    onSelect: (T, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppleColors.current
    var expanded by remember { mutableStateOf(false) }

    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(c.fill2)
                .clickable { expanded = true }
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "排序",
                style = IosText.footnote,
                color = c.label2
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                tint = c.label2,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        // 升降序切换
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(c.fill2)
                .clickable { onSelect(selected, !ascending) },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (ascending) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = if (ascending) "升序" else "降序",
                tint = c.accentText,
                modifier = Modifier.size(20.dp)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.clip(RoundedCornerShape(14.dp))
        ) {
            options.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            expanded = false
                            onSelect(option.key, ascending)
                        }
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = option.label,
                        style = IosText.subhead,
                        color = c.label,
                        modifier = Modifier.weight(1f)
                    )
                    if (option.key == selected) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            tint = c.accentText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

// ── 回到顶部 ─────────────────────────────────────────────────────────────────

@Composable
fun AppleScrollTopButton(
    listState: LazyListState,
    modifier: Modifier = Modifier
) {
    val c = LocalAppleColors.current
    val scope = rememberCoroutineScope()
    Box(
        modifier = modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(c.bgCell)
            .clickable {
                scope.launch { listState.animateScrollToItem(0) }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Filled.KeyboardArrowUp,
            contentDescription = "回到顶部",
            tint = c.accentText,
            modifier = Modifier.size(22.dp)
        )
    }
}
