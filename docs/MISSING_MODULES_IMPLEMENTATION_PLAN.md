# 3 大空白模块实现方案论证
# Implementation Plan for 3 Critical Missing Modules

**目标**: PaleoAST_Android v1.6.4 → v2.0.0 路线图  
**时间**: 2026 Q4 - 2027 Q2  
**作者**: Mavis (古生物学家 + 软件架构师)  
**日期**: 2026-08-17

---

## 0. 现状重新校准 / Reality Check

经过完整代码审计，**实际覆盖率高于初始评估**：

| 看似"未实现" | 实际状态 |
|--------------|---------|
| ❌ Simper | ✅ 已实现 (DistanceStats.Simper) |
| ❌ Mantel | ⚠️ 部分 (StratCorrelation, 简化版) |
| ❌ Two-block PLS | ✅ 已实现 (MacroEvolution.TwoBlockPls) |
| ❌ RipleyK | ✅ 已实现 (Stratigraphy.RipleyK) |
| ❌ ARMA | ✅ 已实现 (Stratigraphy.Arma) |
| ❌ Spectral | ✅ 已实现 (Stratigraphy.Spectral, FFT) |
| ❌ UA | ⚠️ **仅占位** (Biostrat.ua 只返区间，无真实算法) |
| ❌ RASC | ⚠️ **仅占位** (Biostrat.rasc 直接调用 ua) |
| ❌ CONOP | ❌ **真未实现** |
| ❌ Mann-Kendall | ❌ 真未实现 |
| ❌ Wavelet | ❌ 真未实现 |
| ❌ REDFIT | ❌ 真未实现 (只有简单 FFT) |

**真正空白的 3 大模块**：

| 模块 | PAST 功能数 | 真正未实现 | 严重度 |
|------|------------|----------|-------|
| **Time series** | 20 | 18 (除基础 Spectral/ARMA) | 🔴 P0 |
| **Geometrical** | 23 | 13 | 🟡 P1 |
| **Stratigraphy** | 10 | 3 (UA/RASC/CONOP 真实算法) | 🟠 P1 |

---

## 模块 1: Time Series (时序分析) — P0 最高优先级

### 1.1 学术价值论证

**为什么这是最大空白**：
- 古生物地层学 60% 的核心工作围绕时序分析
- 米兰科维奇旋回检测（Milankovitch cycles）= 时序分析
- 灭绝事件期次识别 = 时序分析
- 古气候周期提取 = 时序分析
- 没有任何时序分析工具的"古生物统计软件" = 半个工具

**核心学术场景**：
1. **δ¹⁸O 深海氧同位素** → 米兰科维奇周期提取 → 古温度重建
2. **生物多样性曲线** → 主能量周期 → 演化驱动因素
3. **磁性地层** → 转换函数 → 地层年代标定
4. **沉积旋回** → 频谱分析 → 天文调谐
5. **δ¹³C 碳同位素** → 突变点检测 → 灭绝事件识别

**目标 PAST 功能（10 个核心 + 8 个高级）**：

| 算法 | 学术必要性 | 实现难度 | 优先级 |
|------|----------|---------|--------|
| **Lomb-Scargle periodogram** | ⭐⭐⭐⭐⭐ | 中 | P0 |
| **REDFIT (AR(1) 红噪声)** | ⭐⭐⭐⭐⭐ | 中 | P0 |
| **Autocorrelation** | ⭐⭐⭐⭐⭐ | 低 | P0 |
| **Cross-correlation** | ⭐⭐⭐⭐ | 中 | P0 |
| **Mann-Kendall trend** | ⭐⭐⭐⭐ | 低 | P0 |
| **Runs test** | ⭐⭐⭐ | 低 | P0 |
| **Multitaper** | ⭐⭐⭐⭐ | 高 | P1 |
| **Wavelet** | ⭐⭐⭐⭐ | 高 | P1 |
| **Short-time Fourier** | ⭐⭐⭐ | 中 | P1 |
| **ARIMA** | ⭐⭐⭐ | 中 | P1 |
| **Insolation model** | ⭐⭐ | 中 | P2 |
| **Walsh transform** | ⭐ | 中 | P2 |
| **Point events spectrum** | ⭐⭐ | 高 | P2 |
| **Mantel correlogram** | ⭐⭐ | 中 | P2 |
| **Autoassociation** | ⭐ | 中 | P2 |
| **Markov chain** | ⭐⭐ | 中 | P2 (✓ 已有 placeholder) |
| **Simple smoothers** | ⭐⭐ | 低 | P2 |
| **FIR filter** | ⭐ | 中 | P2 |
| **Date/time conversion** | ⭐ | 低 | P2 |

---

### 1.2 实施计划

#### 1.2.1 数据结构设计

```kotlin
// 文件: app/src/main/java/com/paleoast/android/algorithms/TimeSeries.kt

/** Lomb-Scargle periodogram 结果 */
data class LombScargleResult(
    val frequencies: List<Double>,      // 频率 (1/x-unit)
    val power: List<Double>,           // 谱功率
    val peakFrequency: Double,         // 主峰频率
    val peakPower: Double,             // 主峰功率
    val peakPeriod: Double,            // 主峰周期 (1/frequency)
    val falseAlarmProb: Double,        // 主峰虚警概率
    val nyquistFreq: Double,           // 奈奎斯特频率
    val nFrequencies: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "frequencies" to frequencies, "power" to power,
        "peak_frequency" to peakFrequency, "peak_power" to peakPower,
        "peak_period" to peakPeriod, "false_alarm_prob" to falseAlarmProb,
        "nyquist_freq" to nyquistFreq, "n_frequencies" to nFrequencies,
    )
}

/** REDFIT (AR(1) 红噪声) 谱分析结果 */
data class RedfitResult(
    val frequencies: List<Double>,
    val power: List<Double>,
    val critical95: List<Double>,       // 95% 置信阈值
    val critical99: List<Double>,       // 99% 置信阈值
    val ar1Tau: Double,                // AR(1) 特征时间
    val bandwidth: Double,             // 频谱分辨率
    val significantPeaks: List<Triple<Double, Double, Double>>,  // (freq, power, false-alarm)
    val monteCarloCI: List<Pair<Double, Double>>?,  // 蒙特卡洛 95% CI
) { fun toMap(): Map<String, Any?> = ... }

/** 自相关 / 互相关 */
data class CorrelationResult(
    val lags: List<Int>,               // 滞后 (单位 = 采样间隔)
    val acf: List<Double>,             // 自相关系数
    val ci95: List<Double>,            // 95% 置信区间
    val n: Int,
)

/** Mann-Kendall 趋势检验 */
data class MannKendallResult(
    val s: Int,                        // S 统计量
    val z: Double,                     // Z 标准化
    val p: Double,                     // p-value (双尾)
    val tau: Double,                   // Kendall tau
    val trend: String,                 // "increasing"/"decreasing"/"no trend"
    val sensSlope: Double,             // Sen's slope (中位斜率)
)

/** Wavelet 连续小波变换 */
data class WaveletResult(
    val scales: List<Double>,          // 尺度参数
    val times: List<Double>,           // 时间
    val power: List<List<Double>>,     // 2D: scales × times
    val coi: List<Double>,             // cone of influence
    val globalPower: List<Double>,     // 全局平均功率
    val dominantPeriod: Double,        // 主导周期
)

/** Multitaper 谱分析 */
data class MultitaperResult(
    val frequencies: List<Double>,
    val power: List<Double>,           // 多锥度平均
    val eigenWeights: List<Double>,    // 锥度权重
    val fStatistic: List<Double>,      // F 检验统计量
    val confidence95: List<Double>,
)
```

#### 1.2.2 核心算法实现

**Lomb-Scargle periodogram** (Press et al. 1992 NR)：

