package com.shadowsleuth.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * iOS 字阶(typography.md › Specifications,默认尺寸,1pt = 1sp)。
 *
 * 权重规则(typography.md › Ensuring legibility):
 * - 小字号避免 Light/Thin;层级由字重(Regular → Semibold → Bold)与字号共同承担;
 * - 标题类带轻微负字距,正文不加。
 *
 * 同时把整套值映射进 M3 Typography 槽位,
 * 让仍走 MaterialTheme.typography 的组件也能得到 iOS 尺寸。
 */

object IosText {
    val largeTitle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 34.sp,
        lineHeight = 41.sp,
        letterSpacing = (-0.65).sp
    )
    val title1 = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp
    )
    val title2 = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp
    )
    val title3 = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.2).sp
    )
    val headline = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp
    )
    val body = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 22.sp
    )
    val callout = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 21.sp
    )
    val subhead = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp
    )
    val footnote = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    )
    val caption1 = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
    val caption2 = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 13.sp
    )
}

/** M3 槽位 → iOS 尺寸映射。 */
fun iosTypography(): Typography = Typography(
    displayLarge = IosText.largeTitle,
    displayMedium = IosText.title1,
    displaySmall = IosText.title2,
    headlineLarge = IosText.title1.copy(fontWeight = FontWeight.SemiBold),
    headlineMedium = IosText.title2.copy(fontWeight = FontWeight.Medium),
    headlineSmall = IosText.title3.copy(fontWeight = FontWeight.Medium),
    titleLarge = IosText.headline,
    titleMedium = IosText.subhead.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = IosText.footnote.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = IosText.body,
    bodyMedium = IosText.subhead,
    bodySmall = IosText.footnote,
    labelLarge = IosText.subhead.copy(fontWeight = FontWeight.Medium),
    labelMedium = IosText.caption1,
    labelSmall = IosText.caption2
)
