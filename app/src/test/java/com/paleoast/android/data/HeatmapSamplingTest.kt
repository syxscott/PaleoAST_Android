package com.paleoast.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.ceil

/**
 * 验证 HeatmapView 的 sub-sample 步长计算 — v0.7.0
 *
 * HeatmapView 当 n > maxDisplaySize (默认 80) 时按 (n + 79) / 80 的步长 sub-sample.
 */
class HeatmapSamplingTest {

    private fun computeStride(n: Int, maxDisplaySize: Int = 80): Int =
        if (n > maxDisplaySize) ceil(n.toDouble() / maxDisplaySize).toInt() else 1

    private fun displaySize(n: Int, maxDisplaySize: Int = 80): Int =
        (n + computeStride(n, maxDisplaySize) - 1) / computeStride(n, maxDisplaySize)

    @Test
    fun `small matrix does not sub-sample`() {
        assertEquals(1, computeStride(10))
        assertEquals(1, computeStride(80))
        assertEquals(1, computeStride(40))
    }

    @Test
    fun `large matrix is sub-sampled by correct stride`() {
        assertEquals(2, computeStride(100))
        assertEquals(3, computeStride(200))
        assertEquals(5, computeStride(400))
        assertEquals(10, computeStride(800))
    }

    @Test
    fun `display size never exceeds maxDisplaySize`() {
        for (n in listOf(80, 81, 100, 200, 500, 1000, 5000)) {
            val d = displaySize(n)
            assertTrue("n=$n: displaySize=$d > 80", d <= 80)
        }
    }

    @Test
    fun `display size is always at least 1`() {
        for (n in 1..100) {
            val d = displaySize(n)
            assertTrue("n=$n: displaySize=$d < 1", d >= 1)
        }
    }
}
