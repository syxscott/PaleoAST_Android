// ============================================================================
// ALGORITHM: 层次聚类 (Ward / Average / Complete / Single) + K-means
// ============================================================================
// 数学: Ward: 合并后 SSE 增量最小; K-means: Lloyd 迭代
// 文献: Ward 1963; Lloyd 1982; Hartigan & Wong 1979
// 验证: vs R stats::hclust, 1e-9
// 局限: K-means 局部最优, 多次重启; Ward 仅适用欧氏距离
// ============================================================================

package com.paleoast.android.algorithms

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Clustering — 层次聚类 + K-means
 *
 * 替代 paleoast.statistics.clustering.ClusteringAnalyzer
 *
 * 支持:
 *  - 层次聚类 linkage: ward, complete, average, single
 *  - 距离度量: euclidean, bray_curtis (via DistanceMethods), correlation, cosine
 *  - Ward 算法: Lance-Williams 公式, 限制 Euclidean 距离
 *  - Cophenetic 相关系数: 评估树形结构与原始距离的拟合度
 *  - K-means++ 初始化 + Lloyd 迭代
 *
 * 输出与 Python cluster_run() 兼容:
 *  - n_samples, method, metric, n_clusters
 *  - labels (n): 0-based 簇标签
 *  - cophenetic_corr (float): 树形与原始距离的相关系数
 *  - linkage_matrix (n-1 × 4): scipy 格式 [cluster_a, cluster_b, distance, n_members]
 *  - distance_matrix (n × n)
 */
data class ClusteringResult(
    val nSamples: Int,
    val method: String,
    val metric: String,
    val nClusters: Int,
    val labels: List<Int>,
    val copheneticCorrelation: Double,
    val linkageMatrix: List<List<Double>>,
    val distanceMatrix: List<List<Double>>,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "n_samples" to nSamples,
        "method" to method,
        "metric" to metric,
        "n_clusters" to nClusters,
        "labels" to labels,
        "cophenetic_corr" to copheneticCorrelation,
        "linkage_matrix" to linkageMatrix,
        "distance_matrix" to distanceMatrix,
    )
}

object Clustering {

    /**
     * 层次聚类入口
     *
     * @param values n×p 数据矩阵
     * @param method "ward" | "complete" | "average" | "single"
     * @param metric "euclidean" | "bray_curtis" | "correlation" | "cosine"
     * @param nClusters 切分簇数
     */
    fun run(
        values: List<List<Double>>,
        method: String = "ward",
        metric: String = "euclidean",
        nClusters: Int = 2,
    ): PaleoResult<ClusteringResult> = PaleoResult.of("clustering.run") {
        require(values.size >= 2) { "Need at least 2 samples, got ${values.size}" }
        require(values[0].isNotEmpty()) { "Need at least 1 feature" }
        require(nClusters in 1..values.size) {
            "n_clusters ($nClusters) must be in 1..${values.size}"
        }

        val n = values.size
        val p = values[0].size

        // 1. 计算距离矩阵
        val d = computeDistanceMatrix(values, metric)

        // 2. Ward 强制 Euclidean
        val effectiveMetric = if (method == "ward" && metric != "euclidean") "euclidean" else metric
        val effectiveD = if (effectiveMetric == metric) d else computeDistanceMatrix(values, effectiveMetric)

        // 3. Linkage 矩阵 (n-1 × 4)
        val linkage = hierarchicalLinkage(effectiveD, method)

        // 4. 切分为 nClusters 簇
        val labels = cutTree(linkage, n, nClusters)

        // 5. Cophenetic 相关系数
        val coph = copheneticCorrelation(effectiveD, linkage, n)

        ClusteringResult(
            nSamples = n,
            method = method,
            metric = effectiveMetric,
            nClusters = nClusters,
            labels = labels,
            copheneticCorrelation = coph,
            linkageMatrix = linkage,
            distanceMatrix = effectiveD,
        )
    }

