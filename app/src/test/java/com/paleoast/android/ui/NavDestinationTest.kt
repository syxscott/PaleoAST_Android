package com.paleoast.android.ui

import com.paleoast.android.ui.components.NavDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 验证 NavDestination 完整性 — v0.7.0
 *
 *  - 每个 enum 都有 unique route
 *  - 所有 routes 都是合法小写 [a-z_] 字符
 *  - 关键 9 个 primary nav 全部存在
 */
class NavDestinationTest {

    @Test
    fun `every destination has unique route`() {
        val routes = NavDestination.entries.map { it.route }
        assertEquals("duplicate route detected", routes.size, routes.toSet().size)
    }

    @Test
    fun `all routes use lowercase ascii and underscore only`() {
        val pattern = Regex("^[a-z_]+$")
        for (dest in NavDestination.entries) {
            assertTrue(
                "route '${dest.route}' (${dest.name}) must match $pattern",
                pattern.matches(dest.route),
            )
        }
    }

    @Test
    fun `all 9 primary destinations present`() {
        val expected = setOf(
            "home", "data", "statistics", "morpho", "phylogeny",
            "strat", "macro", "diversity", "settings",
        )
        val actual = NavDestination.entries.map { it.route }.toSet()
        assertEquals("primary nav routes missing", expected, actual)
    }

    @Test
    fun `title res is non-zero for every destination`() {
        for (dest in NavDestination.entries) {
            assertNotNull("titleRes must be set for ${dest.name}", dest.titleRes)
            assertTrue(
                "titleRes must be non-zero for ${dest.name}",
                dest.titleRes != 0,
            )
        }
    }
}
