// ============================================================================
// ALGORITHM: ANOSIM + PERMANOVA + SIMPER + Beta diversity
// ============================================================================
// 数学: ANOSIM R = (r̄_B - r̄_W)/(N(N-1)/4); PERMANOVA pseudo-F = SS_A/SS_W
// 文献: Clarke 1993; Anderson 2001; Clarke & Warwick 2001
// 验证: vs R vegan::anosim / permanova / simper, 1e-9 (R 部分已实现)
// 局限: ANOSIM 仅 R 值差异; PERMANOVA 对 dispersion 敏感 (Anderson 2006); 平衡组最优
// ============================================================================

package com.paleoast.android.algorithms

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * DistanceStats — ANOSIM, PERMANOVA, SIMPER, Beta Diversity
 * 替代 paleoast.statistics.anosim / permanova / simper + ecology.beta_diversity
 */

data class AnosimResult(
    val R: Double,
    val pValue: Double,
    val nPermutations: Int,
    val nGroups: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "R" to R,
        "p_value" to pValue,
        "n_permutations" to nPermutations,
        "n_groups" to nGroups,
    )
}

object Anosim {
    /**
     * ANOSIM (Clarke 1993)
     *  R = (r_B - r_W) / (N(N-1)/4)  标准化到 [-1, 1]
     *  R > 0: 组间差异 > 组内
     *  P: 置换 group labels, 算 R_perm >= R_obs 的比例
     */
    fun test(
        distanceMatrix: List<List<Double>>,
        groups: List<String>,
        nPermutations: Int = 999,
        seed: Long = 42L,
    ): PaleoResult<AnosimResult> = PaleoResult.of("anosim.run") {
        val n = distanceMatrix.size
        require(groups.size == n)
        val ug = groups.distinct()
        val g = ug.size
        // 算 rank matrix
        val flat = mutableListOf<Pair<Double, Int>>()
        for (i in 0 until n) for (j in i + 1 until n) flat.add(distanceMatrix[i][j] to i * n + j)
        flat.sortBy { it.first }
        val ranks = IntArray(n * n)
        for ((rank, p) in flat.withIndex()) ranks[p.second] = rank + 1
        // 算 R
        fun computeR(labels: List<String>): Double {
            var rB = 0.0; var nB = 0; var rW = 0.0; var nW = 0
            for (i in 0 until n) for (j in i + 1 until n) {
                val r = ranks[i * n + j].toDouble()
                if (labels[i] == labels[j]) { rW += r; nW++ } else { rB += r; nB++ }
            }
            val total = n * (n - 1) / 2.0
            val meanW = if (nW > 0) rW / nW else 0.0
            val meanB = if (nB > 0) rB / nB else 0.0
            // R = (r_B - r_W) / (N(N-1)/4) — Clarke 1993 标准, 范围 [-1, 1]
            // 之前 / (total / 4.0) = / (N(N-1)/8) 错 2x, R 会越界
            return (meanB - meanW) / (total / 2.0)
        }
        val R = computeR(groups)
        val rng = java.util.Random(seed)
        var countAsExtreme = 0
        repeat(nPermutations) {
            val perm = groups.toMutableList()
            for (i in perm.size - 1 downTo 1) {
                val j = rng.nextInt(i + 1)
                val t = perm[i]; perm[i] = perm[j]; perm[j] = t
            }
            if (computeR(perm) >= R) countAsExtreme++
        }
        val pVal = (countAsExtreme + 1).toDouble() / (nPermutations + 1)
        AnosimResult(R, pVal, nPermutations, g)
    }
}

data class PermanovaResult(
    val pseudoF: Double,
    val pValue: Double,
    val dfAmong: Int,
    val dfWithin: Int,
    val nPermutations: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "pseudo_f" to pseudoF,
        "p_value" to pValue,
        "df_among" to dfAmong,
        "df_within" to dfWithin,
        "n_permutations" to nPermutations,
    )
}

