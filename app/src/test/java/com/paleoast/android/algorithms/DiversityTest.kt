package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * DiversityTest — 对照 Python paleoast.ecology.diversity.compute_diversity_indices
 *
 * 数值容差 1e-9 (Double 精度极限)
 * 期望值由 Python 脚本用相同公式重新计算得出 (logo-design/diversity-orig.py 同公式)
 *
 * 约定: 输入数组每个 taxon 一项, 即使 0; 0 和负值被过滤
 */
class DiversityTest {

    @Test
    fun classicShannonExample() {
        // 4 物种丰度 10/5/3/2 (N=20, S=4)
        val abundances = listOf(10.0, 5.0, 3.0, 2.0)
        val r = Diversity.compute(abundances, "classic").orFail("diversity.compute")

        // 期望值 (Python 计算, 与原 Python 版同公式):
        //   p = [0.5, 0.25, 0.15, 0.1]
        //   H' = 1.2079736876377633
        //   D = 1 - 0.345 = 0.655
        //   J = H' / ln(4) = 0.8713688243
        //   Margalef = 3/ln(20) = 1.0014246021
        assertEquals(4, r.taxaCount)
        assertEquals(20, r.individuals)
        assertEquals(1.2079736876377633, r.shannon, 1e-9)
        assertEquals(0.655, r.simpson, 1e-9)
        assertEquals(0.8713688243183047, r.pielou!!, 1e-9)
        assertEquals(1.0014246020862048, r.margalef!!, 1e-9)
        assertEquals(4.0, r.chao1, 1e-9)  // f1=0, f2=0 → S_obs
    }

    @Test
    fun singletonSample() {
        // 单种: S=1, 各种指数应退化为退化值
        val r = Diversity.compute(listOf(7.0), "monospecific").orFail("diversity.compute")
        assertEquals(1, r.taxaCount)
        assertEquals(7, r.individuals)
        assertEquals(0.0, r.shannon, 1e-9)
        assertEquals(0.0, r.simpson, 1e-9)
        assertNull("Pielou undefined for S=1", r.pielou)
        assertNull("Margalef undefined for S<2", r.margalef)
    }

    @Test
    fun zerosAndNegativesIgnored() {
        // [0.0, 5.0, -1.0, 3.0, 0.0] → 过滤后剩 [5.0, 3.0] (2 个非零, 忽略 0 和 -1)
        val r = Diversity.compute(listOf(0.0, 5.0, -1.0, 3.0, 0.0), "filtered").orFail("diversity.compute")
        assertEquals(2, r.taxaCount)  // 5 - 3 个非正 = 2
        assertEquals(8, r.individuals)  // 5+3 = 8
    }

    @Test
    fun chao1WithDoubletons() {
        // 12 个 taxon, 4 singletons, 2 doubletons, 1 triplet, 5 quints
        val abundances = listOf(
            1.0, 1.0, 1.0, 1.0,  // 4 singletons (f1=4)
            2.0, 2.0,            // 2 doubletons (f2=2)
            3.0,                 // 1 triplet
            5.0, 5.0, 5.0, 5.0, 5.0  // 5 quints
        )
        val r = Diversity.compute(abundances, "chao1-test").orFail("diversity.compute")
        // S=12, N=36, f1=4, f2=2
        // Chao1 = 12 + 16/4 = 16
        assertEquals(12, r.taxaCount)
        assertEquals(36, r.individuals)
        assertEquals(16.0, r.chao1, 1e-9)
    }

    @Test
    fun chao1NoDoubletons() {
        // f1>0, f2=0 → bias-corrected form
        val abundances = listOf(1.0, 1.0, 1.0, 5.0, 5.0, 10.0)  // f1=3, f2=0
        val r = Diversity.compute(abundances, "no-doubletons").orFail("diversity.compute")
        // S=6, N=23
        // Chao1 = 6 + 3*2/2 = 9
        assertEquals(6, r.taxaCount)
        assertEquals(9.0, r.chao1, 1e-9)
    }

    @Test
    fun chao1NoRareSpecies() {
        // 所有物种丰度 ≥ 2 → 用 S_obs
        val abundances = listOf(5.0, 10.0, 15.0, 20.0)
        val r = Diversity.compute(abundances, "no-rare").orFail("diversity.compute")
        assertEquals(4, r.taxaCount)
        assertEquals(4.0, r.chao1, 1e-9)  // f1=f2=0
    }

    @Test
    fun fisherAlphaConverges() {
        // Fisher's alpha 经典例
        val abundances = listOf(10.0, 5.0, 3.0, 2.0)
        val r = Diversity.compute(abundances, "fisher").orFail("diversity.compute")
        assertNotNull("Fisher's alpha should be computed", r.fisherAlpha)
        assertTrue("Fisher's alpha should be positive: ${r.fisherAlpha}", r.fisherAlpha!! > 0)
    }

    @Test
    fun allEmptyFails() {
        val r = Diversity.compute(listOf(0.0, 0.0, 0.0), "empty")
        assertTrue("should be Failure: $r", r.isFailure)
    }

    @Test
    fun resultToMapShape() {
        val r = Diversity.compute(listOf(3.0, 1.0, 2.0, 1.0), "shape-test").orFail("diversity.compute")
        val m = r.toMap()
        assertEquals(true, m["ok"])
        assertEquals("shape-test", m["sample_name"])
        assertEquals(4, m["taxa_count"])
        assertNotNull(m["shannon"])
        assertNotNull(m["simpson"])
        assertNotNull(m["chao1"])
    }
}
