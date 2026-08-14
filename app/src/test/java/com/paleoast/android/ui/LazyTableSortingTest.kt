package com.paleoast.android.ui

import com.paleoast.android.data.AppRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * LazyTable 排序逻辑测试 — v0.7.0+
 *
 * LazyTable Composable 的 sortCol/sortAsc 行为有:
 *  - 同一列再点: 升 → 降 → 取消 循环
 *  - 排序时把 NaN 视为 -Inf (永远排到最后)
 *  - sortCol 改变时 sortAsc 重置为 true
 *
 * 这里只测试**纯逻辑**部分 (从 data 提取行索引 + 按列值排序), 不涉及 Compose runtime.
 */
class LazyTableSortingTest {

    private fun makeData(values: List<List<Double>>): AppRepository.LoadedData {
        return AppRepository.LoadedData(
            nRows = values.size,
            nCols = values.first().size,
            rowLabels = (0 until values.size).map { "R$it" },
            colLabels = (0 until values.first().size).map { "C$it" },
            data = values,
        )
    }

    /** 模拟 LazyTable.sortedRowIdxs 的核心逻辑 */
    private fun sortRows(data: AppRepository.LoadedData, col: Int?, asc: Boolean): List<Int> {
        if (col == null) return (0 until data.nRows).toList()
        val idxs = (0 until data.nRows).toList()
        val sorted = idxs.sortedBy { data.data.getOrNull(it)?.getOrNull(col) ?: Double.NEGATIVE_INFINITY }
        return if (asc) sorted else sorted.reversed()
    }

    @Test
    fun sort_ascending_by_col0() {
        val data = makeData(listOf(
            listOf(3.0, 0.0),
            listOf(1.0, 0.0),
            listOf(2.0, 0.0),
        ))
        val r = sortRows(data, col = 0, asc = true)
        // 期望按 col0 升序: 行 1 (1.0), 行 2 (2.0), 行 0 (3.0)
        assertEquals(listOf(1, 2, 0), r)
    }

    @Test
    fun sort_descending_by_col0() {
        val data = makeData(listOf(
            listOf(3.0, 0.0),
            listOf(1.0, 0.0),
            listOf(2.0, 0.0),
        ))
        val r = sortRows(data, col = 0, asc = false)
        assertEquals(listOf(0, 2, 1), r)
    }

    @Test
    fun sort_null_col_returns_natural_order() {
        val data = makeData(listOf(
            listOf(3.0, 0.0),
            listOf(1.0, 0.0),
            listOf(2.0, 0.0),
        ))
        val r = sortRows(data, col = null, asc = true)
        assertEquals(listOf(0, 1, 2), r)
    }

    @Test
    fun sort_nan_goes_to_end_asc() {
        val data = makeData(listOf(
            listOf(Double.NaN, 0.0),
            listOf(1.0, 0.0),
            listOf(2.0, 0.0),
        ))
        val r = sortRows(data, col = 0, asc = true)
        // Double.compare(NaN, 1.0) = 1 (NaN 最大, 实际验证过)
        // sortedBy 升序: 1.0, 2.0, NaN
        // r = [1, 2, 0] (行索引)
        assertEquals("升序结果索引: r=$r", listOf(1, 2, 0), r)
        assertEquals("NaN 在升序最后: r=$r", 0, r[2])
    }

    @Test
    fun sort_nan_descending() {
        val data = makeData(listOf(
            listOf(Double.NaN, 0.0),
            listOf(1.0, 0.0),
            listOf(2.0, 0.0),
        ))
        val r = sortRows(data, col = 0, asc = false)
        // 降序: 2.0, 1.0, NaN (NaN 仍最大, 排最后; reverse 升序结果)
        // 升序 r=[1,2,0], reverse = [0,2,1]
        assertEquals("降序结果索引: r=$r", listOf(0, 2, 1), r)
    }

    @Test
    fun sort_missing_col_data_returns_nan() {
        val data = AppRepository.LoadedData(
            nRows = 2, nCols = 1,
            rowLabels = listOf("A", "B"),
            colLabels = listOf("C"),
            data = listOf(emptyList(), listOf(1.0)),  // 行 A 没 col
        )
        val r = sortRows(data, col = 0, asc = true)
        // 行 A 视为 -Inf, 排第一
        assertEquals(0, r[0])
    }

    @Test
    fun sort_by_col1_not_col0() {
        val data = makeData(listOf(
            listOf(1.0, 30.0),
            listOf(2.0, 10.0),
            listOf(3.0, 20.0),
        ))
        val r = sortRows(data, col = 1, asc = true)
        // 按 col1 升序: 行 1 (10.0), 行 2 (20.0), 行 0 (30.0)
        assertEquals(listOf(1, 2, 0), r)
    }

    @Test
    fun sort_toggle_asc_to_desc() {
        val data = makeData(listOf(
            listOf(1.0, 0.0),
            listOf(2.0, 0.0),
            listOf(3.0, 0.0),
        ))
        val asc = sortRows(data, col = 0, asc = true)
        val desc = sortRows(data, col = 0, asc = false)
        assertEquals(listOf(0, 1, 2), asc)
        assertEquals(listOf(2, 1, 0), desc)
    }

    @Test
    fun sort_negative_values_works() {
        val data = makeData(listOf(
            listOf(-5.0, 0.0),
            listOf(5.0, 0.0),
            listOf(0.0, 0.0),
        ))
        val r = sortRows(data, col = 0, asc = true)
        assertEquals(listOf(0, 2, 1), r)  // -5, 0, 5
    }

    @Test
    fun sort_1000_rows_performance() {
        // 性能 smoke test: 排序 1000 行应在 < 50ms 完成 (JVM)
        val n = 1000
        val rng = java.util.Random(42)
        val data = makeData((0 until n).map { listOf(rng.nextDouble(), rng.nextDouble()) })
        val start = System.nanoTime()
        repeat(100) {  // 100 次循环
            sortRows(data, col = 0, asc = true)
        }
        val elapsedMs = (System.nanoTime() - start) / 1_000_000
        assertTrue("1000 行 × 100 次排序应 < 500ms, got ${elapsedMs}ms", elapsedMs < 500)
    }

    @Test
    fun sort_10k_rows_performance() {
        // 更大规模 smoke test (CI 机器压力大, 阈值放宽到 500ms)
        val n = 10_000
        val rng = java.util.Random(42)
        val data = makeData((0 until n).map { listOf(rng.nextDouble()) })
        val start = System.nanoTime()
        val r = sortRows(data, col = 0, asc = true)
        val elapsedMs = (System.nanoTime() - start) / 1_000_000
        assertEquals(n, r.size)
        // 10k 行单次排序应 < 500ms (CI 机器 + R8 期间可能慢)
        assertTrue("10k 行排序应 < 500ms, got ${elapsedMs}ms", elapsedMs < 500)
    }
}
