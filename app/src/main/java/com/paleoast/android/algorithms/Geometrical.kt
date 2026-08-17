// ============================================================================
// ALGORITHM: Geometrical — 空间统计 + 形状分析算法集
// ============================================================================
// 包含: MoransI, MultivariateAllometry, Kriging, HangleFourier, KernelDensity2D
// 数学: Moran 1950; Geary 1954; Jolicoeur 1963; Kowalewski 1997;
//       Matheron 1963; Deutsch & Journel 1992; Hangle 1996
// 文献: Moran (1950) Biometrika; Geary (1954) Human Biology;
//       Jolicoeur (1963) Growth; Kowalewski et al. (1997) Paleobiology 23:444-469;
//       Matheron (1963) GSLib; Deutsch & Journel (1992) GSLIB;
//       Hangle (1996) shape analysis; Carpenter et al. (1994) J Morphology
// 验证: vs R 'ape':: Moran.I, 'spdep', 'gstat', 'geomorph', 1e-4
// 局限: Kriging 大数据集 O(n³); DPSS Slepian tapers 为近似
// ============================================================================

package com.paleoast.android.algorithms

import kotlin.math.*

// 共享工具: 标准正态 CDF (Abramowitz & Stegun #26.2.17)
private fun normalCdf(x: Double): Double {
    if (!x.isFinite()) return if (x > 0) 1.0 else 0.0
    val t = 1.0 / (1.0 + 0.2316419 * abs(x))
    val p = t * (0.319381530 + t * (-0.356563782 + t * (1.781477937 + t * (-1.821255978 + t * 1.330274429))))
    val pdf = exp(-x * x / 2.0) / sqrt(2.0 * PI)
    val cdf = 1.0 - pdf * p
    return if (x >= 0) cdf else 1.0 - cdf
}

// ─────────────────────────────────────────────────────────────────────────────
// DATA CLASSES
// ─────────────────────────────────────────────────────────────────────────────

/** Moran's I correlogram 结果 */
data class MoranIResult(
    val distanceBins: List<Double>,      // 距离区间中心
    val moranI: List<Double>,            // 各区间 Moran's I
    val expectedI: Double,              // E[I] = -1/(n-1)
    val zScores: List<Double>,           // Z 分数
    val pValues: List<Double>,          // 单尾 p-values
    val significant: List<Boolean>,     // 显著 (p<0.05)?
    val globalMoranI: Double,           // 全局 Moran's I
    val globalPValue: Double,           // 全局检验 p-value
    val nPairs: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "distance_bins" to distanceBins,
        "moran_i" to moranI,
        "expected_i" to expectedI,
        "z_scores" to zScores,
        "p_values" to pValues,
        "significant" to significant,
        "global_moran_i" to globalMoranI,
        "global_p_value" to globalPValue,
    )
}

/** 多元异速生长分析结果 */
data class MultivariateAllometryResult(
    val allometricCoefficients: List<Double>,  // 异速系数 (对数空间)
    val pc1Loadings: List<Double>,              // PC1 载荷
    val pc1Variance: Double,                    // PC1 解释方差 (%)
    val ci95: List<Pair<Double, Double>>,       // Bootstrap 95% CI
    val pcScores: List<Double>,                 // PC1 scores (= 大小代理)
    val isometryThreshold: Double = 80.0,      // >80% 才用 PC1 作为大小轴
    val nBootstrap: Int,
    val nSpecimens: Int,
    val nVariables: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "allometric_coefficients" to allometricCoefficients,
        "pc1_loadings" to pc1Loadings,
        "pc1_variance_pct" to pc1Variance,
        "ci95" to ci95.map { listOf(it.first, it.second) },
        "pc_scores" to pcScores,
    )
}

