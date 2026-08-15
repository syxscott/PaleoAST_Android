// ============================================================================
// TYPE-SAFE RESULT — PaleoResult<T> sealed class (v1.4.0 类型化 API 基础)
// ============================================================================
// 设计: 替代直接 throw 模式, 算法返回 PaleoResult<T> = Success(value) | Failure(PaleoError)
// 文献: Rust Result<T, E>; Kotlin Arrow Either; 工业级错误处理 best practice
// 验证: 22+ 算法迁移到 PaleoResult (Pca / Pcoa / Nmds / Univariate / CoxPh / ...)
// 局限: 与 stdlib kotlin.Result 共存; stdlib.Result 用于跨 coroutine/callback 边界, PaleoResult 用于算法返回值
// 迁移指南:
//   - 算法签名: `fun run(...): T` → `fun run(...): PaleoResult<T>`
//   - 实现: 包在 `PaleoResult.of("algo_name") { ... }` 中, 或显式 Success/Failure
//   - 桥接: 调用 `.toApiResult { it.toMap() }` 转 ApiResult (保持向后兼容)
//   - 测试: 用 `result.isSuccess` / `result.getOrNull()` / `result.errorOrNull()` 显式断言
// ============================================================================

package com.paleoast.android.algorithms

/**
 * PaleoResult<T> — 类型化算法返回 (v1.4.0)
 *
 * sealed class 强制穷举处理 Success/Failure, 编译期保证不忽略错误.
 *
 * 与 [kotlin.Result] 区别:
 *  - 错误类型固定为 [PaleoError] (带 i18nErrorKey / algorithm / 上下文)
 *  - 无 Throwable 暴露 (避免 catch (e: Throwable) 把所有错误当 Exception 处理)
 *  - 提供 `.toApiResult` 桥接到 UI 层 [ApiResult]
 *
 * 用法:
 * ```
 * // 1. 显式构造
 * fun compute(): PaleoResult<Int> = if (input.isEmpty()) {
 *     PaleoResult.failure(PaleoError.InsufficientData("compute", 1, 0))
 * } else {
 *     PaleoResult.success(42)
 * }
 *
 * // 2. 自动捕获 (推荐用于小算法)
 * fun compute(input: List<Double>): PaleoResult<Double> = PaleoResult.of("compute") {
 *     require(input.isNotEmpty()) { "input empty" }
 *     input.average()
 * }
 *
 * // 3. 链式
 * val r = compute(input)
 *     .map { it * 2 }
 *     .flatMap { validate(it) }
 *     .onSuccess { log("ok=$it") }
 *     .onFailure { log("err=${it.message}") }
 *
 * // 4. 桥接到 UI
 * val api = r.toApiResult { mapOf("value" to it) }
 * ```
 */
sealed class PaleoResult<out T> {

    /** 成功 — 携带结果值 */
    data class Success<T>(val value: T) : PaleoResult<T>()

    /** 失败 — 携带结构化错误 (非 Throwable) */
    data class Failure(val error: PaleoError) : PaleoResult<Nothing>()

    // ---- 状态查询 ----

    val isSuccess: Boolean get() = this is Success
    val isFailure: Boolean get() = this is Failure

    /** 成功时返回值, 失败时返回 null */
    fun getOrNull(): T? = (this as? Success)?.value

    /** 失败时返回错误, 成功时返回 null */
    fun errorOrNull(): PaleoError? = (this as? Failure)?.error

    // ---- 链式变换 (inline, 无 lambda allocation) ----

    /** 成功时变换值, 失败时透传 */
    inline fun <R> map(transform: (T) -> R): PaleoResult<R> = when (this) {
        is Success -> Success(transform(value))
        is Failure -> this
    }

    /** 成功时返回新 PaleoResult, 失败时透传 (monadic bind) */
    inline fun <R> flatMap(transform: (T) -> PaleoResult<R>): PaleoResult<R> = when (this) {
        is Success -> transform(value)
        is Failure -> this
    }

    /** 成功时执行副作用, 返回自身 (用于 log/telemetry) */
    inline fun onSuccess(action: (T) -> Unit): PaleoResult<T> {
        if (this is Success) action(value)
        return this
    }

    /** 失败时执行副作用, 返回自身 */
    inline fun onFailure(action: (PaleoError) -> Unit): PaleoResult<T> {
        if (this is Failure) action(error)
        return this
    }

    /** 成功返回值, 失败时返回 default (惰性求值) */
    inline fun getOrElse(default: () -> @UnsafeVariance T): T = when (this) {
        is Success -> value
        is Failure -> default()
    }

    /** 转换为 stdlib kotlin.Result (用于和 coroutine 互操作) */
    fun toStdlibResult(): Result<T> = when (this) {
        is Success -> Result.success(value)
        is Failure -> Result.failure(error)
    }

    companion object {
        fun <T> success(value: T): PaleoResult<T> = Success(value)
        fun failure(error: PaleoError): PaleoResult<Nothing> = Failure(error)

        /**
         * 块式构造 — 把同步代码的异常自动转 PaleoError
         *
         * 捕获顺序:
         *  1. [PaleoError] (已是结构化错误, 直接包)
         *  2. [IllegalArgumentException] (Kotlin `require()`) → [PaleoError.InsufficientData]
         *  3. [Throwable] (兜底) → [PaleoError.Unexpected]
         *
         * @param algorithm 算法名, 写入 PaleoError.algorithm (供 i18n + 日志)
         */
        inline fun <T> of(algorithm: String = "unknown", block: () -> T): PaleoResult<T> = try {
            Success(block())
        } catch (e: PaleoError) {
            Failure(e)
        } catch (e: IllegalArgumentException) {
            // 通过构造器传 cause, 不走 initCause (避免 "Can't overwrite cause" 异常)
            Failure(PaleoError.InsufficientData(algorithm, 0, 0, cause = e))
        } catch (e: Throwable) {
            Failure(PaleoError.Unexpected(algorithm, e))
        }
    }
}

// 桥接扩展 toApiResult 放在 com.paleoast.android.bridge.BridgeSupport.kt (避免 algorithms ↔ bridge 循环 import)
