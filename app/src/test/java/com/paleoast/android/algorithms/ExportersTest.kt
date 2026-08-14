package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * ExportersTest — CSV/HTML/PNG 导出 (Mocked for unit tests)
 *
 * 验证文件生成、字节级内容和正确的 file IO
 *
 * 注: 单元测试 JVM 跑没有 android.graphics.*, exportPcaPng 需要 Android.
 * 此处只测 exportCsv 和 exportReportHtml.
 */
class ExportersTest {

    @Test
    fun exportCsv_writes_header_and_data() {
        val tmp = File.createTempFile("paleo_csv_", ".csv")
        tmp.deleteOnExit()
        val r = Exporters.exportCsv(
            values = listOf(listOf(1.0, 2.0, 3.0), listOf(4.0, 5.0, 6.0)),
            colLabels = listOf("a", "b", "c"),
            rowLabels = listOf("r1", "r2"),
            outputPath = tmp.absolutePath
        ) as Map<String, Any?>
        assertEquals(true, r["ok"])
        assertEquals(2, r["n_rows"])
        assertEquals(3, r["n_cols"])
        val content = tmp.readText()
        // First line: ,a,b,c
        val lines = content.lines()
        assertEquals(",a,b,c", lines[0])
        assertEquals("r1,1.000000,2.000000,3.000000", lines[1])
        assertEquals("r2,4.000000,5.000000,6.000000", lines[2])
    }

    @Test
    fun exportCsv_handles_nan_as_empty() {
        val tmp = File.createTempFile("paleo_csv_nan_", ".csv")
        tmp.deleteOnExit()
        Exporters.exportCsv(
            values = listOf(listOf(Double.NaN, 2.0)),
            colLabels = listOf("a", "b"),
            outputPath = tmp.absolutePath
        )
        val content = tmp.readText()
        val lines = content.lines()
        // NaN → empty cell
        assertTrue("NaN empty: ${lines[1]}", lines[1].contains(",,2.000000"))
    }

    @Test
    fun exportCsv_quotes_fields_with_commas() {
        val tmp = File.createTempFile("paleo_csv_quote_", ".csv")
        tmp.deleteOnExit()
        Exporters.exportCsv(
            values = listOf(listOf(1.0)),
            colLabels = listOf("a,b"),
            rowLabels = listOf("c,d"),
            outputPath = tmp.absolutePath
        )
        val content = tmp.readText()
        // Comma in label → quoted
        assertTrue(content.contains("\"a,b\""))
        assertTrue(content.contains("\"c,d\""))
    }

    @Test
    fun exportCsv_default_col_labels() {
        val tmp = File.createTempFile("paleo_csv_def_", ".csv")
        tmp.deleteOnExit()
        Exporters.exportCsv(
            values = listOf(listOf(1.0, 2.0)),
            outputPath = tmp.absolutePath
        )
        val content = tmp.readText()
        // Default col labels: ,col_0,col_1
        assertTrue(content.startsWith(",col_0,col_1\n"))
    }

    @Test
    fun exportCsv_empty_values_throws() {
        try {
            Exporters.exportCsv(
                values = emptyList(),
                outputPath = "x"
            )
            assertTrue("should have thrown", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(true)
        }
    }

    @Test
    fun exportCsv_empty_path_throws() {
        try {
            Exporters.exportCsv(
                values = listOf(listOf(1.0)),
                outputPath = ""
            )
            assertTrue("should have thrown", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("Empty outputPath"))
        }
    }

    @Test
    fun exportReportHtml_basic() {
        val tmp = File.createTempFile("paleo_html_", ".html")
        tmp.deleteOnExit()
        val r = Exporters.exportReportHtml(
            outputPath = tmp.absolutePath,
            title = "Test Report",
            sections = listOf(
                mapOf("heading" to "Section 1", "content" to "Hello world")
            )
        )
        assertEquals(true, r["ok"])
        val content = tmp.readText()
        assertTrue("<!DOCTYPE html>", content.contains("<!DOCTYPE html>"))
        assertTrue("title", content.contains("<title>Test Report</title>"))
        assertTrue("h1", content.contains("<h1>Test Report</h1>"))
        assertTrue("h2", content.contains("<h2>Section 1</h2>"))
        assertTrue("content", content.contains("Hello world"))
    }

    @Test
    fun exportReportHtml_escapes_html() {
        val tmp = File.createTempFile("paleo_html_esc_", ".html")
        tmp.deleteOnExit()
        Exporters.exportReportHtml(
            outputPath = tmp.absolutePath,
            title = "Test & <Demo>",
            sections = listOf(
                mapOf("heading" to "H & I", "content" to "code: <tag>")
            )
        )
        val content = tmp.readText()
        // < and > should be escaped
        assertTrue("amp escaped", content.contains("&amp;"))
        assertTrue("lt escaped", content.contains("&lt;Demo&gt;"))
        assertTrue("escape tag", content.contains("&lt;tag&gt;"))
    }

    @Test
    fun exportReportHtml_newlines_become_br() {
        val tmp = File.createTempFile("paleo_html_br_", ".html")
        tmp.deleteOnExit()
        Exporters.exportReportHtml(
            outputPath = tmp.absolutePath,
            title = "T",
            sections = listOf(
                mapOf("heading" to "H", "content" to "line1\nline2\nline3")
            )
        )
        val content = tmp.readText()
        assertTrue(content.contains("line1<br>line2<br>line3"))
    }

    @Test
    fun exportReportHtml_empty_sections() {
        val tmp = File.createTempFile("paleo_html_empty_", ".html")
        tmp.deleteOnExit()
        val r = Exporters.exportReportHtml(
            outputPath = tmp.absolutePath,
            title = "Empty"
        )
        assertEquals(true, r["ok"])
        val content = tmp.readText()
        assertTrue(content.contains("<!DOCTYPE html>"))
    }

    @Test
    fun exportReportHtml_includes_style() {
        val tmp = File.createTempFile("paleo_html_style_", ".html")
        tmp.deleteOnExit()
        Exporters.exportReportHtml(
            outputPath = tmp.absolutePath,
            title = "T"
        )
        val content = tmp.readText()
        // Brand color
        assertTrue("brand color", content.contains("#0B7B75"))
    }

    @Test
    fun exportReportHtml_empty_path_throws() {
        try {
            Exporters.exportReportHtml(outputPath = "", title = "T")
            assertTrue("should have thrown", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("Empty outputPath"))
        }
    }
}
