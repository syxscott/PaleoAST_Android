package com.paleoast.android.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * BarChart 纯逻辑测试 — v0.7.2+
 *
 * BarChart 内部排序/截断/取 absMax 等都是纯函数, 可以 unit test.
 * 不渲染 Canvas, 不依赖 Compose runtime.
 */
class BarChartTest {

    private fun sortTopN(items: List<Pair<String, Double>>, topN: Int): List<Pair<String, Double>> {
        return items.sortedByDescending { kotlin.math.abs(it.second) }.take(topN)
    }

    private fun absMax(items: List<Pair<String, Double>>): Double {
        return items.maxOf { kotlin.math.abs(it.second) }.coerceAtLeast(1e-9)
    }

    @Test
    fun sort_by_abs_value_descending() {
        val items = listOf(
            "a" to 0.5,
            "b" to -0.9,
            "c" to 0.3,
        )
        val r = sortTopN(items, topN = 5)
        assertEquals(listOf("b" to -0.9, "a" to 0.5, "c" to 0.3), r)
    }

    @Test
    fun topN_truncates() {
        val items = (0 until 20).map { "x$it" to (it.toDouble()) }
        val r = sortTopN(items, topN = 5)
        assertEquals(5, r.size)
        // 应该是 19, 18, 17, 16, 15
        assertEquals(listOf("x19", "x18", "x17", "x16", "x15"), r.map { it.first })
    }

    @Test
    fun absMax_handles_all_zero() {
        val items = listOf("a" to 0.0, "b" to 0.0, "c" to 0.0)
        val m = absMax(items)
        // coerceAtLeast 1e-9 避免除零
        assertTrue("absMax 应 >= 1e-9, got $m", m >= 1e-9)
    }

    @Test
    fun absMax_handles_mixed_signs() {
        val items = listOf("a" to 1.0, "b" to -5.0, "c" to 3.0)
        assertEquals(5.0, absMax(items), 1e-9)
    }

    @Test
    fun topN_handles_empty() {
        val r = sortTopN(emptyList(), topN = 5)
        assertEquals(0, r.size)
    }

    @Test
    fun topN_handles_shorter_than_n() {
        val items = listOf("a" to 1.0, "b" to 2.0)
        val r = sortTopN(items, topN = 10)
        assertEquals(2, r.size)
        assertEquals("b", r[0].first)
    }

    @Test
    fun bar_width_calculation_within_bounds() {
        // absMax 1.0, value 0.5 → 50% width
        val items = listOf("a" to 0.5)
        val am = absMax(items)  // 0.5
        val bw = (kotlin.math.abs(0.5) / am).toFloat()  // 1.0
        assertEquals(1.0f, bw, 0.01f)

        // absMax 1.0, value 0.3 → 30%
        val items2 = listOf("a" to 1.0, "b" to 0.3)
        val am2 = absMax(items2)  // 1.0
        val bw2 = (kotlin.math.abs(0.3) / am2).toFloat()
        assertEquals(0.3f, bw2, 0.01f)
    }
}
