// ============================================================================
// ALGORITHM: PaleoError — 统一错误类型 (v1.1.0 工业级错误处理)
// ============================================================================
// 包含: PaleoError, InsufficientData, DimensionMismatch, SingularMatrix, NotConverged, ParseError, Unsupported, NumericalInstability ...
// 数学: sealed class 错误类型 + i18nErrorKey + algorithm 字段
// 文献: 工业级错误处理 best practice (Kotlin sealed class)
// 验证: vs 各算法测试 (抛 PaleoError 时 catch 验证 i18nErrorKey)
// 局限: 老算法继续 throw (不破坏 dispatch 层); 新算法可选用 Result<T>
// ============================================================================

package com.paleoast.android.algorithms

/**
 * PaleoError — 统一错误类型 (v1.1.0 工业级基础)
 *
 * 替代直接 throw IllegalArgumentException 等异常。
 * 新算法应该返回 Result<T, PaleoError> 而不是 throw。
 * 老算法保留 throw 行为 (避免破坏 dispatch 层和已通过的 646 测试)。
 *
 * 设计原则:
 *  - 错误类型有明确语义 (类型安全)
 *  - 携带上下文 (i18nErrorKey 让 UI 可本地化)
 *  - 兼容现有 throw 模式 (Throwable 父类)
 *
 * 用法:
 * ```
 * fun pca(data: List<List<Double>>): Result<PCAResult, PaleoError> = runCatching {
 *     if (data.isEmpty()) return Result.failure(
 *         PaleoError.InsufficientData("pca", required = 2, actual = 0)
 *     )
 *     // ... compute ...
 *     Result.success(PCAResult(...))
 * }.recoverCatching { e ->
 *     throw PaleoError.Unexpected("pca", e)
 * }
 * ```
 */