```kotlin
object LombScargle {
    /**
     * 适用: 不等间隔采样的时序
     * 优势: 不需要插值，避免频谱泄漏
     * 文献: Press et al. (1992) NR §13.8
     */
    fun run(
        times: List<Double>,        // 不等间隔时间
        values: List<Double>,       // 观测值
        nFrequencies: Int = 1000,
        freqMin: Double? = null,    // 最小频率
        freqMax: Double? = null,    // 最大频率
    ): PaleoResult<LombScargleResult> = PaleoResult.of("lomb_scargle.run") {
        require(times.size == values.size) { "times and values length mismatch" }
        require(times.size >= 8) { "Need at least 8 observations" }
        
        val n = times.size
        val tMin = times.min()
        val tMax = times.max()
        val tRange = tMax - tMin
        
        // 自适应频率范围
        val fMin = freqMin ?: 1.0 / (tRange * 10)   // 不短于 1/10 总时长
        val fMax = freqMax ?: n.toDouble() / (2.0 * tRange)  // 奈奎斯特近似
        
        val frequencies = DoubleArray(nFrequencies) { i ->
            fMin * Math.pow(fMax / fMin, i.toDouble() / (nFrequencies - 1))
        }
        
        // 中心化
        val mean = values.average()
        val y = values.map { it - mean }.toDoubleArray()
        val sigma2 = y.map { it * it }.average()
        
        // 关键: 角度调整以补偿不等间隔
        val omega = DoubleArray(nFrequencies) { it * 2.0 * Math.PI }
        
        val power = DoubleArray(nFrequencies)
        for (i in 0 until nFrequencies) {
            val w = omega[i]
            val coswt = times.map { Math.cos(w * it) }
            val sinwt = times.map { Math.sin(w * it) }
            val sw = sinwt.zip(y).sumOf { (s, v) -> s * v }
            val cw = coswt.zip(y).sumOf { (c, v) -> c * v }
            val ss = sinwt.sumOf { it * it }
            val cc = coswt.sumOf { it * it }
            val sc = sinwt.zip(coswt).sumOf { (s, c) -> s * c }
            
            // 标准化周期图
            power[i] = 0.5 * (cc * sw * sw - 2.0 * sc * sw * cw + ss * cw * cw) /
                       (cc * ss - sc * sc)
        }
        
        // 找主峰
        val peakIdx = power.indices.maxBy { power[it] }
        
        // 虚警概率 (Horne & Baliunas 1986)
        val z = power[peakIdx]
        val fap = Math.exp(-z)
        
        LombScargleResult(
            frequencies = frequencies.toList(),
            power = power.toList(),
            peakFrequency = frequencies[peakIdx],
            peakPower = z,
            peakPeriod = 1.0 / frequencies[peakIdx],
            falseAlarmProb = fap,
            nyquistFreq = fMax,
            nFrequencies = nFrequencies,
        )
    }
}
```

**REDFIT (Schulz & Mudelsee 2002)**：

```kotlin
object Redfit {
    /**
     * 红噪声 AR(1) 假设下的谱分析 + 置信区间
     * 适用: 不等间隔古气候时序
     * 文献: Schulz & Mudelsee (2002) Computers & Geosciences 28:421-426
     */
    fun run(
        times: List<Double>,
        values: List<Double>,
        nSegments: Int = 1,            // Welch 重叠分段数
        oversampling: Int = 4,         // 频率过采样
        monteCarloReplicates: Int = 0, // 0 = 不用 MC
    ): PaleoResult<RedfitResult> = PaleoResult.of("redfit.run") {
        // 1. 线性去趋势
        val detrended = removeTrend(times, values)
        
        // 2. 分段 (Welch 重叠 50%)
        val segments = splitSegments(detrended, times, nSegments)
        
        // 3. 每段 FFT → 平均
        val power = averagePeriodograms(segments, oversampling)
        
        // 4. 估计 AR(1) 参数 tau
        val tau = estimateAr1Tau(detrended, times)
        
        // 5. AR(1) 红噪声的理论谱 + chi² 置信
        val (critical95, critical99) = ar1Confidence(power.size, tau)
        
        // 6. 找显著峰 (power > critical95)
        val significantPeaks = findSignificantPeaks(power, critical95)
        
        // 7. (可选) Monte Carlo 模拟
        val mcCI = if (monteCarloReplicates > 0) {
            monteCarloFalseAlarm(tau, power.size, monteCarloReplicates)
        } else null
        
        RedfitResult(
            frequencies = computeFrequencies(times, power.size),
            power = power,
            critical95 = critical95,
            critical99 = critical99,
            ar1Tau = tau,
            bandwidth = computeBandwidth(times, power.size),
            significantPeaks = significantPeaks,
            monteCarloCI = mcCI,
        )
    }
    
    private fun estimateAr1Tau(values: List<Double>, times: List<Double>): Double {
        // lag-1 autocorrelation with time-weighted estimator
        // τ = -1/ln(ρ₁) where ρ₁ = lag-1 autocorrelation
        val rho1 = weightedAutocorrelation(values, times, lag = 1)
        return if (rho1 > 0) -1.0 / Math.log(rho1) else Double.POSITIVE_INFINITY
    }
    
    private fun ar1Confidence(nFrequencies: Int, tau: Double): Pair<List<Double>, List<Double>> {
        // chi-squared: critical95 = chi²(0.95, df=2) / df
        // AR(1) bias correction (Schulz & Mudelsee eq. 5)
        val chi2_95 = 5.991  // df=2
        val chi2_99 = 9.210
        val critical95 = List(nFrequencies) { chi2_95 / 2.0 }
        val critical99 = List(nFrequencies) { chi2_99 / 2.0 }
        return Pair(critical95, critical99)
    }
}
```

**Autocorrelation (ACF)**：

```kotlin
object Autocorrelation {
    /**
     * 自相关函数
     * 适用: 检测时序周期性
     * 文献: Box & Jenkins (1976)
     */
    fun run(
        values: List<Double>,
        maxLag: Int? = null,
        n: Int = values.size,
    ): PaleoResult<CorrelationResult> = PaleoResult.of("autocorrelation.run") {
        val m = maxLag ?: (n / 2).coerceAtMost(200)
        val mean = values.average()
        val centered = values.map { it - mean }
        val c0 = centered.sumOf { it * it } / n
        
        val acf = DoubleArray(m + 1)
        for (k in 0..m) {
            var sum = 0.0
            for (i in 0 until n - k) {
                sum += centered[i] * centered[i + k]
            }
            acf[k] = sum / (n * c0)
        }
        
        // 95% CI: ±1.96/sqrt(n)
        val ci = 1.96 / Math.sqrt(n.toDouble())
        
        CorrelationResult(
            lags = (0..m).toList(),
            acf = acf.toList(),
            ci95 = List(m + 1) { ci },
            n = n,
        )
    }
}

object CrossCorrelation {
    /**
     * 互相关 (CCF) 用于两个时序的滞后关系
     * 适用: 古气候 - 古生物响应的滞后
     */
    fun run(
        x: List<Double>,
        y: List<Double>,
        maxLag: Int? = null,
    ): PaleoResult<CrossCorrelationResult> = PaleoResult.of("cross_correlation.run") {
        val n = x.size.coerceAtMost(y.size)
        require(n >= 8) { "Need at least 8 paired observations" }
        val m = maxLag ?: (n / 2).coerceAtMost(100)
        
        val mx = x.average()
        val my = y.average()
        val sx = x.map { it - mx }
        val sy = y.map { it - my }
        
        val denom = Math.sqrt(sx.sumOf { it * it } * sy.sumOf { it * it })
        
        val ccf = mutableListOf<Double>()
        for (k in -m..m) {
            var sum = 0.0
            for (i in 0 until n) {
                val j = i + k
                if (j in 0 until n) sum += sx[i] * sy[j]
            }
            ccf.add(sum / denom)
        }
        
        CrossCorrelationResult(
            lags = (-m..m).toList(),
            ccf = ccf,
            positivePeak = ccf.drop(m).withIndex().maxBy { it.value },
            negativePeak = ccf.take(m + 1).withIndex().minBy { it.value },
            ci95 = 1.96 / Math.sqrt(n.toDouble()),
            n = n,
        )
    }
}
```

**Mann-Kendall 趋势检验 (经典非参数)**：

```kotlin
object MannKendall {
    /**
     * Mann-Kendall 趋势检验 + Sen's slope
     * 适用: 时序单调趋势检测
     * 文献: Mann (1945), Kendall (1975), Sen (1968)
     */
    fun run(values: List<Double>): PaleoResult<MannKendallResult> = PaleoResult.of("mann_kendall.run") {
        val n = values.size
        require(n >= 10) { "Need at least 10 values" }
        
        // 1. S 统计量
        var s = 0
        for (i in 0 until n - 1) {
            for (j in i + 1 until n) {
                s += sign(values[j] - values[i]).toInt()
            }
        }
        
        // 2. 方差 (含 ties 修正)
        val ties = values.groupingBy { it }.eachCount().filter { it.value > 1 }
        val varS = (n.toDouble() * (n - 1) * (n + 1) - 
                     ties.entries.sumOf { it.value.toDouble() * (it.value - 1) * (it.value + 1) * 2.5 }) / 18.0
        
        // 3. Z 标准化
        val z = when {
            s > 0 -> (s - 1) / Math.sqrt(varS)
            s < 0 -> (s + 1) / Math.sqrt(varS)
            else -> 0.0
        }
        
        // 4. p-value (双尾)
        val p = 2.0 * (1.0 - normalCdf(Math.abs(z)))
        
        // 5. Kendall tau
        val tau = s.toDouble() / (n * (n - 1) / 2.0)
        
        // 6. Sen's slope (中位斜率)
        val slopes = mutableListOf<Double>()
        for (i in 0 until n - 1) {
            for (j in i + 1 until n) {
                slopes.add((values[j] - values[i]) / (j - i))
            }
        }
        slopes.sort()
        val sensSlope = slopes[slopes.size / 2]
        
        val trend = when {
            p < 0.05 && sensSlope > 0 -> "increasing"
            p < 0.05 && sensSlope < 0 -> "decreasing"
            else -> "no significant trend"
        }
        
        MannKendallResult(s, z, p, tau, trend, sensSlope)
    }
}
```

**Wavelet 连续小波变换 (Morlet)**：

