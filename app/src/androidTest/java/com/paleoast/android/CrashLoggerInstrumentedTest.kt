package com.paleoast.android

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * CrashLoggerInstrumentedTest — 在设备上验证 CrashLogger 行为
 *
 * 与单元测试的 CrashLoggerTest 不同:
 *  - 真实写入 cacheDir, 不只是 mock path
 *  - 真实 cleanup MAX_LOGS=5
 *  - 真实 listCrashLogs
 *
 * 覆盖:
 *  1. logNonFatal 写文件, 文件名以 crash- 开头, .log 结尾
 *  2. 文件内容含 stack trace + device info + package name
 *  3. listCrashLogs 排序按 lastModified 倒序
 *  4. cleanup 保留最近 5 个
 *  5. install 不抛异常, 之后 Thread.getDefaultUncaughtExceptionHandler 不为 null
 */
@RunWith(AndroidJUnit4::class)
class CrashLoggerInstrumentedTest {

    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Before
    fun cleanupBefore() {
        // 清空之前测试遗留的 crash-*.log
        CrashLogger.listCrashLogs(app).forEach { it.delete() }
    }

    @After
    fun cleanupAfter() {
        CrashLogger.listCrashLogs(app).forEach { it.delete() }
    }

    @Test
    fun logNonFatal_writes_file() {
        val ex = RuntimeException("instrumented-test-fatal-1")
        CrashLogger.logNonFatal(app, ex, tag = "Test")
        val logs = CrashLogger.listCrashLogs(app)
        assertEquals("应有一个 crash log 文件", 1, logs.size)
        val f = logs[0]
        assertTrue("文件名以 crash- 开头: ${f.name}", f.name.startsWith("crash-"))
        assertTrue("文件名以 .log 结尾: ${f.name}", f.name.endsWith(".log"))
        assertTrue("文件大小 > 0", f.length() > 0)
        val content = f.readText()
        assertTrue("内容含 stack trace", content.contains("RuntimeException"))
        assertTrue("内容含测试消息", content.contains("instrumented-test-fatal-1"))
        assertTrue("内容含包名", content.contains(app.packageName))
        assertTrue("内容含 Tag", content.contains("Tag: Test"))
        assertTrue("内容含 stack trace header", content.contains("Stack trace:"))
        assertTrue("内容含 Android version", content.contains("Android:"))
    }

    @Test
    fun listCrashLogs_sorted_descending() {
        // 写 3 个 log, 间隔 10ms
        for (i in 1..3) {
            CrashLogger.logNonFatal(app, RuntimeException("ex-$i"), tag = "T$i")
            Thread.sleep(15)
        }
        val logs = CrashLogger.listCrashLogs(app)
        assertEquals(3, logs.size)
        // 倒序: 最新 (i=3) 在前
        assertTrue("logs[0] 应是最新",
            logs[0].lastModified() >= logs[1].lastModified())
        assertTrue("logs[1] 应比 logs[2] 新",
            logs[1].lastModified() >= logs[2].lastModified())
    }

    @Test
    fun cleanup_keeps_at_most_five() {
        // 写 7 个, 间隔 15ms (保证 lastModified 不同)
        for (i in 1..7) {
            CrashLogger.logNonFatal(app, RuntimeException("ex-$i"), tag = "T$i")
            Thread.sleep(15)
        }
        CrashLogger.cleanup(app)
        val logs = CrashLogger.listCrashLogs(app)
        assertTrue("cleanup 后保留 ≤ 5 个, got ${logs.size}", logs.size <= 5)
        assertTrue("cleanup 后保留至少 5 个, got ${logs.size}", logs.size == 5)
    }

    @Test
    fun install_sets_default_uncaught_handler() {
        val before = Thread.getDefaultUncaughtExceptionHandler()
        CrashLogger.install(app)
        val after = Thread.getDefaultUncaughtExceptionHandler()
        assertNotNull("install 后 handler 不能为 null", after)
        // 验证 after ≠ before (因为 CrashLogger 包装了一层)
        assertTrue("install 后 handler 应变化", after !== before)
        // 恢复: 不污染后续测试
        Thread.setDefaultUncaughtExceptionHandler(before)
    }

    @Test
    fun install_does_not_throw_when_called_twice() {
        CrashLogger.install(app)
        // 二次 install 不应抛
        CrashLogger.install(app)
        // 不需要 assert, 跑过即 OK
    }

    @Test
    fun file_path_is_in_cacheDir() {
        CrashLogger.logNonFatal(app, RuntimeException("path-test"), tag = "PathTest")
        val log = CrashLogger.listCrashLogs(app).first()
        assertEquals("crash log 应写在 cacheDir 下",
            app.cacheDir.absolutePath,
            log.parentFile?.absolutePath)
    }
}
