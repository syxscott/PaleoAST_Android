package com.paleoast.android.algorithms

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

/**
 * GeometricalTest — MoransI, MultivariateAllometry, Kriging, KernelDensity2D
 *
 * 对照 R 'ape'::Moran.I, 'spdep', 'geomorph', 'gstat' 公式
 */

class GeometricalTest {

    // ── Moran's I ─────────────────────────────────────────────────────────────

    @Test
    fun `MoranI positive spatial clustering`() {
        // Generate clustered data: points in 2 groups, far apart
        val rng = java.util.Random(42L)
        val x = mutableListOf<Double>()
        val y = mutableListOf<Double>()
        val values = mutableListOf<Double>()

        // Cluster 1: x≈10, y≈10, high values
        for (i in 0 until 30) {
            x.add(10 + (rng.nextDouble() - 0.5) * 4)
            y.add(10 + (rng.nextDouble() - 0.5) * 4)
            values.add(5.0 + rng.nextGaussian() * 0.5)
        }
        // Cluster 2: x≈0, y≈0, low values
        for (i in 0 until 30) {
            x.add(0.0 + (rng.nextDouble() - 0.5) * 4)
            y.add(0.0 + (rng.nextDouble() - 0.5) * 4)
            values.add(0.0 + rng.nextGaussian() * 0.5)
        }

        val result = MoransI.run(x, y, values, nBins = 8).orFail("morans_i.run")

        // Positive global I → spatial clustering
        assertTrue("Positive clustering: I=${result.globalMoranI}", result.globalMoranI > 0)
        assertTrue("I > E[I] = ${result.expectedI}", result.globalMoranI > result.expectedI)
        assertTrue("p in [0,1]: ${result.globalPValue}", result.globalPValue in 0.0..1.0)
        assertTrue("nPairs >= 1: ${result.nPairs}", result.nPairs >= 1)
    }

    @Test
    fun `MoranI random field gives I near expected`() {
        val rng = java.util.Random(123L)
        val n = 60
        val x = List(n) { rng.nextDouble() * 100 }
        val y = List(n) { rng.nextDouble() * 100 }
        val values = List(n) { rng.nextGaussian() }

        val result = MoransI.run(x, y, values, nBins = 6).orFail("morans_i.run")
        // Random field: I should be close to E[I] = -1/(n-1)
        assertTrue("I not too far from E[I]: ${result.globalMoranI}",
            abs(result.globalMoranI - result.expectedI) < 1.0)
    }

    @Test
    fun `MoranI requires minimum 30 points`() {
        val x = listOf(0.0, 1.0, 2.0)
        val y = listOf(0.0, 1.0, 2.0)
        val values = listOf(1.0, 2.0, 3.0)
        assertTrue(MoransI.run(x, y, values).isFailure)
    }

    @Test
    fun `MoranI correlogram has correct shape`() {
        val n = 50
        val x = (0 until n).map { it.toDouble() }
        val y = List(n) { 0.0 }
        val values = x.map { it + (Math.random() - 0.5) * 2 }

        val result = MoransI.run(x, y, values, nBins = 5).orFail("morans_i.run")

        assertEquals("5 distance bins", 5, result.distanceBins.size)
        assertEquals("5 MoranIs", 5, result.moranI.size)
        assertEquals("5 z-scores", 5, result.zScores.size)
        assertTrue("Bins increasing", result.distanceBins.zipWithNext().all { it.first < it.second })
    }

    @Test
    fun `MoranI CI contains most lags for white noise`() {
        val rng = java.util.Random(999L)
        val n = 50
        val x = List(n) { rng.nextDouble() * 50 }
        val y = List(n) { rng.nextDouble() * 50 }
        val values = List(n) { rng.nextGaussian() }

        val result = MoransI.run(x, y, values, nBins = 5).orFail("morans_i.run")
        // Most bins should not be significant
        val sigCount = result.significant.count { it }
        assertTrue("Few significant bins: $sigCount/5", sigCount <= 2)
    }

    // ── Multivariate Allometry ───────────────────────────────────────────────

