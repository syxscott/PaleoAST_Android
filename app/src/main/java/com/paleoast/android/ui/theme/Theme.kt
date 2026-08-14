package com.paleoast.android.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * PaleoAST 主题: 琥珀 + 深青 的科研配色
 *
 *  - 浅色: 浅琥珀点缀 + 深青主色, 米白背景
 *  - 深色: 暗琥珀点缀 + 鲜亮青主色, 深石板背景
 *  - 平板模式: 走自适应 NavRail + 抽屉式侧栏
 *
 * Dynamic Color (Android 12+) 关闭 — 科研工具需要稳定品牌色
 */

private val LightColors = lightColorScheme(
    primary            = Teal600,
    onPrimary          = Neutral0,
    primaryContainer   = Teal100,
    onPrimaryContainer = Teal900,

    secondary            = Amber600,
    onSecondary          = Neutral0,
    secondaryContainer   = Amber100,
    onSecondaryContainer = Amber900,

    tertiary            = Neutral700,
    onTertiary          = Neutral0,
    tertiaryContainer   = Neutral100,
    onTertiaryContainer = Neutral900,

    error            = ErrorRed,
    onError          = Neutral0,
    errorContainer   = Color(0xFFFFE4E4),
    onErrorContainer = Color(0xFF5A0F0F),

    background     = Neutral50,
    onBackground   = Neutral900,
    surface        = Neutral0,
    onSurface      = Neutral900,
    surfaceVariant = Neutral100,
    onSurfaceVariant = Neutral600,
    outline        = Neutral300,
    outlineVariant = Neutral200,
    inverseSurface = Neutral900,
    inverseOnSurface = Neutral50,
    inversePrimary = Teal300,
    scrim = Color(0x80000000),
)

private val DarkColors = darkColorScheme(
    primary            = Teal300,
    onPrimary          = Teal900,
    primaryContainer   = Teal700,
    onPrimaryContainer = Teal100,

    secondary            = Amber400,
    onSecondary          = Amber900,
    secondaryContainer   = Amber800,
    onSecondaryContainer = Amber100,

    tertiary            = Neutral300,
    onTertiary          = Neutral900,
    tertiaryContainer   = Neutral700,
    onTertiaryContainer = Neutral100,

    error            = Color(0xFFFF6B6B),
    onError          = Color(0xFF410001),
    errorContainer   = Color(0xFF5A0F0F),
    onErrorContainer = Color(0xFFFFD9D9),

    background     = Neutral950,
    onBackground   = Neutral100,
    surface        = Neutral900,
    onSurface      = Neutral100,
    surfaceVariant = Neutral800,
    onSurfaceVariant = Neutral300,
    outline        = Neutral600,
    outlineVariant = Neutral700,
    inverseSurface = Neutral100,
    inverseOnSurface = Neutral900,
    inversePrimary = Teal600,
    scrim = Color(0xCC000000),
)

// 兜底 Color 引用 (compile 时避免冲突) — 已不再需要, 全部用 Color.kt 的命名常量
@Composable
fun PaleoASTTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // 关闭 dynamicColor — 科研工具用稳定品牌色
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else      -> LightColors
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            window.navigationBarColor = colorScheme.background.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography  = PaleoTypography,
        shapes      = PaleoShapes,
        content     = content,
    )
}
