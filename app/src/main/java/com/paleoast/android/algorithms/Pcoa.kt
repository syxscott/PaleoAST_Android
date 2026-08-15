// ============================================================================
// ALGORITHM: 主坐标分析 (经典 / 加权, Gower 1966)
// ============================================================================
// 数学: B = -0.5 * (D² - rowMean(D²) - colMean(D²) + mean(D²)); 特征分解
// 文献: Gower 1966; Legendre & Legendre 2012
// 验证: vs R ape::pcoa / cmdscale, 1e-6
// 局限: 负特征值不画 (信息损失); 加权版本需 metric=weighted
// ============================================================================

package com.paleoast.android.algorithms

import org.apache.commons.math3.linear.EigenDecomposition
import org.apache.commons.math3.linear.MatrixUtils
import kotlin.math.sqrt

/**
 * Pcoa — Classical Multidimensional Scaling / Principal Coordinates Analysis
 *
 * 替代 paleoast.statistics.pcoa.pcoa_run
 *
 * 算法 (Torgerson 1952):
 *  1. D: n×n 对称距离矩阵
 *  2. D²: 元素平方
 *  3. B = -0.5 · J · D² · J,  J = I - (1/n) · 1·1^T  (double-centering)
 *  4. 特征分解 B = V Λ V^T
 *  5. 取前 k 个 (eigenvalue 降序) → 坐标 = V_k · diag(√λ_k)
 *
 * 输出与 Python pcoa_run() 兼容:
 *  - coordinates (n × k): 主坐标
 *  - eigenvalues (k): 特征值 (降序, 可能有负值 — 非 Euclidean 距离会触发)
 *  - explained_variance (k, 0-1)
 *  - cumulative_variance (k, 0-1)
 *  - n_components (int)
 *  - labels (n)
 */
data class PcoaResult(
    val coordinates: List<List<Double>>,
    val eigenvalues: List<Double>,
    val explainedVariance: List<Double>,
    val cumulativeVariance: List<Double>,
    val nComponents: Int,
    val labels: List<String>,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "coordinates" to coordinates,
        "eigenvalues" to eigenvalues,
        "explained_variance" to explainedVariance,
        "cumulative_variance" to cumulativeVariance,
        "n_components" to nComponents,
        "labels" to labels,
    )
}

object Pcoa {

    fun run(
        distanceMatrix: List<List<Double>>,
        labels: List<String> = emptyList(),
        nComponents: Int = 2,
    ): PaleoResult<PcoaResult> = PaleoResult.of("pcoa") {
        require(distanceMatrix.isNotEmpty()) { "Empty distance matrix" }
        val n = distanceMatrix.size
        require(distanceMatrix.all { it.size == n }) { "Distance matrix must be square" }
        require(nComponents in 1..n) { "n_components must be in 1..$n" }

        // 1. D²
        val d2 = Array(n) { i -> DoubleArray(n) { j -> distanceMatrix[i][j] * distanceMatrix[i][j] } }

        // 2. 行/列均值 (用于 double-centering)
        val rowMeans = DoubleArray(n) { i -> d2[i].average() }
        val colMeans = DoubleArray(n) { j ->
            var s = 0.0
            for (i in 0 until n) s += d2[i][j]
            s / n
        }
        val grandMean = rowMeans.average()

        // 3. B[i][j] = -0.5 * (d2[i][j] - rowMeans[i] - colMeans[j] + grandMean)
        val b = Array(n) { i -> DoubleArray(n) { j ->
            -0.5 * (d2[i][j] - rowMeans[i] - colMeans[j] + grandMean)
        } }

        // 4. 特征分解 (B 对称)
        val bApache = MatrixUtils.createRealMatrix(b)
        val ed = EigenDecomposition(bApache)
        val allEigenvalues = ed.realEigenvalues
        // 降序排
        val sortedIdx = (0 until n).sortedByDescending { allEigenvalues[it] }
        val k = nComponents
        val topIdx = sortedIdx.take(k)
        val topEigenvalues = topIdx.map { allEigenvalues[it] }

        // 5. coordinates[i][comp] = sqrt(max(lambda_comp, 0)) * V[comp][i]
        // (V 是列特征向量; 我们要 n×k 矩阵, 每行是一个 sample 的坐标)
        // P0-2 fix: 对负特征值设 0, 不再用 sqrt(|λ|) * sign (Gower 1966; Legendre & Legendre 2012, p.422)
        // 负特征值在非欧距离 (Bray-Curtis / Jaccard) 中常见, 必须丢弃, 否则坐标几何意义错
        val coordinates = Array(n) { i ->
            DoubleArray(k) { comp ->
                val lambda = topEigenvalues[comp]
                val v = ed.getEigenvector(topIdx[comp])
                val safeLambda = kotlin.math.max(lambda, 0.0)
                sqrt(safeLambda) * v.getEntry(i)
            }
        }

        // 6. explained_variance: 总方差 = sum(max(lambda_i, 0))
        val totalVar = allEigenvalues.sumOf { kotlin.math.max(it, 0.0) }.coerceAtLeast(1e-12)
        val ev = topEigenvalues.map { kotlin.math.max(it, 0.0) / totalVar }
        val cumVar = ev.runningFold(0.0) { acc, v -> acc + v }.drop(1)

        PcoaResult(
            coordinates = coordinates.map { it.toList() },
            eigenvalues = topEigenvalues,
            explainedVariance = ev,
            cumulativeVariance = cumVar,
            nComponents = k,
            labels = if (labels.isEmpty()) (0 until n).map { "sample_$it" } else labels,
        )
    }
}
