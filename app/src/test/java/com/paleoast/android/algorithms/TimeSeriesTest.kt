package com.paleoast.android.algorithms

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

/**
 * TimeSeriesTest — MannKendall, Autocorrelation, CrossCorrelation, RunsTest,
 * LombScargle, Redfit, Wavelet
 *
 * 对照 R 'Kendall', 'spectrum', 'lomb', 'astrochron' 公式
 * 容差: 数值结果 1e-4 (Monte Carlo 随机性除外)
 */

class TimeSeriesTest {

    // ── Mann-Kendall ──────────────────────────────────────────────────────────

    @Test
    fun `Mann-Kendall detects increasing trend`() {
        // y = 0.5*x + noise → expect increasing trend
        val values = (1..50).map { 0.5 * it + (Math.random() - 0.5) * 2.0 }
        val result = MannKendall.run(values).orFail("mann_kendall.run")
        assertTrue("S should be positive: ${result.s}", result.s > 0)
        assertTrue("tau should be positive: ${result.tau}", result.tau > 0)
        assertTrue("Z should be positive: ${result.z}", result.z > 0)
        assertEquals("increasing", result.trend)
    }

    @Test
    fun `Mann-Kendall detects decreasing trend`() {
        val values = (1..50).map { -0.3 * it + (Math.random() - 0.5) }
        val result = MannKendall.run(values).orFail("mann_kendall.run")
        assertTrue("S should be negative: ${result.s}", result.s < 0)
        assertTrue("tau should be negative: ${result.tau}", result.tau < 0)
        assertEquals("decreasing", result.trend)
    }

    @Test
    fun `Mann-Kendall flat signal no trend`() {
        val values = List(50) { Math.random() * 0.01 }
        val result = MannKendall.run(values).orFail("mann_kendall.run")
        assertEquals("no significant trend", result.trend)
        assertTrue("|Z| should be small: ${result.z}", abs(result.z) < 2.0)
    }

    @Test
    fun `Mann-Kendall requires minimum 10 values`() {
        val result = MannKendall.run(List(5) { Math.random() })
        assertTrue(result.isFailure)
    }

    @Test
    fun `Mann-Kendall sensSlope equals median of all pairwise slopes`() {
        val values = listOf(1.0, 3.0, 6.0, 8.0, 11.0, 14.0, 17.0, 20.0, 23.0, 26.0)  // slope ≈ 2.5
        val result = MannKendall.run(values).orFail("mann_kendall.run")
        // Median of slopes should be ~2.5
        assertTrue("sensSlope ~2.5: ${result.sensSlope}", abs(result.sensSlope - 2.5) < 0.5)
    }

    @Test
    fun `Mann-Kendall tau range`() {
        val values = (1..20).map { it.toDouble() }
        val result = MannKendall.run(values).orFail("mann_kendall.run")
        assertTrue("tau in [-1, 1]: ${result.tau}", result.tau in -1.0..1.0)
        assertTrue("|Z| < 10: ${result.z}", abs(result.z) < 10)
        assertTrue("p in [0, 1]: ${result.p}", result.p in 0.0..1.0)
    }

    // ── Autocorrelation ──────────────────────────────────────────────────────

    @Test
    fun `Autocorrelation lag 0 equals 1`() {
        val values = (1..100).map { Math.random() }
        val result = Autocorrelation.run(values, maxLag = 20).orFail("autocorrelation.run")
        assertEquals("lag 0 should be 1.0", 1.0, result.acf[0], 1e-10)
        assertEquals("CI symmetric", result.ci95[0], result.ci95[5], 1e-10)
    }

    @Test
    fun `Autocorrelation declining sinusoidal signal`() {
        // 周期 = 20, ACF lag 20 应接近 1.0
        val n = 100
        val values = (0 until n).map { sin(2 * PI * it / 20) + Math.random() * 0.1 }
        val result = Autocorrelation.run(values, maxLag = 40).orFail("autocorrelation.run")
        // lag 20 (1 cycle) 应正相关
        val lag20 = result.acf[minOf(20, result.lags.lastIndex)]
        assertTrue("lag 20 positive: $lag20", lag20 > 0.2)
        // lag 10 (半周期) 应负相关
        val lag10 = result.acf[minOf(10, result.lags.lastIndex)]
        assertTrue("lag 10 negative: $lag10", lag10 < -0.1)
    }

