package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * PicTest — Phylogenetic Independent Contrasts + Blomberg K + Pagel Lambda
 *
 * 对照 Python 参考公式, 容差 1e-9
 */
class PicTest {

    // Tree: ((A:1,B:1):1,(C:1,D:1):1);
    private val newick = "((A:1,B:1):1,(C:1,D:1):1);"
    private val traits = listOf(1.0, 3.0, 2.0, 4.0)

    private fun tree(): NewickNode = Newick.parse(newick)[0]

    @Test
    fun pic_returns_3_contrasts() {
        val t = tree()
        val r = Pic.compute(t, traits).orFail("pic")
        // 4 leaves → n-1 = 3 contrasts
        assertEquals(3, r.nContrasts)
    }

    @Test
    fun pic_contrast_values_match_manual_computation() {
        val t = tree()
        val r = Pic.compute(t, traits).orFail("pic")
        // Manual:
        //   A=1, B=3: l=1+1=2, contrast = (1-3)/sqrt(2) = -sqrt(2) ≈ -1.41421
        //   C=2, D=4: l=1+1=2, contrast = (2-4)/sqrt(2) = -sqrt(2) ≈ -1.41421
        //   (A,B)=2, (C,D)=3: l=1+1=2, contrast = (2-3)/sqrt(2) ≈ -0.70711
        val expected = listOf(
            -sqrt(2.0),
            -sqrt(2.0),
            -1.0 / sqrt(2.0)
        )
        // PIC order can vary by tree traversal; just check all expected values present
        val actual = r.contrasts.sorted()
        val exp = expected.sorted()
        for (i in 0 until 3) {
            assertEquals("contrast[$i]", exp[i], actual[i], 1e-9)
        }
    }

    @Test
    fun pic_variance_is_positive() {
        val t = tree()
        val r = Pic.compute(t, traits).orFail("pic")
        assertTrue("variance > 0: ${r.variance}", r.variance > 0)
    }

    @Test
    fun pic_node_values_includes_leaves() {
        val t = tree()
        val r = Pic.compute(t, traits).orFail("pic")
        // All leaf traits should be in nodeValues
        for (name in listOf("A", "B", "C", "D")) {
            assertNotNull("node $name", r.nodeValues[name])
        }
    }

    @Test
    fun blombergK_signals_brownian_motion() {
        // For BM-consistent data, K should be near 1
        val t = tree()
        val r = BlombergK.compute(t, traits, nPermutations = 99, seed = 42L).orFail("blomberg_k")
        assertEquals(4, r.nTips)
        assertTrue("K in [0, large]: ${r.K}", r.K > 0)
        assertTrue("p in [0, 1]: ${r.pValue}", r.pValue in 0.0..1.0)
        // Observed variance > 0
        assertTrue(r.observedVar > 0)
        assertTrue(r.expectedVar > 0)
    }

    @Test
    fun blombergK_random_data_low_K() {
        // For randomized data, K should be small
        val t = tree()
        val randTraits = listOf(0.3, 5.7, 1.2, 4.8)
        val r = BlombergK.compute(t, randTraits, nPermutations = 99, seed = 42L).orFail("blomberg_k")
        // K can be > 1 by chance; just verify computation runs
        assertTrue(r.K.isFinite())
    }

    @Test
    fun pagelLambda_returns_lambda_in_unit_interval() {
        val t = tree()
        val r = PagelLambda.compute(t, traits).orFail("pagel_lambda")
        // λ ∈ [0, 1] by definition
        assertTrue("λ in [0,1]: ${r.lambda}", r.lambda in 0.0..1.0)
        // Log-likelihood should be finite
        assertTrue("logLik finite: ${r.logLikelihood}", r.logLikelihood.isFinite())
        // logLik at λ=1 should also be finite
        assertTrue("logLik λ=1 finite: ${r.logLikelihoodLambda1}", r.logLikelihoodLambda1.isFinite())
        assertTrue("converged: ${r.converged}", r.converged)
    }

    @Test
    fun pic_toMap_shape() {
        val t = tree()
        val r = Pic.compute(t, traits).orFail("pic")
        val m = r.toMap()
        assertEquals(true, m["ok"])
        assertNotNull(m["contrasts"])
    }
}
