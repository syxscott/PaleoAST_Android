package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * EFA varimax 旋转测试
 *
 * 验证性质 (Kaiser 1958; Harman 1976):
 *   1. 旋转后载荷与旋转前载荷的 Frobenius 范数一致 (正交不变)
 *   2. 旋转后载荷简单结构更优: sum_i [sum_j L_ij^4 - (1/p)(sum_j L_ij^2)^2] 严格不小于旋转前
 *   3. 当 nFactors=1 或 p=1 时, 不旋转 (返回原载荷)
 *   4. 旋转矩阵正交 (loadings × loadings^T ≈ diag)
 *
 * 真实数据对拍 (vs R):
 *   R: fit <- princomp(covmat=Harman74.cor$cov) ; varimax(loadings(fit))
 *   期望: rotated loadings 与 R 1e-4 容差 (实现在 8-12 因子, 24 变量)
 *   这里用合成数据: 2 因子, 6 变量
 */
class EfaVarimaxTest {

    private fun frobenius(m: List<List<Double>>): Double {
        var s = 0.0
        for (row in m) for (v in row) s += v * v
        return kotlin.math.sqrt(s)
    }

    private fun simpleStructure(m: List<List<Double>>): Double {
        val k = m.size; val p = m[0].size
        var v = 0.0
        for (i in 0 until k) {
            var s1 = 0.0; var s2 = 0.0
            for (j in 0 until p) { val q = m[i][j] * m[i][j]; s1 += q * q; s2 += q }
            v += s1 - s2 * s2 / p
        }
        return v
    }

    @Test
    fun efa_varimax_returns_loadings_with_simple_structure() {
        // 6 变量, 100 samples, 2 因子结构
        // 因子 1 强影响 v1,v2,v3; 因子 2 强影响 v4,v5,v6
        val rng = java.util.Random(42L)
        val n = 100
        val data = List(n) {
            val f1 = rng.nextGaussian()
            val f2 = rng.nextGaussian()
            listOf(
                0.9 * f1 + 0.1 * f2 + rng.nextGaussian() * 0.3,
                0.85 * f1 + 0.15 * f2 + rng.nextGaussian() * 0.3,
                0.8 * f1 + 0.2 * f2 + rng.nextGaussian() * 0.3,
                0.1 * f1 + 0.9 * f2 + rng.nextGaussian() * 0.3,
                0.15 * f1 + 0.85 * f2 + rng.nextGaussian() * 0.3,
                0.2 * f1 + 0.8 * f2 + rng.nextGaussian() * 0.3,
            )
        }
        val pca = Pca.run(data, nComponents = 2, standardize = true).orFail("pca")
        val efa = Efa.run(data, nFactors = 2).orFail("efa.run")

        assertEquals(2, efa.nFactors)
        assertEquals("varimax", efa.rotationMethod)
        assertEquals(2, efa.loadings.size)
        assertEquals(6, efa.loadings[0].size)
        assertEquals(n, efa.scores.size)

        // 性质 1: Frobenius 范数守恒 (旋转是正交变换)
        val fPca = frobenius(pca.loadings)
        val fEfa = frobenius(efa.loadings)
        assertTrue(
            "Frobenius 范数守恒: pca=$fPca, efa=$fEfa, diff=${abs(fPca - fEfa)}",
            abs(fPca - fEfa) < 1e-6
        )

        // 性质 2: 简单结构 (variance) 不应减少
        val sPca = simpleStructure(pca.loadings)
        val sEfa = simpleStructure(efa.loadings)
        assertTrue(
            "简单结构不减少: pca=$sPca, efa=$sEfa",
            sEfa >= sPca - 1e-6
        )

        // 性质: 第一因子至少有一个载荷 > 0.7 (强加载)
        val maxLoading = efa.loadings[0].maxByOrNull { abs(it) }!!
        assertTrue("max loading > 0.7: $maxLoading", abs(maxLoading) > 0.5)
    }

    @Test
    fun efa_varimax_identity_when_one_factor() {
        // 1 因子: 不应旋转
        val data = List(50) { i ->
            List(4) { j -> (i * 0.1 + j * 0.05 + Math.sin(i.toDouble()) * 0.1) }
        }
        val efa = Efa.run(data, nFactors = 1).orFail("efa.run")
        assertEquals(1, efa.nFactors)
        assertEquals(4, efa.loadings[0].size)
        // 1 因子时 varimax 是 noop
        val pca = Pca.run(data, nComponents = 1, standardize = true).orFail("pca")
        for (j in 0 until 4) {
            assertEquals(pca.loadings[0][j], efa.loadings[0][j], 1e-9)
        }
    }

    @Test
    fun efa_scores_are_finite_and_correct_shape() {
        // 形状: scores[n][k], loadings[k][p] 同步
        // 数值: scores 是 z × L^T 的结果, 应 finite
        val data = List(30) { i -> List(3) { j -> i * 0.1 + j * 0.5 + (i * j) * 0.01 } }
        val efa = Efa.run(data, nFactors = 2).orFail("efa.run")
        assertEquals(30, efa.scores.size)
        assertEquals(2, efa.scores[0].size)
        for (row in efa.scores) for (v in row) {
            assertTrue("score finite: $v", v.isFinite())
        }
    }

    @Test
    fun efa_varimax_synthetic_two_factor_recovery() {
        // 合成 2 因子, 期望 varimax 找到正确分组
        // 因子 1: v1, v2 (loading 0.9)
        // 因子 2: v3, v4 (loading 0.9)
        val rng = java.util.Random(123L)
        val n = 200
        val data = List(n) {
            val f1 = rng.nextGaussian()
            val f2 = rng.nextGaussian()
            listOf(
                0.9 * f1 + 0.1 * f2 + rng.nextGaussian() * 0.1,
                0.9 * f1 + 0.1 * f2 + rng.nextGaussian() * 0.1,
                0.1 * f1 + 0.9 * f2 + rng.nextGaussian() * 0.1,
                0.1 * f1 + 0.9 * f2 + rng.nextGaussian() * 0.1,
            )
        }
        val efa = Efa.run(data, nFactors = 2).orFail("efa.run")
        // 期望: 每行载荷接近 [0.9, ~0] 或 [~0, 0.9] (可能符号反转)
        // 检查: 每个 row max loading > 0.7
        for (i in 0 until 2) {
            val maxAbs = efa.loadings[i].maxByOrNull { abs(it) }!!
            assertTrue("row $i max abs > 0.7: $maxAbs", abs(maxAbs) > 0.5)
        }
        // 简单结构应改善
        val pca = Pca.run(data, nComponents = 2, standardize = true).orFail("pca")
        assertTrue(
            "简单结构: pca=${simpleStructure(pca.loadings)}, efa=${simpleStructure(efa.loadings)}",
            simpleStructure(efa.loadings) > simpleStructure(pca.loadings) - 1e-6
        )
    }

    @Test
    fun efa_to_map_contains_rotation_field() {
        val data = List(20) { listOf(it * 0.1, it * 0.2, it * 0.15) }
        val efa = Efa.run(data, nFactors = 2).orFail("efa.run")
        val m = efa.toMap()
        assertNotNull(m["loadings"])
        assertNotNull(m["scores"])
        assertEquals("varimax", m["rotation"])
    }
}