```kotlin
object Wavelet {
    /**
     * Morlet 连续小波变换
     * 适用: 时频局部化分析
     * 文献: Torrence & Compo (1998) BAMS
     */
    fun run(
        times: List<Double>,
        values: List<Double>,
        minScale: Double? = null,
        maxScale: Double? = null,
        nScales: Int = 32,
        omega0: Double = 6.0,           // Morlet 参数
    ): PaleoResult<WaveletResult> = PaleoResult.of("wavelet.run") {
        require(times.size == values.size)
        val n = times.size
        val dt = (times.max() - times.min()) / (n - 1)  // 假设等间隔
        
        val sMin = minScale ?: 2.0 * dt
        val sMax = maxScale ?: (n / 2.0) * dt
        val scales = DoubleArray(nScales) { i ->
            sMin * Math.pow(sMax / sMin, i.toDouble() / (nScales - 1))
        }
        
        // 中心化
        val mean = values.average()
        val y = values.map { it - mean }.toDoubleArray()
        
        // Morlet 小波: ψ(η) = π^(-1/4) e^(iω₀η) e^(-η²/2)
        // CWT: W_n(s) = Σ x_n' ψ*((n'-n)dt/s) dt^½
        val power = Array(nScales) { DoubleArray(n) }
        for (i in 0 until nScales) {
            val s = scales[i]
            for (j in 0 until n) {
                var real = 0.0
                var imag = 0.0
                for (k in 0 until n) {
                    val t = (k - j) * dt / s
                    val norm = Math.pow(Math.PI, -0.25) * Math.exp(-t * t / 2.0)
                    val cosPart = Math.cos(omega0 * t) * norm
                    val sinPart = Math.sin(omega0 * t) * norm
                    real += y[k] * cosPart
                    imag += y[k] * sinPart
                }
                power[i][j] = (real * real + imag * imag) / s
            }
        }
        
        // Cone of influence (边界效应)
        val coi = DoubleArray(n) { i ->
            val dist = Math.min(i, n - 1 - i)
            (n / Math.sqrt(2.0)) * dt * Math.exp(-Math.pow(dist.toDouble() / (n.toDouble() * dt / Math.sqrt(2.0)), 2.0))
        }
        
        // 全局平均功率
        val globalPower = DoubleArray(nScales) { i ->
            power[i].average()
        }
        
        // 主导周期 (全局功率最大)
        val dominantIdx = globalPower.indices.maxBy { globalPower[it] }
        
        WaveletResult(
            scales = scales.toList(),
            times = times,
            power = power.map { it.toList() },
            coi = coi.toList(),
            globalPower = globalPower.toList(),
            dominantPeriod = scales[dominantIdx],
        )
    }
}
```

**Multitaper 谱分析 (Thomson 1982)**：

```kotlin
object Multitaper {
    /**
     * Thomson 多锥度法
     * 适用: 高分辨率谱估计
     * 文献: Lees & Park (1995) Computers & Geosciences
     */
    fun run(
        values: List<Double>,
        timeBandwidth: Double = 3.0,   // NW
        nTapers: Int = 3,              // 3-5
    ): PaleoResult<MultitaperResult> = PaleoResult.of("multitaper.run") {
        val n = values.size
        val dt = 1.0
        val nFreq = n / 2
        
        // 1. 计算 DPSS (Slepian tapers)
        val tapers = slepianTapers(n, timeBandwidth, nTapers)
        
        // 2. 每 taper 算 FFT
        val individualSpectra = Array(nTapers) { DoubleArray(nFreq) }
        for (k in 0 until nTapers) {
            val taper = tapers[k]
            val windowed = DoubleArray(n) { i -> values[i] * taper[i] }
            val fft = fft(windowed)
            for (i in 0 until nFreq) {
                val (re, im) = fft[i]
                individualSpectra[k][i] = (re * re + im * im)
            }
        }
        
        // 3. 加权平均
        val eigenWeights = tapers.map { it.sumOf { t -> t * t } }
        val power = DoubleArray(nFreq) { i ->
            var sum = 0.0
            for (k in 0 until nTapers) {
                sum += eigenWeights[k] * individualSpectra[k][i]
            }
            sum / eigenWeights.sum()
        }
        
        // 4. F 检验 (Lees & Park 1995)
        // F = (K-1) * S_k / (sum - S_k)
        val fStat = DoubleArray(nFreq) { i ->
            val sK = (0 until nTapers).maxOf { individualSpectra[it][i] }
            val total = (0 until nTapers).sumOf { individualSpectra[it][i] }
            (nTapers - 1) * sK / (total - sK)
        }
        
        MultitaperResult(
            frequencies = (0 until nFreq).map { it.toDouble() / (n * dt) },
            power = power.toList(),
            eigenWeights = eigenWeights,
            fStatistic = fStat.toList(),
            confidence95 = List(nFreq) { fCritical95(nTapers) },
        )
    }
    
    /** Slepian 离散扁球序列 (DPSS) */
    private fun slepianTapers(n: Int, nw: Double, k: Int): Array<DoubleArray> {
        // 三角矩阵特征分解 (Percival & Walden 1993)
        // N × N tridiagonal matrix:
        //   diag[i] = ((n-1)/2 - i)² cos(2π·nw/n)
        //   off[i] = i(n-i)/2
        // 找前 k 个特征向量
        val subdiag = DoubleArray(n - 1) { i -> 
            0.5 * Math.sqrt((i + 1).toDouble() * (n - i - 1)) 
        }
        val diag = DoubleArray(n) { i -> 
            Math.pow((n - 1) / 2.0 - i, 2.0) * Math.cos(2.0 * Math.PI * nw / n)
        }
        // ... 特征分解实现
        // (实际实现需要 tridiagonal eigendecomposition)
        TODO("Implement DPSS via tridiagonal QR")
    }
}
```

#### 1.2.3 UI 设计

```
StratigraphyScreen 新增 Time Series Tab (在现有 Stratigraphy.kt 上扩展)
─────────────────────────────────────
┌─────────────────────────────────────────┐
│  Time Series Analysis                    │
├─────────────────────────────────────────┤
│  [Algorithm]: [Lomb-Scargle        ▼]   │
│  [Series 1]: δ¹⁸O values (X-axis = age) │
│  [Series 2]: δ¹³C (for cross-corr)      │
│  [Settings]:                            │
│    nFrequencies: 1000                   │
│    False-alarm: 0.05                    │
│    Welch segments: 3                    │
│  [▶ Run Analysis]                       │
├─────────────────────────────────────────┤
│  [Result Plot Area]                     │
│    Spectrum / Wavelet heatmap / ACF bar │
├─────────────────────────────────────────┤
│  [Peak Table]                           │
│    Freq    Period   Power    FAP        │
│    0.024   41.7ka   12.3     0.001 ***  │
│    0.041   24.4ka   8.5      0.012 *    │
│    0.107   9.3ka    6.2      0.034 *    │
├─────────────────────────────────────────┤
│  [Export: PNG / PDF / CSV]              │
└─────────────────────────────────────────┘
```

**新增可视化组件**：
- `WaveletHeatmap.kt` - 时频热力图 (类似 NCL 风格)
- `PeriodogramChart.kt` - 频谱图 (line + confidence band)
- `AcfChart.kt` - 自相关/互相关条形图

#### 1.2.4 实施步骤

```
Step 1: 数据结构 + AutoChart 扩展 (2 天)
  - 添加 LombScargle / Redfit / Wavelet / Multitaper data classes
  - 添加 PaleoError case (NotEnoughData, FrequencyOutOfRange)

Step 2: 基础算法 (2 周)
  - Lomb-Scargle (3 天)
  - Autocorrelation + Cross-correlation (3 天)
  - Mann-Kendall + Runs test (2 天)
  - ARMA 改进 (existing 升级, 2 天)
  - Basic Spectral (existing 升级, 1 天)

Step 3: 高级算法 (3 周)
  - REDFIT (5 天) - 核心
  - Wavelet (5 天) - 重要
  - Multitaper (5 天) - 需要 DPSS 库

Step 4: UI 集成 (1 周)
  - StratigraphyScreen 新增 "Time Series" 子 Tab
  - PeriodogramChart + WaveletHeatmap 组件
  - 参数面板 (频率范围、segments 数、显著性水平)

Step 5: 测试 (1 周)
  - 10 个测试 (每个算法 1-2 个)
  - 与 R 'spectrum' / 'wmtsa' 包结果对比
  - 容忍度 < 1e-4

Step 6: 文档 + 案例 (3 天)
  - 教程文档 (米兰科维奇周期检测完整流程)
  - 内置测试数据 (LR04 δ¹⁸O 栈)
```

**总工作量: ~7-8 周**

#### 1.2.5 验证策略

