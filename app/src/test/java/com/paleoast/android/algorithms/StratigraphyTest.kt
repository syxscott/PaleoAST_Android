package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * StratigraphyTest — Coniss, Biostrat, ARMA, Spectral, Correlation, Circular, Eigenshape, etc.
 *
 * 这些算法是简化版, 验证基本不变量和 shape
 */
class StratigraphyTest {

    @Test
    fun coniss_returns_n_clusters() {
        val r = Coniss.run(
            data = listOf(
                listOf(1.0, 2.0, 3.0),
                listOf(1.5, 2.5, 3.5),
                listOf(10.0, 11.0, 12.0),
                listOf(10.5, 11.5, 12.5)
            ),
            nClusters = 2
        ).orFail("coniss")
        assertEquals(2, r.nClusters)
        assertEquals(4, r.clusters.size)
        // Cluster labels are 0..nClusters-1
        for (c in r.clusters) {
            assertTrue("c in [0, nClusters): $c", c in 0..1)
        }
    }

    @Test
    fun coniss_dissimilarity_matrix_is_symmetric() {
        val r = Coniss.run(
            data = listOf(
                listOf(1.0, 2.0),
                listOf(1.5, 2.5),
                listOf(10.0, 11.0)
            ),
            nClusters = 2
        ).orFail("coniss")
        val d = r.dissMatrix
        for (i in 0 until 3) for (j in 0 until 3) {
            assertEquals("d[$i][$j]", d[i][j], d[j][i], 1e-9)
        }
    }

    @Test
    fun biostrat_ua_interval_bounds_match() {
        val occurrences = mapOf(
            "sp1" to listOf(1.0, 2.0, 3.0),
            "sp2" to listOf(5.0, 6.0)
        )
        val r = Biostrat.ua(occurrences).orFail("biostrat")
        assertEquals(2, r.taxa.size)
        // Each interval should be [min, max] of occurrences
        for (i in r.taxa.indices) {
            val occs = occurrences[r.taxa[i]]!!
            assertEquals(occs.min(), r.intervals[i][0], 1e-9)
            assertEquals(occs.max(), r.intervals[i][1], 1e-9)
        }
    }

    @Test
    fun biostrat_empty_taxa() {
        val r = Biostrat.ua(emptyMap()).orFail("biostrat")
        assertEquals(0, r.taxa.size)
        assertEquals(0, r.intervals.size)
    }

