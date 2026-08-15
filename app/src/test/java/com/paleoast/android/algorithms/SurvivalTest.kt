package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SurvivalTest — Kaplan-Meier + Log-rank + Cohort
 *
 * 对照 Python lifelines / R survival 公式; 容差 1e-9
 */
class SurvivalTest {

    @Test
    fun kaplanMeier_starts_at_1() {
        val r = KaplanMeier.compute(
            durations = listOf(5.0, 6.0, 6.0, 2.0, 4.0, 4.0),
            events = listOf(1, 1, 0, 1, 0, 1)
        ).orFail("kaplan_meier.run")
        assertEquals(6, r.n)
        // First survival is 1.0
        assertEquals(1.0, r.survival[0], 1e-12)
        // Survival is monotonically non-increasing
        for (i in 1 until r.survival.size) {
            assertTrue("survival non-increasing at $i: ${r.survival[i]} vs ${r.survival[i-1]}",
                r.survival[i] <= r.survival[i-1] + 1e-12)
        }
        // All survival values in [0, 1]
        for (s in r.survival) {
            assertTrue(s in 0.0..1.0)
        }
        assertEquals(0.0, r.timePoints[0], 0.0)
    }

    @Test
    fun kaplanMeier_no_events_survival_stays_at_1() {
        val r = KaplanMeier.compute(
            durations = listOf(1.0, 2.0, 3.0),
            events = listOf(0, 0, 0)
        ).orFail("kaplan_meier.run")
        // All censored → no events → survival stays at 1
        assertEquals(0, r.nEvents)
        for (s in r.survival) {
            assertEquals(1.0, s, 0.0)
        }
    }

    @Test
    fun kaplanMeier_all_events_drops_to_zero() {
        val r = KaplanMeier.compute(
            durations = listOf(1.0, 2.0, 3.0),
            events = listOf(1, 1, 1)
        ).orFail("kaplan_meier.run")
        assertEquals(3, r.nEvents)
        // First event at t=1: S = 1 - 1/3 = 0.6666
        assertEquals(2.0 / 3.0, r.survival[1], 1e-9)
        // Last survival should be 0
        assertEquals(0.0, r.survival.last(), 1e-9)
    }

    @Test
    fun kaplanMeier_median_found_when_50pct_die() {
        // Simple example: half die at t=3
        val r = KaplanMeier.compute(
            durations = listOf(1.0, 3.0, 3.0, 3.0, 5.0, 7.0),
            events = listOf(0, 1, 1, 1, 1, 1)
        ).orFail("kaplan_meier.run")
        assertNotNull("median should be found", r.median)
        // Median is the time when S drops to 0.5
        // At t=3, 3 events out of at_risk → S(3) = ?
        // n=6, 3 events, 1 censored: at risk at t=3 is 5, S = 1 - 3/5 = 0.4
        // So median should be at or before t=3
        assertTrue("median <= 3: ${r.median}", r.median!! <= 3.0)
    }

    @Test
    fun logRank_two_groups_distributions_differ() {
        val r = LogRank.test(
            durations = listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0),
            events = listOf(1, 1, 1, 0, 1, 0, 1, 1),
            groups = listOf("A", "A", "A", "A", "B", "B", "B", "B")
        ).orFail("log_rank.run")
        assertEquals(1, r.df)
        // Statistic should be positive (groups differ)
        assertTrue("chi2 > 0: ${r.statistic}", r.statistic > 0)
        // p in [0,1]
        assertTrue("p in [0,1]: ${r.pValue}", r.pValue in 0.0..1.0)
    }

    @Test
    fun logRank_single_group_returns_zero() {
        val r = LogRank.test(
            durations = listOf(1.0, 2.0, 3.0),
            events = listOf(1, 1, 1),
            groups = listOf("A", "A", "A")
        ).orFail("log_rank.run")
        assertEquals(0.0, r.statistic, 0.0)
        assertEquals(1.0, r.pValue, 0.0)
    }

    @Test
    fun cohortSurvivorship_decreasing() {
        // 10 ages, 5 bins
        val r = CohortSurvivorship.compute(
            ages = listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0, 10.0),
            nBins = 5
        ).orFail("cohort.run")
        // First survival = 1, then drops
        assertEquals(1.0, r.survivalRate[0], 0.0)
        // Last survival should be 0
        assertEquals(0.0, r.survivalRate.last(), 1e-9)
        // Monotonically non-increasing
        for (i in 1 until r.survivalRate.size) {
            assertTrue("non-increasing at $i", r.survivalRate[i] <= r.survivalRate[i-1] + 1e-12)
        }
        // Sum of counts = n
        var total = 0
        for (interval in r.timeIntervals) {
            total += interval[2].toInt()
        }
        assertEquals(10, total)
    }

    @Test
    fun cohortSurvivorship_shape() {
        val r = CohortSurvivorship.compute(ages = listOf(1.0, 2.0, 3.0), nBins = 3).orFail("cohortsurvivorship")
        assertEquals(3, r.timeIntervals.size)
        assertEquals(4, r.survivalRate.size)  // initial + 3 bins
    }
}