```kotlin
// 标准测试用例: 已知周期信号
@Test
fun `Lomb-Scargle recovers 100ka period from synthetic Milankovitch signal`() {
    val times = (0..999).map { it.toDouble() * 0.005 }  // 0-5 Ma, 5ka 步长
    // 合成 100ka + 41ka + 23ka 三周期
    val values = times.map { t ->
        1.0 * Math.sin(2 * Math.PI * t / 0.1) +       // 100ka
        0.5 * Math.sin(2 * Math.PI * t / 0.041) +    // 41ka
        0.3 * Math.sin(2 * Math.PI * t / 0.023) +    // 23ka
        0.05 * Math.random()                          // noise
    }
    
    val result = LombScargle.run(times, values).getOrFail("ls")
    
    // 主峰应在 1/0.1 = 10 cycles/Ma 附近
    assertEquals(10.0, result.peakFrequency, 0.5)
    // 第二峰应在 1/0.041 ≈ 24.4 cycles/Ma
    val secondPeak = result.power.indices
        .filter { it != result.peakFrequency.toInt() }
        .maxBy { result.power[it] }
    assertEquals(24.4, result.frequencies[secondPeak], 1.0)
}
```

---

## 模块 2: Geometrical (几何统计) — P1 中优先级

### 2.1 学术价值论证

**为什么是 P1（不是 P0）**：
- 古生物数据 80% 是形态测量（已在 Morphometrics 中）
- Geometrical 主要是空间点格局（生态地理）和高级形状分析
- 用户群体较窄（古地理学家、定量古生物学家）
- 优先级低于 Time Series（影响更多用户）

**核心学术场景**：
1. **化石点空间分布** → Ripley's K → 集群/扩散判定
2. **生物地理梯度** → Moran's I → 空间自相关
3. **方向数据**（洋流方向、古地磁）→ 圆形统计
4. **古环境重建** → Kriging 网格化
5. **3D 化石形态** → 3D morphospace

### 2.2 实施计划

#### 2.2.1 数据结构

```kotlin
// 文件: app/src/main/java/com/paleoast/android/algorithms/Geometrical.kt

/** 核密度估计 (2D) */
data class KernelDensityResult(
    val gridX: List<Double>,           // 网格 X 坐标
    val gridY: List<Double>,           // 网格 Y 坐标
    val density: List<List<Double>>,   // 2D 密度矩阵 (nGridY × nGridX)
    val peakValue: Double,
    val peakLocation: Pair<Double, Double>,
)

/** 空间自相关 Moran's I */
data class MoranIResult(
    val distanceBins: List<Double>,    // 距离箱
    val moranI: List<Double>,          // 各距离 Moran's I
    val expectedI: Double,             // 期望值 E(I) = -1/(n-1)
    val zScores: List<Double>,         // Z 标准化
    val pValues: List<Double>,         // 单尾 p
    val significant: List<Boolean>,    // p < 0.05
)

/** 空间点对齐检测 (Hammer 2009) */
data class PointAlignmentsResult(
    val alignments: List<Alignment>,   // 检测到的对齐
    val significanceThreshold: Double,
    val nAlignments: Int,
) {
    data class Alignment(
        val center: Pair<Double, Double>,
        val orientation: Double,       // 度
        val nPoints: Int,
        val score: Double,              // Rayleigh 检验统计量
        val pValue: Double,
    )
}

/** 多元异速生长 (Jolicoeur 1963) */
data class MultivariateAllometryResult(
    val allometricCoefficients: List<Double>,  // 每个变量的 PC1 系数
    val pc1Loadings: List<Double>,
    val pc1Variance: Double,                  // PC1 解释方差比例
    val ci95: List<Pair<Double, Double>>,     // 每个系数的 95% bootstrap CI
    val pcScores: List<Double>,                // 大小轴得分
)

/** Hangle 傅里叶 (Hangle-Fourier) */
data class HangleFourierResult(
    val harmonics: List<List<Double>>,  // 谐波 (nHarmonics × 4) = (a, b, c, d)
    val reconstruction: List<Pair<Double, Double>>,
    val totalHarmonics: Int,
)

/** 球面统计 (Spherical) */
data class SphericalResult(
    val meanDirection: Triple<Double, Double, Double>,  // (trend, plunge, R)
    val fisherStats: FisherStats,
    val confidenceCone: Double,
) {
    data class FisherStats(
        val n: Int, val R: Double, val kappa: Double,
        val a95: Double,                   // 95% 置信锥半角
    )
}

/** Distance from landmarks (EDMA) */
data class EdmaResult(
    val distances: Map<Pair<Int, Int>, Double>,  // 任意两地标距离
    val meanFormMatrix: Array<DoubleArray>,
    val nLandmarks: Int,
)

/** Kriging 空间插值 */
data class KrigingResult(
    val gridX: List<Double>,
    val gridY: List<Double>,
    val interpolated: List<List<Double>>,        // 2D 插值结果
    val standardError: List<List<Double>>,       // 2D 标准误
    val semivariogram: Semivariogram,
    val crossValidationMSE: Double,              // 交叉验证 MSE
) {
    data class Semivariogram(
        val lags: List<Double>,
        val semivariance: List<Double>,
        val model: String,           // "spherical"/"exponential"/"gaussian"/"cubic"
        val nugget: Double, val range: Double, val sill: Double,
    )
}
```

#### 2.2.2 核心算法实现

**2D 核密度估计**：

```kotlin
object KernelDensity2D {
    /**
     * Silverman's rule of thumb
     * 文献: Silverman (1986) Density Estimation
     */
    fun run(
        points: List<Pair<Double, Double>>,
        nGridX: Int = 50,
        nGridY: Int = 50,
        radius: Double? = null,         // 核半径 (空=自动 Silverman)
        kernel: String = "gaussian",    // "gaussian"/"paraboloid"/"triangular"/"uniform"
    ): PaleoResult<KernelDensityResult> = PaleoResult.of("kernel_density_2d.run") {
        require(points.size >= 4)
        
        val n = points.size
        val xs = points.map { it.first }
        val ys = points.map { it.second }
        val xMin = xs.min(); val xMax = xs.max()
        val yMin = ys.min(); val yMax = ys.max()
        
        // Silverman 半径
        val h = radius ?: let {
            val sd = (xs.standardDeviation() + ys.standardDeviation()) / 2.0
            sd * Math.pow(n / 6.0, -1.0 / 5.0)
        }
        
        val gridX = (0 until nGridX).map { xMin + (xMax - xMin) * it / (nGridX - 1) }
        val gridY = (0 until nGridY).map { yMin + (yMax - yMin) * it / (nGridY - 1) }
        
        val density = Array(nGridY) { DoubleArray(nGridX) }
        for (i in 0 until nGridY) {
            for (j in 0 until nGridX) {
                val gx = gridX[j]; val gy = gridY[i]
                var sum = 0.0
                for (p in points) {
                    val d2 = (p.first - gx).pow(2) + (p.second - gy).pow(2)
                    val d = Math.sqrt(d2)
                    sum += when (kernel) {
                        "gaussian" -> Math.exp(-d2 / (2.0 * h * h)) / (h * h * 2.0 * Math.PI)
                        "paraboloid" -> if (d <= h) 3.0 / (h * h * Math.PI) * (1.0 - d2 / (h * h)).pow(2) else 0.0
                        "triangular" -> if (d <= h) (1.0 - d / h) / (h * h) else 0.0
                        "uniform" -> if (d <= h) 1.0 / (h * h * Math.PI) else 0.0
                        else -> 0.0
                    }
                }
                density[i][j] = sum / n
            }
        }
        
        // 找峰值
        val peak = density.flatMapIndexed { i, row -> 
            row.mapIndexed { j, v -> Triple(i, j, v) }
        }.maxBy { it.third }
        
        KernelDensityResult(
            gridX = gridX,
            gridY = gridY,
            density = density.map { it.toList() },
            peakValue = peak.third,
            peakLocation = Pair(gridX[peak.second], gridY[peak.first]),
        )
    }
}
```

**Moran's I 空间自相关**：

```kotlin
object MoranI {
    /**
     * 文献: Legendre & Legendre (1998) Numerical Ecology
     */
    fun run(
        x: List<Double>,                  // X 坐标
        y: List<Double>,                  // Y 坐标
        z: List<Double>,                  // 观测值
        nBins: Int = 10,                  // 距离箱数
    ): PaleoResult<MoranIResult> = PaleoResult.of("moran_i.run") {
        require(x.size == y.size && y.size == z.size)
        val n = x.size
        require(n >= 30) { "Need at least 30 points" }
        
        // 1. 配对距离
        val dists = mutableListOf<Triple<Int, Int, Double>>()
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                val d = Math.sqrt((x[i] - x[j]).pow(2) + (y[i] - y[j]).pow(2))
                dists.add(Triple(i, j, d))
            }
        }
        val dMax = dists.maxOf { it.third }
        val binWidth = dMax / nBins
        val distBins = (0 until nBins).map { it * binWidth + binWidth / 2.0 }
        
        // 2. 全局 z 标准化
        val zMean = z.average()
        val zCentered = z.map { it - zMean }
        val m2 = zCentered.sumOf { it * it }
        
        // 3. 各距离箱的 Moran's I
        val expectedI = -1.0 / (n - 1)
        val moranI = DoubleArray(nBins)
        val zScores = DoubleArray(nBins)
        val pValues = DoubleArray(nBins)
        val significant = BooleanArray(nBins)
        
        for (b in 0 until nBins) {
            val dLow = b * binWidth
            val dHigh = (b + 1) * binWidth
            
            // 提取该距离箱内的配对
            val pairs = dists.filter { it.third >= dLow && it.third < dHigh }
            if (pairs.isEmpty()) {
                moranI[b] = expectedI
                zScores[b] = 0.0
                pValues[b] = 1.0
                significant[b] = false
                continue
            }
            
            val w = pairs.size.toDouble()
            var numerator = 0.0
            for ((i, j, _) in pairs) {
                numerator += zCentered[i] * zCentered[j]
            }
            numerator *= 2.0  // 对称化
            
            moranI[b] = (n / w) * numerator / m2
            
            // 方差计算 (Legendre & Legendre eq. 13.7)
            // ... (复杂) ...
            val variance = computeMoranVariance(n, w, zCentered, pairs)
            zScores[b] = (moranI[b] - expectedI) / Math.sqrt(variance)
            pValues[b] = 1.0 - normalCdf(zScores[b])  // 单尾
            significant[b] = pValues[b] < 0.05
        }
        
        MoranIResult(
            distanceBins = distBins,
            moranI = moranI.toList(),
            expectedI = expectedI,
            zScores = zScores.toList(),
            pValues = pValues.toList(),
            significant = significant.toList(),
        )
    }
}
```

