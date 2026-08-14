package com.paleoast.android.ui

import androidx.annotation.StringRes
import com.paleoast.android.R
import com.paleoast.android.ui.components.NavDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * NavDestination 扩展测试 — v0.7.3
 *
 * 覆盖 NavDestination 的语义完整性 + 9 个 nav_* string 资源在中英文中均存在.
 */
class NavDestinationExtendedTest {

    @Test
    fun `each destination has its own route`() {
        for (dest in NavDestination.entries) {
            assertTrue("route should not be blank for ${dest.name}", dest.route.isNotBlank())
        }
    }

    @Test
    fun `titleRes references a real nav string resource`() {
        // 9 个 enum 必须引用 R.string.nav_* 命名空间
        for (dest in NavDestination.entries) {
            // 编译期保证 non-null; 运行时 assertNotNull 防 0
            assertTrue(
                "titleRes for ${dest.name} should be in nav_* namespace",
                isNavTitleRes(dest.titleRes),
            )
        }
    }

    @Test
    fun `9 primary destinations cover all modules`() {
        val expected = setOf(
            "Home", "Data", "Statistics", "Morpho", "Phylogeny",
            "Stratigraphy", "MacroEvo", "Diversity", "Settings",
        )
        val actual = NavDestination.entries.map { it.name }.toSet()
        assertEquals("missing primary destinations: ${expected - actual}", expected, actual)
    }

    @Test
    fun `routes are valid Compose nav identifiers`() {
        // 不含 '/', '?', '=', '#' 等 URL 特殊字符
        val forbidden = Regex("[/\\?=#&]")
        for (dest in NavDestination.entries) {
            assertTrue(
                "route '${dest.route}' for ${dest.name} contains forbidden char",
                !forbidden.containsMatchIn(dest.route),
            )
        }
    }

    @Test
    fun `route is stable string (does not include enum name suffix)`() {
        // 防止 route 包含 enum 自指 (e.g. "Statistics_statistics")
        for (dest in NavDestination.entries) {
            assertFalse("route '${dest.route}' should not contain enum name '${dest.name}' as suffix") {
                dest.route.endsWith(dest.name.lowercase()) && dest.route != dest.name.lowercase()
            }
        }
    }

    @Test
    fun `nav strings exist in both zh and en resources`() {
        val zh = readStringNames("src/main/res/values/strings.xml")
        val en = readStringNames("src/main/res/values-en/strings.xml")
        for (dest in NavDestination.entries) {
            val key = "nav_${dest.routeToKey()}"
            // 直接比对 expected resource name (从 titleRes ID 反推需要 R class,
            // 这里用 route 衍生规则)
            val expectedKeys = navKeysFor(dest)
            val anyZh = expectedKeys.any { it in zh }
            val anyEn = expectedKeys.any { it in en }
            assertTrue("nav string for ${dest.name} missing in zh: $expectedKeys", anyZh)
            assertTrue("nav string for ${dest.name} missing in en: $expectedKeys", anyEn)
        }
    }

    @Test
    fun `icon and tint fields are non-null`() {
        for (dest in NavDestination.entries) {
            // icon/tint 是 @JvmField val, 编译期保证非 null
            // 反射拿一下确认不 null
            val iconField = NavDestination::class.java.getDeclaredField("icon")
            val tintField = NavDestination::class.java.getDeclaredField("tint")
            iconField.isAccessible = true
            tintField.isAccessible = true
            assertNotNull("icon for ${dest.name}", iconField.get(dest))
            assertNotNull("tint for ${dest.name}", tintField.get(dest))
        }
    }

    @Test
    fun `enum count is exactly 9 (no orphan)`() {
        assertEquals(9, NavDestination.entries.size)
    }

    // ============== 辅助 ==============

    private fun isNavTitleRes(@StringRes id: Int): Boolean {
        // R.string.nav_* 起始, 9 个固定 ID
        val knownNav = listOf(
            R.string.nav_home,
            R.string.nav_data,
            R.string.nav_statistics,
            R.string.nav_morpho,
            R.string.nav_phylogeny,
            R.string.nav_strat,
            R.string.nav_macroevo,
            R.string.nav_diversity,
            R.string.nav_settings,
        )
        return id in knownNav
    }

    private fun NavDestination.routeToKey(): String = when (this) {
        NavDestination.Home -> "home"
        NavDestination.Data -> "data"
        NavDestination.Statistics -> "statistics"
        NavDestination.Morpho -> "morpho"
        NavDestination.Phylogeny -> "phylogeny"
        NavDestination.Stratigraphy -> "strat"
        NavDestination.MacroEvo -> "macroevo"
        NavDestination.Diversity -> "diversity"
        NavDestination.Settings -> "settings"
    }

    private fun navKeysFor(dest: NavDestination): List<String> = listOf(
        "nav_${dest.routeToKey()}",
    )

    private fun readStringNames(path: String): Set<String> {
        val file = File(path)
        if (!file.exists()) return emptySet()
        val text = file.readText()
        val regex = Regex("<string\\s+name=\"([^\"]+)\"")
        return regex.findAll(text).map { it.groupValues[1] }.toSet()
    }

    // assertFalse (lambda overload) - JUnit 4 不直接有, 用 assertTrue + not
    private fun assertFalse(message: String, predicate: () -> Boolean) {
        assertTrue(message, !predicate())
    }
}
