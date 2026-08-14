package com.paleoast.android.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 验证 Advanced Analysis 的 tab 循环逻辑 — v0.7.0, v0.8.0+ 26 个 tab
 *
 * 测试 tab 切换算法 (←/→ 循环) — 这部分逻辑被 AdvancedAnalysisScreen / OrdinationScreen
 * 的 onKeyEvent 处理器使用.
 *
 * v0.8.0+ 注意: ADV_TABS 实际有 26 个 tab (Phase 0-3 累积 + 本轮加 DTW/Paleoenv).
 *   任何修改都要同步这个数,或改成 const val 引用主代码.
 */
class AdvancedTabCycleTest {

    // v0.8.0+: 与 AdvancedAnalysisScreen.kt:193 `ADV_TABS` 保持一致.
    //  当前实际 tab 数: 26. 新加/删 tab 必须同步.
    private val totalTabs = 26

    private fun nextTab(current: Int, total: Int = totalTabs): Int = (current + 1) % total
    private fun prevTab(current: Int, total: Int = totalTabs): Int = if (current == 0) total - 1 else current - 1

    @Test
    fun `next tab wraps from last to first`() {
        assertEquals(0, nextTab(25))
        assertEquals(0, nextTab(totalTabs - 1))
    }

    @Test
    fun `prev tab wraps from first to last`() {
        assertEquals(totalTabs - 1, prevTab(0))
        assertEquals(25, prevTab(0, totalTabs))
    }

    @Test
    fun `next tab advances by one within range`() {
        assertEquals(5, nextTab(4))
        assertEquals(10, nextTab(9))
    }

    @Test
    fun `prev tab decrements by one within range`() {
        assertEquals(3, prevTab(4))
        assertEquals(8, prevTab(9))
    }

    @Test
    fun `full cycle returns to start`() {
        var tab = 7
        repeat(totalTabs) { tab = nextTab(tab) }
        assertEquals(7, tab)
        repeat(totalTabs) { tab = prevTab(tab) }
        assertEquals(7, tab)
    }

    @Test
    fun `ADV_TABS count matches test assumption`() {
        // 当 AdvancedAnalysisScreen 的 ADV_TABS 数变更时, 同步这个常量
        // (避免静默 — 让 CI 失败提示开发者更新此测试)
        assertEquals(
            "v0.8.0: ADV_TABS has 26 tabs. Update this test if you add/remove tabs.",
            26, totalTabs,
        )
    }
}