sealed class PaleoError(
    val algorithm: String,
    val i18nErrorKey: String,
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message) {
    // 注意: 不调 `RuntimeException(message, cause)` — 那会把 cause 字段设成 null
    // (若 cause=null), 后续 initCause 会因 "Can't overwrite cause" 失败.
    // 改用 `RuntimeException(message)` 保留 self-referential 状态, 再 initCause 设置 cause.
    init {
        if (cause != null) initCause(cause)
    }

    /** 输入数据不足 (空 / 行数 < 2 / 唯一组 < 2) */
    class InsufficientData(
        algorithm: String,
        val required: Int,
        val actual: Int,
        cause: Throwable? = null,
    ) : PaleoError(
        algorithm = algorithm,
        i18nErrorKey = "err_insufficient_data",
        message = "$algorithm: 需要至少 $required 个样本, 实际 $actual",
        cause = cause,
    ) {
        override fun errorArgs(): List<Any?> = listOf(algorithm, required, actual)
    }

    /** 数据维度不匹配 (列数不一致 / 协变量长度不等) */
    class DimensionMismatch(
        algorithm: String,
        val expected: Int,
        val actual: Int,
    ) : PaleoError(
        algorithm = algorithm,
        i18nErrorKey = "err_dimension_mismatch",
        message = "$algorithm: 期望维度 $expected, 实际 $actual",
    ) {
        override fun errorArgs(): List<Any?> = listOf(algorithm, expected, actual)
    }

    /** 矩阵奇异 (PCA 不可逆 / 协方差矩阵退化) */
    class SingularMatrix(
        algorithm: String,
        val context: String = "",
    ) : PaleoError(
        algorithm = algorithm,
        i18nErrorKey = "err_singular_matrix",
        message = "$algorithm: 矩阵奇异${if (context.isEmpty()) "" else " ($context)"}",
    ) {
        override fun errorArgs(): List<Any?> = listOf(algorithm, if (context.isEmpty()) "" else " ($context)")
    }

    /** 优化器未收敛 (Cox PH / NMDS / FBD 模拟) */
    class NotConverged(
        algorithm: String,
        val iterations: Int,
        val residual: Double,
        val tolerance: Double,
    ) : PaleoError(
        algorithm = algorithm,
        i18nErrorKey = "err_not_converged",
        message = "$algorithm: $iterations 次迭代后未收敛 (残差=$residual > tol=$tolerance)",
    ) {
        override fun errorArgs(): List<Any?> = listOf(algorithm, iterations, residual, tolerance)
    }

    /** 解析错误 (Newick / NEXUS / TPS / GeoJSON) */
    class ParseError(
        algorithm: String,
        val line: Int = -1,
        val column: Int = -1,
        val reason: String,
    ) : PaleoError(
        algorithm = algorithm,
        i18nErrorKey = "err_parse",
        message = "$algorithm: 解析失败" +
            (if (line >= 0) " (行 $line${if (column >= 0) ":$column" else ""})" else "") +
            " — $reason",
    ) {
        override fun errorArgs(): List<Any?> = listOf(algorithm, reason)
    }

    /** 不支持的特性 (留作未来扩展) */
    class Unsupported(
        algorithm: String,
        val feature: String,
    ) : PaleoError(
        algorithm = algorithm,
        i18nErrorKey = "err_unsupported",
        message = "$algorithm: 不支持 $feature",
    ) {
        override fun errorArgs(): List<Any?> = listOf(algorithm, feature)
    }

    /** 数值溢出 / NaN / Infinity */
    class NumericalInstability(
        algorithm: String,
        val context: String,
    ) : PaleoError(
        algorithm = algorithm,
        i18nErrorKey = "err_numerical",
        message = "$algorithm: 数值不稳定 ($context)",
    ) {
        override fun errorArgs(): List<Any?> = listOf(algorithm, context)
    }

    /** 兜底 (包住意外异常) */
    class Unexpected(
        algorithm: String,
        cause: Throwable,
    ) : PaleoError(
        algorithm = algorithm,
        i18nErrorKey = "err_unexpected",
        message = "$algorithm: ${cause.message ?: cause.javaClass.simpleName}",
        cause = cause,
    ) {
        override fun errorArgs(): List<Any?> {
            val msg = cause?.message ?: cause?.javaClass?.simpleName ?: "unknown"
            return listOf(algorithm, msg)
        }
    }

    /** 简化实现警告 (不是错误, 但用户应该知道结果精度有限) */
    class Simplified(
        algorithm: String,
        val limitation: String,
        val recommendation: String,
    ) : PaleoError(
        algorithm = algorithm,
        i18nErrorKey = "warn_simplified",
        message = "$algorithm: 简化实现 — $limitation. $recommendation",
    ) {
        override fun errorArgs(): List<Any?> = listOf(algorithm, limitation, recommendation)
    }

    companion object {
        /** 把任意 Throwable 包装成 PaleoError (用于 dispatch 层兜底) */
        fun wrap(algorithm: String, t: Throwable): PaleoError = when (t) {
            is PaleoError -> t
            is IllegalArgumentException -> InsufficientData(algorithm, 0, 0)
                .also { it.initCause(t) }
            else -> Unexpected(algorithm, t)
        }
    }

    /**
     * 错误字段 (按 i18nErrorKey 顺序) — 供 UI 层格式化本地化消息
     *
     * 设计: 子类按 i18nErrorKey 对应的字符串模板的占位符顺序提供参数.
     * 例如 "err_insufficient_data" 模板是 "%1$s: 需要至少 %2$d 个样本, 实际 %3$d",
     * 则 args = [algorithm, required, actual].
     *
     * @return 参数列表 (顺序匹配 i18nErrorKey 模板), 若 i18nErrorKey 未知则回退到 message
     */
    open fun errorArgs(): List<Any?> = listOf(message)

    // 按错误类型提供具体参数 (override errorArgs 暴露算法特定字段)
    override fun toString(): String = "${this::class.simpleName}($i18nErrorKey, $message)"
}

/**
 * Result<T, PaleoError> 的便利扩展 — 允许在链式调用中获取 algorithm 名
 */
inline fun <T> paleoRun(algorithm: String, block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: PaleoError) {
    Result.failure(e)
} catch (e: IllegalArgumentException) {
    Result.failure(PaleoError.InsufficientData(algorithm, 0, 0, cause = e))
} catch (e: Throwable) {
    Result.failure(PaleoError.Unexpected(algorithm, e))
}