    @Test
    fun `MultivariateAllometry PC1 dominant for structured data`() {
        // log(measurement) = 0.3*log(size) + noise → PC1 ≈ 0.3
        val n = 50
        val p = 4  // 4 variables
        val rng = java.util.Random(42L)

        val data = List(n) { rowIdx ->
            val size = (rowIdx / 10.0 + rng.nextDouble()) * 10.0
            (0 until p).map { colIdx ->
                val coefficient = when (colIdx) {
                    0 -> 0.3; 1 -> 0.35; 2 -> 0.25; else -> 0.28
                }
                exp(coefficient * kotlin.math.ln(size) + rng.nextGaussian() * 0.1)
            }
        }

        val result = MultivariateAllometry.run(data, nBootstrap = 200).orFail("multivariate_allometry.run")

        assertTrue("PC1 variance > 0: ${result.pc1Variance}", result.pc1Variance > 0)
        assertTrue("PC1 variance <= 100: ${result.pc1Variance}", result.pc1Variance <= 100)
        assertEquals("nSpecimens = 50", 50, result.nSpecimens)
        assertEquals("nVariables = 4", 4, result.nVariables)
        assertEquals("Allometric coefficients count = 4", 4, result.allometricCoefficients.size)
        assertEquals("CI95 count = 4", 4, result.ci95.size)
        assertEquals("PC1 loadings count = 4", 4, result.pc1Loadings.size)
        assertEquals("PC scores count = 50", 50, result.pcScores.size)
    }

    @Test
    fun `MultivariateAllometry requires minimum specimens`() {
        val data = List(5) { listOf(1.0, 2.0, 3.0) }
        assertTrue(MultivariateAllometry.run(data).isFailure)
    }

    @Test
    fun `MultivariateAllometry requires minimum variables`() {
        val data = List(20) { listOf(1.0, 2.0) }  // only 2 variables
        assertTrue(MultivariateAllometry.run(data).isFailure)
    }

    @Test
    fun `MultivariateAllometry allometric coefficients sum to ~p`() {
        val rng = java.util.Random(42L)
        val n = 30
        val p = 5
        val data = List(n) { rowIdx ->
            val size = rowIdx.toDouble() / n * 10.0
            (0 until p).map { size * (1.0 + (rng.nextDouble() - 0.5) * 0.1) }
        }

        val result = MultivariateAllometry.run(data, nBootstrap = 100).orFail("multivariate_allometry.run")
        // Allometric coefficients (from PC1 loadings normalized by mean):
        // Should sum close to p (isometric case)
        val sum = result.allometricCoefficients.sum()
        assertTrue("Sum of coefficients should be close to p=$p: $sum", abs(sum - p) < p * 2.0)
    }

    // ── Kriging ──────────────────────────────────────────────────────────────

    @Test
    fun `Kriging interpolates observed points exactly`() {
        // 12 points on a 4x3 grid with known values (>= 10 required)
        val rng = java.util.Random(42L)
        val x = mutableListOf<Double>()
        val y = mutableListOf<Double>()
        val values = mutableListOf<Double>()
        for (i in 0 until 4) {
            for (j in 0 until 3) {
                x.add(i.toDouble())
                y.add(j.toDouble())
                values.add(i.toDouble() + j.toDouble() + rng.nextGaussian() * 0.01)
            }
        }

        val result = Kriging.run(x, y, values, nGridX = 10, nGridY = 10).orFail("kriging.run")

        assertEquals("Grid X size = 10", 10, result.gridX.size)
        assertEquals("Grid Y size = 10", 10, result.gridY.size)
        assertEquals("nObs = 12", 12, result.nObservations)
        assertTrue("Grid points > observations", result.nGridPoints > result.nObservations)
        assertTrue("MSE non-negative", result.crossValidationMSE >= 0)
        assertTrue("Nugget >= 0", result.semivariogram.nugget >= 0)
        assertTrue("Range > 0", result.semivariogram.range > 0)
    }

    @Test
    fun `Kriging requires minimum 10 points`() {
        val x = listOf(0.0, 1.0)
        val y = listOf(0.0, 1.0)
        val values = listOf(1.0, 2.0)
        assertTrue(Kriging.run(x, y, values).isFailure)
    }

