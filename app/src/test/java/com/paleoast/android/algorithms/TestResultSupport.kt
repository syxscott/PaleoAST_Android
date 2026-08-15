// ============================================================================
// TEST SUPPORT — PaleoResult 拆包辅助 (v1.4.0)
// ============================================================================
// 作用: 测试代码中调 `Algo.run(...).orFail()` 拿到内层值, 失败时清晰报错
// 设计: 替代 `.getOrNull()!!` (信息少) 或 try/catch (啰嗦)
// 局限: 仅测试用, 不进生产代码
// ============================================================================

package com.paleoast.android.algorithms

import org.junit.Assert.fail

/**
 * 把 [PaleoResult] 拆成 T, Failure 时 fail 测试 (带算法名 + 错误信息)
 *
 * 用法:
 * ```
 * val r = Pca.run(data).orFail("pca")
 * assertEquals(1.0, r.eigenvalues[0], 1e-9)
 * ```
 */
fun <T> PaleoResult<T>.orFail(testName: String = ""): T = this.getOrNull() ?: run {
    fail("expected Success${if (testName.isNotEmpty()) " in $testName" else ""}, got Failure(${this.errorOrNull()})")
    @Suppress("UNREACHABLE_CODE")
    throw AssertionError("unreachable")
}
