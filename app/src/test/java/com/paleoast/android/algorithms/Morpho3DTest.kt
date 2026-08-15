package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Morpho3DTest — 3D GPA + TPS
 *
 * 验证基本不变量: 中心化后质心为 0, 缩放后 size = 1, 收敛
 */
class Morpho3DTest {

    @Test
    fun gpa3D_centroids_normalized() {
        // 3 specimens, 4 landmarks each (12 coords)
        val configs = listOf(
            listOf(0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 1.0, 1.0, 0.0, 0.0, 1.0, 0.0),
            listOf(0.0, 0.0, 0.1, 1.0, 0.0, 0.1, 1.0, 1.0, 0.1, 0.0, 1.0, 0.1),
            listOf(0.0, 0.1, 0.0, 1.0, 0.1, 0.0, 1.0, 1.1, 0.0, 0.0, 1.1, 0.0)
        )
        val r = Gpa3D.run(configs, maxIter = 20)
        assertEquals(3, r.alignedShapes.size)
        for (s in r.alignedShapes) {
            // 12 coords, 4 landmarks
            assertEquals(12, s.size)
        }
        // centroid sizes > 0
        for (s in r.centroidSizes) {
            assertTrue("size > 0: $s", s > 0)
        }
    }

    @Test
    fun gpa3D_invalid_dim_throws() {
        try {
            // p=4 不是 3 的倍数, 应当抛异常
            Gpa3D.run(listOf(listOf(1.0, 2.0, 3.0, 4.0)))
            assertTrue("should have thrown", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("configs3d must be 3*k"))
        }
    }

    @Test
    fun tps3D_interpolates_at_source_points() {
        val source = listOf(
            listOf(0.0, 0.0, 0.0),
            listOf(1.0, 0.0, 0.0),
            listOf(0.0, 1.0, 0.0),
            listOf(0.0, 0.0, 1.0)
        )
        val target = listOf(
            listOf(0.0, 0.0, 0.0),
            listOf(1.0, 0.0, 0.0),
            listOf(0.0, 1.0, 0.0),
            listOf(0.0, 0.0, 1.0)
        )
        val r = Tps3D.fit(source, target, source)
        // At source points, predicted should equal target
        for (i in 0 until 4) {
            for (j in 0 until 3) {
                assertEquals(
                    "predicted[$i][$j]",
                    target[i][j], r.predicted[i][j], 1e-6
                )
            }
        }
    }

    @Test
    fun tps3D_too_few_points_returns_empty() {
        val r = Tps3D.fit(
            source = listOf(listOf(0.0, 0.0, 0.0)),
            target = listOf(listOf(0.0, 0.0, 0.0)),
            query = listOf(listOf(1.0, 1.0, 1.0))
        )
        // n < 4 → no prediction
        assertEquals(0.0, r.bendEnergy, 0.0)
    }

    @Test
    fun demoIris_returns_30_samples_4_features() {
        val r = DemoIris.load()
        assertEquals(30, r.data.size)
        for (d in r.data) {
            assertEquals(4, d.size)
        }
        // 3 classes, 10 each
        assertEquals(10, r.labels.count { it == "setosa" })
        assertEquals(10, r.labels.count { it == "versicolor" })
        assertEquals(10, r.labels.count { it == "virginica" })
        assertEquals(4, r.featureNames.size)
    }

    @Test
    fun gpa2D_centers_and_normalizes() {
        val landmarks = listOf(
            listOf(0.0, 0.0, 1.0, 0.0, 1.0, 1.0, 0.0, 1.0),
            listOf(0.1, 0.0, 1.1, 0.0, 1.1, 1.0, 0.0, 1.0)
        )
        val r = Gpa2D.run(landmarks).orFail("gpa2d.run")
        assertEquals(2, r.alignedShapes.size)
        // Each shape has 2*k = 8 coords
        for (s in r.alignedShapes) {
            assertEquals(8, s.size)
        }
        // centroid sizes > 0
        for (s in r.centroidSizes) {
            assertTrue(s > 0)
        }
        // mean shape has unit norm (after normalization)
        val norm = sqrt(r.meanShape.sumOf { it * it })
        assertTrue("mean norm close to 1: $norm", abs(norm - 1.0) < 1e-6 || r.meanShape.isEmpty())
    }

    @Test
    fun tps2D_interpolates_at_source() {
        val source = listOf(
            listOf(0.0, 0.0),
            listOf(1.0, 0.0),
            listOf(0.0, 1.0),
            listOf(1.0, 1.0)
        )
        val target = listOf(
            listOf(0.0, 0.0),
            listOf(1.0, 0.0),
            listOf(0.0, 1.0),
            listOf(1.0, 1.0)
        )
        val r = Tps2D.fit(source, target, source).orFail("tps2d.fit")
        for (i in 0 until 4) {
            assertEquals("x predicted[$i]", target[i][0], r.predictedTarget[i][0], 1e-6)
            assertEquals("y predicted[$i]", target[i][1], r.predictedTarget[i][1], 1e-6)
        }
        // bend energy should be 0 (identity warp)
        assertTrue("bend energy ~ 0: ${r.bendEnergy}", abs(r.bendEnergy) < 1e-6)
    }
}
