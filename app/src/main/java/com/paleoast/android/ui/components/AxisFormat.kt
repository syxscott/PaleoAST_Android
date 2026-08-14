package com.paleoast.android.ui.components

/**
 * AxisFormat — v0.7.0+ 共享坐标轴格式化工具
 *
 * 把 Double 格式化成短字符串:
 *  - 0       → "0"
 *  - 0.0001  → "1.00e-4"
 *  - 0.5     → "0.50"
 *  - 12.3    → "12.3"
 *  - 1500    → "1500"
 */
internal fun formatTick(v: Double): String {
    val av = kotlin.math.abs(v)
    return when {
        av == 0.0 -> "0"
        av < 0.01 -> "%.2e".format(v)
        av < 1.0 -> "%.2f".format(v)
        av < 100 -> "%.1f".format(v)
        else -> "%.0f".format(v)
    }
}
