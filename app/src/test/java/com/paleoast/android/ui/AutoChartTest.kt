package com.paleoast.android.ui

import com.paleoast.android.ui.components.AutoChartPick
import com.paleoast.android.ui.components.pickAutoChart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AutoChart 决策逻辑测试 — v0.7.0+
 *
 * 覆盖:
 *  - 距离矩阵 → MatrixHeat
 *  - n×2 坐标 → Scatter
 *  - Map<String, Double> 排名 → Bar
 *  - 多组 List<Double> → Line
 *  - 单组 List<Double> → Line
 *  - 长度 < 2 折线 → null
 *  - 直方图 + 标线
 *  - 空 / 不规则数据 → null
 */
class AutoChartTest {

    @Test
    fun pick_distance_matrix_to_heatmap() {
        val m = listOf(
            listOf(0.0, 1.0, 2.0),
            listOf(1.0, 0.0, 1.5),
            listOf(2.0, 1.5, 0.0),
        )
        val r = pickAutoChart(mapOf("distance_matrix" to m))
        assertTrue(r is AutoChartPick.MatrixHeat)
        r as AutoChartPick.MatrixHeat
        assertEquals(3, r.matrix.size)
        assertEquals(listOf("R1", "R2", "R3"), r.rowLabels)
    }

    @Test
    fun pick_correlation_key_to_heatmap() {
        val m = listOf(
            listOf(1.0, 0.5),
            listOf(0.5, 1.0),
        )
        val r = pickAutoChart(mapOf("correlation" to m))
        assertTrue(r is AutoChartPick.MatrixHeat)
    }

    @Test
    fun pick_scatter_from_coords() {
        val pts = listOf(
            listOf(0.1, 0.2),
            listOf(0.3, 0.4),
            listOf(0.5, 0.6),
        )
        val r = pickAutoChart(mapOf("coords" to pts, "labels" to listOf("A", "B", "C")))
        assertTrue(r is AutoChartPick.Scatter)
        r as AutoChartPick.Scatter
        assertEquals(3, r.points.size)
        assertEquals(listOf("A", "B", "C"), r.labels)
    }

    @Test
    fun pick_scatter_from_embedding() {
        val pts = listOf(
            listOf(1.0, 2.0, 3.0),  // 多维, 取前 2
            listOf(4.0, 5.0, 6.0),
            listOf(7.0, 8.0, 9.0),
        )
        val r = pickAutoChart(mapOf("embedding" to pts))
        assertTrue(r is AutoChartPick.Scatter)
        r as AutoChartPick.Scatter
        assertEquals(3, r.points.size)
        assertEquals(2, r.points[0].size)  // 截到 2D
    }

    @Test
    fun pick_bar_from_contributions() {
        val m = mapOf("species_a" to 0.45, "species_b" to 0.32, "species_c" to 0.23)
        val r = pickAutoChart(mapOf("contributions" to m))
        assertTrue(r is AutoChartPick.Bar)
        r as AutoChartPick.Bar
        assertEquals(3, r.items.size)
        assertEquals("species_a", r.items[0].first)  // desc sorted
        assertEquals(0.45, r.items[0].second, 1e-9)
    }

    @Test
    fun pick_bar_from_pvalues_takes_abs() {
        // 应当按绝对值降序排
        val m = mapOf("a" to 0.01, "b" to -0.5, "c" to 0.2)
        val r = pickAutoChart(mapOf("p_values" to m))
        assertTrue(r is AutoChartPick.Bar)
        r as AutoChartPick.Bar
        assertEquals("b", r.items[0].first)  // abs(0.5) 最大
    }

    @Test
    fun pick_line_from_values() {
        val ys = listOf(0.1, 0.5, 0.3, 0.7, 0.4)
        val r = pickAutoChart(mapOf("values" to ys))
        assertTrue(r is AutoChartPick.Line)
        r as AutoChartPick.Line
        assertEquals(1, r.series.size)
        assertEquals(5, r.series[0].size)
    }

    @Test
    fun pick_multi_line_from_series() {
        val m = mapOf(
            "shannon" to listOf(1.2, 1.5, 1.8, 2.0),
            "simpson" to listOf(0.5, 0.6, 0.7, 0.8),
        )
        val r = pickAutoChart(mapOf("series" to m))
        assertTrue(r is AutoChartPick.Line)
        r as AutoChartPick.Line
        assertEquals(2, r.series.size)
    }

    @Test
    fun pick_line_too_short_returns_null() {
        val ys = listOf(0.5)  // 只有 1 个点
        val r = pickAutoChart(mapOf("values" to ys))
        assertNull(r)
    }

    @Test
    fun pick_histogram_with_mark() {
        val ys = listOf(0.1, 0.2, 0.15, 0.18, 0.22, 0.3, 0.25, 0.28, 0.19, 0.21)
        val r = pickAutoChart(mapOf("null_distribution" to ys, "statistic" to 0.25))
        assertTrue(r is AutoChartPick.Histogram)
        r as AutoChartPick.Histogram
        assertEquals(10, r.values.size)
        assertEquals(0.25, r.mark!!, 1e-9)
    }

    @Test
    fun pick_histogram_too_few_returns_null() {
        val ys = listOf(0.1, 0.2, 0.3)  // < 5
        val r = pickAutoChart(mapOf("hist" to ys))
        assertNull(r)
    }

    @Test
    fun pick_empty_returns_null() {
        val r = pickAutoChart(emptyMap())
        assertNull(r)
    }

    @Test
    fun pick_unknown_keys_returns_null() {
        val r = pickAutoChart(mapOf("foo" to "bar", "n" to 42))
        assertNull(r)
    }

    @Test
    fun pick_irregular_matrix_returns_null() {
        // 各行长度不等 → 不是正方形矩阵
        val m = listOf(
            listOf(0.0, 1.0),
            listOf(1.0, 0.0, 2.0),  // 长度不等
        )
        val r = pickAutoChart(mapOf("matrix" to m))
        assertNull(r)
    }

    @Test
    fun pick_priority_distance_matrix_over_scatter() {
        // 若同时含 distance_matrix 和 coords → 优先 matrix (key 在 MATRIX_KEYS)
        val m = listOf(
            listOf(0.0, 1.0),
            listOf(1.0, 0.0),
        )
        val pts = listOf(listOf(0.1, 0.2), listOf(0.3, 0.4))
        val r = pickAutoChart(mapOf("distance_matrix" to m, "coords" to pts))
        assertTrue(r is AutoChartPick.MatrixHeat)
    }

    @Test
    fun pick_bar_non_string_key_ignored() {
        val m = mapOf(1 to 0.5, "real" to 0.3)
        val r = pickAutoChart(mapOf("contributions" to m))
        assertNotNull(r)
        r as AutoChartPick.Bar
        // 整数 key 被忽略, 只保留 "real"
        assertEquals(1, r.items.size)
        assertEquals("real", r.items[0].first)
    }
}
