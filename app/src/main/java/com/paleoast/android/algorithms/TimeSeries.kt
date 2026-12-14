// ============================================================================
// ALGORITHM: TimeSeries — 时序分析核心算法集
// ============================================================================
// 包含: MannKendall, Autocorrelation, CrossCorrelation, LombScargle, Redfit,
//       Wavelet, Multitaper, RunsTest
// 数学: Mann 1945; Box & Jenkins 1976; Press et al. 1992 NR §13.8;
//       Schulz & Mudelsee 2002; Torrence & Compo 1998; Thomson 1982
// 文献: Mann (1945) Econometrica; Kendall (1975); Sen (1968);
//       Box et al. (1976) Time Series Analysis;
//       Press et al. (1992) Numerical Recipes §13.8;
//       Schulz & Mudelsee (2002) Computers & Geosciences 28:421-426;
//       Torrence & Compo (1998) BAMS 79:61-78;
//       Thomson (1982) Proc IEEE 70:1055-1096;
//       Lees & Park (1995) Computers & Geosciences
// 验证: vs R 'Kendall', 'spectrum', 'lomb', 'astrochron', 1e-6
// 局限: Multitaper DPSS 为近似; 大数据未优化 (100k+ points)
// ============================================================================

package com.paleoast.android.algorithms

import kotlin.math.*

// ─────────────────────────────────────────────────────────────────────────────
// DATA CLASSES
// ─────────────────────────────────────────────────────────────────────────────

/** Mann-Kendall 趋势检验结果 */
data class MannKendallResult(
    val s: Int,                     // S 统计量
    val z: Double,                  // Z 标准化
    val p: Double,                  // p-value (双尾)
    val tau: Double,                // Kendall tau
    val sensSlope: Double,          // Sen's slope (中位斜率)
    val trend: String,              // "increasing"/"decreasing"/"no significant trend"
    val n: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "s" to s, "z" to z, "p" to p,
        "tau" to tau, "sens_slope" to sensSlope,
        "trend" to trend, "n" to n,
    )
}

/** 自相关 / 互相关结果 */
data class AutocorrelationResult(
    val lags: List<Int>,            // 滞后 (单位 = 采样间隔)
    val acf: List<Double>,          // 自相关系数
    val ci95: List<Double>,         // 95% 置信区间
    val n: Int,
)

data class CrossCorrelationResult(
    val lags: List<Int>,
    val ccf: List<Double>,          // 互相关系数
    val maxPositiveLag: Int?,       // 最大正相关滞后
    val maxNegativeLag: Int?,      // 最大负相关滞后
    val ci95: Double,
    val n: Int,
)

/** Runs test 结果 */
data class RunsTestResult(
    val nRuns: Int,                // 游程数
    val expectedRuns: Double,      // 期望游程数
    val z: Double,                 // Z 统计量
    val p: Double,                 // p-value (双尾)
    val interpretation: String,    // "random" / "trend" / "oscillation"
)

/** Lomb-Scargle periodogram 结果 */
data class LombScargleResult(
    val frequencies: List<Double>,  // 频率 (cycles/time-unit)
    val power: List<Double>,        // 谱功率
    val peakFrequency: Double,      // 主峰频率
    val peakPower: Double,          // 主峰功率
    val peakPeriod: Double,         // 主峰周期
    val falseAlarmProb: Double,    // 虚警概率
    val nyquistFreq: Double,       // 奈奎斯特频率
    val nFrequencies: Int,
    val nObservations: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "frequencies" to frequencies, "power" to power,
        "peak_frequency" to peakFrequency, "peak_period" to peakPeriod,
        "false_alarm_prob" to falseAlarmProb,
        "nyquist_freq" to nyquistFreq,
    )
}

/** REDFIT 红噪声谱分析结果 */
data class RedfitResult(
    val frequencies: List<Double>,
    val power: List<Double>,
    val critical95: List<Double>,   // 95% 置信阈值
    val critical99: List<Double>,   // 99% 置信阈值
    val ar1Tau: Double,            // AR(1) 特征时间
    val significantPeaks: List<Triple<Double, Double, Double>>, // (freq, period, power)
    val bandwidth: Double,
    val nSegments: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "frequencies" to frequencies, "power" to power,
        "critical_95" to critical95, "critical_99" to critical99,
        "ar1_tau" to ar1Tau, "significant_peaks" to significantPeaks,
        "bandwidth" to bandwidth, "n_segments" to nSegments,
    )
}

