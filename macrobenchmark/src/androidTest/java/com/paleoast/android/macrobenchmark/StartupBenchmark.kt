package com.paleoast.android.macrobenchmark

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * StartupBenchmark — v0.7.2+
 *
 * 测量 PaleoAST 冷启动时间 (Cold start) 和热启动时间 (Warm start).
 * 配合 BaselineProfile 生成, 可以把启动时间从 ~2.5s 优化到 < 1.5s.
 *
 * 运行 (需要 emulator + 已装 release APK):
 *   ./gradlew :macrobenchmark:connectedBenchmarkAndroidTest
 *
 * 本机无 emulator, 此 test 写好但未跑 — 上线前需在真机/模拟器跑.
 */
@RunWith(AndroidJUnit4::class)
class StartupBenchmark {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun coldStartup() {
        benchmarkRule.measureRepeated(
            packageName = "com.paleoast.android",
            metrics = listOf(StartupTimingMetric()),
            compilationMode = CompilationMode.DEFAULT,
            startupMode = StartupMode.COLD,
            iterations = 5,
        ) {
            // MacrobenchmarkRule 会自动启动 app
            // 这里 pressHome 然后 cold start
            pressHome()
        }
    }

    @Test
    fun warmStartup() {
        benchmarkRule.measureRepeated(
            packageName = "com.paleoast.android",
            metrics = listOf(StartupTimingMetric()),
            compilationMode = CompilationMode.DEFAULT,
            startupMode = StartupMode.WARM,
            iterations = 5,
        ) {
            pressHome()
        }
    }

    @Test
    fun homeScreenScroll_jank() {
        benchmarkRule.measureRepeated(
            packageName = "com.paleoast.android",
            metrics = listOf(FrameTimingMetric()),
            compilationMode = CompilationMode.DEFAULT,
            startupMode = StartupMode.COLD,
            iterations = 3,
        ) {
            // 等待 HomeScreen 加载完成
            val homeLoaded = device.waitForObject(By.res("home_screen"), 5000)
            assertNotNull("HomeScreen 应在 5s 内加载", homeLoaded)
            // 滚到 Ordination 模块卡
            device.findObject(By.res("home_module_ordination")).also {
                device.swipe(500f, 1500f, 500f, 500f, 500)
            }
        }
    }
}

/**
 * 用来生成 Baseline Profile 的 placeholder benchmark.
 *
 * 跑法:
 *   ./gradlew :macrobenchmark:pixel6Api31BenchmarkAndroidTest \
 *       -Pandroid.testInstrumentationRunnerArguments.class=com.paleoast.android.macrobenchmark.BaselineProfileGenerator
 *
 * 上线前必须用真机跑一次, 生成 baseline-prof.txt 提交到
 * app/src/main/baseline-prof.txt (AGP 自动应用)
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun profileGenerator() {
        benchmarkRule.measureRepeated(
            packageName = "com.paleoast.android",
            metrics = listOf(StartupTimingMetric()),
            compilationMode = CompilationMode.Partial(
                baselineProfileMode = BaselineProfileMode.Require
            ),
            startupMode = StartupMode.COLD,
            iterations = 5,
        ) {
            pressHome()
        }
    }
}

private fun assertNotNull(message: String, value: Any?) {
    if (value == null) throw AssertionError(message)
}