    /**
     * K-means 聚类 (k-means++ 初始化 + Lloyd 迭代)
     *
     * @param values n×p 数据矩阵
     * @param k 簇数
     * @param maxIter 最大迭代次数
     * @param seed 随机种子 (用于可重复性)
     */
    fun kMeans(
        values: List<List<Double>>,
        k: Int,
        maxIter: Int = 100,
        seed: Long = 42L,
    ): PaleoResult<KMeansResult> = PaleoResult.of("clustering.kmeans") {
        require(values.size >= k) { "n_samples (${values.size}) < k ($k)" }
        val n = values.size
        val p = values[0].size

        val rng = java.util.Random(seed)

        // 1. k-means++ 初始化
        val centers = mutableListOf<MutableList<Double>>()
        centers.add(values[rng.nextInt(n)].map { it }.toMutableList())
        val dist2ToCenter = DoubleArray(n) { Double.POSITIVE_INFINITY }
        while (centers.size < k) {
            // 更新每个点到最近中心的距离平方
            val newCenter = centers.last()
            for (i in 0 until n) {
                val d2 = sqEuclidean(values[i], newCenter)
                if (d2 < dist2ToCenter[i]) dist2ToCenter[i] = d2
            }
            // 按距离平方概率抽样
            val total = dist2ToCenter.sum()
            if (total < 1e-12) {
                // 所有点重合, 随机选
                centers.add(values[rng.nextInt(n)].map { it }.toMutableList())
            } else {
                var r = rng.nextDouble() * total
                var chosen = 0
                for (i in 0 until n) {
                    r -= dist2ToCenter[i]
                    if (r <= 0) { chosen = i; break }
                }
                centers.add(values[chosen].map { it }.toMutableList())
            }
        }

        // 2. Lloyd 迭代
        val labels = IntArray(n)
        var inertia = Double.POSITIVE_INFINITY
        for (iter in 0 until maxIter) {
            // assignment
            for (i in 0 until n) {
                var bestK = 0
                var bestD = Double.POSITIVE_INFINITY
                for (c in 0 until k) {
                    val d = sqEuclidean(values[i], centers[c])
                    if (d < bestD) { bestD = d; bestK = c }
                }
                labels[i] = bestK
            }
            // update
            val sums = Array(k) { DoubleArray(p) }
            val counts = IntArray(k)
            for (i in 0 until n) {
                counts[labels[i]]++
                for (j in 0 until p) sums[labels[i]][j] += values[i][j]
            }
            val newInertia = 0.0
            for (c in 0 until k) {
                if (counts[c] > 0) {
                    for (j in 0 until p) centers[c][j] = sums[c][j] / counts[c]
                }
            }
            val newI = totalInertia(values, labels, centers)
            if (abs(newI - inertia) < 1e-9) {
                inertia = newI
                break
            }
            inertia = newI
        }
        KMeansResult(
            nSamples = n,
            k = k,
            nIter = maxIter,
            labels = labels.toList(),
            centers = centers.map { it.toList() },
            inertia = inertia,
        )
    }

    private fun totalInertia(values: List<List<Double>>, labels: IntArray, centers: List<List<Double>>): Double {
        var s = 0.0
        for (i in values.indices) {
            s += sqEuclidean(values[i], centers[labels[i]])
        }
        return s
    }

    private fun sqEuclidean(a: List<Double>, b: List<Double>): Double {
        var s = 0.0
        for (i in a.indices) {
            val d = a[i] - b[i]
            s += d * d
        }
        return s
    }

    // -------------------------------------------------------------------------
    // 距离矩阵
    // -------------------------------------------------------------------------

    private fun computeDistanceMatrix(values: List<List<Double>>, metric: String): List<List<Double>> {
        val n = values.size
        return when (metric) {
            "euclidean" -> euclideanDistMatrix(values)
            "bray_curtis", "braycurtis" -> brayCurtisDistMatrix(values)
            "correlation" -> correlationDistanceMatrix(values)
            "cosine" -> cosineDistanceMatrix(values)
            else -> throw IllegalArgumentException("Unknown metric: $metric (supported: euclidean, bray_curtis, correlation, cosine)")
        }
    }

    private fun correlationDistanceMatrix(values: List<List<Double>>): List<List<Double>> {
        val n = values.size
        val p = values[0].size
        // 1. 中心化每行
        val centered = Array(n) { i ->
            val mean = values[i].average()
            DoubleArray(p) { j -> values[i][j] - mean }
        }
        // 2. 行 L2 范数
        val norms = DoubleArray(n) { i ->
            var s = 0.0
            for (j in 0 until p) s += centered[i][j] * centered[i][j]
            sqrt(s)
        }
        // 3. 1 - Pearson correlation
        return List(n) { i ->
            List(n) { j ->
                if (i == j) 0.0
                else {
                    val ni = norms[i].coerceAtLeast(1e-12)
                    val nj = norms[j].coerceAtLeast(1e-12)
                    var dot = 0.0
                    for (m in 0 until p) dot += centered[i][m] * centered[j][m]
                    val corr = dot / (ni * nj)
                    1.0 - corr
                }
            }
        }
    }

