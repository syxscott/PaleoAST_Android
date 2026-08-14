package com.paleoast.android

import android.app.Application
import android.os.Build
import android.os.StrictMode
import android.util.Log
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import com.paleoast.android.bridge.PaleoPython
import com.paleoast.android.data.PreferencesRepository

/**
 * Application 类 — 启动时初始化 Chaquopy Python 内核
 *
 * 关键点:
 *  - 必须在主进程启动时 Python.start(AndroidPlatform(this))
 *  - 之后通过 PaleoPython 单例访问
 *  - 初始化 DataStore (PreferencesRepository)
 *  - Debug build 启用 StrictMode 检测主线程 IO (jank/ANR 早期发现)
 */
class PaleoASTApp : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this
        if (BuildConfig.DEBUG) {
            enableStrictMode()
        }
        initPython()
        PreferencesRepository.init(this)
    }

    /**
     * 启用 StrictMode (只在 debug build)
     *
     * 检测:
     *  - 主线程磁盘 IO (会卡 UI, 引起 ANR)
     *  - 主线程网络 IO (PaleoAST 是 100% 离线, 任何网络都是 bug)
     *  - Activity 泄漏 (生命周期违规)
     *  - SQLite 锁 (我们用 DataStore 不应该出现)
     *
     * 违规会打印到 logcat + 在开发机上显示红屏.
     */
    private fun enableStrictMode() {
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .detectNetwork()  // 离线 app 不该有网络
                .detectCustomSlowCalls()
                .penaltyLog()
                .build()
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectLeakedSqlLiteObjects()
                .detectLeakedClosableObjects()
                .detectActivityLeaks()
                .penaltyLog()
                .build()
        )
    }

    private fun initPython() {
        try {
            if (!Python.isStarted()) {
                Python.start(AndroidPlatform(this))
            }
            // v0.7.2+: 只 initKernel, 不 import 业务模块 (numpy/scipy/sklearn lazy load)
            // 之前 init() 会触发 paleoast_api → numpy → scipy chain (~500-1000ms cold)
            // 现在只 Python.getInstance() (<50ms), 业务模块在第一次 callApi 时 import
            PaleoPython.initKernel()
            Log.i(TAG, "Python kernel pre-started (lazy import for paleoast_api)")
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to init Python kernel", e)
        }
    }

    companion object {
        private const val TAG = "PaleoASTApp"
        lateinit var instance: PaleoASTApp
            private set
    }
}