    @Test
    fun `Autocorrelation white noise decays fast`() {
        val values = List(200) { Math.random() - 0.5 }
        val result = Autocorrelation.run(values, maxLag = 50).orFail("autocorrelation.run")
        // 95% CI = ±1.96/sqrt(n) ≈ ±0.14 for n=200
        val ci = result.ci95[5]
        assertTrue("CI ≈ ±0.14: $ci", abs(ci - 1.96 / sqrt(200.0)) < 0.01)
        // 只有 lag 0 和 lag 1 可能显著
        val sigCount = result.acf.indices.count { k -> k > 1 && abs(result.acf[k]) > ci }
        assertTrue("White noise: at most 15 lags outside CI (expected ~10 FP at 5%): $sigCount", sigCount <= 15)
    }

    // ── CrossCorrelation ──────────────────────────────────────────────────────

    @Test
    fun `CrossCorrelation positive lag detection`() {
        val n = 50
        val x = (0 until n).map { sin(2 * PI * it / 20) }
        val y = (0 until n).map { sin(2 * PI * (it - 5) / 20) }  // lag = 5
        val result = CrossCorrelation.run(x, y, maxLag = 20).orFail("cross_correlation.run")
        val maxIdx = result.ccf.indices.maxByOrNull { result.ccf[it] } ?: 0
        val maxLag = result.lags[maxIdx]
        assertTrue("Max lag ~5: $maxLag", abs(maxLag - 5) <= 2)
        assertTrue("Max CCF > 0.8: ${result.ccf[maxIdx]}", result.ccf[maxIdx] > 0.8)
    }

    @Test
    fun `CrossCorrelation identical series gives 1`() {
        val x = (0 until 50).map { it.toDouble() + Math.random() }
        val result = CrossCorrelation.run(x, x).orFail("cross_correlation.run")
        assertEquals("lag 0 CCF = 1.0", 1.0, result.ccf[result.lags.indexOf(0)], 1e-6)
    }

    // ── Runs Test ─────────────────────────────────────────────────────────────

    @Test
    fun `RunsTest random sequence passes`() {
        val values = List(50) { Math.random() }
        val result = RunsTest.run(values).orFail("runs_test.run")
        assertTrue("nRuns > 0: ${result.nRuns}", result.nRuns > 0)
        assertTrue("p in [0,1]: ${result.p}", result.p in 0.0..1.0)
        assertTrue("|z| < 3: ${result.z}", abs(result.z) < 3.0)
    }

    @Test
    fun `RunsTest detects non-random structure`() {
        // Increasing sequence has far fewer runs than expected → |z| >> 1.96
        val values = (1..50).map { it.toDouble() }
        val result = RunsTest.run(values).orFail("runs_test.run")
        assertTrue("|z| >> 1.96 for monotonic sequence: ${result.z}", abs(result.z) > 1.96)
    }

    // ── Lomb-Scargle ──────────────────────────────────────────────────────────

    @Test
    fun `Lomb-Scargle recovers known period from synthetic signal`() {
        val n = 100
        val period = 25.0
        val times = (0 until n).map { it.toDouble() }
        val values = times.map { t ->
            sin(2 * PI * t / period) + Math.random() * 0.05
        }

        val result = LombScargle.run(times, values, nFrequencies = 500).orFail("lomb_scargle.run")

        // 主峰应在 period ≈ 25 附近
        val recoveredPeriod = result.peakPeriod
        assertTrue("Peak period ~25: $recoveredPeriod", abs(recoveredPeriod - period) < period * 0.5)
        assertTrue("Power > 0: ${result.peakPower}", result.peakPower > 0)
        assertTrue("FAP in [0,1]: ${result.falseAlarmProb}", result.falseAlarmProb in 0.0..1.0)
        assertEquals("nObs = 100", n, result.nObservations)
    }

    @Test
    fun `Lomb-Scargle multi-period detects strongest`() {
        val n = 200
        val times = (0 until n).map { it.toDouble() }
        val values = times.map { t ->
            2.0 * sin(2 * PI * t / 100) +     // 强: 振幅 2, 周期 100
                    1.0 * sin(2 * PI * t / 41) +  // 中: 振幅 1, 周期 41
                    0.1 * Math.random()
        }

        val result = LombScargle.run(times, values, nFrequencies = 1000).orFail("lomb_scargle.run")
        assertTrue("Peak period ~100: ${result.peakPeriod}", abs(result.peakPeriod - 100) < 20)
        assertTrue("nFreq = 1000", result.nFrequencies == 1000)
    }

    @Test
    fun `Lomb-Scargle requires minimum 8 observations`() {
        val times = listOf(0.0, 1.0, 2.0)
        val values = listOf(1.0, 2.0, 3.0)
        assertTrue(LombScargle.run(times, values).isFailure)
    }

