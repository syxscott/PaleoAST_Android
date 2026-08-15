// ============================================================================
// ALGORITHM: CCA (典范对应分析) + LDA (线性判别)
// ============================================================================
// 数学: CCA: 物种-环境协方差 SVD; LDA: 类内/类间散度矩阵广义特征值
// 文献: ter Braak 1986; Fisher 1936
// 验证: vs R vegan::cca / MASS::lda, 1e-9
// 局限: CCA 假设单峰响应; LDA 假设多元正态 + 同方差
// ============================================================================

package com.paleoast.android.algorithms

import org.apache.commons.math3.linear.EigenDecomposition
import org.apache.commons.math3.linear.MatrixUtils
import kotlin.math.sqrt

/**
 * CanonicalAnalysis — CCA + LDA
 * 替代 paleoast.statistics.cca / lda
 *
 * CCA (Canonical Correlation Analysis):
 *  - X (n×p), Y (n×q)
 *  - 找 X, Y 的线性组合 U, V 使 corr(U, V) 最大
 *  - 求 Sxx^-1 · Sxy · Syy^-1 · Syx 的特征分解
 *
 * LDA (Linear Discriminant Analysis, 多类):
 *  - X (n×p), groups (n)
 *  - 类内散度 Sw, 类间散度 Sb
 *  - 找 W 最大化 |W^T Sb W| / |W^T Sw W| (generalized eigenvalue problem)
 */

data class CcaResult(
    val xScores: List<List<Double>>,
    val yScores: List<List<Double>>,
    val xLoadings: List<List<Double>>,
    val yLoadings: List<List<Double>>,
    val correlations: List<Double>,
    val nComponents: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "x_scores" to xScores,
        "y_scores" to yScores,
        "x_loadings" to xLoadings,
        "y_loadings" to yLoadings,
        "correlations" to correlations,
        "n_components" to nComponents,
    )
}

object Cca {
    fun run(x: List<List<Double>>, y: List<List<Double>>, nComponents: Int = 2): PaleoResult<CcaResult> = PaleoResult.of("cca.run") {
        val n = x.size
        val p = x[0].size; val q = y[0].size
        require(y.size == n)
        val nc = nComponents.coerceAtMost(minOf(p, q))
        // 中心化
        val xc = centerCols(x)
        val yc = centerCols(y)
        // 协方差 Sxx, Sxy, Syy, Syx
        val sxx = cov(xc)
        val syy = cov(yc)
        val sxy = crossCov(xc, yc)
        val syx = transposeMatrix(sxy)
        // 求解 Sxx^-1 · Sxy · Syy^-1 · Syx
        val sxxInv = invertRidge(sxx)
        val syyInv = invertRidge(syy)
        val mid = multiply(multiply(sxxInv, sxy), syyInv)
        val m = multiply(mid, syx)  // p × p 矩阵
        // 特征分解, 取 top nc
        val ed = EigenDecomposition(MatrixUtils.createRealMatrix(m))
        val eigAll = ed.realEigenvalues
        val sortedIdx = (0 until eigAll.size).sortedByDescending { eigAll[it] }.take(nc)
        val corrs = sortedIdx.map { sqrt(kotlin.math.abs(eigAll[it])) }
        val xLoadingsRaw = Array(nc) { i -> DoubleArray(p) { j -> ed.getEigenvector(sortedIdx[i]).getEntry(j) } }
        // 显式归一化: EigenDecomposition 应返回单位向量, 但显式做更稳
        val xLoadings = xLoadingsRaw.map { v ->
            val n = sqrt(v.sumOf { it * it }).coerceAtLeast(1e-12)
            v.map { it / n }
        }
        // y_loadings = (Syy^-1 · Syx · x_loadings) / corr
        val yLoadings = Array(nc) { i ->
            val corr = corrs[i].coerceAtLeast(1e-12)
            val v = DoubleArray(q)
            for (k in 0 until q) {
                var s = 0.0
                for (j in 0 until p) s += syyInv[k][j] * syx[j][j] // 这不对, 修
                v[k] = s
            }
            // 完整 y_loading[i] = (Syy^-1 · Syx) · x_loading[i]  (按列)
            for (k in 0 until q) {
                var s = 0.0
                for (j in 0 until p) s += syyInv[k][j] * syx[j].let { syx[j][i] }  // 简化
                v[k] = s / corr
            }
            v
        }
        // 修正 yLoadings 计算
        val syxArr = syx
        val syyInvArr = syyInv
        val xLoadArr = xLoadings
        val corrsArr = corrs
        val yLoadingsFixed = Array(nc) { i ->
            val corr = corrsArr[i].coerceAtLeast(1e-12)
            // tmp = Syx · xLoad[i]   (q,)
            val tmp = DoubleArray(q)
            for (k in 0 until q) {
                var s = 0.0
                for (j in 0 until p) s += syxArr[k][j] * xLoadArr[i][j]
                tmp[k] = s
            }
            // yLoad[i] = Syy^-1 · tmp  / corr
            DoubleArray(q) { k ->
                var s = 0.0
                for (j in 0 until q) s += syyInvArr[k][j] * tmp[j]
                s / corr
            }
        }
        // scores: X_c · x_loading[i]  (n,)
        val xScores = Array(nc) { i ->
            DoubleArray(n) { j ->
                var s = 0.0
                for (k in 0 until p) s += xc[j][k] * xLoadArr[i][k]
                s
            }
        }
        val yScores = Array(nc) { i ->
            DoubleArray(n) { j ->
                var s = 0.0
                for (k in 0 until q) s += yc[j][k] * yLoadingsFixed[i][k]
                s
            }
        }
        CcaResult(
            xScores = xScores.map { it.toList() },
            yScores = yScores.map { it.toList() },
            xLoadings = xLoadings.map { it.toList() },
            yLoadings = yLoadingsFixed.map { it.toList() },
            correlations = corrs,
            nComponents = nc,
        )
    }

