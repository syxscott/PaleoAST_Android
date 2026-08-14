package com.paleoast.android.algorithms

import kotlin.math.sqrt

/**
 * DistanceMethods — 距离矩阵 + 树构建
 * 替代 paleoast.phylogenetics.distance_methods
 */

/** Euclidean 距离矩阵 n×n (sample × feature → D[i][j]) */
fun euclideanDistMatrix(data: List<List<Double>>): List<List<Double>> {
    val n = data.size
    val d = Array(n) { DoubleArray(n) }
    for (i in 0 until n) {
        for (j in i + 1 until n) {
            var s = 0.0
            for (k in data[i].indices) {
                val diff = data[i][k] - data[j][k]
                s += diff * diff
            }
            val v = sqrt(s)
            d[i][j] = v
            d[j][i] = v
        }
    }
    return d.map { it.toList() }
}

/** Bray-Curtis 距离 (生态学常用) */
fun brayCurtisDistMatrix(data: List<List<Double>>): List<List<Double>> {
    val n = data.size
    val d = Array(n) { DoubleArray(n) }
    for (i in 0 until n) {
        for (j in i + 1 until n) {
            var num = 0.0
            var den = 0.0
            for (k in data[i].indices) {
                num += kotlin.math.abs(data[i][k] - data[j][k])
                den += data[i][k] + data[j][k]
            }
            val v = if (den > 0) num / den else 0.0
            d[i][j] = v
            d[j][i] = v
        }
    }
    return d.map { it.toList() }
}

data class DistanceMatrix(
    val matrix: List<List<Double>>,
    val labels: List<String>,
    val metric: String,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "matrix" to matrix,
        "labels" to labels,
        "metric" to metric,
    )
}

object DistanceMethods {
    fun compute(
        data: List<List<Double>>,
        labels: List<String> = emptyList(),
        metric: String = "euclidean",
    ): DistanceMatrix {
        val n = data.size
        val resolvedLabels = if (labels.isEmpty()) (0 until n).map { "sample_$it" } else labels
        val m = when (metric) {
            "bray_curtis" -> brayCurtisDistMatrix(data)
            "euclidean" -> euclideanDistMatrix(data)
            else -> euclideanDistMatrix(data)
        }
        return DistanceMatrix(m, resolvedLabels, metric)
    }
}
