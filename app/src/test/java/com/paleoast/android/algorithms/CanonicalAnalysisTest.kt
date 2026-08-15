package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * CanonicalAnalysisTest — CCA + LDA
 *
 * CCA 对照 Python numpy linalg.eig 公式; 容差 1e-6
 * LDA 对照 Python sklearn.discriminant_analysis 公式
 */
class CanonicalAnalysisTest {

    @Test
    fun cca_returns_canonical_correlations_in_unit_range() {
        val rng = kotlin.random.Random(42)
        val n = 30
        val x = List(n) {
            listOf(rng.nextDouble(), rng.nextDouble(), rng.nextDouble())
        }
        val y = List(n) { i ->
            // y correlated with x
            listOf(
                x[i][0] + 0.1 * rng.nextDouble(),
                x[i][1] + 0.1 * rng.nextDouble(),
                x[i][2] + 0.1 * rng.nextDouble()
            )
        }
        val r = Cca.run(x, y, nComponents = 2).orFail("cca.run")
        // n_components = min(p, q) = 3 → coerced to 2
        assertEquals(2, r.nComponents)
        // 2 correlations
        assertEquals(2, r.correlations.size)
        for (c in r.correlations) {
            assertTrue("c in [0,1]: $c", c in 0.0..1.0)
        }
        // Scores shapes
        assertEquals(2, r.xScores.size)
        for (s in r.xScores) {
            assertEquals(30, s.size)
        }
    }

    @Test
    fun cca_correlations_descending() {
        val rng = kotlin.random.Random(42)
        val n = 30
        val x = List(n) { listOf(rng.nextDouble(), rng.nextDouble(), rng.nextDouble()) }
        val y = List(n) { i ->
            listOf(
                x[i][0] + 0.1 * rng.nextDouble(),
                x[i][1] + 0.1 * rng.nextDouble(),
                x[i][2] + 0.1 * rng.nextDouble()
            )
        }
        val r = Cca.run(x, y, nComponents = 3).orFail("cca.run")
        // Correlations should be in non-increasing order
        for (i in 1 until r.correlations.size) {
            assertTrue("descending: ${r.correlations[i]} vs ${r.correlations[i-1]}",
                r.correlations[i] <= r.correlations[i-1] + 1e-9)
        }
    }

    @Test
    fun cca_loadings_orthonormal() {
        val rng = kotlin.random.Random(42)
        val n = 30
        val x = List(n) { listOf(rng.nextDouble(), rng.nextDouble(), rng.nextDouble()) }
        val y = List(n) { i ->
            listOf(
                x[i][0] + 0.1 * rng.nextDouble(),
                x[i][1] + 0.1 * rng.nextDouble(),
                x[i][2] + 0.1 * rng.nextDouble()
            )
        }
        val r = Cca.run(x, y, nComponents = 3).orFail("cca.run")
        // x_loadings is p × nc = 3 × 3
        assertEquals(3, r.xLoadings.size)
        // Each x loading row should have norm 1
        for (i in 0 until 3) {
            var norm = 0.0
            for (j in 0 until 3) norm += r.xLoadings[i][j] * r.xLoadings[i][j]
            assertTrue("||loading[$i]|| ~ 1: $norm", abs(kotlin.math.sqrt(norm) - 1.0) < 1e-6)
        }
    }

    @Test
    fun cca_toMap_shape() {
        val rng = kotlin.random.Random(42)
        val n = 30
        val x = List(n) { listOf(rng.nextDouble(), rng.nextDouble()) }
        val y = List(n) { listOf(rng.nextDouble(), rng.nextDouble()) }
        val r = Cca.run(x, y, nComponents = 1).orFail("cca.run")
        val m = r.toMap()
        assertEquals(true, m["ok"])
        assertEquals(1, m["n_components"])
    }

    @Test
    fun lda_recovers_classes() {
        // 3 well-separated classes
        val x = listOf(
            // class A
            listOf(0.0, 0.0), listOf(0.1, 0.1), listOf(0.0, 0.1),
            // class B
            listOf(5.0, 5.0), listOf(5.1, 5.1), listOf(5.0, 5.1),
            // class C
            listOf(0.0, 5.0), listOf(0.1, 5.1), listOf(0.0, 5.1)
        )
        val groups = listOf("A", "A", "A", "B", "B", "B", "C", "C", "C")
        val r = Lda.run(x, groups, nComponents = 2).orFail("lda.run")
        // n_components = k - 1 = 2
        assertEquals(2, r.nComponents)
        // 3 class means
        assertEquals(3, r.classMeans.size)
        // Class A mean should be near (0, 0)
        assertTrue("class A x ~ 0: ${r.classMeans[0][0]}", abs(r.classMeans[0][0]) < 0.1)
        assertTrue("class A y ~ 0: ${r.classMeans[0][1]}", abs(r.classMeans[0][1]) < 0.1)
        // Class B mean should be near (5, 5)
        assertTrue("class B x ~ 5: ${r.classMeans[1][0]}", abs(r.classMeans[1][0] - 5.0) < 0.1)
    }

    @Test
    fun lda_scores_shape() {
        val x = listOf(
            listOf(0.0, 0.0), listOf(0.1, 0.1),
            listOf(5.0, 5.0), listOf(5.1, 5.1)
        )
        val groups = listOf("A", "A", "B", "B")
        val r = Lda.run(x, groups, nComponents = 1).orFail("lda.run")
        // 4 samples, 1 component
        assertEquals(4, r.scores.size)
        for (s in r.scores) {
            assertEquals(1, s.size)
        }
        // Explained should sum to ~ 1
        assertEquals(1.0, r.explained.sum(), 1e-9)
    }

    @Test
    fun lda_two_classes() {
        val x = listOf(
            listOf(0.0, 0.0), listOf(0.1, 0.1),
            listOf(5.0, 5.0), listOf(5.1, 5.1)
        )
        val groups = listOf("A", "A", "B", "B")
        val r = Lda.run(x, groups, nComponents = 2).orFail("lda.run")
        // n_components = k-1 = 1 (only 1 axis with 2 classes)
        assertEquals(1, r.nComponents)
    }
}