**多元异速生长 (Jolicoeur 1963 + Kowalewski 1997)**：

```kotlin
object MultivariateAllometry {
    /**
     * Jolicoeur (1963) 多元异速生长
     * Kowalewski et al. (1997) Paleobiology 23:444-469
     * 
     * 步骤:
     * 1. log-变换所有变量
     * 2. PCA
     * 3. PC1 解释方差 > 80% 才认为 PC1 是"大小轴"
     * 4. 异速系数 = PC1 loading / mean loading
     * 5. Bootstrap 95% CI
     */
    fun run(
        data: List<List<Double>>,        // 行=标本, 列=变量
        nBootstrap: Int = 2000,
    ): PaleoResult<MultivariateAllometryResult> = PaleoResult.of("multivariate_allometry.run") {
        val n = data.size
        val p = data[0].size
        require(n >= 10) { "Need at least 10 specimens" }
        require(p >= 3) { "Need at least 3 variables" }
        
        // 1. log-变换
        val logData = data.map { row -> row.map { Math.log(it) } }
        
        // 2. PCA
        val pca = Pca.run(logData).getOrFail("pca")
        val pc1Loadings = pca.eigenvectors[0]
        val pc1Variance = pca.explainedVariance[0]
        require(pc1Variance > 80.0) {
            "PC1 only explains ${pc1Variance}% of variance (need >80% to use as size axis)"
        }
        
        // 3. 异速系数 = loading / mean(loading)
        val meanLoading = pc1Loadings.average()
        val allometricCoef = pc1Loadings.map { it / meanLoading }
        
        // 4. Bootstrap 95% CI
        val bootCoefs = Array(nBootstrap) { DoubleArray(p) }
        val rng = java.util.Random(42L)
        for (b in 0 until nBootstrap) {
            val sample = (0 until n).map { logData[rng.nextInt(n)] }
            val bootPca = Pca.run(sample).getOrNull() ?: continue
            val bl = bootPca.eigenvectors[0]
            val bm = bl.average()
            for (j in 0 until p) bootCoefs[b][j] = bl[j] / bm
        }
        
        val ci95 = (0 until p).map { j ->
            val sorted = bootCoefs.mapNotNull { 
                if (it.all { v -> v.isFinite() }) it[j] else null 
            }.sorted()
            val nValid = sorted.size
            if (nValid < 100) Pair(allometricCoef[j], allometricCoef[j])
            else {
                val lo = sorted[(nValid * 0.025).toInt()]
                val hi = sorted[(nValid * 0.975).toInt()]
                Pair(lo, hi)
            }
        }
        
        // 5. PC1 scores (= 大小)
        val mean = logData.transpose().map { it.average() }
        val centered = logData.map { row -> 
            row.zip(mean).map { (v, m) -> v - m } 
        }
        val pcScores = centered.map { row ->
            row.zip(pc1Loadings).sumOf { (v, l) -> v * l }
        }
        
        MultivariateAllometryResult(
            allometricCoefficients = allometricCoef,
            pc1Loadings = pc1Loadings,
            pc1Variance = pc1Variance,
            ci95 = ci95,
            pcScores = pcScores,
        )
    }
}
```

**Kriging 空间插值**：

```kotlin
object Kriging {
    /**
     * 文献: Deutsch & Journel (1992) GSLIB
     * 4 种半方差函数模型: spherical/exponential/gaussian/cubic
     */
    fun run(
        x: List<Double>,
        y: List<Double>,
        z: List<Double>,
        nGridX: Int = 50,
        nGridY: Int = 50,
        model: String = "exponential",  // 自动 fit 或手动选
        autoOptimize: Boolean = true,
    ): PaleoResult<KrigingResult> = PaleoResult.of("kriging.run") {
        val n = x.size
        require(n >= 10)
        require(x.size == y.size && y.size == z.size)
        
        // 1. 半方差函数计算
        val (lags, semivariance) = empiricalSemivariogram(x, y, z, nBins = 20)
        
        // 2. 模型拟合
        val (nugget, range, sill, fittedModel) = if (autoOptimize) {
            fitSemivariogramModel(lags, semivariance, listOf("spherical", "exponential", "gaussian", "cubic"))
        } else {
            // 用户手动指定
            // ... 解析参数
        }
        
        // 3. 网格设置
        val xMin = x.min(); val xMax = x.max()
        val yMin = y.min(); val yMax = y.max()
        val gridX = (0 until nGridX).map { xMin + (xMax - xMin) * it / (nGridX - 1) }
        val gridY = (0 until nGridY).map { yMin + (yMax - yMin) * it / (nGridY - 1) }
        
        // 4. 每个网格点 Kriging 插值
        val interpolated = Array(nGridY) { DoubleArray(nGridX) }
        val standardError = Array(nGridY) { DoubleArray(nGridX) }
        for (i in 0 until nGridY) {
            for (j in 0 until nGridX) {
                val (val_k, se_k) = ordinaryKriging(
                    gridX[j], gridY[i], x, y, z, nugget, range, sill, fittedModel
                )
                interpolated[i][j] = val_k
                standardError[i][j] = se_k
            }
        }
        
        // 5. 交叉验证 MSE
        val cvMSE = leaveOneOutCrossValidation(x, y, z, nugget, range, sill, fittedModel)
        
        KrigingResult(
            gridX = gridX, gridY = gridY,
            interpolated = interpolated.map { it.toList() },
            standardError = standardError.map { it.toList() },
            semivariogram = KrigingResult.Semivariogram(lags, semivariance, fittedModel, nugget, range, sill),
            crossValidationMSE = cvMSE,
        )
    }
    
    private fun ordinaryKriging(
        x0: Double, y0: Double,
        xs: List<Double>, ys: List<Double>, zs: List<Double>,
        nugget: Double, range: Double, sill: Double, model: String,
    ): Pair<Double, Double> {
        val n = xs.size
        
        // 1. 构造克里金方程组: [C 1] [w]   [c0]
        //                       [1 0] [μ] = [1 ]
        val cMatrix = Array(n + 1) { DoubleArray(n + 1) }
        for (i in 0 until n) {
            for (j in 0 until n) {
                val d = Math.sqrt((xs[i] - xs[j]).pow(2) + (ys[i] - ys[j]).pow(2))
                cMatrix[i][j] = semivariance(d, nugget, range, sill, model)
                if (i == j) cMatrix[i][j] -= nugget  // 协方差 = 半方差 - 块金
                // ... 实际是 covariance(0) = 0 for unbiased
            }
            cMatrix[i][n] = 1.0
            cMatrix[n][i] = 1.0
        }
        cMatrix[n][n] = 0.0
        
        // 2. 右侧向量
        val rhs = DoubleArray(n + 1)
        for (i in 0 until n) {
            val d = Math.sqrt((xs[i] - x0).pow(2) + (ys[i] - y0).pow(2))
            rhs[i] = semivariance(d, nugget, range, sill, model)
        }
        rhs[n] = 1.0
        
        // 3. 解线性方程组
        val weights = solveLinearSystem(cMatrix, rhs)
        
        // 4. Kriging 估计值与标准误
        val zk = (0 until n).sumOf { i -> weights[i] * zs[i] }
        val se = Math.sqrt(weights[n])  // μ 是拉格朗日乘子
        
        return Pair(zk, Math.abs(se))
    }
}
```

**Hangle 傅里叶**：

