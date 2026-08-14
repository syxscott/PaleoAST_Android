package com.paleoast.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * DemoData 工业级 group 推断测试 — v0.7.4
 *
 * 之前 inferBinaryGroups(nRows) 是纯硬 split (前/后), 这是演示级做法.
 * v0.7.4 改 inferGroupsFromLabels 优先从 rowLabels 提取字母段 (如 site_A_001 → A),
 * 真实科研用户的 rowLabels 通常带 group 标识, 工业级应该尊重用户数据.
 *
 * 测试覆盖:
 *  - 标准 site_x_NNN 格式
 *  - 横线分隔 group-specimen
 *  - 中文 label
 *  - 全相同 label (无法推断 → empty)
 *  - fallback 路径 (rowLabels 为空 / 全相同)
 */
class DemoDataInferenceTest {

    // ============== inferGroupsFromLabels ==============

    @Test
    fun `extracts group from site_x_NNN format`() {
        val labels = listOf("site_A_001", "site_A_002", "site_B_001", "site_B_002")
        val groups = DemoData.inferGroupsFromLabels(labels)
        // A → 0, B → 1
        assertEquals(4, groups.size)
        assertEquals(0, groups[0])
        assertEquals(0, groups[1])
        assertEquals(1, groups[2])
        assertEquals(1, groups[3])
    }

    @Test
    fun `extracts group from dash-separated labels`() {
        val labels = listOf("group-A-specimen1", "group-A-specimen2", "group-B-specimen1")
        val groups = DemoData.inferGroupsFromLabels(labels)
        assertEquals(3, groups.size)
        assertEquals(0, groups[0])
        assertEquals(0, groups[1])
        assertEquals(1, groups[2])
    }

    @Test
    fun `extracts group from Chinese labels`() {
        val labels = listOf("保护区甲_001", "保护区甲_002", "保护区乙_001")
        val groups = DemoData.inferGroupsFromLabels(labels)
        // 保护区甲 → 0, 保护区乙 → 1
        assertEquals(3, groups.size)
        assertEquals(0, groups[0])
        assertEquals(0, groups[1])
        assertEquals(1, groups[2])
    }

    @Test
    fun `returns empty when all labels identical (no group info)`() {
        val labels = listOf("sample_001", "sample_002", "sample_003")
        val groups = DemoData.inferGroupsFromLabels(labels)
        // 全 "sample" — 1 个 distinct → empty
        assertTrue("should be empty when no group info", groups.isEmpty())
    }

    @Test
    fun `returns empty when labels empty`() {
        val groups = DemoData.inferGroupsFromLabels(emptyList())
        assertTrue(groups.isEmpty())
    }

    @Test
    fun `returns empty when labels are pure numbers (no alpha token)`() {
        val labels = listOf("001", "002", "003")
        val groups = DemoData.inferGroupsFromLabels(labels)
        // 纯数字 → 0 个字母段
        assertTrue("pure numbers should yield empty (caller falls back)", groups.isEmpty())
    }

    @Test
    fun `three groups inferred correctly`() {
        val labels = listOf("A_1", "A_2", "B_1", "B_2", "C_1", "C_2")
        val groups = DemoData.inferGroupsFromLabels(labels)
        assertEquals(6, groups.size)
        // A,B,C → 0,1,2 (sorted)
        assertEquals(0, groups[0])
        assertEquals(1, groups[2])
        assertEquals(2, groups[4])
    }

    // ============== inferBinaryGroups (with rowLabels) ==============

    @Test
    fun `inferBinaryGroups uses rowLabels when 2 distinct groups`() {
        val labels = listOf("site_X_1", "site_X_2", "site_Y_1", "site_Y_2")
        val groups = DemoData.inferBinaryGroups(labels, labels.size)
        // X, Y → 0, 1
        assertEquals(listOf(0, 0, 1, 1), groups)
    }

    @Test
    fun `inferBinaryGroups falls back to split when labels identical`() {
        val labels = listOf("sample_1", "sample_2", "sample_3", "sample_4")
        val groups = DemoData.inferBinaryGroups(labels, labels.size)
        // 全相同 → fallback, 4 行 → 2 / 2 split
        assertEquals(listOf(0, 0, 1, 1), groups)
    }

    @Test
    fun `inferBinaryGroups falls back to split when only 1 group in labels`() {
        val labels = listOf("A_1", "A_2", "A_3", "A_4")
        val groups = DemoData.inferBinaryGroups(labels, labels.size)
        // 只有 A → fallback to split
        assertEquals(listOf(0, 0, 1, 1), groups)
    }

    @Test
    fun `inferBinaryGroups handles 3+ groups by remapping to binary`() {
        val labels = listOf("A_1", "A_2", "B_1", "C_1")
        val groups = DemoData.inferBinaryGroups(labels, labels.size)
        // 3 distinct → 不能用 2-group, fallback to split
        // (因为 2-way test 需要恰好 2 group, 多个会让结果不可解释)
        assertEquals(4, groups.size)
    }

    // ============== inferThreeGroups (with rowLabels) ==============

    @Test
    fun `inferThreeGroups uses rowLabels when 3 distinct groups`() {
        val labels = listOf("A_1", "A_2", "B_1", "B_2", "C_1", "C_2")
        val groups = DemoData.inferThreeGroups(labels, labels.size)
        assertEquals(listOf(0, 0, 1, 1, 2, 2), groups)
    }

    @Test
    fun `inferThreeGroups falls back to thirds when labels identical`() {
        val labels = listOf("s_1", "s_2", "s_3", "s_4", "s_5", "s_6", "s_7", "s_8", "s_9")
        val groups = DemoData.inferThreeGroups(labels, labels.size)
        // 全相同 → 9 行 / 3 = 3, 3, 3
        assertEquals(9, groups.size)
        assertEquals(0, groups[0])
        assertEquals(0, groups[2])
        assertEquals(1, groups[3])
        assertEquals(1, groups[5])
        assertEquals(2, groups[6])
        assertEquals(2, groups[8])
    }

    @Test
    fun `inferThreeGroups with only 2 groups falls back to thirds`() {
        val labels = listOf("A_1", "A_2", "B_1", "B_2")
        val groups = DemoData.inferThreeGroups(labels, labels.size)
        // 只有 2 distinct (需要 ≥3) → fallback to thirds
        assertEquals(4, groups.size)
    }

    // ============== 边角 case ==============

    @Test
    fun `handles single-row labels (degenerate)`() {
        val groups = DemoData.inferGroupsFromLabels(listOf("A_1"))
        assertEquals(1, groups.size)
        assertEquals(0, groups[0])
    }

    @Test
    fun `handles mixed chinese english`() {
        val labels = listOf("site_北京_001", "site_北京_002", "site_上海_001")
        val groups = DemoData.inferGroupsFromLabels(labels)
        // "site" (4 char ASCII) vs "北京" (2 char 中文) vs "上海" (2 char 中文)
        // minBy length → "北京" / "上海" (更短, 更像 group 名)
        // 北京 → 0, 上海 → 1 (按首次出现顺序)
        assertEquals(3, groups.size)
        assertEquals(0, groups[0])
        assertEquals(0, groups[1])
        assertEquals(1, groups[2])
    }
}
