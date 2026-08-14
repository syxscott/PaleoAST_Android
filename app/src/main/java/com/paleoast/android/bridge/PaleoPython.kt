package com.paleoast.android.bridge

import com.paleoast.android.algorithms.CsvLoader
import com.paleoast.android.algorithms.Diversity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * PaleoPython — v0.9.0+ Phase 1 过渡桩
 *
 * 历史:
 *  - v0.7.x ~ v0.8.x: 通过 Chaquopy 调 Python 内核 (numpy/scipy/sklearn)
 *  - v0.9.0+ Phase 1: 弃 Chaquopy, 算法逐步 Kotlin 化 (Apache Commons Math + 自研)
 *
 * 当前状态: 桩 + 部分实装
 *  - 保持原 API 表面, 旧 caller 代码无需改
 *  - initKernel() / init() 不抛异常
 *  - ping() / kernelInfo() 返回静态 "kotlin-core" 信息
 *  - callApi(name, ...): 命中 [implemented] 集合的 → 走真实现, 否则返回 stub failure
 *  - 之后每个算法 Kotlin 化后, 把对应名字加到 [implemented] 集合即可
 */
object PaleoPython {

    @Volatile
    private var kernelInitialized = false

    /** Phase 1 已实装的 API (Kotlin 实现); 命中时 callApi 走真实现, 否则返回 stub failure */
    private val implemented: Set<String> = setOf(
        "diversity_compute",  // OK Kotlin: algorithms/Diversity.kt
        "csv_load",           // OK Kotlin: algorithms/CsvLoader.kt
        "matrix_summary",     // OK Kotlin: inline (basic stats)
        // 即将加入: pca_run, pcoa_run, rarefaction_compute, nmds_run, cox_ph_run
    )

    @Synchronized
    fun initKernel() {
        if (kernelInitialized) return
        kernelInitialized = true
    }

    @Synchronized
    fun init() {
        initKernel()
    }

    fun ping(): String? = "kotlin-core-v0.9.0"

    fun kernelInfo(): Map<String, Any?> = mapOf(
        "ok" to true,
        "kernel" to "kotlin-core",
        "version" to "0.9.0",
        "pythonVersion" to "n/a (Kotlin 重构)",
        "numpyVersion" to "n/a",
        "scipyVersion" to "n/a",
        "sklearnVersion" to "n/a",
        "implementedApis" to implemented.toList(),
        "pendingApis" to TOTAL_PALEOAST_APIS - implemented.size,
    )

    suspend fun callApi(funcName: String, vararg args: Any?): ApiResult = withContext(Dispatchers.IO) {
        try {
            when (funcName) {
                "diversity_compute" -> dispatchDiversity(args)
                "csv_load" -> dispatchCsvLoad(args)
                "matrix_summary" -> dispatchMatrixSummary(args)
                else -> notImplemented(funcName)
            }
        } catch (t: Throwable) {
            ApiResult.Failure(
                error = t.message ?: t.javaClass.simpleName,
                errorType = t.javaClass.simpleName,
                traceback = ""
            )
        }
    }

    private fun notImplemented(funcName: String): ApiResult.Failure = ApiResult.Failure(
        error = "$funcName 尚未 Kotlin 化 (Phase 1 进度: ${implemented.size}/$TOTAL_PALEOAST_APIS, 即将实装: PCA/PCoA/NMDS/Cox)",
        errorType = "NotImplemented",
        traceback = ""
    )

    // ---- real algorithm dispatchers ---------------------------------------

    private fun dispatchDiversity(args: Array<out Any?>): ApiResult.Success {
        val raw0 = args.getOrNull(0) as? List<Any?> ?: error("arg 0 must be List<Double>")
        val abundances = raw0.map { (it as? Number)?.toDouble() ?: error("abundance must be number") }
        val name = (args.getOrNull(1) as? String) ?: "Sample"
        val r = Diversity.compute(abundances, name)
        return ApiResult.Success(r.toMap())
    }

    private fun dispatchCsvLoad(args: Array<out Any?>): ApiResult.Success {
        val path = (args.getOrNull(0) as? String) ?: error("arg 0 must be file path")
        val delim = (args.getOrNull(1) as? String) ?: ","
        val hasHeader = (args.getOrNull(2) as? Boolean) ?: true
        val hasRowLabels = (args.getOrNull(3) as? Boolean) ?: false
        val missing = (args.getOrNull(4) as? String) ?: ""
        val t = CsvLoader.load(path, delim, hasHeader, hasRowLabels, missing)
        return ApiResult.Success(t.toMap())
    }

    private fun dispatchMatrixSummary(args: Array<out Any?>): ApiResult.Success {
        val rawData = args.getOrNull(0) as? List<Any?> ?: error("arg 0 must be List<List<Double>>")
        val data = rawData.map { row ->
            val rowList = row as? List<Any?> ?: error("row must be List<Double>")
            rowList.map { (it as? Number)?.toDouble() ?: error("non-numeric cell") }
        }
        val flat = data.flatten()
        val finite = flat.filter { !it.isNaN() && !it.isInfinite() }
        val nanCount = flat.size - finite.size
        val mean = if (finite.isEmpty()) Double.NaN else finite.average()
        val variance = if (finite.size < 2) 0.0 else finite.sumOf { (it - mean) * (it - mean) } / (finite.size - 1)
        val std = kotlin.math.sqrt(variance)
        return ApiResult.Success(mapOf(
            "n_rows" to data.size,
            "n_cols" to if (data.isEmpty()) 0 else data[0].size,
            "total_cells" to flat.size,
            "nan_count" to nanCount,
            "min" to (finite.minOrNull() ?: Double.NaN),
            "max" to (finite.maxOrNull() ?: Double.NaN),
            "mean" to mean,
            "std" to std,
        ))
    }

    fun getVersion(): String = "0.9.0-kotlin-core"
}

/** paleoast_api.py 中的总 API 数 (v0.8.0 baseline) */
const val TOTAL_PALEOAST_APIS = 88

sealed class ApiResult {
    data class Success(val data: Map<String, Any?>) : ApiResult()
    data class Failure(val error: String, val errorType: String, val traceback: String) : ApiResult()

    val isOk: Boolean get() = this is Success
    val isFailure: Boolean get() = this is Failure
}