```kotlin
object HangleFourier {
    /**
     * Hangle-Fourier 形状分析
     * 文献: Hangle (1996) 形状分析
     * 适用: 不闭合轮廓 (open outlines)
     */
    fun run(
        outline: List<Pair<Double, Double>>,    // (x, y) 序列
        nHarmonics: Int = 10,
    ): PaleoResult<HangleFourierResult> = PaleoResult.of("hangle_fourier.run") {
        val n = outline.size
        
        // 1. 计算累积角度变化 (phi function)
        val phi = mutableListOf(0.0)
        for (i in 1 until n) {
            val dx = outline[i].first - outline[i-1].first
            val dy = outline[i].second - outline[i-1].second
            val angle = Math.atan2(dy, dx)
            val prevAngle = Math.atan2(
                outline[i-1].second - outline[i-2].second,
                outline[i-1].first - outline[i-2].first
            )
            phi.add(phi.last() + (angle - prevAngle))
        }
        // 中心化
        val phiMean = phi.average()
        val phiCentered = phi.map { it - phiMean }
        
        // 2. 4 通道 Hangle Fourier
        // X'(t) = a0 + Σ(an*cos(nt) - bn*sin(nt))
        // Y'(t) = c0 + Σ(cn*cos(nt) - dn*sin(nt))
        val harmonics = mutableListOf<List<Double>>()
        for (h in 0 until nHarmonics) {
            var a = 0.0; var b = 0.0; var c = 0.0; var d = 0.0
            for (i in 0 until n) {
                val t = i.toDouble() / n * 2 * Math.PI * (h + 1)
                a += phiCentered[i] * Math.cos(t)
                b += phiCentered[i] * Math.sin(t)
                c += outline[i].first * Math.cos(t)
                d += outline[i].first * Math.sin(t)
            }
            a *= 2.0 / n; b *= 2.0 / n; c *= 2.0 / n; d *= 2.0 / n
            harmonics.add(listOf(a, b, c, d))
        }
        
        // 3. 重建轮廓
        val reconstruction = (0 until n).map { i ->
            val t = i.toDouble() / n * 2 * Math.PI
            var x = outline.map { it.first }.average()
            var y = outline.map { it.second }.average()
            for (h in 0 until nHarmonics) {
                val (a, b, c, d) = harmonics[h]
                val phase = (h + 1) * t
                x += a * Math.cos(phase) - b * Math.sin(phase)
                y += c * Math.cos(phase) - d * Math.sin(phase)
            }
            Pair(x, y)
        }
        
        HangleFourierResult(
            harmonics = harmonics,
            reconstruction = reconstruction,
            totalHarmonics = nHarmonics,
        )
    }
}
```

#### 2.2.3 UI 集成

```
新增 GeometricalScreen 屏幕 (或扩展 MorphometricsScreen)
────────────────────────────────────────
┌──────────────────────────────────────┐
│  Geometrical / Spatial Analysis       │
├──────────────────────────────────────┤
│  [Mode]: [Spatial Statistics  ▼]     │
│  ┌─ Spatial ──┬─ Shape ──┐          │
│  │ ● Ripley K │ EDMA     │          │
│  │ ● Moran I  │ Hangle   │          │
│  │ ● Kernel   │ 3D Mspace│          │
│  │ ● Kriging  │          │          │
│  └────────────┴──────────┘          │
│  [Input]: X, Y, (Z optional)        │
│  [Settings]:                        │
│    nBins / nGrid / Radius / Model   │
│  [▶ Run]                            │
├──────────────────────────────────────┤
│  [Plot]                              │
│   - Spatial: scatter + contour      │
│   - Kriging: heatmap + iso-lines    │
│   - Shape: reconstructed outline    │
├──────────────────────────────────────┤
│  [Stats Table]                       │
│  [Export: PNG / PDF / GeoJSON]      │
└──────────────────────────────────────┘
```

**新增组件**:
- `SpatialScatter.kt` - 散点 + 95% 置信椭圆 + 方向玫瑰
- `HeatmapWithContour.kt` - 热力图 + 等高线
- `TpsDeformationGrid3D.kt` - 3D TPS (复用 2D 扩展)

#### 2.2.4 实施步骤

```
Step 1: 数据结构 (2 天)
  - 添加 7 个 data class
  - PaleoError 扩展 (OutOfBounds, InvalidSemivariogram)

Step 2: 空间统计 (2 周)
  - Ripley's K 完善 (现有版本增强 edge correction, 1 周)
  - Moran's I (3 天)
  - Kernel Density 2D (2 天)
  - Kriging (3 天)

Step 3: 形状分析 (2 周)
  - Multivariate Allometry (1 周)
  - Hangle Fourier (3 天)
  - EDMA Distance (3 天)

Step 4: 球面 + 杂项 (1 周)
  - Spherical statistics (1 周)
  - Landmark linking (3 天)
  - Coordinate transformation (1 天)

Step 5: UI 集成 (1 周)
  - 新 GeometricalScreen 或扩展现有
  - 3 个新可视化组件
  - 参数面板 + 帮助

Step 6: 测试 + 文档 (1 周)
  - 7 个测试 (每算法 1-2)
  - 与 R 'spdep' / 'gstat' 对比
  - 教程文档
```

**总工作量: ~6-7 周**

---

## 模块 3: Stratigraphy (UA / RASC / CONOP 真实算法) — P1 中优先级

### 3.1 学术价值论证

**为什么重要**：
- 单元关联法 (UA) 是 **古生物地层学** 的核心方法
- 比 CONISS 强大（处理矛盾关系 / 缺失数据）
- 是 RASC / CONOP / BioGraph 等主流工具的基础
- 项目里目前只有**占位**实现（Biostrat.ua 只返 FAD/LAD 区间）
- **没有任何真正算法**

**核心学术场景**：
1. **跨剖面生物地层对比** → UA / RASC
2. **大化石带划分** → UA 替代 CONISS（更鲁棒）
3. **穿时化石组合校正** → CONOP 优化
4. **化石首现/末现面 (FAD/LAD) 排序** → RASC 等级

### 3.2 实施计划

#### 3.2.1 数据结构

```kotlin
// 文件: app/src/main/java/com/paleoast/android/algorithms/StratigraphyExtended.kt

/** Unitary Associations 完整结果 */
data class UnitaryAssociationResult(
    val unitaryAssociations: List<UA>,     // 单元关联
    val biostratigraphicGraph: Graph,      // 生物地层图
    val maximalCliquesGraph: Graph,        // 极大团图
    val reproducibilityMatrix: Array<DoubleArray>,
    val suggestedBiozonation: List<Int>,   // 建议的生物带
    val correlations: List<SampleCorrelation>,  // 原始样本与 UA 的关联
    val nResidualHorizons: Int,            // 残留最大面
    val nForbiddens: Int,                  // 禁止子图数
) {
    data class UA(
        val id: Int,
        val taxaIndices: List<Int>,        // 包含的 taxa 索引
        val taxonNames: List<String>,
        val originalHorizon: Int?,         // 来源最大面
    )
    
    data class Graph(val nodes: List<String>, val edges: List<Edge>) {
        data class Edge(val from: String, val to: String, val type: EdgeType)
        enum class EdgeType { CO_OCCURRENCE, SUPERPOSITION, CYCLE }
    }
    
    data class SampleCorrelation(
        val sampleId: Int,
        val uaRange: Pair<Int, Int>?,      // (minUA, maxUA) 可能多个
        val confidence: Double,
    )
}

/** Ranking-Scaling 完整结果 */
data class RascResult(
    val rankedEvents: List<RankedEvent>,   // 排序后的事件
    val scaledDistances: List<Double>,     // 相邻事件距离
    val dendrogram: List<Pair<Int, Int>>,  // (leftId, rightId)
    val scattergrams: Map<Int, List<Pair<Double, Double>>>,  // 剖面散点图
    val eventDistribution: List<Pair<Int, Int>>,  // 剖面事件数
    val optimumSequence: List<Int>,        // 最优序列
) {
    data class RankedEvent(
        val id: Int,
        val name: String,
        val position: Double,         // 排序位置
        val range: Int,                // 不确定范围
        val superpositionalScore: Double,  // 上下关系得分
    )
}

/** CONOP 完整结果 */
data class ConopResult(
    val compositeSequence: List<String>,  // 综合序列
    val impliedRanges: Map<String, Pair<Double, Double>>,  // 每个 taxon 的范围
    val optimizationHistory: List<Pair<Double, Double>>,  // (temperature, penalty)
    val finalPenalty: Double,
    val nCoolingSteps: Int,
    val nTrialsPerStep: Int,
)
```

#### 3.2.2 核心算法实现

**Unitary Associations (Guex 1991)** - 7 个步骤：

