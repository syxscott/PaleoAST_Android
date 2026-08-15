// ============================================================================
// ERROR MESSAGES — i18n 错误消息查找辅助 (v1.5.0)
// ============================================================================
// 设计: 把 ApiResult.Failure / AnalysisResult.Failure / Throwable / PaleoError
//       统一转成本地化字符串. UI 层不需要重复 getString(...) 逻辑.
// 文献: Android 资源 i18n + sealed class 错误类型
// 验证: ErrorMessageTest (5+ 用例覆盖所有 PaleoError 子类 + 兜底)
// 局限: 仅同步; 异步错误流留给后续 v1.6+
// ============================================================================

package com.paleoast.android.bridge

import android.content.Context
import com.paleoast.android.R
import com.paleoast.android.algorithms.PaleoError
import com.paleoast.android.data.AnalysisResult

/**
 * 错误信息资源 ID 缓存 — 用 i18n key 找 R.string.* id, 找不到时回退到 R.string.error_unknown.
 *
 * 查找逻辑:
 *  1. 拿 i18n key (e.g. "err_insufficient_data")
 *  2. 用 Context.getResources().getIdentifier(key, "string", packageName) 找 ID
 *  3. 若找到, 用 Context.getString(id, *args) 格式化
 *  4. 若没找到, 用 R.string.error_unknown 兜底, 拼上原始 message
 */
object ErrorMessages {
    /**
     * 把 [ApiResult.Failure] 转成本地化字符串.
     *
     * @return 本地化错误消息 (永不抛异常, 保证 UI 层能稳定显示)
     */
    fun format(context: Context, failure: ApiResult.Failure): String {
        val key = failure.i18nErrorKey ?: return failure.error
        val resId = lookupResId(context, key) ?: return "${failure.error} [key=$key]"
        return try {
            context.getString(resId, *failure.errorArgs.toTypedArray())
        } catch (e: Throwable) {
            // 参数不匹配模板 (开发期 bug) — 兜底显示原始 message
            failure.error
        }
    }

    /**
     * 把 [AnalysisResult.Failure] 转成本地化字符串.
     */
    fun format(context: Context, failure: AnalysisResult.Failure): String {
        val key = failure.i18nErrorKey ?: return failure.error
        val resId = lookupResId(context, key) ?: return "${failure.error} [key=$key]"
        return try {
            context.getString(resId, *failure.errorArgs.toTypedArray())
        } catch (e: Throwable) {
            failure.error
        }
    }

    /**
     * 把 [PaleoError] 直接转成本地化字符串.
     *
     * 用法: 已知是 PaleoError 的场景 (e.g. 单元测试, 自定义错误路径)
     */
    fun format(context: Context, error: PaleoError): String {
        val resId = lookupResId(context, error.i18nErrorKey) ?: return error.message ?: error.i18nErrorKey
        return try {
            context.getString(resId, *error.errorArgs().toTypedArray())
        } catch (e: Throwable) {
            error.message ?: error.i18nErrorKey
        }
    }

    /**
     * 兜底: 把任意 [Throwable] 包装成 [PaleoError.Unexpected] 再 format.
     */
    fun format(context: Context, t: Throwable): String {
        val wrapped = PaleoError.Unexpected("app", t)
        return format(context, wrapped)
    }

    /**
     * 用 i18n key 找 R.string.* id. 找不到返 null.
     */
    private fun lookupResId(context: Context, key: String): Int? {
        val id: Int = try {
            context.resources.getIdentifier(key, "string", context.packageName)
        } catch (e: Throwable) {
            return null
        }
        return if (id != 0) id else null
    }
}
