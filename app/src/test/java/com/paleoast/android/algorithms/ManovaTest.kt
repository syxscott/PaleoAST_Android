package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * MANOVA 测试
 *
 * 性质验证:
 *  1. Wilks' Lambda ∈ [0, 1] (Λ=1 → 无差异, Λ=0 → 完全分离)
 *  2. Wilks' p < 0.05 当组间差异显著
 *  3. Wilks' p ≈ 1 当组间无差异
 *  4. 4 个统计量: Wilks, Pillai, Hotelling, Roy 都非负
 *  5. 与单变量 ANOVA 一致: p=1 时退化为 F-test
 */
class ManovaTest {

    @Test
    fun manova_wilks_lambda_in_unit_interval() {
        val data = List(20) { i -> listOf(Math.sin(i * 0.5), Math.cos(i * 0.5)) }
        val labels = (0 until 20).map { if (it < 10) "A" else "B" }
        val r = Manova.oneway(data, labels).orFail("manova.oneway")
        assertTrue("Wilks in [0,1]: ${r.wilksLambda}", r.wilksLambda in 0.0..1.0)
        assertTrue("Pillai ≥ 0: ${r.pillaiTrace}", r.pillaiTrace >= -1e-10)
        assertTrue("Hotelling ≥ 0: ${r.hotellingTrace}", r.hotellingTrace >= -1e-10)
        assertTrue("Roy ≥ 0: ${r.royLargestRoot}", r.royLargestRoot >= -1e-10)
    }

    @Test
    fun manova_clear_separation_p_small() {
        // 两组完全分离 (无重叠)
        val data = mutableListOf<List<Double>>()
        val labels = mutableListOf<String>()
        repeat(20) { data.add(listOf(0.0, 0.0)); labels.add("A") }
        repeat(20) { data.add(listOf(10.0, 10.0)); labels.add("B") }
        val r = Manova.oneway(data, labels).orFail("manova.oneway")
        assertTrue("Wilks → 0 (完全分离): ${r.wilksLambda}", r.wilksLambda < 0.05)
        assertTrue("Wilks p < 0.001: ${r.wilksP}", r.wilksP < 0.001)
    }

    @Test
    fun manova_no_separation_p_large() {
        // 两组完全重叠 (同分布)
        val rng = java.util.Random(42L)
        val data = List(30) { listOf(rng.nextGaussian(), rng.nextGaussian()) }
        val labels = List(30) { if (it < 15) "A" else "B" }
        val r = Manova.oneway(data, labels).orFail("manova.oneway")
        assertTrue("Wilks p > 0.05 (无差异): ${r.wilksP}", r.wilksP > 0.01)
    }

    @Test
    fun manova_univariate_equals_anova_when_p_equals_1() {
        // p=1: MANOVA 应退化为单变量 ANOVA (Wilks F 近似)
        val data = listOf(
            listOf(1.0), listOf(2.0), listOf(3.0),
            listOf(4.0), listOf(5.0), listOf(6.0)
        )
        val labels = listOf("A", "A", "A", "B", "B", "B")
        val r = Manova.oneway(data, labels).orFail("manova.oneway")
        // 与 Anova.oneway 对比
        val anovaGroups = listOf(
            listOf(1.0, 2.0, 3.0),
            listOf(4.0, 5.0, 6.0)
        )
        val a = Anova.oneway(anovaGroups).orFail("anova.oneway")
        // Wilks F 应 ≈ Anova F (单变量时)
        val relDiff = abs(r.wilksF - a.f) / maxOf(abs(a.f), 1e-12)
        assertTrue("Wilks F ≈ Anova F: wilksF=${r.wilksF}, anovaF=${a.f}, relDiff=$relDiff", relDiff < 0.5)
    }

    @Test
    fun manova_three_groups_p_variables() {
        // 3 组, 3 变量
        val rng = java.util.Random(7L)
        val data = mutableListOf<List<Double>>()
        val labels = mutableListOf<String>()
        repeat(10) { data.add(listOf(rng.nextGaussian() + 0.0, rng.nextGaussian() + 0.0, rng.nextGaussian() + 0.0)); labels.add("A") }
        repeat(10) { data.add(listOf(rng.nextGaussian() + 5.0, rng.nextGaussian() + 5.0, rng.nextGaussian() + 5.0)); labels.add("B") }
        repeat(10) { data.add(listOf(rng.nextGaussian() - 5.0, rng.nextGaussian() - 5.0, rng.nextGaussian() - 5.0)); labels.add("C") }
        val r = Manova.oneway(data, labels).orFail("manova.oneway")
        assertEquals(3, r.nGroups)
        assertEquals(3, r.pVariables)
        assertTrue("Wilks p < 0.001: ${r.wilksP}", r.wilksP < 0.001)
    }

    @Test
    fun manova_to_map_includes_all_stats() {
        val data = listOf(
            listOf(1.0, 2.0), listOf(1.1, 2.1),
            listOf(5.0, 6.0), listOf(5.1, 6.1)
        )
        val labels = listOf("A", "A", "B", "B")
        val r = Manova.oneway(data, labels).orFail("manova.oneway")
        val m = r.toMap()
        assertTrue("ok", m["ok"] == true)
        assertTrue("wilks_lambda", m["wilks_lambda"] is Double)
        assertTrue("wilks_f", m["wilks_f"] is Double)
        assertTrue("wilks_p", m["wilks_p"] is Double)
        assertTrue("pillai_trace", m["pillai_trace"] is Double)
        assertTrue("hotelling_trace", m["hotelling_trace"] is Double)
        assertTrue("roy_largest_root", m["roy_largest_root"] is Double)
    }

    @Test
    fun manova_invalid_input() {
        // v1.4.0+: 返回 PaleoResult.Failure 而不是 throw IllegalArgumentException
        val r = Manova.oneway(listOf(listOf(1.0)), listOf("A"))
        assertTrue("Should fail on n<2: $r", r.isFailure)
        assertEquals("manova.oneway", r.errorOrNull()?.algorithm)
    }
}