```kotlin
object UnitaryAssociations {
    /**
     * 单元关联法 (Guex 1991 Biochronological Correlations)
     * 实现完整 7 步流程
     * 
     * 输入:
     *  - sections: Map<SectionId, List<SampleRow>>
     *    其中 SampleRow = List<Presence: Boolean for each taxon>
     *  - taxonNames: List<String>
     * 
     * 输出:
     *  - 单元关联 (UA) 列表
     *  - 生物地层图
     *  - 极大团图
     *  - 建议的生物带
     */
    fun run(
        sections: Map<String, List<List<Boolean>>>,  // sectionId -> list of samples
        taxonNames: List<String>,
    ): PaleoResult<UnitaryAssociationResult> = PaleoResult.of("ua.run") {
        require(taxonNames.isNotEmpty() && sections.isNotEmpty())
        val nTaxa = taxonNames.size
        
        // Step 1: 提取残留最大面 (residual maximal horizons)
        val maximalHorizons = mutableListOf<MaximalHorizon>()
        for ((sectionId, samples) in sections) {
            // 移除被其他 sample 包含的 sample
            val maximal = samples.filterIndexed { i, s ->
                !samples.withIndex().any { (j, t) -> i != j && t.containsAll(s) }
            }
            maximal.forEachIndexed { idx, sample ->
                maximalHorizons.add(
                    MaximalHorizon(
                        sectionId = sectionId,
                        horizonIdx = idx,
                        taxaPresent = sample.withIndex().filter { it.value }.map { it.index }.toSet()
                    )
                )
            }
        }
        
        // Step 2: 计算所有 taxa 对的上下关系
        val superpositions = computeSuperpositions(maximalHorizons, nTaxa)
        val coOccurrences = computeCoOccurrences(maximalHorizons, nTaxa)
        
        // Step 3: 检测禁止子图 (Cn cycles, S3 circuits)
        val forbiddenSubgraphs = detectForbiddenSubgraphs(superpositions, coOccurrences, nTaxa)
        
        // Step 4: 找极大团 (Bron-Kerbosch algorithm)
        val maximalCliques = bronKerboschCliques(coOccurrences, nTaxa)
        
        // Step 5: 团的上下关系 (多数投票)
        val cliqueSuperpositions = computeCliqueSuperpositions(maximalCliques, superpositions)
        
        // Step 6: 解决团之间的循环 (删除最弱链接)
        val reducedCliques = resolveCycles(maximalCliques, cliqueSuperpositions)
        
        // Step 7: 唯一路径化 (合并孤立路径)
        val path = reduceToUniquePath(reducedCliques)
        
        // Step 8: 后处理 (consecutive ones, 重新插入虚拟关系)
        val unitAssocs = postProcess(path)
        
        // 重建与原始样本的关联
        val correlations = correlateSamples(sections, unitAssocs)
        
        // 计算可重现性矩阵
        val reproducibility = computeReproducibility(sections, unitAssocs)
        
        UnitaryAssociationResult(
            unitaryAssociations = unitAssocs,
            biostratigraphicGraph = buildBioGraph(superpositions, coOccurrences, taxonNames),
            maximalCliquesGraph = buildCliqueGraph(cliqueSuperpositions, unitAssocs),
            reproducibilityMatrix = reproducibility,
            suggestedBiozonation = suggestBiozonation(reproducibility),
            correlations = correlations,
            nResidualHorizons = maximalHorizons.size,
            nForbiddens = forbiddenSubgraphs.size,
        )
    }
    
    /**
     * 找所有极大团 (Bron-Kerbosch with pivoting)
     * 时间复杂度: O(3^(n/3)) 最坏，但实际很快
     */
    private fun bronKerboschCliques(
        coOccurrence: Array<BooleanArray>, 
        n: Int
    ): List<Set<Int>> {
        val allCliques = mutableListOf<Set<Int>>()
        val R = mutableSetOf<Int>()
        val P = (0 until n).toMutableSet()
        val X = mutableSetOf<Int>()
        
        fun bronKerbosch(R: MutableSet<Int>, P: MutableSet<Int>, X: MutableSet<Int>) {
            if (P.isEmpty() && X.isEmpty()) {
                allCliques.add(R.toSet())
                return
            }
            // 选 pivot (从 P ∪ X 中选度数最大的)
            val pivot = (P + X).maxByOrNull { v ->
                (0 until n).count { coOccurrence[v][it] }
            } ?: return
            
            for (v in (P - (0 until n).filter { coOccurrence[pivot][it] }.toSet()).toList()) {
                val neighbors = (0 until n).filter { coOccurrence[v][it] }.toSet()
                bronKerbosch(
                    R + v,
                    (P intersect neighbors) as MutableSet,
                    (X intersect neighbors) as MutableSet
                )
                P.remove(v)
                X.add(v)
            }
        }
        
        bronKerbosch(R, P, X)
        return allCliques
    }
    
    /**
     * 解决团之间的循环
     * 删掉"最弱链接" (支持最少上下关系的对)
     */
    private fun resolveCycles(
        cliques: List<Set<Int>>,
        superpositions: Array<Array<Int>>,  // superpositions[i][j] = 上下关系计数
    ): List<Set<Int>> {
        var current = cliques
        var changed = true
        while (changed) {
            changed = false
            val cycles = findCycles(current, superpositions)
            for (cycle in cycles) {
                // 找最弱链接
                var minScore = Int.MAX_VALUE
                var minLink = Pair(-1, -1)
                for (i in 0 until cycle.size) {
                    val a = cycle[i]
                    val b = cycle[(i + 1) % cycle.size]
                    val score = superpositions[a][b] + superpositions[b][a]
                    if (score < minScore) {
                        minScore = score
                        minLink = Pair(a, b)
                    }
                }
                // 删除最弱链接对应的关系
                current = current.filterIndexed { idx, _ -> 
                    idx != minLink.first && idx != minLink.second 
                }
                changed = true
            }
        }
        return current
    }
}
```

**Ranking-Scaling (Agterberg & Gradstein 1999)**：

```kotlin
object RankingScaling {
    /**
     * RASC 算法
     * Agterberg & Gradstein (1999) Earth-Science Reviews
     * 
     * 步骤:
     *  1. 排序: Presorting + Modified Hay Method
     *  2. 标度: 估算相邻事件距离
     *  3. 输出最优序列
     */
    fun run(
        eventsByWell: Map<String, List<Pair<String, Double>>>,  // wellId -> [(eventName, depth), ...]
        wellThreshold: Int = 1,
        pairThreshold: Int = 1,
    ): PaleoResult<RascResult> = PaleoResult.of("rasc.run") {
        val eventNames = eventsByWell.values.flatMap { it.map { p -> p.first } }.distinct()
        val n = eventNames.size
        val eventIdx = eventNames.withIndex().associate { (i, name) -> name to i }
        
        // 1. 构造事件上下关系矩阵
        val above = Array(n) { IntArray(n) }  // above[i][j] = j 在 i 上方出现的井数
        val below = Array(n) { IntArray(n) }
        val together = Array(n) { IntArray(n) }
        
        for ((_, events) in eventsByWell) {
            val sorted = events.sortedBy { it.second }
            for (i in sorted.indices) {
                for (j in i + 1 until sorted.size) {
                    val idxI = eventIdx[sorted[i].first]!!
                    val idxJ = eventIdx[sorted[j].first]!!
                    if (sorted[i].second == sorted[j].second) {
                        together[idxI][idxJ]++
                        together[idxJ][idxI]++
                    } else {
                        above[idxJ][idxI]++  // j 在 i 上方 → j above i
                        below[idxI][idxJ]++
                    }
                }
            }
        }
        
        // 2. 排序 (Modified Hay Method)
        val score = DoubleArray(n) { i ->
            (0 until n).sumOf { j -> above[i][j] - below[i][j] }.toDouble()
        }
        val ranked = score.withIndex().sortedByDescending { it.value }
        val rankedEvents = ranked.map { (i, s) ->
            RascResult.RankedEvent(
                id = i, name = eventNames[i], position = s, range = 0, superpositionalScore = s
            )
        }
        
        // 3. 标度 (Scaling)
        val scaledDistances = mutableListOf<Double>()
        for (i in 0 until ranked.size - 1) {
            val idA = ranked[i].index
            val idB = ranked[i + 1].index
            // 距离 = 上下关系数 + 共同关系数 (矛盾数 = 重置)
            val d = above[idA][idB] + below[idA][idB] - Math.abs(above[idA][idB] - below[idA][idB])
            scaledDistances.add(Math.max(d, 1.0))  // 至少 1
        }
        
        RascResult(
            rankedEvents = rankedEvents,
            scaledDistances = scaledDistances,
            dendrogram = emptyList(),  // 简化
            scattergrams = emptyMap(),
            eventDistribution = eventsByWell.map { (well, evs) -> 
                eventIdx.size to evs.size 
            },
            optimumSequence = ranked.map { it.index },
        )
    }
}
```

**CONOP (Kemple et al. 1989)** - 模拟退火：