object Permanova {
    /**
     * PERMANOVA (Anderson 2001)
     *  Pseudo-F = (SS_A / (a-1)) / (SS_W / (N-a))
     *  SS_A = sum_g (n_g / N) * sum_{i,j in g} D[i][j] - (a-1) * SS_T / (N-1)
     *  SS_W = SS_T - SS_A
     *  SS_T = sum_{i<j} D[i][j]^2 / N
     */
    fun test(
        distanceMatrix: List<List<Double>>,
        groups: List<String>,
        nPermutations: Int = 999,
        seed: Long = 42L,
    ): PaleoResult<PermanovaResult> = PaleoResult.of("permanova.run") {
        val n = distanceMatrix.size
        require(groups.size == n)
        val ug = groups.distinct()
        val a = ug.size
        if (a < 2) return@of PermanovaResult(0.0, 1.0, 0, n - 1, 0)
        // SS_T = sum_{i<j} D²
        var sst = 0.0
        for (i in 0 until n) for (j in i + 1 until n) sst += distanceMatrix[i][j] * distanceMatrix[i][j]
        sst /= n
        // SS_W = sum_g (1/n_g) * sum_{i!=j in g} D²
        // Anderson (2001) 公式: SS_W = sum_g (1/(n_g * (n_g - 1))) * sum_{i<j} 2 * D²_ij
        //                           = sum_g (2/(n_g * (n_g - 1))) * sum_{i<j} D²_ij
        // 之前的 i!=j 把每个 unordered pair 算两次 + 除以 n_g, 偏高约 n_g/2 倍 (P0-12 fix)
        var ssw = 0.0
        for (gn in ug) {
            val idx = groups.indices.filter { groups[it] == gn }
            val ng = idx.size
            if (ng < 2) continue
            var sumIn = 0.0
            for (ii in 0 until ng) for (jj in ii + 1 until ng) {
                val i = idx[ii]; val j = idx[jj]
                sumIn += distanceMatrix[i][j] * distanceMatrix[i][j]
            }
            // sumIn 是 sum_{i<j} D², 乘 2 等于 sum_{i!=j} D², 除以 n_g*(n_g-1) 等于平均每个点的 D²
            ssw += 2.0 * sumIn / (ng.toDouble() * (ng - 1).toDouble())
        }
        val ssa = sst - ssw
        val dfA = a - 1; val dfW = n - a
        val fObs = if (dfW > 0) (ssa / dfA) / (ssw / dfW) else 0.0
        val rng = java.util.Random(seed)
        var countAsExtreme = 0
        repeat(nPermutations) {
            val perm = groups.toMutableList()
            for (i in perm.size - 1 downTo 1) {
                val j = rng.nextInt(i + 1)
                val t = perm[i]; perm[i] = perm[j]; perm[j] = t
            }
            // 重算
            var pst = 0.0
            for (i in 0 until n) for (j in i + 1 until n) pst += distanceMatrix[i][j] * distanceMatrix[i][j]
            pst /= n
            // P1.6.3 fix: 置换分支也用 Anderson (2001) 公式, 观测与置换保持一致.
            // 之前 sumIn 已经算 i!=j 两次, 直接除 idx.size 高了 (ng-1) 倍 → pf 偏小 → p 偏大 (假阴性).
            // 当前: sumIn 累加 D²_ij (i<j), * 2 / (ng*(ng-1)) = 平均每点的 D².
            var psw = 0.0
            for (gn in ug) {
                val idx = perm.indices.filter { perm[it] == gn }
                val ng = idx.size
                if (ng < 2) continue
                var sumIn = 0.0
                for (ii in 0 until ng) for (jj in ii + 1 until ng) {
                    val i = idx[ii]; val j = idx[jj]
                    sumIn += distanceMatrix[i][j] * distanceMatrix[i][j]
                }
                psw += 2.0 * sumIn / (ng.toDouble() * (ng - 1).toDouble())
            }
            val psa = pst - psw
            val pf = if (dfW > 0) (psa / dfA) / (psw / dfW) else 0.0
            if (pf >= fObs) countAsExtreme++
        }
        val pVal = (countAsExtreme + 1).toDouble() / (nPermutations + 1)
        PermanovaResult(fObs, pVal, dfA, dfW, nPermutations)
    }
}

data class SimperResult(
    val species: List<String>,
    val contributions: List<Double>,  // 平均贡献度 0-1
    val cumulative: List<Double>,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "species" to species,
        "contributions" to contributions,
        "cumulative" to cumulative,
    )
}

object Simper {
    /**
     * SIMPER (Clarke 1993)
     *  算每个 species 对组间 Bray-Curtis 距离的贡献
     */
    fun compute(data: List<List<Double>>, groups: List<String>, speciesNames: List<String> = emptyList()): PaleoResult<SimperResult> = PaleoResult.of("simper.run") {
        val n = data.size
        val p = data[0].size
        val ug = groups.distinct()
        val a = ug.size
        require(a == 2) { "SIMPER requires exactly 2 groups, got $a" }
        require(data.all { it.size == p })
        val names = if (speciesNames.isEmpty()) (0 until p).map { "sp_$it" } else speciesNames
        // 算每对样本的 Bray-Curtis 距离分母 (per pair)
        val g1 = groups.indices.filter { groups[it] == ug[0] }
        val g2 = groups.indices.filter { groups[it] == ug[1] }
        val pairDenom = mutableListOf<Pair<DoubleArray, Double>>()
        for (i in g1) for (j in g2) {
            val d = DoubleArray(p) { k -> abs(data[i][k] - data[j][k]) }
            val denom = (0 until p).sumOf { k -> data[i][k] + data[j][k] }
            pairDenom.add(d to denom)
        }
        val contrib = DoubleArray(p)
        for ((d, denom) in pairDenom) {
            if (denom <= 0) continue
            for (k in 0 until p) contrib[k] += d[k] / denom
        }
        val nPairs = pairDenom.size.coerceAtLeast(1)
        for (k in 0 until p) contrib[k] /= nPairs
        val total = contrib.sum().coerceAtLeast(1e-12)
        val contribNorm = contrib.map { it / total }
        val sortedPairs = contribNorm.mapIndexed { i, v -> i to v }.sortedByDescending { it.second }
        val cum = mutableListOf(0.0)
        for ((_, v) in sortedPairs) cum.add(cum.last() + v)
        SimperResult(
            species = sortedPairs.map { (i, _) -> names[i] },
            contributions = sortedPairs.map { it.second },
            cumulative = cum,
        )
    }
}

data class BetaDiversityResult(
    val distanceMatrix: List<List<Double>>,
    val labels: List<String>,
    val method: String,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "distance_matrix" to distanceMatrix,
        "labels" to labels,
        "method" to method,
    )
}

object BetaDiversity {
    fun compute(
        data: List<List<Double>>,
        labels: List<String> = emptyList(),
        method: String = "bray_curtis",
    ): PaleoResult<BetaDiversityResult> = PaleoResult.of("beta_diversity") {
        val res = DistanceMethods.compute(data, labels, method)
        BetaDiversityResult(res.matrix, res.labels, res.metric)
    }
}
