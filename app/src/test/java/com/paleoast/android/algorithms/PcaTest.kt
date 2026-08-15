package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PcaTest — 对照 Python numpy 参考值 (同一 Numpy 实现, 确保算法一致)
 *
 * 数值容差 1e-9 (Double 精度极限)
 *
 * 测试数据: 4 变量 6 样本的小合成数据集
 *   X = [[2.0, 0.0, 1.0, 3.0],
 *        [0.0, 1.0, 2.0, 1.0],
 *        [1.0, 2.0, 0.0, 2.0],
 *        [3.0, 1.0, 2.0, 0.0],
 *        [2.0, 3.0, 1.0, 2.0],
 *        [1.0, 0.0, 3.0, 1.0]]
 *
 * 参考值由 Python numpy.linalg.eigh 算出 (相同算法, 标准化相关矩阵)
 */
class PcaTest {

    private val data = listOf(
        listOf(2.0, 0.0, 1.0, 3.0),
        listOf(0.0, 1.0, 2.0, 1.0),
        listOf(1.0, 2.0, 0.0, 2.0),
        listOf(3.0, 1.0, 2.0, 0.0),
        listOf(2.0, 3.0, 1.0, 2.0),
        listOf(1.0, 0.0, 3.0, 1.0),
    )

    // --- 相关矩阵 PCA (standardize=true) ---

    @Test
    fun correlation_eigenvalues_match_numpy() {
        val r = Pca.run(data, nComponents = 4, standardize = true).orFail("pca")
        val expected = listOf(1.8997749857283868, 1.0883773977416578, 0.8344350639523185, 0.17741255257763602)
        for (i in 0 until 4) {
            assertEquals(
                "eigenvalue[$i]",
                expected[i], r.eigenvalues[i], 1e-9
            )
        }
    }

    @Test
    fun correlation_explained_variance_ratio_sum_to_one() {
        val r = Pca.run(data, nComponents = 4, standardize = true).orFail("pca")
        val sum = r.explainedVarianceRatio.sum()
        assertEquals("explained_variance sums to 1", 1.0, sum, 1e-9)
    }

    @Test
    fun correlation_cumulative_variance_increases() {
        val r = Pca.run(data, nComponents = 4, standardize = true).orFail("pca")
        val c = r.cumulativeVariance
        assertEquals("first cumulative == first ratio", r.explainedVarianceRatio[0], c[0], 1e-9)
        for (i in 1 until c.size) {
            assertTrue("cumulative is non-decreasing at $i", c[i] >= c[i - 1] - 1e-12)
        }
        // 最后一项应该是 1
        assertEquals(1.0, c.last(), 1e-9)
    }

    @Test
    fun correlation_loadings_orthonormal() {
        // loadings[k][p] 的行向量是单位正交的
        val r = Pca.run(data, nComponents = 4, standardize = true).orFail("pca")
        val k = r.loadings.size
        val p = r.loadings[0].size
        for (i in 0 until k) {
            // ||row_i|| = 1
            var norm = 0.0
            for (j in 0 until p) norm += r.loadings[i][j] * r.loadings[i][j]
            assertEquals("||loadings[$i]|| = 1", 1.0, norm, 1e-9)
            for (j in i + 1 until k) {
                var dot = 0.0
                for (m in 0 until p) dot += r.loadings[i][m] * r.loadings[j][m]
                assertEquals("loadings[$i] · loadings[$j] = 0", 0.0, dot, 1e-9)
            }
        }
    }

    @Test
    fun correlation_method_label() {
        val r = Pca.run(data, nComponents = 2, standardize = true).orFail("pca")
        assertEquals("correlation", r.method)
        val r2 = Pca.run(data, nComponents = 2, standardize = false).orFail("pca")
        assertEquals("covariance", r2.method)
    }

    @Test
    fun correlation_mean_and_std_vectors() {
        val r = Pca.run(data, nComponents = 2, standardize = true).orFail("pca")
        // mean 应该 = data 列均值
        val expectedMean = listOf(1.5, 1.1666666666666667, 1.5, 1.5)  // 1.5, 7/6, 1.5, 1.5
        for (i in 0 until 4) {
            assertEquals("mean[$i]", expectedMean[i], r.meanVector[i], 1e-9)
        }
        // std (ddof=1) 应该 = 列标准差
        val expectedStd = listOf(1.0488088481701516, 1.1690451944500122, 1.0488088481701516, 1.0488088481701516)
        for (i in 0 until 4) {
            assertEquals("std[$i]", expectedStd[i], r.stdVector[i], 1e-9)
        }
    }

    // --- 协方差 PCA (standardize=false) ---

    @Test
    fun covariance_eigenvalues_sum_to_total_variance() {
        val r = Pca.run(data, nComponents = 4, standardize = false).orFail("pca")
        // 协方差 PCA 特征值之和 = 总方差 (列方差之和, ddof=1)
        // 列方差: 1.1, 1.36666..., 1.1, 1.1  (n-1=5)
        val expectedTotal = 1.1 + 1.3666666666666667 + 1.1 + 1.1
        val sumEig = r.eigenvalues.sum()
        assertEquals("sum(eigenvalues) = total variance", expectedTotal, sumEig, 1e-9)
    }

    @Test
    fun covariance_uses_only_centering() {
        val r = Pca.run(data, nComponents = 2, standardize = false).orFail("pca")
        // standardize=false 时, std_vector 全部为 1.0
        for (s in r.stdVector) {
            assertEquals(1.0, s, 1e-12)
        }
    }
}
