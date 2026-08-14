package com.paleoast.android.data

import kotlinx.serialization.Serializable

/**
 * 数据模型 — Kotlin 端对 Python API 返回值的镜像
 *
 * 所有列表使用 List<Double> / List<Float>, 因为 JSON 解出来都是 Double
 * 数值精度: 浮点用 Double, 整数用 Int
 */

// ============== 通用 ==============

@Serializable
data class ApiError(
    val error: String,
    val errorType: String,
    val traceback: String = "",
)

// ============== 矩阵摘要 ==============

@Serializable
data class MatrixSummary(
    val nRows: Int,
    val nCols: Int,
    val mean: List<Double>,
    val std: List<Double>,
    val min: List<Double>,
    val max: List<Double>,
    val missingCount: List<Int>,
) {
    companion object {
        fun fromMap(m: Map<String, Any?>): MatrixSummary = MatrixSummary(
            nRows = (m["n_rows"] as? Number)?.toInt() ?: 0,
            nCols = (m["n_cols"] as? Number)?.toInt() ?: 0,
            mean = (m["mean"] as? List<*>)?.mapNotNull { (it as? Number)?.toDouble() } ?: emptyList(),
            std = (m["std"] as? List<*>)?.mapNotNull { (it as? Number)?.toDouble() } ?: emptyList(),
            min = (m["min"] as? List<*>)?.mapNotNull { (it as? Number)?.toDouble() } ?: emptyList(),
            max = (m["max"] as? List<*>)?.mapNotNull { (it as? Number)?.toDouble() } ?: emptyList(),
            missingCount = (m["missing_count"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() } ?: emptyList(),
        )
    }
}

// ============== PCA ==============

@Serializable
data class PCAResult(
    val scores: List<List<Double>>,           // n × k (samples × components)
    // v0.8.0+: loadings shape is (k × p) = (components × features), 在 Python 端
    //   `paleoast/statistics/pca.py:_pca_correlation/_pca_covariance` 已转置 (`(V*sqrt(λ)).T`).
    //   ⚠️ 与 desktop PaleoAST (p × k) 不一样 — 跨平台对比时务必明确维度.
    //   访问约定: loadings[pc][feature] (pc=0..k-1, feature=0..p-1)
    val loadings: List<List<Double>>,
    val eigenvalues: List<Double>,
    val explainedVariance: List<Double>,      // 0-1
    val cumulativeVariance: List<Double>,     // 0-1
    val meanVector: List<Double>,
    val stdVector: List<Double> = emptyList(),
    val nComponents: Int = 0,
    val method: String = "covariance",
    val rowLabels: List<String> = emptyList(),
) {
    companion object {
        fun fromMap(m: Map<String, Any?>): PCAResult = PCAResult(
            scores = (m["scores"] as? List<*>)?.map { row -> (row as? List<*>)?.mapNotNull { (it as? Number)?.toDouble() } ?: emptyList() } ?: emptyList(),
            loadings = (m["loadings"] as? List<*>)?.map { row -> (row as? List<*>)?.mapNotNull { (it as? Number)?.toDouble() } ?: emptyList() } ?: emptyList(),
            eigenvalues = (m["eigenvalues"] as? List<*>)?.mapNotNull { (it as? Number)?.toDouble() } ?: emptyList(),
            explainedVariance = (m["explained_variance"] as? List<*>)?.mapNotNull { (it as? Number)?.toDouble() } ?: emptyList(),
            cumulativeVariance = (m["cumulative_variance"] as? List<*>)?.mapNotNull { (it as? Number)?.toDouble() } ?: emptyList(),
            meanVector = (m["mean_vector"] as? List<*>)?.mapNotNull { (it as? Number)?.toDouble() } ?: emptyList(),
            stdVector = (m["std_vector"] as? List<*>)?.mapNotNull { (it as? Number)?.toDouble() } ?: emptyList(),
            nComponents = (m["n_components"] as? Number)?.toInt() ?: 0,
            method = (m["method"] as? String) ?: "covariance",
            rowLabels = (m["row_labels"] as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList(),
        )
    }
}

// ============== NMDS ==============

@Serializable
data class NMDSResult(
    val coordinates: List<List<Double>>,
    val stress: Double,
    val nIterations: Int,
    val converged: Boolean,
    val rowLabels: List<String> = emptyList(),
) {
    companion object {
        fun fromMap(m: Map<String, Any?>): NMDSResult = NMDSResult(
            coordinates = (m["coordinates"] as? List<*>)?.map { row -> (row as? List<*>)?.mapNotNull { (it as? Number)?.toDouble() } ?: emptyList() } ?: emptyList(),
            stress = (m["stress"] as? Number)?.toDouble() ?: Double.NaN,
            nIterations = (m["n_iterations"] as? Number)?.toInt() ?: 0,
            converged = (m["converged"] as? Boolean) ?: false,
            rowLabels = (m["row_labels"] as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList(),
        )
    }
}

// ============== PCoA ==============

@Serializable
data class PCoAResult(
    val coordinates: List<List<Double>>,
    val eigenvalues: List<Double>,
    val proportionExplained: List<Double>,
    val distanceMetric: String = "",
    val distanceMatrix: List<List<Double>> = emptyList(),
    val rowLabels: List<String> = emptyList(),
) {
    companion object {
        fun fromMap(m: Map<String, Any?>): PCoAResult = PCoAResult(
            coordinates = (m["coordinates"] as? List<*>)?.map { row -> (row as? List<*>)?.mapNotNull { (it as? Number)?.toDouble() } ?: emptyList() } ?: emptyList(),
            eigenvalues = (m["eigenvalues"] as? List<*>)?.mapNotNull { (it as? Number)?.toDouble() } ?: emptyList(),
            proportionExplained = (m["proportion_explained"] as? List<*>)?.mapNotNull { (it as? Number)?.toDouble() } ?: emptyList(),
            distanceMetric = (m["distance_metric"] as? String) ?: "",
            distanceMatrix = (m["distance_matrix"] as? List<*>)?.map { row -> (row as? List<*>)?.mapNotNull { (it as? Number)?.toDouble() } ?: emptyList() } ?: emptyList(),
            rowLabels = (m["row_labels"] as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList(),
        )
    }
}

// ============== Diversity ==============

@Serializable
data class DiversityResult(
    val shannon: Double = 0.0,
    val simpson: Double = 0.0,
    val chao1: Double = 0.0,
    val observed: Int = 0,
    val fisherAlpha: Double = 0.0,
    val pielou: Double = 0.0,
    val margalef: Double = 0.0,
) {
    companion object {
        /**
         * 从 Python 端返回的 DiversityResult 字典中解析 (i18n 双语字段)
         */
        fun fromMap(m: Map<String, Any?>): DiversityResult {
            val indices = m["indices"] as? Map<String, Any?> ?: emptyMap()
            fun dci(key: String): Double {
                val idx = indices[key] as? Map<String, Any?> ?: return 0.0
                return (idx["value"] as? Number)?.toDouble() ?: 0.0
            }
            return DiversityResult(
                shannon    = dci("shannon"),
                simpson    = dci("simpson"),
                chao1      = dci("chao1"),
                observed   = (m["taxa_count"] as? Number)?.toInt() ?: 0,
                fisherAlpha = dci("fisher_alpha"),
                pielou     = dci("pielou"),
                margalef   = dci("margalef"),
            )
        }
    }
}

// ============== Rarefaction ==============

@Serializable
data class RarefactionCurve(
    val sampleSizes: List<Double>,
    val expectedRichness: List<Double>,
) {
    companion object {
        fun fromMap(m: Map<String, Any?>): RarefactionCurve = RarefactionCurve(
            sampleSizes = (m["sample_sizes"] as? List<*>)?.mapNotNull { (it as? Number)?.toDouble() } ?: emptyList(),
            expectedRichness = (m["expected_richness"] as? List<*>)?.mapNotNull { (it as? Number)?.toDouble() } ?: emptyList(),
        )
    }
}

// ============== 内核信息 ==============

@Serializable
data class KernelInfo(
    val paleoastVersion: String = "?",
    val pythonVersion: String = "?",
    val numpyVersion: String = "?",
    val scipyVersion: String = "?",
    val sklearnVersion: String? = null,
    val platform: String = "?",
) {
    companion object {
        fun fromMap(m: Map<String, Any?>): KernelInfo = KernelInfo(
            paleoastVersion = (m["paleoast_version"] as? String) ?: "?",
            pythonVersion = (m["python_version"] as? String) ?: "?",
            numpyVersion = (m["numpy_version"] as? String) ?: "?",
            scipyVersion = (m["scipy_version"] as? String) ?: "?",
            sklearnVersion = (m["sklearn_version"] as? String),
            platform = (m["platform"] as? String) ?: "?",
        )
    }
}
