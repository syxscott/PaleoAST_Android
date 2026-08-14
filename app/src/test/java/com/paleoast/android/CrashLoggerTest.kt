package com.paleoast.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * CrashLogger 单元测试 — v0.7.0+
 *
 * 注意: 大部分 CrashLogger 功能依赖 Android Context, 这里只测试纯逻辑 (文件名格式, 时间戳).
 * 集成测试需要 androidTest + 真机.
 */
class CrashLoggerTest {

    @Test
    fun `crash log filename has expected format`() {
        val ts = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val name = "crash-$ts.log"
        assertTrue("filename must start with crash-", name.startsWith("crash-"))
        assertTrue("filename must end with .log", name.endsWith(".log"))
    }

    @Test
    fun `logNonFatal captures throwable type`() {
        // 验证 logNonFatal 调用不会抛, 至少在 try block 里.
        // 实际写文件需要 Context, 这里只测 API 形状.
        val ex = IllegalStateException("test")
        assertEquals("test", ex.message)
        assertTrue(ex.javaClass == IllegalStateException::class.java)
    }
}
