package com.paleoast.android.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Histogram bin 计算测试 — v0.7.2+
 *
 * Histogram 把 List<Double> 切成等宽 bin, 累计每个 bin 的 count.
 * 验证边界 + NaN handling + 单点数据.
 */
class HistogramTest {

    private fun computeBins(values: List<Double>, bins: Int): IntArray {
        val finite = values.filter { !it.isNaN() && !it.isInfinite() }
        if (finite.isEmpty()) return IntArray(0)
        val vMin = finite.min()
        val vMax = finite.max()
        if (vMax == vMin) return IntArray(0)
        val actualBins = bins.coerceIn(5, 100)
        val binWidth = (vMax - vMin) / actualBins
        val counts = IntArray(actualBins)
        finite.forEach { v ->
            val idx = ((v - vMin) / binWidth).toInt().coerceIn(0, actualBins - 1)
            counts[idx]++
        }
        return counts
    }

    @Test
    fun compute_bins_uniform_distribution() {
        // 0..99 均匀分布, 10 个 bin, 每个 bin 应有 10 个
        val values = (0 until 100).map { it.toDouble() }
        val counts = computeBins(values, bins = 10)
        assertEquals(10, counts.size)
        assertTrue("每个 bin 大约 10 个, actual=${counts.toList()}",
            counts.all { it in 8..12 })  // 允许 ±2 浮动
    }

    @Test
    fun compute_bins_skewed_distribution() {
        // 偏向 0 的分布
        val values = listOf(0.1, 0.2, 0.15, 0.18, 0.12, 0.05, 0.08, 10.0, 20.0, 30.0)
        val counts = computeBins(values, bins = 5)
        assertEquals(5, counts.size)
        assertEquals(10, counts.sum())
        // 第一个 bin 应该有大部分
        assertTrue("第一个 bin 应最多: ${counts.toList()}", counts[0] >= 4)
    }

    @Test
    fun compute_bins_filters_nan_and_infinite() {
        val values = listOf(1.0, 2.0, Double.NaN, 3.0, Double.POSITIVE_INFINITY, 4.0)
        val counts = computeBins(values, bins = 5)
        // 只 4 个 finite value
        assertEquals(4, counts.sum())
    }

    @Test
    fun compute_bins_empty_returns_empty() {
        val counts = computeBins(emptyList(), bins = 10)
        assertEquals(0, counts.size)
    }

    @Test
    fun compute_bins_all_same_value_returns_empty() {
        // vMin == vMax → 无 bin 宽度
        val counts = computeBins(listOf(5.0, 5.0, 5.0), bins = 10)
        assertEquals(0, counts.size)
    }

    @Test
    fun compute_bins_clamps_below_5() {
        val values = listOf(1.0, 2.0, 3.0)
        val counts = computeBins(values, bins = 2)  // coerceIn(5, 100) → 5
        assertEquals(5, counts.size)
    }

    @Test
    fun compute_bins_clamps_above_100() {
        val values = listOf(1.0, 2.0, 3.0)
        val counts = computeBins(values, bins = 1000)  // clamp 到 100
        assertEquals(100, counts.size)
    }

    @Test
    fun compute_bins_count_equals_input_size() {
        val values = (0 until 50).map { it.toDouble() }
        val counts = computeBins(values, bins = 10)
        assertEquals(50, counts.sum())
    }
}
