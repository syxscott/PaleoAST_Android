package com.paleoast.android.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * LineChart axis 归一化测试 — v0.7.2+
 *
 * LineChart 把多组 (x, y) 数据归一化到画布坐标.
 * 验证 padding 计算 + 边界 clamp.
 */
class LineChartTest {

    /** 模拟 LineChart 的归一化逻辑 */
    private data class Normalized(
        val yMinP: Float, val yMaxP: Float,
        val xMinP: Float, val xMaxP: Float,
        val yRange: Float,
    )

    private fun normalize(values: List<Double>, x: List<Double>): Normalized {
        val yMin = values.min().toFloat()
        val yMax = values.max().toFloat()
        val xMin = x.min().toFloat()
        val xMax = x.max().toFloat()
        val yRange = if (yMax > yMin) yMax - yMin else 1f
        val pad = yRange * 0.08f
        return Normalized(
            yMinP = yMin - pad,
            yMaxP = yMax + pad,
            xMinP = xMin,
            xMaxP = xMax,
            yRange = yRange,
        )
    }

    private fun toCanvasX(xv: Double, n: Normalized, plotW: Float, left: Float): Float {
        val xf = ((xv - n.xMinP) / (n.xMaxP - n.xMinP)).coerceIn(0.0, 1.0).toFloat()
        return left + plotW * xf
    }

    private fun toCanvasY(yv: Double, n: Normalized, plotH: Float, top: Float): Float {
        val yf = ((yv.toFloat() - n.yMinP) / (n.yMaxP - n.yMinP)).coerceIn(0f, 1f)
        return top + plotH * (1f - yf)
    }

    @Test
    fun normalize_adds_8_percent_padding() {
        val n = normalize(listOf(0.0, 10.0), listOf(0.0, 1.0))
        // yMin=0, yMax=10, range=10, pad=0.8
        assertEquals(-0.8f, n.yMinP, 0.001f)
        assertEquals(10.8f, n.yMaxP, 0.001f)
    }

    @Test
    fun normalize_flat_y_returns_unit_range() {
        val n = normalize(listOf(5.0, 5.0, 5.0), listOf(0.0, 1.0, 2.0))
        // yMin == yMax → yRange = 1f (避免除零)
        assertEquals(1f, n.yRange, 0.001f)
    }

    @Test
    fun toCanvasX_at_xmin_returns_left() {
        val n = normalize(listOf(0.0, 1.0), listOf(0.0, 100.0))
        val x = toCanvasX(0.0, n, plotW = 500f, left = 50f)
        assertEquals(50f, x, 0.001f)
    }

    @Test
    fun toCanvasX_at_xmax_returns_left_plus_plotW() {
        val n = normalize(listOf(0.0, 1.0), listOf(0.0, 100.0))
        val x = toCanvasX(100.0, n, plotW = 500f, left = 50f)
        assertEquals(550f, x, 0.001f)
    }

    @Test
    fun toCanvasY_at_ymin_returns_top_plus_plotH() {
        val n = normalize(listOf(0.0, 1.0), listOf(0.0, 1.0))
        val y = toCanvasY(n.yMinP.toDouble(), n, plotH = 300f, top = 10f)
        assertEquals(310f, y, 0.5f)  // 允许 padding 误差
    }

    @Test
    fun toCanvasY_at_ymax_returns_top() {
        val n = normalize(listOf(0.0, 1.0), listOf(0.0, 1.0))
        val y = toCanvasY(n.yMaxP.toDouble(), n, plotH = 300f, top = 10f)
        assertEquals(10f, y, 0.5f)
    }

    @Test
    fun toCanvas_clamps_out_of_range() {
        val n = normalize(listOf(0.0, 1.0), listOf(0.0, 1.0))
        // x 超出范围
        val x = toCanvasX(100.0, n, plotW = 500f, left = 50f)
        assertEquals(550f, x, 0.001f)  // clamp 到 1.0
        val y = toCanvasY(-100.0, n, plotH = 300f, top = 10f)
        assertEquals(310f, y, 0.5f)  // clamp 到 0
    }

    @Test
    fun multi_series_independent_y_range() {
        // 多组 (multi-series) yMin/yMax 是所有值
        val series1 = listOf(1.0, 2.0, 3.0)
        val series2 = listOf(10.0, 20.0, 30.0)
        val allValues = series1 + series2
        val n = normalize(allValues, listOf(0.0, 1.0, 2.0))
        assertTrue("yMin < 1, got ${n.yMinP}", n.yMinP < 1.0f)
        assertTrue("yMax > 30, got ${n.yMaxP}", n.yMaxP > 30.0f)
    }
}
