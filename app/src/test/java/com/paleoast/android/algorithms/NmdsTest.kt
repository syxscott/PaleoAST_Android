package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/**
 * NmdsTest — Non-metric Multidimensional Scaling
 *
 * 简化 SMACOF (无单调回归), 数值与 scipy 不可直接比较,
 * 只验证基本不变量: 坐标形状, stress 收敛, 距离矩阵性质
 */
class NmdsTest {

    private val dm = listOf(
        listOf(0.0, 1.0, 2.0, 3.0, 4.0),
        listOf(1.0, 0.0, 1.5, 2.5, 3.5),
        listOf(2.0, 1.5, 0.0, 1.0, 2.0),
        listOf(3.0, 2.5, 1.0, 0.0, 1.0),
        listOf(4.0, 3.5, 2.0, 1.0, 0.0)
    )

    @Test
    fun output_shapes() {
        val r = Nmds.run(dm, nDimensions = 2, maxIterations = 100).orFail("nmds")
        assertEquals(5, r.coordinates.size)
        for (c in r.coordinates) {
            assertEquals(2, c.size)
        }
    }

    @Test
    fun stress_is_finite_and_non_negative() {
        val r = Nmds.run(dm, nDimensions = 2, maxIterations = 100).orFail("nmds")
        assertTrue("stress >= 0: ${r.stress}", r.stress >= 0.0)
        assertTrue("stress finite: ${r.stress}", r.stress.isFinite())
    }

    @Test
    fun stress_history_monotonic_decreasing_or_stable() {
        val r = Nmds.run(dm, nDimensions = 2, maxIterations = 50).orFail("nmds")
        for (i in 1 until r.stressHistory.size) {
            // Each step should not increase stress dramatically
            // (some oscillation allowed but typically decreasing)
            assertTrue("stress not explode: ${r.stressHistory[i]} vs ${r.stressHistory[i-1]}",
                r.stressHistory[i] <= r.stressHistory[i-1] * 1.1 + 1e-6)
        }
    }

    @Test
    fun stress_formula_default_is_raw_stress() {
        val r = Nmds.run(dm, nDimensions = 2).orFail("nmds")
        assertEquals("raw_stress", r.stressFormula)
    }

    @Test
    fun stress_formula_stress1_works() {
        val r = Nmds.run(dm, nDimensions = 2, stressFormula = "stress_1").orFail("nmds")
        assertEquals("stress_1", r.stressFormula)
        assertTrue(r.stress.isFinite())
    }

    @Test
    fun n_restarts_propagated() {
        val r = Nmds.run(dm, nDimensions = 2, nRestarts = 5, seed = 42L).orFail("nmds")
        assertEquals(5, r.nRestarts)
    }

    @Test
    fun determinism_same_seed() {
        val r1 = Nmds.run(dm, nDimensions = 2, maxIterations = 50, seed = 42L).orFail("nmds")
        val r2 = Nmds.run(dm, nDimensions = 2, maxIterations = 50, seed = 42L).orFail("nmds")
        assertEquals(r1.stress, r2.stress, 1e-9)
    }

    @Test
    fun different_seeds_different_but_close() {
        val r1 = Nmds.run(dm, nDimensions = 2, maxIterations = 50, seed = 42L).orFail("nmds")
        val r2 = Nmds.run(dm, nDimensions = 2, maxIterations = 50, seed = 7L).orFail("nmds")
        // Both should produce reasonable stress (under 0.5 for nice matrix)
        assertTrue("r1 stress ok: ${r1.stress}", r1.stress < 0.5)
        assertTrue("r2 stress ok: ${r2.stress}", r2.stress < 0.5)
    }

    @Test
    fun empty_distance_matrix_returns_failure() {
        // v1.4.0+: 返回 PaleoResult.Failure 而不是 throw IllegalArgumentException
        val r = Nmds.run(emptyList())
        assertTrue("should be Failure: $r", r.isFailure)
        assertTrue("algorithm name: ${r.errorOrNull()?.algorithm}", r.errorOrNull()?.algorithm == "nmds")
    }

    @Test
    fun toMap_includes_expected_keys() {
        val r = Nmds.run(dm, nDimensions = 2, maxIterations = 10).orFail("nmds")
        val m = r.toMap()
        assertEquals(true, m["ok"])
        assertNotNull(m["coordinates"])
        assertNotNull(m["stress"])
        assertNotNull(m["converged"])
    }
}