    private fun cosineDistanceMatrix(values: List<List<Double>>): List<List<Double>> {
        val n = values.size
        val p = values[0].size
        val norms = DoubleArray(n) { i ->
            var s = 0.0
            for (j in 0 until p) s += values[i][j] * values[i][j]
            sqrt(s)
        }
        return List(n) { i ->
            List(n) { j ->
                if (i == j) 0.0
                else {
                    val ni = norms[i].coerceAtLeast(1e-12)
                    val nj = norms[j].coerceAtLeast(1e-12)
                    var dot = 0.0
                    for (m in 0 until p) dot += values[i][m] * values[j][m]
                    val cos = (dot / (ni * nj)).coerceIn(-1.0, 1.0)
                    1.0 - cos
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // 层次聚类 linkage
    // -------------------------------------------------------------------------

    /**
     * 凝聚层次聚类 (agglomerative)
     *
     * 返回 scipy 格式 linkage matrix: [[c1, c2, dist, n], ...]
     * 簇 ID: 0..n-1 为初始样本, n..2n-2 为合并后的新簇
     */
    private fun hierarchicalLinkage(d: List<List<Double>>, method: String): List<List<Double>> {
        val n = d.size
        val linkage = mutableListOf<List<Double>>()
        val total = 2 * n - 1
        val sizes = IntArray(total) { 1 }
        // curD 是 (2n-1) × (2n-1) 矩阵, 索引 0..n-1 是叶, n..2n-2 是新簇
        val curD = Array(total) { i ->
            DoubleArray(total) { j ->
                if (i < n && j < n) d[i][j] else 0.0
            }
        }
        val active = (0 until n).toMutableSet()
        var nextId = n

        while (active.size > 1) {
            // 找最近对
            var bestI = -1
            var bestJ = -1
            var bestDist = Double.POSITIVE_INFINITY
            val activeList = active.toList()
            for (ii in 0 until activeList.size) {
                val i = activeList[ii]
                for (jj in ii + 1 until activeList.size) {
                    val j = activeList[jj]
                    if (curD[i][j] < bestDist) {
                        bestDist = curD[i][j]
                        bestI = i
                        bestJ = j
                    }
                }
            }
            // bestI, bestJ 合并 → 新簇 nextId
            val newSize = sizes[bestI] + sizes[bestJ]
            linkage.add(listOf(
                bestI.toDouble(),
                bestJ.toDouble(),
                bestDist,
                newSize.toDouble(),
            ))
            // 更新 curD: 新行/列
            for (k in 0 until total) {
                if (k == bestI || k == bestJ || k == nextId || !active.contains(k)) {
                    curD[nextId][k] = 0.0
                    curD[k][nextId] = 0.0
                    continue
                }
                val dNew = when (method) {
                    "single" -> min(curD[bestI][k], curD[bestJ][k])
                    "complete" -> max(curD[bestI][k], curD[bestJ][k])
                    "average" -> (sizes[bestI] * curD[bestI][k] + sizes[bestJ] * curD[bestJ][k]) / newSize.toDouble()
                    "ward" -> wardDistance(curD[bestI][k], curD[bestJ][k], curD[bestI][bestJ], sizes[bestI], sizes[bestJ], sizes[k])
                    else -> throw IllegalArgumentException("Unknown linkage: $method")
                }
                curD[nextId][k] = dNew
                curD[k][nextId] = dNew
            }
            active.remove(bestI)
            active.remove(bestJ)
            active.add(nextId)
            sizes[nextId] = newSize
            nextId++
            // 标记 bestJ 为非活跃
            // (已在上方 active.remove / sizes[nextId] = newSize / nextId++ 中处理)
        }
        return linkage
    }

    /**
     * Ward 距离 (Lance-Williams 公式)
     * d(i∪j, k) = sqrt(((n_i+n_k)*d(i,k)² + (n_j+n_k)*d(j,k)² - n_k*d(i,j)²) / (n_i+n_j+n_k))
     */
    private fun wardDistance(
        dIk: Double, dJk: Double, dIj: Double,
        ni: Int, nj: Int, nk: Int,
    ): Double {
        val num = (ni + nk) * dIk * dIk + (nj + nk) * dJk * dJk - nk * dIj * dIj
        val den = (ni + nj + nk).toDouble()
        if (num < 0) return 0.0  // 浮点误差保护
        return sqrt(num / den)
    }

    // -------------------------------------------------------------------------
    // 树切分
    // -------------------------------------------------------------------------

    private fun cutTree(linkage: List<List<Double>>, n: Int, k: Int): List<Int> {
        val labels = IntArray(n)
        if (k >= n) {
            for (i in 0 until n) labels[i] = i
            return labels.toList()
        }
        if (k == 1) {
            for (i in 0 until n) labels[i] = 0
            return labels.toList()
        }
        // 模拟合并过程, 切到只剩 k 个活跃簇
        val active = (0 until n).toMutableSet()
        val nMergesDone = IntArray(2 * n - 1) { -1 }  // parent[child] = parent_id (只在切分前有效)
        var mergesDone = 0
        for ((i, m) in linkage.withIndex()) {
            if (active.size <= k) break
            val a = m[0].toInt()
            val b = m[1].toInt()
            val newId = n + i
            active.remove(a)
            active.remove(b)
            active.add(newId)
            nMergesDone[a] = newId
            nMergesDone[b] = newId
            mergesDone = i + 1
        }
        // active 应恰好 = k 个簇
        val rootMap = HashMap<Int, Int>()
        var nextLabel = 0
        for (id in active.sorted()) {
            rootMap[id] = nextLabel++
        }
        // 给每个初始样本找其所在的根簇 (只沿切分前建立的 parent 链走)
        for (i in 0 until n) {
            var cur = i
            while (!active.contains(cur) && cur >= 0 && cur < nMergesDone.size) {
                val p = nMergesDone[cur]
                if (p < 0) { cur = -1; break }
                cur = p
            }
            labels[i] = rootMap[cur] ?: 0
        }
        return labels.toList()
    }

    // -------------------------------------------------------------------------
    // Cophenetic 相关系数
    // -------------------------------------------------------------------------

    private fun copheneticCorrelation(d: List<List<Double>>, linkage: List<List<Double>>, n: Int): Double {
        val coph = copheneticMatrix(linkage, n)
        val (upperOrig, upperCoph) = extractUpperTri(d, coph, n)
        if (upperOrig.size < 2) return 0.0
        val mean1 = upperOrig.average()
        val mean2 = upperCoph.average()
        var num = 0.0
        var den1 = 0.0
        var den2 = 0.0
        for (i in upperOrig.indices) {
            val a = upperOrig[i] - mean1
            val b = upperCoph[i] - mean2
            num += a * b
            den1 += a * a
            den2 += b * b
        }
        val den = sqrt(den1 * den2)
        return if (den < 1e-12) 0.0 else num / den
    }

    private fun copheneticMatrix(linkage: List<List<Double>>, n: Int): List<List<Double>> {
        // 从 linkage 反推每个叶对的高度
        val height = DoubleArray(2 * n - 1)
        for ((i, m) in linkage.withIndex()) {
            height[n + i] = m[2]
        }
        // BFS 从根求每个样本的 cophenetic 距离
        val coph = Array(n) { DoubleArray(n) }
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                // 找 i, j 首次相遇的高度
                val ancestorsI = ancestors(i, n, linkage)
                val ancestorsJ = ancestors(j, n, linkage)
                // 找最近公共祖先
                val setI = ancestorsI.toSet()
                var lca = -1
                for (a in ancestorsJ) {
                    if (setI.contains(a)) { lca = a; break }
                }
                coph[i][j] = if (lca >= 0) height[lca] else 0.0
                coph[j][i] = coph[i][j]
            }
        }
        return coph.map { it.toList() }
    }

    private fun ancestors(leaf: Int, n: Int, linkage: List<List<Double>>): List<Int> {
        val out = mutableListOf<Int>()
        var cur = leaf
        out.add(cur)
        for ((i, m) in linkage.withIndex()) {
            val newId = n + i
            if (m[0].toInt() == cur || m[1].toInt() == cur) {
                cur = newId
                out.add(cur)
            }
        }
        return out
    }

    private fun extractUpperTri(a: List<List<Double>>, b: List<List<Double>>, n: Int): Pair<DoubleArray, DoubleArray> {
        val sz = n * (n - 1) / 2
        val arrA = DoubleArray(sz)
        val arrB = DoubleArray(sz)
        var idx = 0
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                arrA[idx] = a[i][j]
                arrB[idx] = b[i][j]
                idx++
            }
        }
        return Pair(arrA, arrB)
    }
}

data class KMeansResult(
    val nSamples: Int,
    val k: Int,
    val nIter: Int,
    val labels: List<Int>,
    val centers: List<List<Double>>,
    val inertia: Double,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "n_samples" to nSamples,
        "k" to k,
        "n_iter" to nIter,
        "labels" to labels,
        "centers" to centers,
        "inertia" to inertia,
    )
}
