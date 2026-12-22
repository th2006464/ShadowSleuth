package com.shadowsleuth.app.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Apple HIG 语义色板(v2,替代 v1 的"电青/紫罗兰/琥珀"三色 flat 体系)。
 *
 * 取值依据 apple-design-skill 的 token 体系(references/tokens.md、assets/apple-style.css):
 * - 单一强调色 systemBlue,及其满足 4.5:1 对比度的填充/文本变体;
 * - label/label2/label3/separator 分层文本色;
 * - grouped/cell 分层背景;fill/fill2 控件填充;
 * - 语义色 red/green/orange(系统值,仅 Apple 官方文档为图像来源,此处按 skill 建议值)。
 *
 * 原则(color.md › System colors):一个颜色只表达一个含义;
 * 明暗两套同语义切换;不把内容色用于导航,不把强调色大面积铺在内容层。
 */

data class AppleColors(
    // 强调
    val accent: Color,          // systemBlue,聚焦环/图标点缀
    val accentFill: Color,      // prominent 按钮底色,白字 ≥ 4.5:1
    val accentText: Color,      // 蓝色文本,在 tinted/cell 底上 ≥ 4.5:1
    // 文本
    val label: Color,
    val label2: Color,          // 次要文本 ≥ 4.5:1
    val label3: Color,          // 三级(chevron、占位图形)
    // 背景
    val bgGrouped: Color,       // systemGroupedBackground 页面底
    val bgCell: Color,          // secondarySystemGroupedBackground 单元格底
    val bgCell2: Color,         // 更高一层单元格底
    // 填充与分隔
    val fill: Color,            // tinted 控件填充(较深)
    val fill2: Color,           // tinted 控件填充(较浅)
    val separator: Color,
    val switchOff: Color,
    val segmentTrack: Color,
    val segmentSelected: Color,
    // 语义色
    val red: Color,
    val green: Color,
    val orange: Color,
    val gray: Color
) {
    // 匹配等级配色:EXACT=绿 NEAR=蓝 SIMILAR=橙(color.md: 一个颜色一个含义)
    val gradeExact: Color get() = green
    val gradeNear: Color get() = accentText
    val gradeSimilar: Color get() = orange

    fun gradeColor(grade: com.shadowsleuth.app.data.engine.MatchGrade): Color = when (grade) {
        com.shadowsleuth.app.data.engine.MatchGrade.EXACT -> gradeExact
        com.shadowsleuth.app.data.engine.MatchGrade.NEAR -> gradeNear
        com.shadowsleuth.app.data.engine.MatchGrade.SIMILAR -> gradeSimilar
    }
}

val LocalAppleColors = staticCompositionLocalOf { LightAppleColors }

val LightAppleColors = AppleColors(
    accent = Color(0xFF007AFF),
    accentFill = Color(0xFF0071EC),
    accentText = Color(0xFF0062CE),
    label = Color(0xFF000000),
    label2 = Color(0xBA3C3C43),   // rgba(60,60,67,0.73)
    label3 = Color(0x4D3C3C43),   // rgba(60,60,67,0.30)
    bgGrouped = Color(0xFFF2F2F7),
    bgCell = Color(0xFFFFFFFF),
    bgCell2 = Color(0xFFFFFFFF),
    fill = Color(0x33787880),      // rgba(120,120,128,0.20)
    fill2 = Color(0x1F787880),     // rgba(120,120,128,0.12)
    separator = Color(0x4A3C3C43), // rgba(60,60,67,0.29)
    switchOff = Color(0xFFE9E9EB),
    segmentTrack = Color(0x1E767680),
    segmentSelected = Color(0xFFFFFFFF),
    red = Color(0xFFFF3B30),
    green = Color(0xFF34C759),
    orange = Color(0xFFFF9500),
    gray = Color(0xFF8E8E93)
)

val DarkAppleColors = AppleColors(
    accent = Color(0xFF0A84FF),
    accentFill = Color(0xFF0974DF),
    accentText = Color(0xFF3F9EFF),
    label = Color(0xFFFFFFFF),
    label2 = Color(0x99EBEBF5),   // rgba(235,235,245,0.60)
    label3 = Color(0x4DEBEBF5),   // rgba(235,235,245,0.30)
    bgGrouped = Color(0xFF000000),
    bgCell = Color(0xFF1C1C1E),
    bgCell2 = Color(0xFF2C2C2E),
    fill = Color(0x5C787880),      // rgba(120,120,128,0.36)
    fill2 = Color(0x3D787880),     // rgba(120,120,128,0.24)
    separator = Color(0x99545458), // rgba(84,84,88,0.60)
    switchOff = Color(0xFF39393D),
    segmentTrack = Color(0x3D767680),
    segmentSelected = Color(0xFF636366),
    red = Color(0xFFFF453A),
    green = Color(0xFF30D158),
    orange = Color(0xFFFF9F0A),
    gray = Color(0xFF8E8E93)
)

// ── Material 3 色板映射 ────────────────────────────────────────────────────────
// 让仍走 MaterialTheme 的组件(Slider、进度等)拾取同一语义。

fun lightM3Scheme() = androidx.compose.material3.lightColorScheme(
    primary = LightAppleColors.accentFill,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = LightAppleColors.fill2,
    onPrimaryContainer = LightAppleColors.accentText,
    secondary = LightAppleColors.accent,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = LightAppleColors.fill,
    onSecondaryContainer = LightAppleColors.accentText,
    tertiary = LightAppleColors.orange,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = LightAppleColors.fill2,
    onTertiaryContainer = Color(0xFF5A3A00),
    error = LightAppleColors.red,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0x26FF3B30),
    onErrorContainer = Color(0xFFB3261E),
    background = LightAppleColors.bgGrouped,
    onBackground = LightAppleColors.label,
    surface = LightAppleColors.bgCell,
    onSurface = LightAppleColors.label,
    surfaceVariant = LightAppleColors.bgCell2,
    onSurfaceVariant = LightAppleColors.label2,
    outline = LightAppleColors.separator,
    outlineVariant = LightAppleColors.separator
)

fun darkM3Scheme() = androidx.compose.material3.darkColorScheme(
    primary = DarkAppleColors.accentFill,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = DarkAppleColors.fill2,
    onPrimaryContainer = DarkAppleColors.accentText,
    secondary = DarkAppleColors.accent,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = DarkAppleColors.fill,
    onSecondaryContainer = DarkAppleColors.accentText,
    tertiary = DarkAppleColors.orange,
    onTertiary = Color(0xFF000000),
    tertiaryContainer = DarkAppleColors.fill2,
    onTertiaryContainer = Color(0xFFFFD9A0),
    error = DarkAppleColors.red,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0x26FF453A),
    onErrorContainer = Color(0xFFFFB4AB),
    background = DarkAppleColors.bgGrouped,
    onBackground = DarkAppleColors.label,
    surface = DarkAppleColors.bgCell,
    onSurface = DarkAppleColors.label,
    surfaceVariant = DarkAppleColors.bgCell2,
    onSurfaceVariant = DarkAppleColors.label2,
    outline = DarkAppleColors.separator,
    outlineVariant = DarkAppleColors.separator
)
