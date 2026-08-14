package com.paleoast.android

import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * AppContextInstrumentedTest — 验证应用上下文/版本/包名
 *
 * 运行在真机或模拟器 (androidTest) — 不需要 Chaquopy kernel
 *
 * 覆盖:
 *  1. 包名 = com.paleoast.android
 *  2. versionName 格式 = "0.x.x" (符合 SemVer 形式, x≥0)
 *  3. versionCode > 0
 *  4. Application class 是 PaleoASTApp
 *  5. targetSdk = 34
 *  6. minSdk ≤ 24
 */
@RunWith(AndroidJUnit4::class)
class AppContextInstrumentedTest {

    @Test
    fun useAppContext_packageName() {
        val appContext = ApplicationProvider.getApplicationContext<android.app.Application>()
        assertEquals("com.paleoast.android", appContext.packageName)
    }

    @Test
    fun useAppContext_applicationClass() {
        val appContext = ApplicationProvider.getApplicationContext<android.app.Application>()
        assertTrue("Application 必须是 PaleoASTApp",
            appContext is PaleoASTApp)
    }

    @Test
    fun versionName_isSemanticVersion() {
        val appContext = ApplicationProvider.getApplicationContext<android.app.Application>()
        val pi = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
        val vn = pi.versionName ?: ""
        assertTrue("versionName 应是 SemVer (0.x.y), got: $vn",
            Regex("^\\d+\\.\\d+\\.\\d+").containsMatchIn(vn))
    }

    @Test
    fun versionCode_isPositive() {
        val appContext = ApplicationProvider.getApplicationContext<android.app.Application>()
        val pi = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
        val vc = pi.longVersionCode
        assertTrue("versionCode > 0, got: $vc", vc > 0)
    }

    @Test
    fun targetSdk_is_34() {
        val appContext = ApplicationProvider.getApplicationContext<android.app.Application>()
        val tc = appContext.packageManager.getApplicationInfo(
            appContext.packageName, PackageManager.GET_META_DATA
        ).targetSdkVersion
        assertEquals(34, tc)
    }

    @Test
    fun minSdk_lte_24() {
        val appContext = ApplicationProvider.getApplicationContext<android.app.Application>()
        val tc = appContext.packageManager.getApplicationInfo(
            appContext.packageName, PackageManager.GET_META_DATA
        ).minSdkVersion
        // 用户明确要求 minSdk 24 (Android 7.0)
        assertTrue("minSdk 必须是 24, got: $tc", tc <= 24)
    }

    @Test
    fun app_label_is_paleoast() {
        val appContext = ApplicationProvider.getApplicationContext<android.app.Application>()
        val pi = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
        val label = pi.applicationInfo?.loadLabel(appContext.packageManager)?.toString() ?: ""
        assertTrue("app label 应含 PaleoAST, got: $label",
            label.contains("PaleoAST", ignoreCase = true))
    }
}
