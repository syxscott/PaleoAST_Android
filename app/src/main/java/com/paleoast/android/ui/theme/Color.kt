package com.paleoast.android.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * PaleoAST 品牌色 — 古生物地层色系
 *
 * 设计理念:
 *  - 暖琥珀 (Amber)  =  化石、地质、温暖
 *  - 深青 (Teal)     =  古海、生命、深邃
 *  - 中性灰 (Neutral)=  数据可视化
 *
 * 全部从 Color.kt 集中导出, 不要在别处直接用 androidx Color(0xFF...) 硬编码
 */

// ============== 品牌: 琥珀 ==============
val Amber50  = Color(0xFFFEF7E6)
val Amber100 = Color(0xFFFEF0C7)
val Amber200 = Color(0xFFFDE08A)
val Amber300 = Color(0xFFFCCF4D)
val Amber400 = Color(0xFFF9B91F)
val Amber500 = Color(0xFFE0A411)
val Amber600 = Color(0xFFB98008)
val Amber700 = Color(0xFF8C5E04)
val Amber800 = Color(0xFF5F3F02)
val Amber900 = Color(0xFF3D2801)

// ============== 品牌: 深青 ==============
val Teal50  = Color(0xFFE6F6F5)
val Teal100 = Color(0xFFC2EAE7)
val Teal200 = Color(0xFF8FD5D0)
val Teal300 = Color(0xFF52BAB3)
val Teal400 = Color(0xFF1F9F97)
val Teal500 = Color(0xFF0B7B75)
val Teal600 = Color(0xFF065F5B)
val Teal700 = Color(0xFF054A47)
val Teal800 = Color(0xFF053634)
val Teal900 = Color(0xFF022523)

// ============== 中性 ==============
val Neutral0   = Color(0xFFFFFFFF)
val Neutral50  = Color(0xFFF6F8FB)
val Neutral100 = Color(0xFFE8EBF1)
val Neutral200 = Color(0xFFCFD4DE)
val Neutral300 = Color(0xFFB0B7C5)
val Neutral400 = Color(0xFF8E96A8)
val Neutral500 = Color(0xFF6B7488)
val Neutral600 = Color(0xFF475065)
val Neutral700 = Color(0xFF2E3340)
val Neutral800 = Color(0xFF222631)
val Neutral850 = Color(0xFF1A1D25)
val Neutral900 = Color(0xFF12141A)
val Neutral950 = Color(0xFF0A0B0E)

// ============== 语义色 ==============
val ErrorRed   = Color(0xFFE04F4F)
val WarningOrange = Color(0xFFF59E0B)
val SuccessGreen = Color(0xFF22C55E)
val InfoBlue   = Color(0xFF3B82F6)

// ============== 数据可视化调色板 (Plot categorical) ==============
val PlotPalette = listOf(
    Color(0xFFE0A411),  // 琥珀
    Color(0xFF1F9F97),  // 深青
    Color(0xFF7C3AED),  // 紫
    Color(0xFFEC4899),  // 粉
    Color(0xFF14B8A6),  // 薄荷
    Color(0xFFF97316),  // 橙
    Color(0xFF0EA5E9),  // 天蓝
    Color(0xFF84CC16),  // 黄绿
    Color(0xFFA855F7),  // 淡紫
    Color(0xFFF43F5E),  // 玫红
)
