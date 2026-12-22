package com.shadowsleuth.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

/**
 * 主题:Material 组件用映射后的 M3 色板/字阶,
 * 自绘组件用 [LocalAppleColors] 语义色。
 * 无应用内独立配色,明暗跟随主题模式(dark-mode.md)。
 */
@Composable
fun ShadowSleuthTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val apple = if (darkTheme) DarkAppleColors else LightAppleColors
    val colorScheme = if (darkTheme) darkM3Scheme() else lightM3Scheme()

    CompositionLocalProvider(LocalAppleColors provides apple) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = iosTypography(),
            content = content
        )
    }
}

/** 语义色访问快捷方式。 */
object AppleTheme {
    val colors: AppleColors
        @Composable get() = LocalAppleColors.current
}