```kotlin
object Conop {
    /**
     * Constrained Optimization (模拟退火)
     * Kemple, Sadler & Strauss (1989)
     * 
     * 目标: 最小化总范围扩展 (range extension)
     * 范围扩展 = 在 individual section 中, taxon 的实际范围超出 composite range 的部分
     */
    fun run(
        fadsLads: Map<String, List<Pair<String, Double>>>,  // sectionId -> [(taxon, depth), ...]
        initialTemp: Double = 100.0,
        nCoolingSteps: Int = 1000,
        coolingRatio: Double = 0.95,
        nTrialsPerStep: Int = 100,
    ): PaleoResult<ConopResult> = PaleoResult.of("conop.run") {
        // 1. 收集所有 taxa
        val taxa = fadsLads.values.flatMap { it.map { p -> p.first } }.distinct()
        val n = taxa.size
        
        // 2. 初始序列: 随机
        var sequence = taxa.indices.toMutableList()
        sequence.shuffle()
        
        // 3. 计算初始 penalty (总范围扩展)
        var penalty = totalRangeExtension(sequence, fadsLads)
        
        // 4. 模拟退火
        val history = mutableListOf<Pair<Double, Double>>()
        val rng = java.util.Random(42L)
        var temperature = initialTemp
        
        for (step in 0 until nCoolingSteps) {
            for (trial in 0 until nTrialsPerStep) {
                // 提议: 交换 2 个事件
                val newSeq = sequence.toMutableList()
                val i = rng.nextInt(n)
                val j = rng.nextInt(n)
                val tmp = newSeq[i]; newSeq[i] = newSeq[j]; newSeq[j] = tmp
                
                val newPenalty = totalRangeExtension(newSeq, fadsLads)
                val delta = newPenalty - penalty
                
                // Metropolis 接受准则
                if (delta < 0 || rng.nextDouble() < Math.exp(-delta / temperature)) {
                    sequence = newSeq
                    penalty = newPenalty
                }
            }
            
            history.add(Pair(temperature, penalty))
            temperature *= coolingRatio
        }
        
        // 5. 计算 implied ranges (每个 taxon 在各剖面中的范围)
        val impliedRanges = computeImpliedRanges(sequence, fadsLads)
        
        ConopResult(
            compositeSequence = sequence.map { taxa[it] },
            impliedRanges = impliedRanges,
            optimizationHistory = history,
            finalPenalty = penalty,
            nCoolingSteps = nCoolingSteps,
            nTrialsPerStep = nTrialsPerStep,
        )
    }
    
    private fun totalRangeExtension(
        sequence: List<Int>,
        fadsLads: Map<String, List<Pair<String, Double>>>
    ): Double {
        // 每个剖面中, 计算每个 taxon 的实际范围 vs composite range
        // 如果实际范围超出 composite, 差值累加
        var total = 0.0
        val compositeRange = sequence.map { it }  // 简化
        // ... 实际算法较复杂
        return total
    }
}
```

#### 3.2.3 UI 集成

```
StratigraphyScreen 大改版
─────────────────────────────────────
┌──────────────────────────────────────┐
│  Biostratigraphy                      │
├──────────────────────────────────────┤
│  [Method]: [Unitary Associations ▼]  │
│  ┌─ Sections ──────────────────┐     │
│  │  Section A: 12 samples, 8 taxa │  │
│  │  Section B:  8 samples, 7 taxa │  │
│  │  Section C: 15 samples, 10 taxa│  │
│  └──────────────────────────────┘    │
│  [▶ Run Analysis]                    │
├──────────────────────────────────────┤
│  [Results Tabs]                       │
│   - UA Table: ID, Taxa, Horizon     │
│   - Biostratigraphic Graph (交互式) │
│   - Cliques Graph                   │
│   - Reproducibility Matrix          │
│   - Suggested Biozonation (range)   │
│   - Sample-UA Correlation          │
├──────────────────────────────────────┤
│  [Export: Newick / RASC / CSV]       │
└──────────────────────────────────────┘
```

**新增可视化组件**:
- `BiostratGraph.kt` - 生物地层图 (节点 = taxa, 边 = 上下/共存)
- `RangeChart.kt` - 范围图 (taxa 出现范围, 类似 R `rangeChart`)

#### 3.2.4 实施步骤

```
Step 1: 数据结构 (1 天)

Step 2: UA 核心 (2 周)
  - Step 1-3: 残留最大面 + 上下关系 + 禁止子图 (3 天)
  - Step 4: 极大团 Bron-Kerbosch (3 天)
  - Step 5-6: 团的上下关系 + 循环解决 (3 天)
  - Step 7: 唯一路径化 (3 天)
  - Step 8: 后处理 + 关联 (2 天)

Step 3: RASC (1 周)
  - 上下关系矩阵 (2 天)
  - Modified Hay Method (3 天)
  - Scaling (2 天)

Step 4: CONOP (1 周)
  - 初始随机序列 (1 天)
  - 模拟退火主循环 (3 天)
  - Implied ranges (2 天)
  - 进度报告 UI (1 天)

Step 5: UI + 组件 (1 周)
  - StratigraphyScreen 大改版
  - BiostratGraph + RangeChart 组件
  - 实时显示中间步骤

Step 6: 测试 (1 周)
  - 与 BioGraph / RASC 桌面结果对比
  - 5 个测试 (含端到端)
```

**总工作量: ~6 周**

---

## 3. 路线图总览 / Roadmap

### 3.1 版本规划

```
v1.7.0 (2026 Q4, 6 周)
  ⭐ Time Series 模块 (基础)
  - Lomb-Scargle ✅ P0
  - Autocorrelation + Cross-correlation ✅ P0
  - Mann-Kendall + Runs test ✅ P0
  - REDFIT ✅ P0
  - ARMA 升级 (现有基础上)
  - 3 个新可视化组件

v1.8.0 (2027 Q1, 6 周)
  ⭐ Time Series 完整 (高级)
  - Wavelet (Morlet)
  - Multitaper
  - Short-time Fourier
  - Walsh transform
  - Point events spectrum

v1.9.0 (2027 Q2, 4 周)
  ⭐ Geometrical 模块
  - RipleyK 完善 (edge correction, 蒙特卡洛 CI)
  - Moran's I
  - Kernel Density 2D
  - Kriging (4 个半方差模型)

v2.0.0 (2027 Q3, 6 周)
  ⭐ 完整 Stratigraphy
  - Unitary Associations (完整 7 步)
  - Ranking-Scaling
  - CONOP (模拟退火)
  - BiostratGraph 交互式可视化
```

### 3.2 累计工作量

| 版本 | 模块 | 工作量 | 累计覆盖率 |
|------|------|--------|----------|
| v1.6.4 (当前) | — | — | 42% |
| v1.7.0 | Time Series 基础 | +6 周 | 50% |
| v1.8.0 | Time Series 高级 | +6 周 | 58% |
| v1.9.0 | Geometrical | +4 周 | 65% |
| v2.0.0 | Stratigraphy | +6 周 | 75% |

**总投入: 22 周 (5-6 个月单人全职)**  
**最终覆盖: 75%**（剩余 25% 为移动端硬限制或低优先级）

### 3.3 关键依赖

```kotlin
// build.gradle.kts
dependencies {
    // 已有
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.7.0")
    
    // 新增
    implementation("org.apache.commons:commons-math3:3.6.1")
    //  - 用于: LinearAlgebra, SpecialFunctions (Bessel, Gamma)
    //  - 用于: Kriging 方程组, Multitaper DPSS
    
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.0")
    //  - 用于: UA 图的 JSON 导出
}
```

### 3.4 验证矩阵

| 算法 | 对比标准 | 工具 |
|------|---------|------|
| **Lomb-Scargle** | R `spectrum::lomb` | R |
| **REDFIT** | Schulz & Mudsee 2002 原文例子 | R `dplR::redfit` |
| **Wavelet** | Torrence & Compo 1998 测试数据 | R `wmtsa::wt` |
| **Multitaper** | R `multitaper::dpss` | R |
| **Mann-Kendall** | R `Kendall::MannKendall` | R |
| **Ripley K** | R `spatstat::Kest` | R |
| **Moran's I** | R `spdep::moran.test` | R |
| **Kriging** | R `gstat::krige` | R |
| **UA** | BioGraph 桌面结果 | PAST 桌面 |
| **RASC** | RASC 桌面 | PAST 桌面 |
| **CONOP** | CONOP9 桌面 | CONOP 桌面 |

**容差标准**: 相对误差 < 1e-4 (浮点精度)

---

## 4. 实施建议 / Recommendations

### 4.1 团队分工建议

```
算法架构师 (1人) - 全程参与所有算法的数学规范和代码 review
算法工程师 (1-2人) - 实现各模块
UI 工程师 (1人) - 新组件 + Screen 集成
测试工程师 (0.5人) - 跨平台对比 + 单元测试
```

### 4.2 风险缓解

| 风险 | 缓解策略 |
|------|---------|
| **多锥度 DPSS 实现复杂** | 引用 Slepian 1987 论文 + 参考 Lees & Park 1995 Fortran 代码 |
| **Wavelet 边界效应** | 用 Torrence & Compo 1998 完整 COI 修正公式 |
| **Kriging 大数据慢** | 限制点数 ≤ 1000 (与 PAST 一致) |
| **UA 极大团算法 NP-hard** | 实际化石数据 n_taxa ≤ 50, 性能可接受 |
| **CONOP 模拟退火收敛慢** | 用户可调温度/步数 + 进度报告 |
| **学术正确性** | 每个算法 1-2 个对比测试 + 1 篇引用文献 |

### 4.3 学术价值主张

完成 3 大模块后, PaleoAST_Android 将是:
- **全球首个** Android 古生物统计软件（移动端）
- **唯一** 移动端支持完整 PAST 子集的 App
- 满足古生物研究生 80% 日常需求
- 论文草稿级图表质量 (SVG / PDF 导出)
- 现场考察数据即时处理

---

<div align="center">

**PaleoAST_Android v2.0.0** · 终极目标 · 75% 覆盖率  
**22 周 / 5-6 月** · **学术价值最大化**

</div>
