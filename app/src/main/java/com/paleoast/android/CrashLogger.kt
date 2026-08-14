package com.paleoast.android

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * CrashLogger — 轻量级本地崩溃日志 (v0.7.0+)
 *
 * 设计:
 *  - 全局 Thread.UncaughtExceptionHandler — 捕获 native 线程未捕获异常
 *  - 写入 context.cacheDir / crash-{timestamp}.log (每次崩溃一个新文件, 保留最近 5 个)
 *  - 同时输出 Logcat (debug 用)
 *  - 隐私: 不会包含任何用户数据, 只有 stack trace + device info
 *
 * 优点:
 *  - 不依赖 Firebase Crashlytics / Sentry (那需要账号 / 隐私政策)
 *  - 100% offline
 *  - 用户可以主动分享 crash log 给开发者
 */
object CrashLogger {
    private const val TAG = "PaleoAST-Crash"
    private const val MAX_LOGS = 5
    private const val LOG_PREFIX = "crash-"

    /**
     * 在 Application.onCreate 早期调用一次
     */
    fun install(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                writeCrashLog(context.applicationContext, thread, throwable)
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to write crash log", t)
            }
            // 委托给之前的 handler (Android 默认会 kill app)
            previous?.uncaughtException(thread, throwable)
        }
    }

    /**
     * 主动写入日志 (例如业务代码 catch 到的非致命错误)
     */
    fun logNonFatal(context: Context, throwable: Throwable, tag: String = "NonFatal") {
        try {
            writeCrashLog(context.applicationContext, Thread.currentThread(), throwable, tag)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to write non-fatal log", t)
        }
    }

    /**
     * 列出所有 crash log 文件
     */
    fun listCrashLogs(context: Context): List<File> {
        val dir = context.cacheDir
        return dir.listFiles { f -> f.isFile && f.name.startsWith(LOG_PREFIX) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    /**
     * 清理最早的 crash log 保留最近 MAX_LOGS 个
     */
    fun cleanup(context: Context) {
        val logs = listCrashLogs(context)
        if (logs.size > MAX_LOGS) {
            logs.drop(MAX_LOGS).forEach { it.delete() }
        }
    }

    private fun writeCrashLog(
        context: Context,
        thread: Thread,
        throwable: Throwable,
        tag: String = "FATAL",
    ) {
        val sw = StringWriter()
        PrintWriter(sw).use { throwable.printStackTrace(it) }
        val timestamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val file = File(context.cacheDir, "$LOG_PREFIX$timestamp.log")
        val content = buildString {
            append("=== PaleoAST Crash Report ===\n")
            append("Tag: $tag\n")
            append("Timestamp: $timestamp\n")
            append("Thread: ${thread.name} (id=${thread.id}, priority=${thread.priority})\n")
            append("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.PRODUCT})\n")
            append("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})\n")
            append("App: ${context.packageName}\n")
            append("Exception: ${throwable.javaClass.name}\n")
            append("Message: ${throwable.message}\n")
            append("Stack trace:\n")
            append(sw.toString())
            append("\n=== End ===\n")
        }
        file.writeText(content)
        Log.e(TAG, "Crash logged to ${file.absolutePath}")
        cleanup(context)
    }
}
