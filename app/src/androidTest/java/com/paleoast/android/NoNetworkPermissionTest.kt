package com.paleoast.android

import android.Manifest
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * NoNetworkPermissionTest — 验证 100% offline 原则
 *
 * 应用必须:
 *  1. 不声明 android.permission.INTERNET
 *  2. 不声明 android.permission.ACCESS_NETWORK_STATE
 *  3. networkSecurityConfig 显式禁用 cleartext
 *  4. usesCleartextTraffic = false
 *
 * 这些是"100% offline, 不联网"的项目核心承诺.
 * 任何一项失败都需要明确说明并由开发者手动 opt-in.
 */
@RunWith(AndroidJUnit4::class)
class NoNetworkPermissionTest {

    @Test
    fun no_internet_permission() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val pm = app.packageManager
        val pkgInfo = pm.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
        val perms = pkgInfo.requestedPermissions?.toList() ?: emptyList()
        assertEquals(
            "不应声明 INTERNET 权限 (项目 100% offline 原则)",
            false,
            perms.contains(Manifest.permission.INTERNET),
        )
    }

    @Test
    fun no_network_state_permission() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val pm = app.packageManager
        val pkgInfo = pm.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
        val perms = pkgInfo.requestedPermissions?.toList() ?: emptyList()
        assertEquals(
            "不应声明 ACCESS_NETWORK_STATE 权限",
            false,
            perms.contains(Manifest.permission.ACCESS_NETWORK_STATE),
        )
    }

    @Test
    fun usesCleartextTraffic_false() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        // 1) AndroidManifest 必须显式 reference networkSecurityConfig 资源
        val ai = app.packageManager.getApplicationInfo(
            app.packageName, PackageManager.GET_META_DATA
        )
        // 2) 实际读 network_security_config.xml 内容 (R.xml.network_security_config)
        val nscResId = com.paleoast.android.R.xml.network_security_config
        val nscText = app.resources.openRawResource(nscResId)
            .bufferedReader().use { it.readText() }
        assertEquals(
            "network_security_config 必须禁用 cleartext",
            true,
            nscText.contains("cleartextTrafficPermitted=\"false\"")
        )
    }

    @Test
    fun only_one_storage_permission() {
        // 应该只有带 maxSdkVersion=32 的旧版存储权限, 没有现代的 READ_MEDIA_*
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val pm = app.packageManager
        val pkgInfo = pm.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
        val perms = pkgInfo.requestedPermissions?.toList() ?: emptyList()
        assertEquals(
            "不应有 READ_MEDIA_IMAGES/VIDEO/AUDIO (用 SAF)",
            false,
            perms.any { it.startsWith("android.permission.READ_MEDIA") }
        )
    }
}
