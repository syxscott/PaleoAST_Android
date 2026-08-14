package com.paleoast.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AppRepository.LoadedData 单元测试 — v0.7.0+
 *
 * 验证数据类的基本 invariants + i18n 字段稳定性
 */
class AppRepositoryTest {

    @Test
    fun `LoadedData carries nRows and nCols correctly`() {
        val data = AppRepository.LoadedData(
            nRows = 10,
            nCols = 5,
            rowLabels = listOf("A", "B"),
            colLabels = listOf("x", "y"),
            data = listOf(
                listOf(1.0, 2.0),
                listOf(3.0, 4.0),
            ),
            sourceFile = "/tmp/test.csv",
        )
        assertEquals(10, data.nRows)
        assertEquals(5, data.nCols)
        assertEquals(2, data.rowLabels.size)
        assertEquals(2, data.colLabels.size)
    }

    @Test
    fun `LoadedData equality is structural`() {
        val a = AppRepository.LoadedData(
            nRows = 3, nCols = 2,
            rowLabels = listOf("r1", "r2", "r3"),
            colLabels = listOf("c1", "c2"),
            data = listOf(listOf(1.0, 2.0), listOf(3.0, 4.0), listOf(5.0, 6.0)),
            sourceFile = "/tmp/x",
        )
        val b = a.copy()
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
    }

    @Test
    fun `LoadedData allows empty labels`() {
        val data = AppRepository.LoadedData(
            nRows = 1, nCols = 1,
            rowLabels = emptyList(),
            colLabels = emptyList(),
            data = listOf(listOf(42.0)),
            sourceFile = "",
        )
        assertTrue(data.rowLabels.isEmpty())
        assertTrue(data.colLabels.isEmpty())
        assertNotNull(data.data)
    }
}
