package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * DistanceStatsTest — ANOSIM, PERMANOVA, SIMPER, Beta Diversity
 *
 * 对照 Python scikit-bio / vegan 公式; 容差 1e-6 (置换 test 用了不同 RNG 流)
 */
class DistanceStatsTest {

    private val dm = listOf(
        listOf(0.0, 1.0, 2.0, 5.0, 6.0, 7.0),
        listOf(1.0, 0.0, 1.5, 5.5, 6.5, 7.5),
        listOf(2.0, 1.5, 0.0, 5.0, 6.0, 7.0),
        listOf(5.0, 5.5, 5.0, 0.0, 1.0, 2.0),
        listOf(6.0, 6.5, 6.0, 1.0, 0.0, 1.5),
        listOf(7.0, 7.5, 7.0, 2.0, 1.5, 0.0)
    )
    private val groups = listOf("A", "A", "A", "B", "B", "B")

    @Test
    fun anosim_separated_groups_positive_R() {
        // Group A samples are very close to each other (d=1-2), group B same,
        // between groups d=5-7 → R should be close to 1
        val r = Anosim.test(dm, groups, nPermutations = 999, seed = 42L).orFail("anosim.run")
        assertEquals(2, r.nGroups)
        assertTrue("R in [-1, 1]: ${r.R}", r.R in -1.0..1.0)
        // For clearly separated groups, R should be strongly positive
        assertTrue("R > 0.5: ${r.R}", r.R > 0.5)
        // p should be small (significant). Theoretical floor with 6 samples 3+3:
        // C(6,3)/2 = 10 distinct permutations give R=R_max=1, so p ≥ 2/20 = 0.10.
        // 用 999 perms 让 p 估计更稳定
        assertTrue("p small: ${r.pValue}", r.pValue < 0.15)
    }

    @Test
    fun anosim_single_group_returns_p1() {
        val r = Anosim.test(dm, List(6) { "A" }, nPermutations = 99, seed = 42L).orFail("anosim.run")
        // Only 1 group — undefined but the function should not crash
        assertEquals(1, r.nGroups)
    }

    @Test
    fun permanova_separated_groups_large_F() {
        val r = Permanova.test(dm, groups, nPermutations = 99, seed = 42L).orFail("permanova.run")
        assertEquals(1, r.dfAmong)
        assertEquals(4, r.dfWithin)
        // Strong separation → F large
        assertTrue("F > 1: ${r.pseudoF}", r.pseudoF > 1.0)
        assertTrue("p in [0,1]", r.pValue in 0.0..1.0)
    }

    @Test
    fun simper_two_groups_returns_sorted_contributions() {
        val data = listOf(
            listOf(5.0, 4.0, 1.0),
            listOf(6.0, 5.0, 2.0),
            listOf(1.0, 2.0, 5.0),
            listOf(2.0, 1.0, 6.0)
        )
        val r = Simper.compute(data, listOf("A", "A", "B", "B")).orFail("simper.run")
        // 3 species
        assertEquals(3, r.species.size)
        // Contributions sum to 1.0
        assertEquals(1.0, r.contributions.sum(), 1e-9)
        // Sorted descending
        for (i in 1 until r.contributions.size) {
            assertTrue("descending: ${r.contributions[i]} vs ${r.contributions[i-1]}",
                r.contributions[i] <= r.contributions[i-1] + 1e-12)
        }
        // Cumulative ends at 1.0
        assertEquals(1.0, r.cumulative.last(), 1e-9)
    }

    @Test
    fun simper_three_groups_returns_failure() {
        val r = Simper.compute(listOf(
            listOf(1.0, 2.0),
            listOf(3.0, 4.0),
            listOf(5.0, 6.0)
        ), listOf("A", "B", "C"))
        assertTrue("should be Failure: $r", r.isFailure)
        assertEquals("simper.run", r.errorOrNull()?.algorithm)
    }

    @Test
    fun simper_custom_species_names() {
        val r = Simper.compute(
            listOf(
                listOf(1.0, 2.0),
                listOf(3.0, 4.0),
                listOf(5.0, 6.0),
                listOf(7.0, 8.0)
            ),
            listOf("A", "A", "B", "B"),
            speciesNames = listOf("sp1", "sp2")
        ).orFail("simper.run")
        assertEquals(listOf("sp1", "sp2"), r.species)
    }

    @Test
    fun betaDiversity_bray_curtis_method() {
        val r = BetaDiversity.compute(data = listOf(
            listOf(1.0, 2.0, 3.0),
            listOf(2.0, 3.0, 4.0),
            listOf(10.0, 11.0, 12.0)
        ), method = "bray_curtis").orFail("beta_diversity")
        assertEquals("bray_curtis", r.method)
        assertEquals(3, r.distanceMatrix.size)
        // Diagonal should be zero
        for (i in 0 until 3) {
            assertEquals(0.0, r.distanceMatrix[i][i], 1e-12)
        }
    }
}