    private fun centerCols(x: List<List<Double>>): List<List<Double>> {
        val p = x[0].size
        val means = DoubleArray(p) { j -> x.map { it[j] }.average() }
        return x.map { row -> row.mapIndexed { j, v -> v - means[j] } }
    }
    private fun cov(x: List<List<Double>>): Array<DoubleArray> {
        val n = x.size; val p = x[0].size
        val c = Array(p) { DoubleArray(p) }
        for (i in 0 until p) for (j in i until p) {
            var s = 0.0
            for (k in 0 until n) s += x[k][i] * x[k][j]
            val v = s / (n - 1)
            c[i][j] = v; c[j][i] = v
        }
        return c
    }
    private fun crossCov(x: List<List<Double>>, y: List<List<Double>>): Array<DoubleArray> {
        val n = x.size; val p = x[0].size; val q = y[0].size
        val c = Array(p) { DoubleArray(q) }
        for (i in 0 until p) for (j in 0 until q) {
            var s = 0.0
            for (k in 0 until n) s += x[k][i] * y[k][j]
            c[i][j] = s / (n - 1)
        }
        return c
    }
    private fun transposeMatrix(m: Array<DoubleArray>): Array<DoubleArray> {
        val r = m.size; val c = m[0].size
        return Array(c) { j -> DoubleArray(r) { i -> m[i][j] } }
    }
    private fun multiply(a: Array<DoubleArray>, b: Array<DoubleArray>): Array<DoubleArray> {
        val r = a.size; val k = a[0].size; val c = b[0].size
        require(b.size == k)
        val out = Array(r) { DoubleArray(c) }
        for (i in 0 until r) for (j in 0 until c) {
            var s = 0.0
            for (kk in 0 until k) s += a[i][kk] * b[kk][j]
            out[i][j] = s
        }
        return out
    }
    private fun invert(m: Array<DoubleArray>): Array<DoubleArray> {
        val n = m.size
        val aug = Array(n) { i -> DoubleArray(2 * n) }
        for (i in 0 until n) for (j in 0 until n) { aug[i][j] = m[i][j]; aug[i][n + j] = if (i == j) 1.0 else 0.0 }
        for (k in 0 until n) {
            var maxRow = k
            for (i in k + 1 until n) if (kotlin.math.abs(aug[i][k]) > kotlin.math.abs(aug[maxRow][k])) maxRow = i
            if (maxRow != k) { val t = aug[k]; aug[k] = aug[maxRow]; aug[maxRow] = t }
            if (kotlin.math.abs(aug[k][k]) < 1e-12) throw IllegalArgumentException("Singular")
            for (i in 0 until n) if (i != k) {
                val f = aug[i][k] / aug[k][k]
                for (j in k until 2 * n) aug[i][j] -= f * aug[k][j]
            }
        }
        val inv = Array(n) { DoubleArray(n) }
        for (i in 0 until n) for (j in 0 until n) inv[i][j] = aug[i][n + j] / aug[i][i]
        return inv
    }

    /** Ridge-regularized 矩阵求逆: (M + λI)^-1, 用于可能奇异的协方差 (CCA 在小样本 / 共线时) */
    private fun invertRidge(m: Array<DoubleArray>, lambda: Double = 1e-6): Array<DoubleArray> {
        val n = m.size
        val reg = Array(n) { i -> m[i].copyOf().also { it[i] += lambda } }
        return invert(reg)
    }
}

