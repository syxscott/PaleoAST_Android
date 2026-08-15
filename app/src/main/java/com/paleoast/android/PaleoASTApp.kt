package com.paleoast.android

import android.app.Application
import android.os.Build
import android.os.StrictMode
import android.util.Log
import com.paleoast.android.bridge.PaleoPython
import com.paleoast.android.data.PreferencesRepository
import com.paleoast.android.data.phylo.PhyloPicRepository

/**
 * Application 入口
 *
 * v0.9.0+ (Phase 1):
 *  - 弃 Chaquopy Python 内核, 算法 Kotlin 化
 *  - 不再调 Python.start(AndroidPlatform(this)) / PaleoPython.initKernel() 等
 *  - PaleoPython 改为 stub (同 package 兼容旧 caller)
 *
 * 保留:
 *  - PreferencesRepository.init (DataStore 仍然需要)
 *  - Debug build 启用 StrictMode (抓 IO/泄漏)
 */
class PaleoASTApp : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this
        if (BuildConfig.DEBUG) {
            enableStrictMode()
        }
        // v0.9.0+: 不再 init Python kernel. PaleoPython 改 stub, 启动 0 延迟.
        PreferencesRepository.init(this)
        // v1.6.0+ (PhyloPic): 注入 application context, 默认 enabled=false (保持离线)
        PhyloPicRepository.init(this)
        Log.i(TAG, "PaleoASTApp: kotlin-core init done (Python kernel removed)")
    }

    /**
     * 启用 StrictMode (只 debug build)
     */
    private fun enableStrictMode() {
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .detectNetwork()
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

    companion object {
        private const val TAG = "PaleoASTApp"
        lateinit var instance: PaleoASTApp
            private set
    }
}
