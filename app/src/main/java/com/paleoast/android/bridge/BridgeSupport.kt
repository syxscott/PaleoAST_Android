// ============================================================================
// BRIDGE SUPPORT — PaleoResult ↔ ApiResult 桥接 (v1.4.0)
// ============================================================================
// 设计: 把 algorithms.PaleoResult<T> 桥接到 bridge.ApiResult (保持 UI 层 ApiResult 接口不变)
// 文献: sealed class 类型安全 + i18nErrorKey 透传
// 验证: PaleoResultTest.toApiResult_* (3 个测试覆盖 Success / Failure / 异常 message)
// 局限: 仅同步 API; 异步 / 流的桥接留给后续 v1.5+
// ============================================================================

package com.paleoast.android.bridge

import com.paleoast.android.algorithms.PaleoError
import com.paleoast.android.algorithms.PaleoResult

/**
 * 桥接到 UI 层 [ApiResult] — 保留向后兼容 (现有 UI 代码不变)
 *
 * @param valueToMap 成功时把 T 序列化为 Map (通常是 `it.toMap()`)
 *
 * 用法:
 * ```
 * private fun dispatchPca(args: Array<out Any?>) =
 *     Pca.run(toDoubleMatrix(args[0], "data"), ...).toApiResult { it.toMap() }
 * ```
 */
fun <T> PaleoResult<T>.toApiResult(valueToMap: (T) -> Map<String, Any?>): ApiResult = when (this) {
    is PaleoResult.Success -> ApiResult.Success(valueToMap(value))
    is PaleoResult.Failure -> ApiResult.Failure(
        error = error.message ?: error.i18nErrorKey,
        errorType = error.javaClass.simpleName,
        traceback = error.stackTraceToString().take(2000),  // 限长, 防止 OOM
        i18nErrorKey = error.i18nErrorKey,
        errorArgs = error.errorArgs(),
    )
}

/**
 * 把 [PaleoError] 直接转 [ApiResult.Failure] (用于算法之外的错误包装)
 *
 * 用法:
 * ```
 * return someBridgeFn(args).toApiResult()
 * ```
 */
fun PaleoError.toApiResultFailure(): ApiResult.Failure = ApiResult.Failure(
    error = message ?: i18nErrorKey,
    errorType = javaClass.simpleName,
    traceback = stackTraceToString().take(2000),
    i18nErrorKey = i18nErrorKey,
    errorArgs = errorArgs(),
)