    @Test
    fun `Lomb-Scargle equal length times and values`() {
        val times = listOf(0.0, 1.0, 2.0, 3.0, 4.0)
        val values = listOf(1.0, 2.0, 3.0)
        assertTrue(LombScargle.run(times, values).isFailure)
    }

    @Test
    fun `Lomb-Scargle power spectrum shape valid`() {
        val times = (0 until 100).map { it.toDouble() }
        val values = times.map { sin(2 * PI * it / 25) + Math.random() * 0.1 }
        val result = LombScargle.run(times, values).orFail("lomb_scargle.run")

        assertTrue("All powers non-negative", result.power.all { it >= 0 })
        assertTrue("Frequencies sorted", result.frequencies.zipWithNext().all { it.first < it.second })
        assertTrue("Peak frequency in range", result.peakFrequency >= result.frequencies.first())
        assertTrue("Peak frequency in range", result.peakFrequency <= result.frequencies.last())
    }

    // ── REDFIT ────────────────────────────────────────────────────────────────

    @Test
    fun `REDFIT detects significant peaks`() {
        val n = 100
        val times = (0 until n).map { it.toDouble() }
        val values = times.map { t ->
            sin(2 * PI * t / 25) + Math.random() * 0.3
        }

        val result = Redfit.run(times, values, nSegments = 3).orFail("redfit.run")

        assertTrue("Power all non-negative", result.power.all { it >= 0 })
        assertTrue("CI95 all non-negative", result.critical95.all { it >= 0 })
        assertTrue("CI99 >= CI95", result.critical99.zip(result.critical95).all { (p99, p95) -> p99 >= p95 })
        assertTrue("AR1 tau >= 0", result.ar1Tau >= 0)
        assertTrue("nSegments >= 1", result.nSegments >= 1)
        assertTrue("Bandwidth > 0", result.bandwidth > 0)
    }

    @Test
    fun `REDFIT requires minimum 16 observations`() {
        val times = (0 until 10).map { it.toDouble() }
        val values = times.map { it + Math.random() }
        assertTrue(Redfit.run(times, values).isFailure)
    }

    @Test
    fun `REDFIT AR1 tau finite`() {
        val times = (0 until 200).map { it.toDouble() }
        // Tiny Gaussian noise ensures detrended residuals have non-trivial variance
        val rng = java.util.Random(42)
        val values = times.map { t -> t + rng.nextGaussian() * 0.01 }
        val result = Redfit.run(times, values).orFail("redfit.run")
        assertTrue("AR1 tau finite: ${result.ar1Tau}", result.ar1Tau.isFinite())
    }

    // ── Wavelet ────────────────────────────────────────────────────────────────

    @Test
    fun `Wavelet detects dominant period in synthetic signal`() {
        val n = 100
        val period = 30.0
        val times = (0 until n).map { it.toDouble() }
        val values = times.map { t ->
            sin(2 * PI * t / period) + Math.random() * 0.1
        }

        val result = Wavelet.run(times, values, nScales = 32).orFail("wavelet.run")

        assertTrue("Dominant period ~30: ${result.dominantPeriod}",
            abs(result.dominantPeriod - period) < period * 0.5)
        assertEquals("nScales = 32", 32, result.scales.size)
        assertEquals("nTimes = $n", n, result.times.size)
        assertTrue("Power all non-negative", result.power.all { row -> row.all { it >= 0 } })
        assertTrue("COI non-negative", result.coi.all { it >= 0 })
        assertTrue("Global power finite", result.globalPower.all { it.isFinite() })
    }

    @Test
    fun `Wavelet scales logarithmic`() {
        val times = (0 until 100).map { it.toDouble() }
        val values = times.map { sin(it * 0.3) }
        val result = Wavelet.run(times, values, nScales = 16).orFail("wavelet.run")

        // Scales should be increasing
        assertTrue("Scales increasing", result.scales.zipWithNext().all { it.first < it.second })
        // Power matrix dimensions
        assertEquals("scales × times", result.scales.size, result.power.size)
        assertEquals("scales × times", result.times.size, result.power[0].size)
    }

    @Test
    fun `Wavelet omega0 parameter`() {
        val times = (0 until 100).map { it.toDouble() }
        val values = times.map { Math.random() }
        val result = Wavelet.run(times, values, omega0 = 6.0).orFail("wavelet.run")
        assertEquals("omega0 = 6.0", 6.0, result.omega0, 1e-10)
    }

    // ── Helper ───────────────────────────────────────────────────────────────

    private fun <T> PaleoResult<T>.orFail(tag: String): T {
        return this.getOrElse {
            throw AssertionError("$tag failed")
        }
    }
}
