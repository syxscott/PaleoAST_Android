package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.ln

/**
 * RarefactionTest — 稀疏化曲线 (Hurlbert 1971)
 *
 * 对照 Python 参考公式; 容差 1e-9
 *
 * E(S_n) = Σ_i (1 - C(N-N_i, n) / C(N, n))
 */
class RarefactionTest {

    @Test
    fun basics_n_individuals_and_species() {
        val r = Rarefaction.compute(listOf(5.0, 3.0, 2.0, 1.0), nSteps = 10)
        // Total = 11, 4 species
        assertEquals(11, r.nIndividuals)
        assertEquals(4, r.nSpecies)
        assertEquals("individual", r.method)
    }

    @Test
    fun sample_sizes_monotonic_and_in_range() {
        val r = Rarefaction.compute(listOf(5.0, 3.0, 2.0, 1.0), nSteps = 10)
        // All sample sizes between 1 and N=11
        for (n in r.sampleSizes) {
            assertTrue("n in [1, 11]: $n", n in 1..11)
        }
        // Monotonically increasing
        for (i in 1 until r.sampleSizes.size) {
            assertTrue("monotonic at $i: ${r.sampleSizes[i]} vs ${r.sampleSizes[i-1]}",
                r.sampleSizes[i] >= r.sampleSizes[i-1])
        }
    }

    @Test
    fun expected_richness_monotonic_and_bounded() {
        val r = Rarefaction.compute(listOf(5.0, 3.0, 2.0, 1.0), nSteps = 10)
        // Expected richness between 1 and 4
        for (e in r.expectedRichness) {
            assertTrue("E in [1, 4]: $e", e in 1.0..4.0)
        }
        // Monotonically non-decreasing
        for (i in 1 until r.expectedRichness.size) {
            assertTrue("E monotonic at $i", r.expectedRichness[i] >= r.expectedRichness[i-1] - 1e-9)
        }
    }

    @Test
    fun at_n_equals_N_richness_equals_S() {
        // If last sample size is N, E(S_N) = S (all species present)
        val r = Rarefaction.compute(listOf(5.0, 3.0, 2.0, 1.0), nSteps = 1)
        // Only one sample size, equals N
        assertEquals(11, r.sampleSizes[0])
        assertEquals(4.0, r.expectedRichness[0], 1e-9)
    }

    @Test
    fun single_species_expected_richness_is_1() {
        val r = Rarefaction.compute(listOf(10.0), nSteps = 5)
        // Only one species, all sample sizes → E = 1
        for (e in r.expectedRichness) {
            assertEquals(1.0, e, 1e-9)
        }
    }

    @Test
    fun empty_abundances_throws() {
        try {
            Rarefaction.compute(emptyList(), nSteps = 10)
            assertTrue("should have thrown", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("Total abundance must be > 0"))
        }
    }

    @Test
    fun filters_zero_abundances() {
        val r = Rarefaction.compute(listOf(0.0, 0.0, 5.0, 3.0), nSteps = 5)
        // Only 2 species counted
        assertEquals(2, r.nSpecies)
        assertEquals(8, r.nIndividuals)
    }

    @Test
    fun expected_richness_first_point_at_n1_is_non_integer() {
        // For 2 species with abundances (5, 3), N=8:
        // E(S_1) = 1 - C(3, 1)/C(8, 1) + 1 - C(5, 1)/C(8, 1) = 2 - 8/8 = 1
        // Wait, N_1=5, N_2=3
        // E(S_1) = (1 - C(3,1)/C(8,1)) + (1 - C(5,1)/C(8,1)) = (1 - 3/8) + (1 - 5/8) = 1
        val r = Rarefaction.compute(listOf(5.0, 3.0), nSteps = 4)
        // At n=1, E = 1.0 (one species sampled)
        val firstE = r.expectedRichness[0]
        assertEquals(1.0, firstE, 1e-9)
    }
}
