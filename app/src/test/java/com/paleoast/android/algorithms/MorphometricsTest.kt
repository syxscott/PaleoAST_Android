package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * MorphometricsTest — 2D GPA + 2D TPS
 *
 * 验证基本不变量
 */
class MorphometricsTest {

    @Test
    fun gpa2D_shape_and_norm() {
        val data = listOf(
            listOf(0.0, 0.0, 1.0, 0.0, 1.0, 1.0, 0.0, 1.0),
            listOf(0.5, 0.5, 1.5, 0.5, 1.5, 1.5, 0.5, 1.5)
        )
        val r = Gpa2D.run(data).orFail("gpa2d.run")
        assertEquals(2, r.alignedShapes.size)
        // 2*k = 8 coords
        for (s in r.alignedShapes) {
            assertEquals(8, s.size)
        }
        // Sizes should be non-zero
        for (s in r.centroidSizes) {
            assertTrue("size > 0: $s", s > 0)
        }
    }

    @Test
    fun gpa2D_invalid_dim_returns_failure() {
        // v1.4.0+: 返回 PaleoResult.Failure 而不是 throw IllegalArgumentException
        val r = Gpa2D.run(listOf(listOf(1.0, 2.0, 3.0)))
        assertTrue("should be Failure: $r", r.isFailure)
        assertTrue("algorithm=gpa2d.run: ${r.errorOrNull()?.algorithm}", r.errorOrNull()?.algorithm == "gpa2d.run")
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
        // Identity warp → predicted at source = target
        for (i in 0 until 4) {
            assertEquals(target[i][0], r.predictedTarget[i][0], 1e-6)
            assertEquals(target[i][1], r.predictedTarget[i][1], 1e-6)
        }
        // bend energy ~ 0 for identity
        assertTrue("bend ~ 0: ${r.bendEnergy}", abs(r.bendEnergy) < 1e-6)
    }

    @Test
    fun tps2D_too_few_returns_empty() {
        val r = Tps2D.fit(
            sourceX = listOf(listOf(0.0, 0.0), listOf(1.0, 0.0)),
            targetY = listOf(listOf(0.0, 0.0), listOf(1.0, 0.0)),
            queryPoints = listOf(listOf(0.5, 0.5))
        ).orFail("tps2d.fit")
        // n < 3 → empty prediction
        assertEquals(0.0, r.bendEnergy, 0.0)
    }

    @Test
    fun tps2D_handles_simple_deformation() {
        val source = listOf(
            listOf(0.0, 0.0),
            listOf(1.0, 0.0),
            listOf(1.0, 1.0),
            listOf(0.0, 1.0)
        )
        // Translate target up by 0.1
        val target = source.map { listOf(it[0], it[1] + 0.1) }
        val r = Tps2D.fit(source, target, listOf(listOf(0.5, 0.5))).orFail("tps2d.fit")
        // Predicted at center should be ~ (0.5, 0.6)
        assertTrue("x close to 0.5: ${r.predictedTarget[0][0]}", abs(r.predictedTarget[0][0] - 0.5) < 0.1)
        assertTrue("y close to 0.6: ${r.predictedTarget[0][1]}", abs(r.predictedTarget[0][1] - 0.6) < 0.1)
    }
}