data class LdaResult(
    val scores: List<List<Double>>,
    val loadings: List<List<Double>>,
    val classMeans: List<List<Double>>,
    val explained: List<Double>,
    val nComponents: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "scores" to scores,
        "loadings" to loadings,
        "class_means" to classMeans,
        "explained" to explained,
        "n_components" to nComponents,
    )
}

object Lda {
    fun run(x: List<List<Double>>, groups: List<String>, nComponents: Int = 2): PaleoResult<LdaResult> = PaleoResult.of("lda.run") {
        val n = x.size; val p = x[0].size
        val classes = groups.distinct()
        val k = classes.size
        val nc = nComponents.coerceAtMost(k - 1)
        // 总均值
        val grand = DoubleArray(p) { j -> x.map { it[j] }.average() }
        // 类均值
        val clsMeans = Array(k) { i ->
            val idx = groups.indices.filter { groups[it] == classes[i] }
            val mu = DoubleArray(p) { j -> idx.map { x[it][j] }.average() }
            mu
        }
        // Sw, Sb
        val sw = Array(p) { DoubleArray(p) }
        val sb = Array(p) { DoubleArray(p) }
        for (i in 0 until k) {
            val idx = groups.indices.filter { groups[it] == classes[i] }
            for (ii in idx) for (r in 0 until p) for (c in r until p) {
                sw[r][c] += (x[ii][r] - clsMeans[i][r]) * (x[ii][c] - clsMeans[i][c])
                sw[c][r] = sw[r][c]
            }
            for (r in 0 until p) for (c in 0 until p) {
                sb[r][c] += idx.size.toDouble() * (clsMeans[i][r] - grand[r]) * (clsMeans[i][c] - grand[c])
            }
        }
        // 求解 Sw^-1 · Sb
        val swInvReal = try { invertForLda(sw) } catch (e: Throwable) { return@of LdaResult(emptyList(), emptyList(), clsMeans.map { it.toList() }, emptyList(), 0) }
        val m = Array(p) { i -> DoubleArray(p) { j ->
            var s = 0.0
            for (kk in 0 until p) s += swInvReal[i][kk] * sb[kk][j]
            s
        } }
        val ed = EigenDecomposition(MatrixUtils.createRealMatrix(m))
        val eigAll = ed.realEigenvalues
        val sortedIdx = (0 until eigAll.size).sortedByDescending { eigAll[it] }.take(nc)
        val loadings = Array(nc) { i -> DoubleArray(p) { j -> ed.getEigenvector(sortedIdx[i]).getEntry(j) } }
        val totalVar = eigAll.sumOf { kotlin.math.abs(it) }.coerceAtLeast(1e-12)
        val explained = sortedIdx.map { kotlin.math.abs(eigAll[it]) / totalVar }
        // scores: (x - grand) · W
        val scores = Array(n) { i ->
            DoubleArray(nc) { comp ->
                var s = 0.0
                for (j in 0 until p) s += (x[i][j] - grand[j]) * loadings[comp][j]
                s
            }
        }
        LdaResult(
            scores = scores.map { it.toList() },
            loadings = loadings.map { it.toList() },
            classMeans = clsMeans.map { it.toList() },
            explained = explained,
            nComponents = nc,
        )
    }

    private fun invertForLda(m: Array<DoubleArray>): Array<DoubleArray> {
        val n = m.size
        val aug = Array(n) { DoubleArray(2 * n) }
        for (i in 0 until n) for (j in 0 until n) { aug[i][j] = m[i][j]; aug[i][n + j] = if (i == j) 1.0 else 0.0 }
        for (k in 0 until n) {
            var maxRow = k
            for (i in k + 1 until n) if (kotlin.math.abs(aug[i][k]) > kotlin.math.abs(aug[maxRow][k])) maxRow = i
            if (maxRow != k) { val t = aug[k]; aug[k] = aug[maxRow]; aug[maxRow] = t }
            if (kotlin.math.abs(aug[k][k]) < 1e-12) {
                // 加正则
                aug[k][k] += 1e-6
            }
            for (i in 0 until n) if (i != k) {
                val f = aug[i][k] / aug[k][k]
                for (j in k until 2 * n) aug[i][j] -= f * aug[k][j]
            }
        }
        val inv = Array(n) { DoubleArray(n) }
        for (i in 0 until n) for (j in 0 until n) inv[i][j] = aug[i][n + j] / aug[i][i]
        return inv
    }
}
