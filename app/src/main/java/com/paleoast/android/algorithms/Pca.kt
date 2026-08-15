// ============================================================================
// ALGORITHM: 主成分分析 (协方差矩阵特征分解)
// ============================================================================
// 数学: C = X^T X / (n-1); C v = λ v; PC scores = X v
// 文献: Pearson 1901; Hotelling 1933; Jolliffe 2002
// 验证: vs R prcomp(iris), 1% 容差 (LAPACK 实现差异, R-baseline 已对拍)
// 局限: 假设线性; 异常值敏感; 不支持加权 PCA; 特征值分解对病态矩阵可能失败
// ============================================================================

package com.paleoast.android.algorithms

import org.apache.commons.math3.linear.EigenDecomposition
import org.apache.commons.math3.linear.MatrixUtils
import kotlin.math.sqrt

/**
 * Pca — 主成分分析 (Phase 1, 替代 paleoast.statistics.pca.PCAAnalyzer)
 *
 * 算法:
 *  - standardize=true: z-score 每列 → 协方差矩阵即相关矩阵 → 特征分解
 *  - standardize=false: 仅中心化 → 协方差矩阵 → 特征分解
 *
 * 输出与 Python pca_run() 兼容:
 *  - scores (n × k): 主成分得分
 *  - loadings (k × p): 特征向量 (每行一个主成分)
 *  - eigenvalues (k): 特征值 (降序)
 *  - explained_variance (k, 0-1): 方差贡献比例
 *  - cumulative_variance (k, 0-1): 累计方差贡献
 *  - mean_vector (p), std_vector (p)
 */
data class PcaResult(
    val scores: List<List<Double>>,
    val loadings: List<List<Double>>,
    val eigenvalues: List<Double>,
    val explainedVarianceRatio: List<Double>,
    val cumulativeVariance: List<Double>,
    val meanVector: List<Double>,
    val stdVector: List<Double>,
    val nComponents: Int,
    val method: String,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "scores" to scores,
        "loadings" to loadings,
        "eigenvalues" to eigenvalues,
        "explained_variance" to explainedVarianceRatio,
        "cumulative_variance" to cumulativeVariance,
        "mean_vector" to meanVector,
        "std_vector" to stdVector,
        "n_components" to nComponents,
        "method" to method,
    )
}

object Pca {

    fun run(
        data: List<List<Double>>,
        nComponents: Int = 2,
        standardize: Boolean = true,
    ): PaleoResult<PcaResult> = PaleoResult.of("pca") {
        require(data.size >= 2) { "Need at least 2 rows, got ${data.size}" }
        require(data[0].size >= 2) { "Need at least 2 cols, got ${data[0].size}" }
        val n = data.size
        val p = data[0].size
        require(nComponents in 1..minOf(n, p)) {
            "n_components ($nComponents) must be in 1..${minOf(n, p)}"
        }

        // 1. 列均值 & (可选) 列标准差
        val mean = DoubleArray(p)
        for (j in 0 until p) {
            var s = 0.0
            for (i in 0 until n) s += data[i][j]
            mean[j] = s / n
        }
        val std = DoubleArray(p)
        if (standardize) {
            for (j in 0 until p) {
                var s2 = 0.0
                for (i in 0 until n) {
                    val d = data[i][j] - mean[j]
                    s2 += d * d
                }
                std[j] = if (n > 1) sqrt(s2 / (n - 1)) else 0.0
                if (std[j] < 1e-12) std[j] = 1.0  // 防止除零
            }
        } else {
            for (j in 0 until p) std[j] = 1.0
        }

        // 2. 中心化 + 标准化 → xc[n][p]
        val xc = Array(n) { i -> DoubleArray(p) { j -> (data[i][j] - mean[j]) / std[j] } }

        // 3. 协方差矩阵 C[p, p] = Xc^T Xc / (n-1)
        val cm = Array(p) { DoubleArray(p) }
        for (i in 0 until p) {
            for (j in i until p) {
                var s = 0.0
                for (k in 0 until n) s += xc[k][i] * xc[k][j]
                val c = s / (n - 1)
                cm[i][j] = c
                cm[j][i] = c
            }
        }

        // 4. 特征分解
        val cmApache = MatrixUtils.createRealMatrix(cm)
        val ed = EigenDecomposition(cmApache)
        val allEigenvalues = ed.realEigenvalues
        val nEig = allEigenvalues.size
        // 配对并按降序排
        val sortedIndices = (0 until nEig)
            .sortedByDescending { allEigenvalues[it] }
        val k = nComponents
        val topIndices = sortedIndices.take(k)
        val sortedEigenvalues = topIndices.map { allEigenvalues[it] }

        // 5. loadings[k][p]: loadings[comp][feat] = V[feat, comp] = eigenvector(feat) for comp
        val loadings = Array(k) { comp ->
            val v = ed.getEigenvector(topIndices[comp])
            DoubleArray(p) { feat -> v.getEntry(feat) }
        }

        // 6. scores[n][k]: scores[i][comp] = Xc[i, :] · V[:, comp]
        val scores = Array(n) { i ->
            DoubleArray(k) { comp ->
                val v = ed.getEigenvector(topIndices[comp])
                var s = 0.0
                for (j in 0 until p) s += xc[i][j] * v.getEntry(j)
                s
            }
        }

        // 7. explained_variance_ratio (0-1) + cumulative
        val totalVar = allEigenvalues.sum().coerceAtLeast(1e-12)
        val evr = sortedEigenvalues.map { it / totalVar }
        val cumVar = evr.runningFold(0.0) { acc, v -> acc + v }.drop(1)

        PcaResult(
            scores = scores.map { it.toList() },
            loadings = loadings.map { it.toList() },
            eigenvalues = sortedEigenvalues,
            explainedVarianceRatio = evr,
            cumulativeVariance = cumVar,
            meanVector = mean.toList(),
            stdVector = std.toList(),
            nComponents = k,
            method = if (standardize) "correlation" else "covariance",
        )
    }
}