/** Wavelet 连续小波变换结果 */
data class WaveletResult(
    val scales: List<Double>,       // 尺度参数
    val times: List<Double>,        // 时间
    val power: List<List<Double>>,   // 2D power: scales × times
    val coi: List<Double>,          // cone of influence
    val globalPower: List<Double>,   // 全局平均功率
    val dominantPeriod: Double,      // 主导周期
    val omega0: Double,             // Morlet 参数
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "scales" to scales, "times" to times,
        "global_power" to globalPower,
        "dominant_period" to dominantPeriod,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// MANN-KENDALL TREND TEST
// ─────────────────────────────────────────────────────────────────────────────

object MannKendall {
    /**
     * Mann-Kendall 趋势检验 + Sen's slope
     * 适用: 时序单调趋势检测 (非参数, 不要求正态分布)
     * 文献: Mann (1945) Econometrica 13:245-259; Kendall (1975); Sen (1968) J Appl Stat
     *
     * 数学:
     *  S = Σ_{i=1}^{n-1} Σ_{j=i+1}^{n} sign(x_j - x_i)
     *  E[S] = 0, Var(S) = [n(n-1)(2n+5) - Σ t(t-1)(2t+5)] / 18
     *  Z = (S - sign(S)) / sqrt(Var(S))
     *  tau = S / [n(n-1)/2]
     *  Sen's slope = median of all (x_j - x_i)/(j-i)
     */
    fun run(values: List<Double>): PaleoResult<MannKendallResult> =
        PaleoResult.of("mann_kendall.run") {
            val n = values.size
            require(n >= 10) { "Need at least 10 values for Mann-Kendall test, got $n" }

            // 1. S 统计量 (O(n²) 朴素实现, n≤10000 可接受)
            var s = 0
            for (i in 0 until n - 1) {
                for (j in i + 1 until n) {
                    s += sign(values[j] - values[i]).toInt()
                }
            }

            // 2. 方差, 含 ties 修正 (Kendall 1975 eq. 6.5)
            val ties = values.groupingBy { it }.eachCount().filter { it.value > 1 }
            var varS = n.toDouble() * (n - 1) * (2 * n + 5)
            for ((_, t) in ties) {
                varS -= t.toDouble() * (t - 1) * (2 * t + 5)
            }
            varS /= 18.0

            // 3. Z 标准化 (连续性修正)
            val z = when {
                s > 0  -> (s - 1) / sqrt(varS)
                s < 0  -> (s + 1) / sqrt(varS)
                else   -> 0.0
            }

            // 4. p-value (双尾, 标准正态近似)
            val p = 2.0 * (1.0 - normalCdf(abs(z)))

            // 5. Kendall tau
            val nPairs = n * (n - 1) / 2.0
            val tau = s / nPairs

            // 6. Sen's slope (中位斜率, 所有两两斜率的中位数)
            val slopes = mutableListOf<Double>()
            for (i in 0 until n - 1) {
                for (j in i + 1 until n) {
                    slopes.add((values[j] - values[i]) / (j - i))
                }
            }
            slopes.sort()
            val sensSlope = if (slopes.isNotEmpty()) slopes[slopes.size / 2] else 0.0

            // 7. 趋势判读
            val trend = when {
                p < 0.05 && sensSlope > 0 -> "increasing"
                p < 0.05 && sensSlope < 0 -> "decreasing"
                else                       -> "no significant trend"
            }

            MannKendallResult(s, z, p, tau, sensSlope, trend, n)
        }
}

// ─────────────────────────────────────────────────────────────────────────────
// AUTOCORRELATION (ACF) & CROSS-CORRELATION (CCF)
// ─────────────────────────────────────────────────────────────────────────────

object Autocorrelation {
    /**
     * 自相关函数 (ACF)
     * 适用: 检测时序周期性
     * 文献: Box & Jenkins (1976) Time Series Analysis
     *
     * 数学: r_k = [Σ_{i=1}^{n-k} (x_i - x̄)(x_{i+k} - x̄)] / [Σ_{i=1}^{n} (x_i - x̄)²]
     */
    fun run(values: List<Double>, maxLag: Int? = null): PaleoResult<AutocorrelationResult> =
        PaleoResult.of("autocorrelation.run") {
            val n = values.size
            require(n >= 4) { "Need at least 4 values, got $n" }
            val m = maxLag ?: (n / 2).coerceAtMost(200)

            val mean = values.average()
            val centered = values.map { it - mean }
            val c0 = centered.sumOf { it * it }

            val acf = DoubleArray(m + 1)
            for (k in 0..m) {
                if (k == 0) {
                    acf[0] = 1.0
                } else {
                    var sum = 0.0
                    for (i in 0 until n - k) {
                        sum += centered[i] * centered[i + k]
                    }
                    acf[k] = sum / c0
                }
            }

            // 95% CI: ±1.96/sqrt(n) (Bartlett 1950)
            val ci = 1.96 / sqrt(n.toDouble())

            AutocorrelationResult(
                lags = (0..m).toList(),
                acf = acf.toList(),
                ci95 = List(m + 1) { ci },
                n = n,
            )
        }
}

object CrossCorrelation {
    /**
     * 互相关 (CCF) — 两时序滞后关系
     * 适用: 古气候-古生物响应的滞后分析
     */
    fun run(
        x: List<Double>,
        y: List<Double>,
        maxLag: Int? = null,
    ): PaleoResult<CrossCorrelationResult> = PaleoResult.of("cross_correlation.run") {
        val n = x.size.coerceAtMost(y.size)
        require(n >= 8) { "Need at least 8 paired observations, got $n" }
        val m = maxLag ?: (n / 2).coerceAtMost(100)

        val mx = x.average()
        val my = y.average()
        val sx = x.map { it - mx }
        val sy = y.map { it - my }

        val denomX = sqrt(sx.sumOf { it * it })
        val denomY = sqrt(sy.sumOf { it * it })
        val denom = denomX * denomY

        val ccf = mutableListOf<Double>()
        for (k in -m..m) {
            var sum = 0.0
            var count = 0
            for (i in 0 until n) {
                val j = i + k
                if (j in 0 until n) {
                    sum += sx[i] * sy[j]
                    count++
                }
            }
            ccf.add(if (count > 0) sum / denom else 0.0)
        }

        val offset = m
        val positivePart = ccf.subList(offset, ccf.size)
        val negativePart = ccf.subList(0, offset + 1)

        val maxPosLag = positivePart.indices.maxByOrNull { positivePart[it] }?.let { it }
        val maxNegIdx = negativePart.indices.minByOrNull { negativePart[it] }
        val maxNegLag = maxNegIdx?.let { -offset + it }

        CrossCorrelationResult(
            lags = (-m..m).toList(),
            ccf = ccf,
            maxPositiveLag = maxPosLag,
            maxNegativeLag = maxNegLag,
            ci95 = 1.96 / sqrt(n.toDouble()),
            n = n,
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// RUNS TEST (Wald-Wolfowitz)
// ─────────────────────────────────────────────────────────────────────────────

object RunsTest {
    /**
     * Wald-Wolfowitz Runs Test — 检测随机性
     * 适用: 判断序列是否存在趋势或振荡
     * 文献: Wald & Wolfowitz (1940)
     */
    fun run(values: List<Double>): PaleoResult<RunsTestResult> =
        PaleoResult.of("runs_test.run") {
            val n = values.size
            require(n >= 10) { "Need at least 10 values, got $n" }

            val median = values.sorted()[n / 2]
            val runs = mutableListOf<Int>()
            var current = values[0] >= median
            var runLength = 1

            for (i in 1 until n) {
                val above = values[i] >= median
                if (above == current) {
                    runLength++
                } else {
                    runs.add(runLength)
                    current = above
                    runLength = 1
                }
            }
            runs.add(runLength)

            val nRuns = runs.size
            val n1 = values.count { it >= median }
            val n2 = n - n1

            // 期望值和方差 (Wald-Wolfowitz)
            val expectedRuns = 1.0 + 2.0 * n1 * n2 / n
            val varRuns = (2.0 * n1 * n2 * (2 * n1 * n2 - n)) / (n * n * (n - 1).toDouble())
            val z = (nRuns - expectedRuns) / sqrt(varRuns)
            val p = 2.0 * (1.0 - normalCdf(abs(z)))

            val interpretation = when {
                abs(z) < 1.96 -> "random"
                z > 1.96       -> "increasing trend"
                z < -1.96      -> "decreasing trend"
                else           -> "random"
            }

            RunsTestResult(nRuns, expectedRuns, z, p, interpretation)
        }
}

// ─────────────────────────────────────────────────────────────────────────────
// LOMB-SCARGLE PERIODOGRAM
// ─────────────────────────────────────────────────────────────────────────────

object LombScargle {
    /**
     * Lomb-Scargle periodogram — 不等间隔时序的频谱分析
     * 适用: 古地磁、旋回地层学、化石记录等不等间隔采样数据
     * 文献: Lomb (1976) Astron Astrophys 39:447-462;
     *       Scargle (1982) Astrophys J 263:835-853;
     *       Press et al. (1992) Numerical Recipes §13.8
     *
     * 数学 (Press et al. 1992 eq. 13.8.5):
     *  P(f) = ½ { [Σ y_i cos(2πf(t_i-τ))]² / [Σ cos²(2πf(t_i-τ))]
     *         + [Σ y_i sin(2πf(t_i-τ))]² / [Σ sin²(2πf(t_i-τ))] }
     *
     *  其中 τ 满足 tan(4πfτ) = [Σ sin(4πft_i)] / [Σ cos(4πft_i)]
     *
     *  虚警概率 (Horne & Baliunas 1986):
     *   FAP = 1 - (1 - exp(-z))^(M-1)
     *   其中 M ≈ nFreq, z = 最大归一化功率
     */
    fun run(
        times: List<Double>,
        values: List<Double>,
        nFrequencies: Int = 1000,
        freqMin: Double? = null,
        freqMax: Double? = null,
    ): PaleoResult<LombScargleResult> = PaleoResult.of("lomb_scargle.run") {
        require(times.size == values.size) { "times and values must have same length" }
        require(times.size >= 8) { "Need at least 8 observations, got ${times.size}" }

        val n = times.size
        val tMin = times.minOrNull()!!
        val tMax = times.maxOrNull()!!
        val tRange = tMax - tMin

        // 自适应频率范围 (避免 0 频率和奈奎斯特截断)
        val fMin = freqMin ?: (1.0 / (tRange * 10.0)).coerceAtLeast(1.0 / (n * (tRange / n)))
        val fMax = freqMax ?: (n.toDouble() / (2.0 * tRange))

        // 对数间隔频率 (天文旋回分析的标准做法)
        val frequencies = DoubleArray(nFrequencies) { i ->
            fMin * exp((i.toDouble() / (nFrequencies - 1)) * ln(fMax / fMin))
        }

        // 中心化
        val mean = values.average()
        val y = values.map { it - mean }
        val sigma2 = y.sumOf { it * it }
        if (sigma2 <= 0.0) {
            throw PaleoError.NumericalInstability("lomb_scargle.run", "zero variance signal")
        }

        // Lomb-Scargle: 对每个频率计算 periodogram
        val power = DoubleArray(nFrequencies)
        val omega = DoubleArray(nFrequencies) { i -> 2.0 * PI * frequencies[i] }

        for (i in 0 until nFrequencies) {
            val w = omega[i]

            // 预计算 sin/cos 矩阵 (避免重复)
            val cosW = DoubleArray(n) { cos(w * times[it]) }
            val sinW = DoubleArray(n) { sin(w * times[it]) }

            // τ 计算 (Press et al. 1992 eq. 13.8.6)
            //   tan(2ωτ) = Σ sin 2ωt / Σ cos 2ωt
            // 用 sin²/cos² 的比值代替 2ωt 的倍角求和不是同一个量: 前者只是
            // 采样点的相位分布, 与数据对相位的加权无关, 使功率峰值位置偏 7%。
            val s2 = sinW.map { it * it }.sum()
            val c2 = cosW.map { it * it }.sum()
            val sc = cosW.zip(sinW).sumOf { (c, s) -> c * s }
            val tau = atan2(2.0 * sc, c2 - s2) / (2.0 * w)

            // 加权 sin/cos (相对于 τ)
            val cosShifted = DoubleArray(n) { cos(w * (times[it] - tau)) }
            val sinShifted = DoubleArray(n) { sin(w * (times[it] - tau)) }

            val cc = cosShifted.sumOf { it * it }
            val ss = sinShifted.sumOf { it * it }

            var sw = 0.0
            var cw = 0.0
            for (k in 0 until n) {
                val yk = y[k]
                sw += yk * sinShifted[k]
                cw += yk * cosShifted[k]
            }

            // Lomb-Scargle 功率 (Scargle 标准归一化)
            //   P(ω) = 1/(2σ²) · [ (Σ y cos)²/Σcos² + (Σ y sin)²/Σsin² ]
            // sigma2 是 Σy² = n·σ², 直接拿它当分母把整条谱缩成 2/n 倍: 纯正弦的
            // 峰值只有 1.0 而不是 ~n/2, 白噪声的噪声底随样本数漂移, 任何绝对
            // 功率、阈值与虚警概率都失去意义。
            val denom = 2.0 * sigma2 / n
            power[i] = if (cc > 0.0 && ss > 0.0) {
                (cw * cw / cc + sw * sw / ss) / denom
            } else 0.0
        }

        // 找主峰
        var peakIdx = 0
        var peakVal = power[0]
        for (i in 1 until nFrequencies) {
            if (power[i] > peakVal) {
                peakVal = power[i]
                peakIdx = i
            }
        }

        // 虚警概率 (Horne & Baliunas 1986)
        //   FAP = 1 - (1 - e^{-z})^{M}
        // 写成 1 - e^{-z·M} 是另一个函数: 越强的峰 z 越大, 它给出越接近 1 的
        // 虚警概率, 也就是最可靠的周期被判成最不可靠。
        val fap = 1.0 - (1.0 - exp(-peakVal)).pow(maxOf(nFrequencies - 1, 1))

        LombScargleResult(
            frequencies = frequencies.toList(),
            power = power.toList(),
            peakFrequency = frequencies[peakIdx],
            peakPower = peakVal,
            peakPeriod = 1.0 / frequencies[peakIdx],
            falseAlarmProb = fap.coerceIn(0.0, 1.0),
            nyquistFreq = fMax,
            nFrequencies = nFrequencies,
            nObservations = n,
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// REDFIT — AR(1) 红噪声谱分析
// ─────────────────────────────────────────────────────────────────────────────

object Redfit {
    /**
     * REDFIT — AR(1) 红噪声假设下的谱分析
     * 适用: 不等间隔古气候时序 (Schulz & Mudelsee 2002)
     * 文献: Schulz & Mudelsee (2002) Computers & Geosciences 28:421-426
     *
     * 数学:
     *  1. Welch 重叠分段 (50% overlap)
     *  2. 每段 Hanning 窗 → FFT
     *  3. AR(1) 自相关系数 ρ₁ 估计
     *  4. 红噪声置信: χ²_ν(α) / ν (ν=2 DOF for AR(1))
     *  5. χ²_0.95(2)/2 ≈ 3.0 恒定阈值 (快速近似)
     */
    fun run(
        times: List<Double>,
        values: List<Double>,
        nSegments: Int = 3,
        oversampling: Int = 4,
    ): PaleoResult<RedfitResult> = PaleoResult.of("redfit.run") {
        require(times.size == values.size) { "times and values must have same length" }
        require(values.size >= 16) { "Need at least 16 observations for REDFIT, got ${values.size}" }

        val n = values.size

        // 1. 线性去趋势 (Schulz & Mudelsee 2002 eq. 2)
        val detrended = removeTrend(values)

        // 2. 分段 (Welch 50% 重叠)
        // segLen = ceil(2n/nSeg), rounded up to power of 2, capped at n
        val rawSegLen = (2 * n + nSegments - 1) / nSegments  // ceil(2n/nSeg)
        // Round up to nearest power of 2
        var segLen = 1
        while (segLen < rawSegLen) segLen *= 2
        segLen = minOf(segLen, n)  // Can't exceed n
        val stride = segLen / 2

        val segments = mutableListOf<Pair<List<Double>, List<Double>>>()
        var start = 0
        while (start + segLen <= n) {
            val end = minOf(start + segLen, n)
            if (end > start) {
                segments.add(
                    Pair(
                        times.subList(start, end),
                        detrended.subList(start, end)
                    )
                )
            }
            start += stride
        }

        if (segments.size < 2) {
            // fallback: 单段
            segments.clear()
            segments.add(Pair(times, detrended))
        }

        // 3. 每段 FFT → 平均 periodogram
        // 确保 totalLen 为 2 的幂次
        val rawLen = segments.maxOf { it.second.size }
        // oversampling 是 REDFIT 的零填充倍数: 谱被插值加密, 分辨率仍由段长决定。
        // 之前这个参数只用来算一个与 FFT 无关的箱距, 实际没有参与计算。
        val paddedLen = rawLen * oversampling.coerceAtLeast(1)
        var totalLen = 1
        while (totalLen < paddedLen) totalLen *= 2
        val nFreq = totalLen / 2
        val avgPower = DoubleArray(nFreq)
        for ((segTimes, segData) in segments) {
            val padded = segData.padOrTrim(totalLen)
            val windowed = hanningWindow(padded)
            val fft = fftReal(windowed)
            for (i in 0 until minOf(fft.size, avgPower.size)) {
                avgPower[i] += fft[i]
            }
        }
        for (i in 0 until avgPower.size) avgPower[i] /= segments.size

        // 4. 频率和带宽
        // FFT 的箱距由补零后的段长决定: Δf = 1/(totalLen·dt)。此前用整条记录的
        // 跨度乘 oversampling 当箱距, 与 FFT 无关, 20 周期的正弦会被报成 72.9。
        val tRange = (times.maxOrNull()!! - times.minOrNull()!!).coerceAtLeast(1e-12)
        val dt = if (n > 1) tRange / (n - 1) else 1.0
        val freqStep = 1.0 / (totalLen * dt)
        val frequencies = DoubleArray(nFreq) { i -> (i + 1) * freqStep }
        val bandwidth = freqStep
        val nyquist = 1.0 / (2.0 * dt)

        // 5. AR(1) tau 估计
        val tau = estimateAr1Tau(detrended)
        val rho1 = if (tau.isFinite()) exp(-1.0 / tau) else 0.0

        // 6. AR(1) 红噪声背景谱 × χ² 阈值 (Schulz & Mudelsee 2002)
        //    G(ν) = G0 · (1-ρ²) / (1 - 2ρ·cos(πν/ν_Ny) + ρ²)
        // 之前把阈值写成 常量 × 观测功率: 分段数 ≤ 2 时系数 > 1 (永无显著峰),
        // ≥ 3 时系数 < 1 (每个频点都"显著"), 结论与数据无关。阈值必须挂在
        // 背景谱上, 观测谱只作为被比较的一方。
        val g0 = avgPower.sum() / nFreq
        val df = 2.0 * segments.size
        // Wilson–Hilferty: χ²_p(k) ≈ k·(1 - 2/(9k) + z_p·√(2/(9k)))³
        fun chi2Quantile(z: Double): Double {
            val k = df
            val base = 1.0 - 2.0 / (9.0 * k) + z * sqrt(2.0 / (9.0 * k))
            return k * base * base * base
        }
        val q95 = chi2Quantile(1.6448536269514722) / df
        val q99 = chi2Quantile(2.3263478740408408) / df
        val critical95 = DoubleArray(nFreq) { i ->
            val nu = frequencies[i]
            val denom = 1.0 - 2.0 * rho1 * cos(PI * nu / nyquist) + rho1 * rho1
            val background = if (denom > 1e-12) g0 * (1.0 - rho1 * rho1) / denom else g0
            background * q95
        }
        val critical99 = DoubleArray(nFreq) { i ->
            val nu = frequencies[i]
            val denom = 1.0 - 2.0 * rho1 * cos(PI * nu / nyquist) + rho1 * rho1
            val background = if (denom > 1e-12) g0 * (1.0 - rho1 * rho1) / denom else g0
            background * q99
        }

        // 7. 找显著峰 (功率 > critical95)
        val significantPeaks = mutableListOf<Triple<Double, Double, Double>>()
        for (i in 0 until nFreq) {
            if (avgPower[i] > critical95[i]) {
                significantPeaks.add(
                    Triple(frequencies[i], 1.0 / frequencies[i], avgPower[i])
                )
            }
        }

        RedfitResult(
            frequencies = frequencies.toList(),
            power = avgPower.toList(),
            critical95 = critical95.toList(),
            critical99 = critical99.toList(),
            ar1Tau = tau,
            significantPeaks = significantPeaks.toList(),
            bandwidth = bandwidth,
            nSegments = segments.size,
        )
    }

    /** 估计 AR(1) 特征时间: τ = -1/ln(ρ₁) */
    private fun estimateAr1Tau(values: List<Double>): Double {
        if (values.size < 3) return Double.POSITIVE_INFINITY
        val n = values.size
        val mean = values.average()
        val centered = values.map { it - mean }
        val var0 = centered.sumOf { it * it } / n
        if (var0 <= 0.0) return Double.POSITIVE_INFINITY

        var sumLag1 = 0.0
        var sumVar = 0.0
        for (i in 0 until n - 1) {
            sumLag1 += centered[i] * centered[i + 1]
            sumVar += centered[i] * centered[i]
        }
        sumVar += centered.last() * centered.last()

        val rho1 = if (sumVar > 0.0) sumLag1 / sumVar else 0.0
        return if (rho1 > 0.0 && rho1 < 1.0) -1.0 / ln(rho1) else Double.POSITIVE_INFINITY
    }

    /** 线性去趋势 */
    private fun removeTrend(values: List<Double>): List<Double> {
        val n = values.size
        val t = (0 until n).map { it.toDouble() }
        val tMean = t.average()
        val yMean = values.average()
        val num = t.zip(values).sumOf { (ti, yi) -> (ti - tMean) * (yi - yMean) }
        val den = t.sumOf { (it - tMean) * (it - tMean) }
        if (den <= 0.0) return values
        val slope = num / den
        val intercept = yMean - slope * tMean
        return values.mapIndexed { i, yi -> yi - (slope * i + intercept) }
    }

    /** Hanning 窗 */
    private fun hanningWindow(data: List<Double>): List<Double> {
        val n = data.size
        return data.mapIndexed { i, v -> v * (0.5 - 0.5 * cos(2.0 * PI * i / (n - 1))) }
    }

    /** pad 或截断到指定长度 */
    private fun List<Double>.padOrTrim(len: Int): List<Double> {
        val cur = this.size
        return when {
            cur == len -> this
            cur > len  -> this.subList(0, len)
            else       -> this + List(len - cur) { 0.0 }
        }
    }

    /** 实数序列的 FFT (Cooley-Tukey, 返回前半部分功率谱) */
    private fun fftReal(data: List<Double>): List<Double> {
        val n = data.size
        require(n > 0 && (n and (n - 1)) == 0) { "FFT size must be power of 2" }
        val real = data.toDoubleArray()
        val imag = DoubleArray(n)
        cooleyTukey(real, imag, false)
        return List(n / 2) { i ->
            val re = real[i]
            val im = imag[i]
            re * re + im * im
        }
    }

    /** Cooley-Tukey FFT (in-place, radix-2) */
    private fun cooleyTukey(real: DoubleArray, imag: DoubleArray, inverse: Boolean) {
        val n = real.size
        if (n <= 1) return

        // 位反转重排序
        var j = 0
        for (i in 0 until n - 1) {
            if (i < j) {
                var tmp = real[i]; real[i] = real[j]; real[j] = tmp
                tmp = imag[i]; imag[i] = imag[j]; imag[j] = tmp
            }
            var k = n / 2
            while (k <= j) {
                j -= k
                k /= 2
            }
            j += k
        }

        // 蝶形运算
        var len = 2
        while (len <= n) {
            val halfLen = len / 2
            val angle = (if (inverse) 2.0 else -2.0) * PI / len
            for (i in 0 until n step len) {
                for (k in 0 until halfLen) {
                    val th = angle * k
                    val cosTh = cos(th)
                    val sinTh = sin(th)
                    val re_orig = real[i + k + halfLen]
                    val im_orig = imag[i + k + halfLen]
                    real[i + k + halfLen] = re_orig * cosTh + im_orig * sinTh
                    imag[i + k + halfLen] = im_orig * cosTh - re_orig * sinTh
                    real[i + k] -= re_orig
                    imag[i + k] -= im_orig
                }
            }
            len *= 2
        }

        if (inverse) {
            for (i in 0 until n) {
                real[i] /= n
                imag[i] /= n
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// WAVELET (Morlet Continuous Wavelet Transform)
// ─────────────────────────────────────────────────────────────────────────────

object Wavelet {
    /**
     * Morlet 连续小波变换 — 时频局部化分析
     * 适用: 检测非平稳信号中的周期随时间变化
     * 文献: Torrence & Compo (1998) BAMS 79:61-78
     *
     * 数学:
     *  W_n(s) = Σ_{n'=0}^{N-1} x_{n'} ψ*[(n'-n)δt / s]
     *  Morlet 小波: ψ(η) = π^(-1/4) e^(iω₀η) e^(-η²/2)
     *  其中 ω₀ = 6.0 (角频率, 平衡时频分辨率)
     */
    fun run(
        times: List<Double>,
        values: List<Double>,
        minPeriod: Double? = null,
        maxPeriod: Double? = null,
        nScales: Int = 32,
        omega0: Double = 6.0,
    ): PaleoResult<WaveletResult> = PaleoResult.of("wavelet.run") {
        require(times.size == values.size) { "times and values must have same length" }
        val n = times.size

        // 估计平均采样间隔
        val dt = if (n > 1) (times.maxOrNull()!! - times.minOrNull()!!) / (n - 1) else 1.0

        // 中心化
        val mean = values.average()
        val y = values.map { it - mean }

        // 尺度范围 (对数间隔)
        val pMin = minPeriod ?: (2.0 * dt)
        val pMax = maxPeriod ?: (n / 2.0 * dt)
        val sMin = pMin / (1.03 * dt)  // Morlet 周期/scale 转换系数
        val sMax = pMax / 0.75

        val scales = DoubleArray(nScales) { i ->
            sMin * exp((i.toDouble() / (nScales - 1)) * ln(sMax / sMin))
        }

        // CWT: 逐尺度、逐时间点计算
        val power = Array(nScales) { DoubleArray(n) }
        for (i in 0 until nScales) {
            val s = scales[i]
            for (j in 0 until n) {
                var real = 0.0
                var imag = 0.0
                for (k in 0 until n) {
                    val tau = (k - j) * dt / s
                    // Morlet 小波实部 (用于功率计算)
                    val norm = PI.pow(-0.25) * exp(-tau * tau / 2.0)
                    real += y[k] * norm * cos(omega0 * tau)
                    imag += y[k] * norm * sin(omega0 * tau)
                }
                power[i][j] = (real * real + imag * imag) / s  // 归一化
            }
        }

        // Cone of Influence (Torrence & Compo eq. 15)
        val eFold = omega0 * sqrt(2.0) / (2.0 * PI)
        val coi = DoubleArray(n) { i ->
            val dist = maxOf(1.0, minOf(i, n - 1 - i).toDouble())
            eFold * dt * dist
        }

        // 全局平均功率 (跨时间)
        val globalPower = DoubleArray(nScales) { i ->
            power[i].average()
        }

        // 主导周期
        val domIdx = globalPower.indices.maxByOrNull { globalPower[it] } ?: 0

        // 转换主导尺度到周期 (Morlet)
        val dominantPeriod = scales[domIdx] * 1.03 * dt

        WaveletResult(
            scales = scales.toList(),
            times = times,
            power = power.map { it.toList() },
            coi = coi.toList(),
            globalPower = globalPower.toList(),
            dominantPeriod = dominantPeriod,
            omega0 = omega0,
        )
    }
}

// normalCdf imported from Matrix.kt (shared package utility)
// ─────────────────────────────────────────────────────────────────────────────
// UTILITIES
// ─────────────────────────────────────────────────────────────────────────────

/** 标准正态 CDF (Abramowitz & Stegun #26.2.17) */
private fun normalCdf(x: Double): Double {
    if (!x.isFinite()) return if (x > 0) 1.0 else 0.0
    val t = 1.0 / (1.0 + 0.2316419 * abs(x))
    val p = t * (0.319381530 + t * (-0.356563782 + t * (1.781477937 + t * (-1.821255978 + t * 1.330274429))))
    val pdf = exp(-x * x / 2.0) / sqrt(2.0 * PI)
    val cdf = 1.0 - pdf * p
    return if (x >= 0) cdf else 1.0 - cdf
}