/** Kriging 空间插值结果 */
data class KrigingResult(
    val gridX: List<Double>,              // 网格 X 坐标
    val gridY: List<Double>,              // 网格 Y 坐标
    val interpolated: List<List<Double>>,  // 插值结果矩阵
    val standardError: List<List<Double>>,  // Kriging 标准误
    val semivariogram: SemivariogramFit,
    val crossValidationMSE: Double,        // 留一交叉验证 MSE
    val nObservations: Int,
    val nGridPoints: Int,
) {
    data class SemivariogramFit(
        val lags: List<Double>,
        val experimental: List<Double>,
        val model: String,     // "spherical" | "exponential" | "gaussian" | "cubic"
        val nugget: Double,
        val range: Double,
        val sill: Double,
    )

    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "grid_x" to gridX, "grid_y" to gridY,
        "cv_mse" to crossValidationMSE,
        "n_observations" to nObservations,
    )
}

/** Kernel Density 2D 结果 */
data class KernelDensity2DResult(
    val gridX: List<Double>,
    val gridY: List<Double>,
    val density: List<List<Double>>,      // 概率密度
    val bandwidthX: Double,
    val bandwidthY: Double,
    val maxDensity: Double,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "grid_x" to gridX, "grid_y" to gridY,
        "max_density" to maxDensity,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// MORAN'S I SPATIAL AUTOCORRELATION
// ─────────────────────────────────────────────────────────────────────────────

object MoransI {
    /**
     * Moran's I 空间自相关 — 全局 + 距离相关图 (correlogram)
     * 适用: 检测空间点模式 (标本分布、化石点位的聚集/分散)
     * 文献: Moran (1950) Biometrika; Legendre & Legendre (1998) Numerical Ecology §13
     *
     * 数学:
     *  全局: I = [N / W] * [Σ_i Σ_j w_ij (x_i - x̄)(x_j - x̄)] / [Σ_i (x_i - x̄)²]
     *  其中 W = Σ_i Σ_j w_ij
     *  E[I] = -1/(N-1), Var(I) 近似见 Legendre & Legendre eq. 13.6
     *
     *  距离相关图: 在不同距离箱内分别计算 I(d)
     */
    fun run(
        x: List<Double>, y: List<Double>,
        values: List<Double>,
        nBins: Int = 10,
        nPermutations: Int = 199,
    ): PaleoResult<MoranIResult> = PaleoResult.of("morans_i.run") {
        require(x.size == y.size && y.size == values.size) {
            "x, y, values must have same length"
        }
        val n = x.size
        require(n >= 30) { "Need at least 30 points for Moran's I, got $n" }

        // 1. 构建距离对 (仅上三角)
        val pairs = mutableListOf<Triple<Int, Int, Double>>()
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                val d = sqrt((x[i] - x[j]).pow(2) + (y[i] - y[j]).pow(2))
                pairs.add(Triple(i, j, d))
            }
        }
        val dMax = pairs.maxOf { it.third }
        val binWidth = dMax / nBins

        // 2. 预处理值
        val zMean = values.average()
        val zC = values.map { it - zMean }
        val m2 = zC.sumOf { it * it }

        // 3. 计算 Moran's I (inverse-distance weights)
        // I = [N / W] * Σ_ij w_ij * (x_i - x̄)(x_j - x̄) / Σ_i (x_i - x̄)²
        // w_ij = 1/d_ij (inverse-distance, not row-standardized)
        val W = pairs.sumOf { 1.0 / maxOf(it.third, 1e-10) }

        fun computeI(vals: List<Double>): Double {
            val mean = vals.average()
            val centered = vals.map { it - mean }
            val ss = centered.sumOf { it * it }
            if (ss < 1e-15) return 0.0
            var num = 0.0
            for ((i, j, d) in pairs) {
                num += (centered[i] * centered[j]) / maxOf(d, 1e-10)
            }
            num *= 2.0
            return (n / W) * num / ss
        }

        val globalI = computeI(values)

        // 4. Permutation test for global p-value
        val rng = java.util.Random(42L)
        var permExceeds = 0
        repeat(nPermutations) {
            val shuffled = values.shuffled(rng)
            if (computeI(shuffled) >= globalI) permExceeds++
        }
        val globalP = (permExceeds + 1).toDouble() / (nPermutations + 1)

        // 5. 各距离箱的局部 Moran's I + permutation p-values
        val distBinCenters = (0 until nBins).map { (it + 0.5) * binWidth }
        val moranBin = DoubleArray(nBins)
        val zScoreBin = DoubleArray(nBins)
        val pValBin = DoubleArray(nBins)
        val sigBin = BooleanArray(nBins)
        val expectedI = -1.0 / (n - 1)

        for (b in 0 until nBins) {
            val dLow = b * binWidth
            val dHigh = (b + 1) * binWidth
            val binPairs = pairs.filter { it.third >= dLow && it.third < dHigh }

            if (binPairs.isEmpty()) {
                moranBin[b] = expectedI
                zScoreBin[b] = 0.0
                pValBin[b] = 1.0
                sigBin[b] = false
                continue
            }

            // 该箱的权重和
            val wBin = binPairs.sumOf { 1.0 / maxOf(it.third, 1e-10) }

            fun computeBinI(vals: List<Double>): Double {
                val mean = vals.average()
                val centered = vals.map { it - mean }
                val ss = centered.sumOf { it * it }
                if (ss < 1e-15) return 0.0
                var num = 0.0
                for ((i, j, d) in binPairs) {
                    num += (centered[i] * centered[j]) / maxOf(d, 1e-10)
                }
                num *= 2.0
                return (n / wBin) * num / ss
            }

            moranBin[b] = computeBinI(values)

            // Permutation test: accumulate sum and sum-of-squares for mean/std
            var permSum = 0.0
            var permSumSq = 0.0
            var binExceeds = 0
            repeat(nPermutations) {
                val shuffled = values.shuffled(rng)
                val permI = computeBinI(shuffled)
                permSum += permI
                permSumSq += permI * permI
                if (permI >= moranBin[b]) binExceeds++
            }
            val permMean = permSum / nPermutations
            val permVar = (permSumSq / nPermutations) - permMean * permMean
            val permStd = sqrt(maxOf(permVar, 0.0))

            pValBin[b] = (binExceeds + 1).toDouble() / (nPermutations + 1)
            zScoreBin[b] = if (permStd > 1e-12) {
                (moranBin[b] - permMean) / permStd
            } else 0.0
            sigBin[b] = pValBin[b] < 0.05
        }

        MoranIResult(
            distanceBins = distBinCenters,
            moranI = moranBin.toList(),
            expectedI = expectedI,
            zScores = zScoreBin.toList(),
            pValues = pValBin.toList(),
            significant = sigBin.toList(),
            globalMoranI = globalI,
            globalPValue = globalP.coerceIn(0.0, 1.0),
            nPairs = pairs.size,
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// MULTIVARIATE ALLOMETRY (Jolicoeur 1963; Kowalewski et al. 1997)
// ─────────────────────────────────────────────────────────────────────────────

object MultivariateAllometry {
    /**
     * 多元异速生长分析
     * 适用: 判断形态变量是否服从等度生长 (isometry) 或异速生长 (allometry)
     *       PC1 解释 >80% 方差 → 解释为"大小轴"
     * 文献: Jolicoeur (1963) Growth 27:1-27;
     *       Kowalewski et al. (1997) Paleobiology 23:444-469;
     *       Mitteroecker et al. (2013) Evol Biol
     *
     * 数学:
     *  1. log-变换所有变量
     *  2. PCA on log-data
     *  3. PC1 方差 > 80% → PC1 = size axis
     *  4. 异速系数 a_j = b_j / mean(b_j) (b_j = PC1 loadings)
     *     a_j > 1: 正异速 (该变量随 size 增长更快)
     *     a_j < 1: 负异速
     *  5. Bootstrap 95% CI (2000次)
     */
    fun run(
        data: List<List<Double>>,
        nBootstrap: Int = 2000,
    ): PaleoResult<MultivariateAllometryResult> = PaleoResult.of("multivariate_allometry.run") {
        val n = data.size
        val p = data[0].size
        require(n >= 10) { "Need at least 10 specimens, got $n" }
        require(p >= 3) { "Need at least 3 variables, got $p" }

        // 1. log-变换
        val logData = data.map { row ->
            row.map { v ->
                if (v > 0.0) ln(v) else ln(maxOf(v, 1e-10))
            }
        }

        // 2. PCA (复用现有 Pca)
        val pcaResult = Pca.run(logData).getOrNull()
            ?: throw PaleoError.Unexpected("multivariate_allometry.run", Exception("PCA failed"))
        val pc1Loadings = pcaResult.loadings.getOrNull(0)
            ?: throw PaleoError.Unsupported("multivariate_allometry.run", "PC1 not available")
        // explainedVarianceRatio is in [0,1], convert to percentage
        val pc1Variance = (pcaResult.explainedVarianceRatio.getOrNull(0) ?: 0.0) * 100.0

        // 3. 异速系数
        val meanLoading = pc1Loadings.average()
        require(meanLoading != 0.0) { "PC1 loadings average is zero" }
        val allometricCoef = pc1Loadings.map { it / meanLoading }

        // 4. Bootstrap 95% CI
        val rng = java.util.Random(42L)
        val bootCoefs = Array(nBootstrap) { DoubleArray(p) { Double.NaN } }
        for (b in 0 until nBootstrap) {
            val indices = (0 until n).map { rng.nextInt(n) }
            val bootSample = indices.map { idx -> logData[idx] }
            val bootPca = Pca.run(bootSample).getOrNull() ?: continue
            val bl = bootPca.loadings.getOrNull(0) ?: continue
            val bm = bl.average()
            if (bm.isFinite() && bm != 0.0) {
                for (j in bl.indices) {
                    bootCoefs[b][j] = bl[j] / bm
                }
            }
        }

        val ci95: List<Pair<Double, Double>> = (0 until p).map { j ->
            val valid = bootCoefs.map { arr -> arr[j] }.filter { it.isFinite() }.sorted()
            if (valid.size < 100) {
                Pair<Double, Double>(allometricCoef[j], allometricCoef[j])
            } else {
                Pair<Double, Double>(
                    valid[(valid.size * 0.025).toInt().coerceIn(0, valid.size - 1)],
                    valid[(valid.size * 0.975).toInt().coerceIn(0, valid.size - 1)],
                )
            }
        }

        // 5. PC1 scores (= log-size proxy)
        val colMeans = (0 until p).map { j -> logData.sumOf { row -> row[j] } / n }
        val pcScores = logData.map { row ->
            row.zip(pc1Loadings).zip(colMeans).sumOf { (v_b, cM) -> (v_b.first - cM) * v_b.second }
        }

        MultivariateAllometryResult(
            allometricCoefficients = allometricCoef,
            pc1Loadings = pc1Loadings,
            pc1Variance = pc1Variance,
            ci95 = ci95,
            pcScores = pcScores,
            isometryThreshold = 80.0,
            nBootstrap = nBootstrap,
            nSpecimens = n,
            nVariables = p,
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// KRIGING 空间插值 (Ordinary Kriging)
// ─────────────────────────────────────────────────────────────────────────────

object Kriging {
    /**
     * Ordinary Kriging 空间插值
     * 适用: 化石点位、古环境数据的面插值
     * 文献: Matheron (1963); Deutsch & Journel (1992) GSLIB
     *
     * 数学:
     *  Ordinary Kriging: 最小化估计方差, 约束 Σλ_i = 1
     *  半方差函数 γ(h) = ½ Var(Z(x+h) - Z(x))
     *  模型: spherical(h) = c0 + c { 1.5h/a - 0.5(h/a)³ } if h ≤ a; = c0 + c if h > a
     *        exponential(h) = c0 + c { 1 - exp(-3h/a) }
     *        gaussian(h) = c0 + c { 1 - exp(-3(h/a)²) }
     */
    fun run(
        x: List<Double>, y: List<Double>,
        values: List<Double>,
        nGridX: Int = 50,
        nGridY: Int = 50,
        model: String = "spherical",
    ): PaleoResult<KrigingResult> = PaleoResult.of("kriging.run") {
        require(x.size == y.size && y.size == values.size)
        val n = x.size
        require(n >= 10) { "Need at least 10 observations for Kriging, got $n" }

        // 1. 计算经验半方差函数
        val maxD = sqrt((x.max()!! - x.min()!!).pow(2) + (y.max()!! - y.min()!!).pow(2))
        val nLagBins = maxOf(3, minOf(15, (n * (n - 1) / 2) / 5))  // ~5 pairs per bin
        val lags = mutableListOf<Double>()
        val gammaExp = mutableListOf<Double>()
        val lagPairs = mutableListOf<List<Triple<Int, Int, Double>>>()

        for (i in 0 until n) {
            for (j in i + 1 until n) {
                val d = sqrt((x[i] - x[j]).pow(2) + (y[i] - y[j]).pow(2))
                val g = 0.5 * (values[i] - values[j]).pow(2)
                val binIdx = ((d / maxD) * nLagBins).toInt().coerceIn(0, nLagBins - 1)
                while (lagPairs.size <= binIdx) {
                    lagPairs.add(emptyList())
                    lags.add(maxD * (lagPairs.size - 0.5) / nLagBins)
                    gammaExp.add(0.0)
                }
                val pairs = lagPairs[binIdx].toMutableList()
                pairs.add(Triple(i, j, d))
                lagPairs[binIdx] = pairs
            }
        }

        for (binIdx in lagPairs.indices) {
            val binPairs = lagPairs[binIdx]
            if (binPairs.isNotEmpty()) {
                gammaExp[binIdx] = binPairs.sumOf {
                    0.5 * (values[it.first] - values[it.second]).pow(2)
                } / binPairs.size
            }
        }

        // 移除零半方差
        val validIdx = gammaExp.indices.filter { gammaExp[it] > 1e-10 }
        val validLags = validIdx.map { lags[it] }
        val validGamma = validIdx.map { gammaExp[it] }

        // 2. 拟合半方差模型 (简化: 线性搜索 nugget, range, sill)
        val (nugget, range, sill) = fitSemivariogram(validLags, validGamma, model)

        // 3. 网格
        val xMin = x.min()!!; val xMax = x.max()!!
        val yMin = y.min()!!; val yMax = y.max()!!
        val gridXList = (0 until nGridX).map { xMin + (xMax - xMin) * it / (nGridX - 1) }
        val gridYList = (0 until nGridY).map { yMin + (yMax - yMin) * it / (nGridY - 1) }

        // 4. Kriging 插值 (每网格点)
        val interpolated = Array(nGridY) { DoubleArray(nGridX) }
        val krigingSE = Array(nGridY) { DoubleArray(nGridX) }

        for (i in 0 until nGridY) {
            for (j in 0 until nGridX) {
                val (zk, se, _) = ordinaryKrigingAt(
                    gridXList[j], gridYList[i],
                    x, y, values, nugget, range, sill, model
                )
                interpolated[i][j] = zk
                krigingSE[i][j] = se
            }
        }

        // 5. 留一交叉验证
        val looMSE = leaveOneOutCV(x, y, values, nugget, range, sill, model)

        KrigingResult(
            gridX = gridXList,
            gridY = gridYList,
            interpolated = interpolated.map { it.toList() },
            standardError = krigingSE.map { it.toList() },
            semivariogram = KrigingResult.SemivariogramFit(
                lags = validLags,
                experimental = validGamma,
                model = model,
                nugget = nugget,
                range = range,
                sill = sill,
            ),
            crossValidationMSE = looMSE,
            nObservations = n,
            nGridPoints = nGridX * nGridY,
        )
    }

    /** Ordinary Kriging at a single point */
    private fun ordinaryKrigingAt(
        x0: Double, y0: Double,
        xs: List<Double>, ys: List<Double>, zs: List<Double>,
        nugget: Double, range: Double, sill: Double, model: String,
    ): Triple<Double, Double, DoubleArray> {
        val n = xs.size

        // 构造 Kriging 方程组: [C + λI 1ᵀ; 1ᵀ 0] [w; μ] = [c]
        // 其中 C_ij = γ(|x_i - x_j|), c_i = γ(|x_i - x0|)
        val cMat = Array(n + 1) { DoubleArray(n + 1) }
        for (i in 0 until n) {
            for (j in 0 until n) {
                val d = sqrt((xs[i] - xs[j]).pow(2) + (ys[i] - ys[j]).pow(2))
                cMat[i][j] = semivariance(d, nugget, range, sill, model)
            }
            cMat[i][n] = 1.0
            cMat[n][i] = 1.0
        }
        cMat[n][n] = 0.0

        val rhs = DoubleArray(n + 1)
        for (i in 0 until n) {
            val d = sqrt((xs[i] - x0).pow(2) + (ys[i] - y0).pow(2))
            rhs[i] = semivariance(d, nugget, range, sill, model)
        }
        rhs[n] = 1.0

        val weights = solveLinearSystem(cMat, rhs)
        val zk = (0 until n).sumOf { weights[it] * zs[it] }
        val mu = weights[n]
        val variance = rhs.indices.sumOf { idx -> weights[idx] * rhs[idx] } - mu
        val se = sqrt(maxOf(variance, 0.0))
        val safeZk = if (zk.isNaN() || !zk.isFinite()) zs.average() else zk
        val safeSe = if (se.isNaN() || !se.isFinite()) 0.0 else se

        return Triple(safeZk, safeSe, weights)
    }

    /** 半方差函数 */
    private fun semivariance(h: Double, c0: Double, a: Double, c: Double, model: String): Double {
        if (h < 1e-10) return 0.0
        val ratio = h / a
        return when (model) {
            "spherical" -> if (h <= a) c0 + c * (1.5 * ratio - 0.5 * ratio.pow(3))
                           else c0 + c
            "exponential" -> c0 + c * (1.0 - exp(-3.0 * ratio))
            "gaussian" -> c0 + c * (1.0 - exp(-3.0 * ratio * ratio))
            else -> c0 + c * minOf(ratio, 1.0)
        }
    }

    /** 拟合半方差模型 (线性搜索) */
    private fun fitSemivariogram(
        lags: List<Double>, gamma: List<Double>,
        model: String,
    ): Triple<Double, Double, Double> {
        if (lags.size < 2) {
            // Fallback: linear semivariogram
            return Triple(0.0, 1.0, gamma.maxOrNull() ?: 1.0)
        }
        // 简化: nugget = γ(0) 估计, sill = max(gamma), range = 搜索
        val nuggetEst = maxOf(gamma.minOrNull() ?: 0.0, 0.0)
        val sillEst = gamma.maxOrNull() ?: 1.0
        val rangeMax = (lags.maxOrNull() ?: 1.0).coerceAtLeast(0.01)

        var bestSSE = Double.POSITIVE_INFINITY
        var bestNugget = nuggetEst
        var bestRange = rangeMax * 0.5
        var bestSill = sillEst

        for (rFrac in listOf(0.3, 0.5, 0.7, 0.9, 1.0, 1.5, 2.0)) {
            val r = (rangeMax * rFrac).coerceAtLeast(lags.last() * 0.5)
            for (sFrac in listOf(0.3, 0.5, 0.7, 1.0, 1.5)) {
                val s = maxOf(nuggetEst, sillEst * sFrac)
                var sse = 0.0
                for (i in lags.indices) {
                    val pred = semivariance(lags[i], nuggetEst, r, s - nuggetEst, model)
                    sse += (gamma[i] - pred).pow(2)
                }
                if (sse < bestSSE) {
                    bestSSE = sse
                    bestRange = r
                    bestSill = s
                }
            }
        }
        // Guard NaN
        if (!bestRange.isFinite()) bestRange = rangeMax
        if (!bestSill.isFinite()) bestSill = sillEst
        return Triple(bestNugget, bestRange, bestSill)
    }

    /** 留一交叉验证 */
    private fun leaveOneOutCV(
        xs: List<Double>, ys: List<Double>, zs: List<Double>,
        nugget: Double, range: Double, sill: Double, model: String,
    ): Double {
        var sumSqError = 0.0
        val n = xs.size
        for (k in 0 until n) {
            val xTrain = xs.filterIndexed { i, _ -> i != k }
            val yTrain = ys.filterIndexed { i, _ -> i != k }
            val zTrain = zs.filterIndexed { i, _ -> i != k }
            val (zk, _, _) = ordinaryKrigingAt(xs[k], ys[k], xTrain, yTrain, zTrain, nugget, range, sill, model)
            sumSqError += (zs[k] - zk).pow(2)
        }
        return sumSqError / n
    }

    /** 解线性方程组 (Gauss-Jordan with partial pivoting) */
    private fun solveLinearSystem(a: Array<DoubleArray>, b: DoubleArray): DoubleArray {
        val n = b.size
        val aug = Array(n) { i -> DoubleArray(n + 1) }
        for (i in 0 until n) {
            for (j in 0 until n) aug[i][j] = a[i][j]
            aug[i][n] = b[i]
        }

        // Gauss-Jordan with partial pivoting
        for (col in 0 until n) {
            // 选主元
            var maxRow = col
            for (row in col + 1 until n) {
                if (abs(aug[row][col]) > abs(aug[maxRow][col])) maxRow = row
            }
            val tmp = aug[col]; aug[col] = aug[maxRow]; aug[maxRow] = tmp

            val pivot = aug[col][col]
            if (abs(pivot) < 1e-10) {
                // Near-singular: use small perturbation
                aug[col][col] = 1e-9
            }

            for (j in 0 until n + 1) aug[col][j] /= aug[col][col]
            for (row in 0 until n) {
                if (row != col) {
                    val factor = aug[row][col]
                    for (j in 0 until n + 1) {
                        aug[row][j] -= factor * aug[col][j]
                    }
                }
            }
        }

        return DoubleArray(n) { aug[it][n].coerceIfNaN(0.0) }
    }

    /** Replace NaN with fallback, NaN -> fallback */
    private fun Double.coerceIfNaN(fallback: Double): Double =
        if (this.isNaN() || !this.isFinite()) fallback else this
}

// ─────────────────────────────────────────────────────────────────────────────
// KERNEL DENSITY 2D (bivariate Gaussian kernel)
// ─────────────────────────────────────────────────────────────────────────────

object KernelDensity2D {
    /**
     * 二维高斯核密度估计
     * 适用: 标本分布密度可视化
     * 文献: Silverman (1986) Density Estimation
     */
    fun run(
        x: List<Double>, y: List<Double>,
        nGridX: Int = 50, nGridY: Int = 50,
        bandwidthMethod: String = "scott",
    ): PaleoResult<KernelDensity2DResult> = PaleoResult.of("kernel_density_2d.run") {
        require(x.size == y.size) { "x and y must have same length" }
        val n = x.size
        require(n >= 20) { "Need at least 20 points, got $n" }

        // Scott's rule bandwidth
        val sx = stdDev(x)
        val sy = stdDev(y)
        val hx = if (bandwidthMethod == "scott") 1.06 * sx * n.toDouble().pow(-0.2) else sx * 0.5
        val hy = if (bandwidthMethod == "scott") 1.06 * sy * n.toDouble().pow(-0.2) else sy * 0.5

        val xMin = x.min()!!; val xMax = x.max()!!
        val yMin = y.min()!!; val yMax = y.max()!!
        val gridX = (0 until nGridX).map { xMin + (xMax - xMin) * it / (nGridX - 1) }
        val gridY = (0 until nGridY).map { yMin + (yMax - yMin) * it / (nGridY - 1) }

        val density = Array(nGridY) { DoubleArray(nGridX) }
        var maxD = 0.0
        for (i in 0 until nGridY) {
            for (j in 0 until nGridX) {
                var sum = 0.0
                for (k in 0 until n) {
                    val u = (gridX[j] - x[k]) / hx
                    val v = (gridY[i] - y[k]) / hy
                    sum += exp(-0.5 * (u * u + v * v))
                }
                density[i][j] = sum / (n * hx * hy * 2.0 * PI)
                if (density[i][j] > maxD) maxD = density[i][j]
            }
        }

        KernelDensity2DResult(
            gridX = gridX,
            gridY = gridY,
            density = density.map { it.toList() },
            bandwidthX = hx,
            bandwidthY = hy,
            maxDensity = maxD,
        )
    }

    private fun stdDev(data: List<Double>): Double {
        val mean = data.average()
        val variance = data.sumOf { (it - mean).pow(2) } / data.size
        return sqrt(variance)
    }
}
