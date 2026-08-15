package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.StringReader

/**
 * CsvLoaderTest — CSV/TSV 解析器
 *
 * 验证解析器在各种格式下的正确性
 */
class CsvLoaderTest {

    @Test
    fun parse_csv_with_header() {
        val csv = """
            a,b,c
            1.0,2.0,3.0
            4.0,5.0,6.0
        """.trimIndent()
        val r = CsvLoader.parse(
            reader = BufferedReader(StringReader(csv)),
            delimiter = ",",
            hasHeader = true
        ).orFail("csvloader")
        assertEquals(2, r.nRows)
        assertEquals(3, r.nCols)
        assertEquals(listOf("a", "b", "c"), r.colLabels)
        assertEquals(1.0, r.data[0][0], 1e-9)
        assertEquals(6.0, r.data[1][2], 1e-9)
    }

    @Test
    fun parse_csv_with_row_labels() {
        val csv = """
            ,a,b
            row1,1.0,2.0
            row2,3.0,4.0
        """.trimIndent()
        val r = CsvLoader.parse(
            reader = BufferedReader(StringReader(csv)),
            delimiter = ",",
            hasHeader = true,
            hasRowLabels = true
        ).orFail("csvloader")
        assertEquals(2, r.nRows)
        assertEquals(2, r.nCols)
        assertEquals(listOf("row1", "row2"), r.rowLabels)
        assertEquals(listOf("a", "b"), r.colLabels)
    }

    @Test
    fun parse_tsv_tab_delimiter() {
        val tsv = "a\tb\tc\n1.0\t2.0\t3.0\n"
        val r = CsvLoader.parse(
            reader = BufferedReader(StringReader(tsv)),
            delimiter = "\t",
            hasHeader = true
        ).orFail("csvloader")
        assertEquals(1, r.nRows)
        assertEquals(3, r.nCols)
        assertEquals(1.0, r.data[0][0], 1e-9)
    }

    @Test
    fun parse_handles_missing_values() {
        val csv = """
            a,b
            1.0,NA
            2.0,3.0
        """.trimIndent()
        val r = CsvLoader.parse(
            reader = BufferedReader(StringReader(csv)),
            delimiter = ",",
            hasHeader = true
        ).orFail("csvloader")
        assertTrue("first b is NaN: ${r.data[0][1]}", r.data[0][1].isNaN())
        assertEquals(2.0, r.data[1][0], 1e-9)
    }

    @Test
    fun parse_skips_blank_lines() {
        val csv = "a,b\n\n1.0,2.0\n\n3.0,4.0\n"
        val r = CsvLoader.parse(
            reader = BufferedReader(StringReader(csv)),
            delimiter = ","
        ).orFail("csvloader")
        assertEquals(2, r.nRows)
    }

    @Test
    fun parse_skips_comment_lines() {
        val csv = """
            # this is a comment
            a,b
            1.0,2.0
            # another comment
            3.0,4.0
        """.trimIndent()
        val r = CsvLoader.parse(
            reader = BufferedReader(StringReader(csv)),
            delimiter = ","
        ).orFail("csvloader")
        assertEquals(2, r.nRows)
    }

    @Test
    fun parse_space_delimiter() {
        val csv = """
            a b c
            1.0 2.0 3.0
            4.0 5.0 6.0
        """.trimIndent()
        val r = CsvLoader.parse(
            reader = BufferedReader(StringReader(csv)),
            delimiter = " "
        ).orFail("csvloader")
        assertEquals(2, r.nRows)
        assertEquals(3, r.nCols)
    }

    @Test
    fun parse_no_header_uses_default_labels() {
        val csv = """
            1.0,2.0,3.0
            4.0,5.0,6.0
        """.trimIndent()
        val r = CsvLoader.parse(
            reader = BufferedReader(StringReader(csv)),
            hasHeader = false
        ).orFail("csvloader")
        assertEquals(2, r.nRows)
        assertEquals(3, r.nCols)
        assertEquals(3, r.colLabels.size)
        assertTrue("col 1: ${r.colLabels[0]}", r.colLabels[0].startsWith("col_"))
    }

    @Test
    fun parse_mismatched_columns_returns_failure() {
        val csv = """
            a,b
            1.0,2.0
            3.0
        """.trimIndent()
        val r = CsvLoader.parse(
            reader = BufferedReader(StringReader(csv)),
            delimiter = ","
        )
        assertTrue("should be Failure: $r", r.isFailure)
        assertEquals("csv_parse", r.errorOrNull()?.algorithm)
    }

    @Test
    fun parse_invalid_number_returns_failure() {
        val csv = """
            a,b
            1.0,xyz
        """.trimIndent()
        val r = CsvLoader.parse(
            reader = BufferedReader(StringReader(csv)),
            delimiter = ","
        )
        assertTrue("should be Failure: $r", r.isFailure)
    }

    @Test
    fun parse_empty_after_filter_returns_failure() {
        val csv = """
            # only comments
        """.trimIndent()
        val r = CsvLoader.parse(
            reader = BufferedReader(StringReader(csv)),
            delimiter = ","
        )
        assertTrue("should be Failure: $r", r.isFailure)
    }

    @Test
    fun toMap_shape() {
        val csv = "a,b\n1.0,2.0\n"
        val r = CsvLoader.parse(
            reader = BufferedReader(StringReader(csv)),
            delimiter = ","
        ).orFail("csvloader")
        val m = r.toMap()
        assertEquals(1, m["n_rows"])
        assertEquals(2, m["n_cols"])
    }
}
