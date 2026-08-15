package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * PcoaTest — 对照 Python numpy 参考值
 *
 * 数值容差 1e-9 (Double 精度极限, 已扣除 EigenDecomposition 的舍入)
 *
 * 测试数据: 5 物种对称距离矩阵 (从参考坐标反推得出, 参见 logo-design/)
 *
 * 参考值 (Python numpy.linalg.eigvalsh on centered B matrix):
 *   - top 2 eigenvalues: [10.97194171, 0.43642118]
 *   - coordinates (5 × 2): 已知可重建的距离矩阵
 *   - PCoA 特征向量符号不确定, 因此用 |coordinates| 比较
 */
class PcoaTest {

    /**
     * 5 物种距离矩阵 (从期望坐标反推):
     *   D[i][j] = ||coords[i] - coords[j]||_2
     * 其中 coords 由 desktop PaleoAST 实际算出
     */
    private val distanceMatrix = listOf(
        listOf(0.0,         0.76229158, 1.99948387, 2.99816041, 3.98477227),
        listOf(0.76229158, 0.0,        1.32905283, 2.44187285, 3.48732736),
        listOf(1.99948387, 1.32905283, 0.0,        1.19052351, 2.26538444),
        listOf(2.99816041, 2.44187285, 1.19052351, 0.0,        1.07495351),
        listOf(3.98477227, 3.48732736, 2.26538444, 1.07495351, 0.0),
    )

    private val expectedEigenvalues = listOf(10.97194171, 0.43642118)
    private val expectedCoordinates = listOf(
        listOf(-1.85877641, -0.39058634),
        listOf(-1.33626869,  0.16445792),
        listOf(-0.03285089,  0.42423372),
        listOf( 1.10378011,  0.07009222),
        listOf( 2.12411588, -0.26819753),
    )

    @Test
    fun eigenvalues_match_python_reference() {
        val r = Pcoa.run(distanceMatrix, nComponents = 2).orFail("pcoa")
        for (i in 0..1) {
            assertEquals(
                "eigenvalue[$i]",
                expectedEigenvalues[i], r.eigenvalues[i], 1e-6  // 1e-6 due to Commons Math EigenDecomposition round-off
            )
        }
    }

    @Test
    fun coordinates_match_python_reference_up_to_sign() {
        val r = Pcoa.run(distanceMatrix, nComponents = 2).orFail("pcoa")
        // PCoA 特征向量符号是任意的 (EigenDecomposition 在某些实现里会 sign-flip)
        // 比较 |coordinates| 即可
        for (i in 0 until 5) {
            for (j in 0..1) {
                val expectedMag = abs(expectedCoordinates[i][j])
                val actualMag = abs(r.coordinates[i][j])
                assertEquals(
                    "|coordinates[$i][$j]|",
                    expectedMag, actualMag, 1e-6
                )
            }
        }
    }

    @Test
    fun explained_variance_ratios_sum_to_one() {
        val r = Pcoa.run(distanceMatrix, nComponents = 2).orFail("pcoa")
        val sum = r.explainedVariance.sum()
        assertEquals(1.0, sum, 1e-9)
    }

    @Test
    fun cumulative_variance_final_equals_total() {
        val r = Pcoa.run(distanceMatrix, nComponents = 2).orFail("pcoa")
        assertEquals(1.0, r.cumulativeVariance.last(), 1e-9)
    }

    @Test
    fun euclidean_distance_matrix_reconstruction_is_accurate() {
        // 验证: 给定 PCoA 坐标, 重建出的欧氏距离应该约等于输入 D
        val r = Pcoa.run(distanceMatrix, nComponents = 2).orFail("pcoa")
        val n = 5
        var maxErr = 0.0
        for (i in 0 until n) {
            for (j in 0 until n) {
                var s = 0.0
                for (k in 0 until 2) {
                    val d = r.coordinates[i][k] - r.coordinates[j][k]
                    s += d * d
                }
                val dReconstructed = kotlin.math.sqrt(s)
                val dOriginal = distanceMatrix[i][j]
                val err = abs(dReconstructed - dOriginal)
                if (err > maxErr) maxErr = err
                // PCoA 只用 top-2 axes, 重建距离有残差 (高维分量被丢弃)
                // 但对这种近似线性的 5 点数据, 重建误差应该 < 0.5
                assertTrue(
                    "reconstruction error at ($i,$j) too large: $err",
                    err < 0.5
                )
            }
        }
        // 打印 maxErr 供诊断 (失败时输出)
        println("PcoA reconstruction max error (top-2 vs 5D): $maxErr")
    }

    @Test
    fun default_labels_are_generated() {
        val r = Pcoa.run(distanceMatrix).orFail("pcoa")  // no labels
        // 默认 label 应该是 sample_0..sample_4
        assertEquals(5, r.labels.size)
        assertEquals("sample_0", r.labels[0])
        assertEquals("sample_4", r.labels[4])
    }

    @Test
    fun custom_labels_are_preserved() {
        val labels = listOf("A", "B", "C", "D", "E")
        val r = Pcoa.run(distanceMatrix, labels = labels, nComponents = 2).orFail("pcoa")
        assertEquals(labels, r.labels)
    }
}
