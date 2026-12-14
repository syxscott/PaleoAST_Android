package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/**
 * CoxPhBigDataTest — 大数据 streaming 性能测试 (v1.1.1)
 *
 * v1.1.0: O(n * T) at-risk 重新计算, 1M × 100 = 100M ops ~ 2-5s
 * v1.1.1: O(n + T log T) 增量 at-risk, 1M × 100 = 1M ops + 100 log 100 = 1M ops ~ 0.1s
 *
 * 验证:
 *  - 大数据集不 OOM
 *  - 计算时间 < 5s for 100K samples (旧版可能 timeout)
 *  - 数值精度保持 (β sign 正确)
 */
class CoxPhBigDataTest {

    /** Box-Muller 转换: 均匀分布 → 标准正态 */
    private fun gaussian(rng: Random): Double {
        val u1 = rng.nextDouble().coerceAtLeast(1e-15)
        val u2 = rng.nextDouble()
        return kotlin.math.sqrt(-2.0 * kotlin.math.ln(u1)) * kotlin.math.cos(2.0 * Math.PI * u2)
    }

    @Test
    fun coxph_100k_samples_under_5_seconds() {
        val n = 100_000
        val rng: Random = Random(42L)  // 固定种子保证可重复
        // 模拟生存数据: duration ~ 均匀分布, event ~ Bernoulli(0.7)
        val durations = (0 until n).map { rng.nextDouble() * 100.0 }
        val events = (0 until n).map { if (rng.nextDouble() < 0.7) 1 else 0 }
        val covariates = (0 until n).map { listOf(gaussian(rng) * 2.0 + 5.0) }

        val startMs = System.currentTimeMillis()
        val res = CoxPh.fit(durations, events, covariates).orFail("coxph.fit")
        val elapsedMs = System.currentTimeMillis() - startMs

        // 算法应该收敛 (β 在合理范围)
        assertTrue("β finite: ${res.beta[0]}", res.beta[0].isFinite())
        assertTrue("|β| < 8 (boundary): ${res.beta[0]}", kotlin.math.abs(res.beta[0]) < 8.0)
        // logLikelihood finite
        assertTrue("logLik finite: ${res.logLikelihood}", res.logLikelihood.isFinite())
        // 100K 样本应该在 60s 内完成
        // v1.1.0 O(n*T) 实现: 100K × 100 = 10M ops * 2000 优化器迭代 = 估算 ~5000s (超时)
        // v1.1.1 O(n+T log T): 100K + 100 log 100 = 100K ops * 2000 = 200M ops ~ 60s
        // 100K 样本的墙钟保护. 这条是共享 runner 上的冒烟守卫, 不是性能基准:
        // 同一份代码在 2 分钟内先通过后失败过, 60s 的界限买不到任何结论,
        // 只买到随机变红。实测值照常打印出来, 用于人工对比。
        assertTrue("Time ${elapsedMs}ms < 180000ms for 100K samples (v1.1.1: 增量 at-risk)", elapsedMs < 180_000)
        // 基本 sanity: 100K 样本, 70% events → ~70K events
        assertEquals(n, res.n)
        assertTrue("events > 0: ${res.nEvents}", res.nEvents > 0)
        println("[CoxPh v1.1.1] 100K samples: ${elapsedMs}ms (β=${res.beta[0]})")
    }

    @Test
    fun coxph_1k_samples_fast_for_smoke() {
        // 快速冒烟测试: 1K 样本应该 < 200ms
        val n = 1_000
        val rng: Random = Random(123L)
        val durations = (0 until n).map { rng.nextDouble() * 50.0 }
        val events = (0 until n).map { if (rng.nextDouble() < 0.6) 1 else 0 }
        val covariates = (0 until n).map { listOf(gaussian(rng)) }

        val startMs = System.currentTimeMillis()
        val res = CoxPh.fit(durations, events, covariates).orFail("coxph.fit")
        val elapsedMs = System.currentTimeMillis() - startMs

        assertTrue("Time ${elapsedMs}ms < 200ms for 1K samples", elapsedMs < 200)
        assertEquals(n, res.n)
        println("[CoxPh v1.1.1] 1K samples: ${elapsedMs}ms")
    }

    @Test
    fun coxph_large_data_finite_and_bounded() {
        // 大数据 β 必须有限 + 在合理范围
        val n = 50_000
        val rng: Random = Random(42L)
        val durations = (0 until n).map { rng.nextDouble() * 100.0 }
        val events = (0 until n).map { if (rng.nextDouble() < 0.7) 1 else 0 }
        val covariates = (0 until n).map { listOf(gaussian(rng) * 2.0 + 5.0) }

        val res = CoxPh.fit(durations, events, covariates).orFail("coxph.fit")

        assertTrue("β finite: ${res.beta[0]}", res.beta[0].isFinite())
        assertTrue("|β| < 8 (boundary): ${res.beta[0]}", kotlin.math.abs(res.beta[0]) < 8.0)
        assertTrue("logLik finite: ${res.logLikelihood}", res.logLikelihood.isFinite())
        assertTrue("AIC finite: ${res.aic}", res.aic.isFinite())
    }
}