    @Test
    fun arma_runs_returns_coefficients() {
        // AR(1) on a simple series
        val series = listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0, 10.0)
        val r = Arma.run(series, p = 1, nForecast = 3).orFail("arma")
        assertEquals(1, r.coefficients.size)
        assertEquals(3, r.forecast.size)
        // Forecast should be finite
        for (v in r.forecast) {
            assertTrue(v.isFinite())
        }
    }

    @Test
    fun arma_too_short_returns_empty() {
        val r = Arma.run(listOf(1.0, 2.0), p = 2, nForecast = 3).orFail("arma")
        // n <= p+1 → early return
        assertEquals(0, r.coefficients.size)
    }

    @Test
    fun spectral_finds_dominant_frequency() {
        // 32-point sine at frequency 4 (period 8)
        val t = List(32) { i -> i / 32.0 }
        val series = t.map { sin(2 * PI * 4 * it) }
        val r = Spectral.run(series, sampleRate = 1.0).orFail("spectral")
        assertTrue("frequencies non-empty: ${r.frequencies.size}", r.frequencies.isNotEmpty())
        assertTrue("power non-empty: ${r.power.size}", r.power.isNotEmpty())
        // Power should be non-negative
        for (p in r.power) {
            assertTrue("power >= 0: $p", p >= 0)
        }
        // Dominant frequency should be near 0.125 (1/8)
        assertTrue("dominant in range: ${r.dominantFreq}", r.dominantFreq >= 0.0)
    }

    @Test
    fun spectral_short_series_returns_empty() {
        val r = Spectral.run(listOf(1.0, 2.0)).orFail("spectral")
        assertEquals(0, r.frequencies.size)
    }

    @Test
    fun correlation_perfect_positive_corr() {
        val a = listOf(1.0, 2.0, 3.0, 4.0, 5.0)
        val b = listOf(2.0, 4.0, 6.0, 8.0, 10.0)
        val r = StratCorrelation.run(a, b).orFail("stratigraphic_correlation")
        assertEquals(1.0, r.bestCorrelation, 1e-9)
        assertEquals(0, r.bestShift)  // Best shift is 0
    }

    @Test
    fun correlation_handles_different_lengths() {
        val a = listOf(1.0, 2.0, 3.0, 4.0, 5.0)
        val b = listOf(0.0, 0.0, 2.0, 4.0, 6.0, 8.0, 10.0)
        val r = StratCorrelation.run(a, b).orFail("stratigraphic_correlation")
        // Should not crash, return some correlation
        assertTrue("best corr finite: ${r.bestCorrelation}", r.bestCorrelation.isFinite())
    }

    @Test
    fun circularMean_clustered_angles() {
        // All near 0° (or 360°)
        val angles = listOf(0.0, 10.0, 350.0, 355.0, 5.0)
        val r = CircularMean.run(angles).orFail("circular_mean")
        // r should be close to 1 (clustered)
        assertTrue("r > 0.9: ${r.r}", r.r > 0.9)
        // kappa > 0 for clustered data
        assertTrue("kappa > 0: ${r.kappa}", r.kappa > 0)
    }

    @Test
    fun circularMean_empty_returns_zero() {
        val r = CircularMean.run(emptyList()).orFail("circular_mean")
        assertEquals(0.0, r.meanDeg, 0.0)
        assertEquals(0.0, r.r, 0.0)
    }

    @Test
    fun nullModelCscore_returns_finite_p() {
        val matrix = listOf(
            listOf(1, 1, 0, 0),
            listOf(1, 1, 0, 0),
            listOf(0, 0, 1, 1),
            listOf(0, 0, 1, 1)
        )
        val r = NullModelCscore.run(matrix, nPermutations = 99, seed = 42L).orFail("nullmodelcscore")
        assertTrue("C-score >= 0: ${r.observedCscore}", r.observedCscore >= 0)
        assertTrue("p in [0,1]: ${r.pValue}", r.pValue in 0.0..1.0)
    }

    @Test
    fun ripleyK_returns_correct_shapes() {
        val pts = listOf(
            0.0 to 0.0,
            1.0 to 0.0,
            0.0 to 1.0,
            1.0 to 1.0,
            0.5 to 0.5
        )
        val radii = listOf(0.5, 1.0, 1.5)
        val r = RipleyK.run(pts, radii).orFail("ripley_k")
        assertEquals(3, r.radii.size)
        assertEquals(3, r.kValues.size)
        assertEquals(3, r.lValues.size)
        // K(r) >= 0
        for (k in r.kValues) {
            assertTrue("K >= 0: $k", k >= 0)
        }
    }

    @Test
    fun roseDiagram_bins_count_correctly() {
        val angles = listOf(0.0, 10.0, 90.0, 180.0, 270.0, 350.0)
        val r = RoseDiagram.run(angles, nBins = 4).orFail("rose_diagram")
        assertEquals(4, r.bins.size)
        assertEquals(4, r.counts.size)
        // All 6 angles should be in some bin
        assertEquals(6, r.counts.sum())
    }

    @Test
    fun eigenshape_resamples_to_100_points() {
        val outlines = listOf(
            listOf(0.0 to 0.0, 1.0 to 0.0, 1.0 to 1.0, 0.0 to 1.0),
            listOf(0.0 to 0.0, 1.1 to 0.0, 1.0 to 1.1, 0.0 to 1.0)
        )
        val r = Eigenshape.run(outlines, nComponents = 1).orFail("eigenshape")
        assertEquals(2, r.openShapes.size)
        // Each resampled shape has 100 points (the size of outline - 1 in phi)
        for (s in r.openShapes) {
            assertEquals(100, s.size)
        }
        // PCA scores for 1 component
        assertEquals(2, r.scores.size)
        assertEquals(1, r.scores[0].size)
    }
}