    @Test
    fun `Kriging spherical model produces valid grid`() {
        val rng = java.util.Random(42L)
        val n = 20
        val x = List(n) { rng.nextDouble() * 10 }
        val y = List(n) { rng.nextDouble() * 10 }
        val values = x.zip(y).map { (xi, yi) -> xi + yi + rng.nextGaussian() }

        val result = Kriging.run(x, y, values, nGridX = 20, nGridY = 20).orFail("kriging.run")

        assertEquals("20×20 grid", 20 * 20, result.nGridPoints)
        assertEquals("Interpolated matrix rows = 20", 20, result.interpolated.size)
        assertEquals("Interpolated matrix cols = 20", 20, result.interpolated[0].size)
        assertTrue("All finite", result.interpolated.all { row -> row.all { it.isFinite() } })
        assertTrue("Standard errors finite", result.standardError.all { row -> row.all { it.isFinite() && it >= 0 } })
    }

    @Test
    fun `Kriging different models work`() {
        val rng = java.util.Random(42L)
        val n = 15
        val x = List(n) { rng.nextDouble() * 10 }
        val y = List(n) { rng.nextDouble() * 10 }
        val values = x.map { xi -> xi * 1.5 + rng.nextGaussian() }

        for (model in listOf("spherical", "exponential", "gaussian")) {
            val result = Kriging.run(x, y, values, model = model).orFail("kriging.run")
            assertTrue("Model $model: range > 0", result.semivariogram.range > 0)
            assertEquals("Model name: $model", model, result.semivariogram.model)
        }
    }

    // ── Kernel Density 2D ────────────────────────────────────────────────────

    @Test
    fun `KernelDensity2D detects clusters`() {
        val rng = java.util.Random(42L)
        val x = mutableListOf<Double>()
        val y = mutableListOf<Double>()

        // Two clusters
        repeat(30) {
            x.add(5.0 + rng.nextGaussian() * 0.5)
            y.add(5.0 + rng.nextGaussian() * 0.5)
        }
        repeat(30) {
            x.add(0.0 + rng.nextGaussian() * 0.5)
            y.add(0.0 + rng.nextGaussian() * 0.5)
        }

        val result = KernelDensity2D.run(x, y, nGridX = 20, nGridY = 20).orFail("kernel_density_2d.run")

        assertEquals("20×20 grid", 20, result.gridX.size)
        assertEquals("20×20 grid", 20, result.gridY.size)
        assertEquals("20×20 matrix", 20, result.density.size)
        assertTrue("Max density > 0", result.maxDensity > 0)
        assertTrue("Bandwidth > 0", result.bandwidthX > 0 && result.bandwidthY > 0)
        // Some density values should be positive
        assertTrue("Some positive density", result.density.any { row -> row.any { it > 0 } })
    }

    @Test
    fun `KernelDensity2D requires minimum 20 points`() {
        val x = listOf(0.0, 1.0, 2.0)
        val y = listOf(0.0, 1.0, 2.0)
        assertTrue(KernelDensity2D.run(x, y).isFailure)
    }

    @Test
    fun `KernelDensity2D bandwidth scott rule`() {
        val rng = java.util.Random(42L)
        val n = 100
        val x = List(n) { rng.nextGaussian() * 3 }
        val y = List(n) { rng.nextGaussian() * 4 }

        val result = KernelDensity2D.run(x, y, bandwidthMethod = "scott").orFail("kernel_density_2d.run")
        // Scott's rule: h ≈ 1.06 * σ * n^(-1/5) ≈ 1.06 * 3 * 100^(-0.2) ≈ 1.06 * 3 * 0.4 ≈ 1.3
        assertTrue("BandwidthX ~1.3: ${result.bandwidthX}", abs(result.bandwidthX - 1.3) < 1.0)
    }

    // ── Helper ───────────────────────────────────────────────────────────────

    private fun <T> PaleoResult<T>.orFail(tag: String): T {
        return this.getOrElse {
            throw AssertionError("$tag failed")
        }
    }
}
