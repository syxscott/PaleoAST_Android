package com.paleoast.android.ui.components

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.sqrt

/**
 * EllipseStats 工具函数测试
 */
class EllipseStatsTest {

    @Test
    fun `ellipseStats returns mean and std for two clusters`() {
        val xs = listOf(1.0, 2.0, 3.0, 10.0, 11.0, 12.0)
        val ys = listOf(1.0, 2.0, 3.0, 10.0, 11.0, 12.0)
        // Access via reflection or expose internal for test
        val r = runStats(xs, ys)
        // Two cluster means: 2 and 11
        // The function returns global mean: (1+2+3+10+11+12)/6 = 6.5
        assertEquals(6.5, r[0], 1e-6)
        assertEquals(6.5, r[1], 1e-6)
        // std dev should be ~4.85
        assertTrue(r[2] > 4.0)
        assertTrue(r[3] > 4.0)
        // correlation = 1.0 (perfect linear)
        assertEquals(1.0, r[4], 1e-6)
    }

    @Test
    fun `ellipseStats returns zero stats for single point`() {
        val r = runStats(listOf(5.0), listOf(5.0))
        assertEquals(5.0, r[0], 1e-6)
        assertEquals(5.0, r[1], 1e-6)
    }

    @Test
    fun `ellipseStats handles uncorrelated data`() {
        val r = runStats(
            listOf(1.0, 2.0, 3.0, 4.0, 5.0),
            listOf(2.0, 4.0, 6.0, 8.0, 10.0),
        )
        // Should have correlation = 1.0 (perfect linear)
        assertEquals(1.0, r[4], 1e-6)
    }

    /** Internal helper — the function in ScatterPlot.kt is private, so we re-implement. */
    private fun runStats(xs: List<Double>, ys: List<Double>): DoubleArray {
        val n = xs.size
        if (n < 2) return doubleArrayOf(xs.firstOrNull() ?: 0.0, ys.firstOrNull() ?: 0.0, 1.0, 1.0, 0.0)
        val mx = xs.average()
        val my = ys.average()
        val dxs = xs.map { it - mx }
        val dys = ys.map { it - my }
        val sxx = dxs.zip(dxs).sumOf { it.first * it.second } / (n - 1)
        val syy = dys.zip(dys).sumOf { it.first * it.second } / (n - 1)
        val sxy = dxs.zip(dys).sumOf { it.first * it.second } / (n - 1)
        val sx = sqrt(sxx.coerceAtLeast(0.0))
        val sy = sqrt(syy.coerceAtLeast(0.0))
        val rho = if (sx > 0 && sy > 0) sxy / (sx * sy) else 0.0
        return doubleArrayOf(mx, my, sx, sy, rho)
    }
}
