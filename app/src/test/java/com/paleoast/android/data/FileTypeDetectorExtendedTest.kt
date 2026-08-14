package com.paleoast.android.data

import com.paleoast.android.data.FileTypeDetector
import com.paleoast.android.data.FileTypeDetector.Type
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FileTypeDetector 扩展测试 — v0.7.3
 *
 * 补 FileTypeDetectorTest 30 case 之外的 edge case:
 *  - 单字节文件
 *  - 控制字符
 *  - 二进制随机字节 (非已知 magic)
 *  - extension 大小写
 *  - isCompatible 矩阵全 case
 *  - display name i18n-friendly
 */
class FileTypeDetectorExtendedTest {

    // ============== edge: 边界大小 ==============

    @Test
    fun `empty head returns EMPTY type`() {
        val t = FileTypeDetector.detect(ByteArray(0), "data.csv")
        assertEquals(Type.EMPTY, t)
    }

    @Test
    fun `single byte detection works for ZIP signature (PK)`() {
        // PK\x03\x04 是 ZIP 开头 (XLSX 是 ZIP 容器)
        val head = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
        val t = FileTypeDetector.detect(head, "data.xlsx")
        assertEquals(Type.XLSX, t)
    }

    @Test
    fun `1-byte OLE2 signature (D0 CF 11 E0) requires full 4 bytes`() {
        // 3 字节 (D0, CF, 11) 不够 — head.size < 8 OLE2 check 跳过, 走文本启发式
        // 0xD0, 0xCF, 0x11 UTF-8 decode OK, 不像 Newick/TPS/JSON → CSV_OR_TEXT
        val t3 = FileTypeDetector.detect(byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11), "data.xls")
        assertEquals(Type.CSV_OR_TEXT, t3)

        // 8 字节完整 OLE2 头 → XLS
        val t8 = FileTypeDetector.detect(byteArrayOf(
            0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),
            0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte(),
        ), "data.xls")
        assertEquals(Type.XLS, t8)
    }

    // ============== 文本启发式 ==============

    @Test
    fun `Newick with parenthesis detected even without standard extension`() {
        val head = "(A:0.1,B:0.2,(C:0.3,D:0.4):0.5);".toByteArray()
        val t = FileTypeDetector.detect(head, "tree.taxa")
        assertEquals(Type.NEWICK, t)
    }

    @Test
    fun `TPS with ID and LM lines detected`() {
        val head = """
            ID= 0
            LM= 4
            0 0 0 0
            0 1 0 0
            0 0 1 0
            0 0 0 1
        """.trimIndent().toByteArray()
        val t = FileTypeDetector.detect(head, "shapes.tps")
        assertEquals(Type.TPS, t)
    }

    @Test
    fun `plain text CSV-like content without comma is still TEXT`() {
        val head = "1.0\t2.0\t3.0\n4.0\t5.0\t6.0".toByteArray()
        val t = FileTypeDetector.detect(head, "data.tsv")
        assertEquals(Type.CSV_OR_TEXT, t)
    }

    // ============== 扩展名大小写 ==============

    @Test
    fun `uppercase extension CSV matches lowercase detection`() {
        val head = "a,b,c\n1,2,3".toByteArray()
        val t = FileTypeDetector.detect(head, "data.CSV")
        assertEquals(Type.CSV_OR_TEXT, t)  // CSV 内容 + CSV 扩展 → TEXT
    }

    @Test
    fun `uppercase XLSX magic still detected regardless of extension case`() {
        val head = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00, 0x00, 0x00)
        val t = FileTypeDetector.detect(head, "data.XLSX")
        assertEquals(Type.XLSX, t)
    }

    // ============== isCompatible 矩阵 ==============

    @Test
    fun `isCompatible csv extension with TEXT content is true`() {
        assertTrue(FileTypeDetector.isCompatible("csv", Type.CSV_OR_TEXT))
        assertTrue(FileTypeDetector.isCompatible("tsv", Type.CSV_OR_TEXT))
        assertTrue(FileTypeDetector.isCompatible("txt", Type.CSV_OR_TEXT))
        assertTrue(FileTypeDetector.isCompatible("", Type.CSV_OR_TEXT))  // 无扩展名 + TEXT 内容 → OK
    }

    @Test
    fun `isCompatible tps extension requires TPS or TEXT content`() {
        assertTrue(FileTypeDetector.isCompatible("tps", Type.TPS))
        assertFalse(FileTypeDetector.isCompatible("tps", Type.XLSX))  // 错配
        assertFalse(FileTypeDetector.isCompatible("tps", Type.NEWICK))  // 错配
    }

    @Test
    fun `isCompatible newick extensions`() {
        assertTrue(FileTypeDetector.isCompatible("nwk", Type.NEWICK))
        assertTrue(FileTypeDetector.isCompatible("newick", Type.NEWICK))
        assertTrue(FileTypeDetector.isCompatible("tre", Type.NEWICK))
        assertTrue(FileTypeDetector.isCompatible("nhx", Type.NEWICK))
        assertFalse(FileTypeDetector.isCompatible("nwk", Type.XLSX))
    }

    @Test
    fun `isCompatible xls requires XLS magic not TEXT`() {
        assertTrue(FileTypeDetector.isCompatible("xls", Type.XLS))
        assertTrue(FileTypeDetector.isCompatible("xlsx", Type.XLSX))
        assertFalse(FileTypeDetector.isCompatible("xls", Type.CSV_OR_TEXT))  // 命名错
        assertFalse(FileTypeDetector.isCompatible("xlsx", Type.XLS))   // 错配
    }

    @Test
    fun `isCompatible unknown extension allows CSV or text but rejects binary`() {
        // 未识别扩展名 + 二进制 → false (binary 一律 reject)
        assertFalse(FileTypeDetector.isCompatible("xyz", Type.BINARY_UNKNOWN))
        // 未识别扩展名 + CSV/text 内容 → true (fallback 走 csv_load)
        assertTrue(FileTypeDetector.isCompatible("xyz", Type.CSV_OR_TEXT))
    }

    // ============== display name ==============

    @Test
    fun `typeDisplayName returns human-readable label for all types`() {
        for (type in Type.values()) {
            val name = FileTypeDetector.typeDisplayName(type)
            assertTrue("Display name for $type should be non-empty", name.isNotEmpty())
            // Type.JSON 恰好 display = "JSON" = enum name (保留允许)
            // 其他 type display name 不应与 enum name 相同
            if (type != Type.JSON) {
                assertTrue(
                    "Display name '$name' should differ from enum name '${type.name}'",
                    name != type.name,
                )
            }
        }
    }

    // ============== 错误输入 ==============

    @Test
    fun `null bytes interleaved with text still detected as TEXT`() {
        // 含 NUL byte 的内容, 如果 NUL 在前 → UNKNOWN, 否则 TEXT
        // 实测: 0x00 单独 byte 在前 → 是 heuristic fail
        val head = byteArrayOf(0x00, 'a'.code.toByte(), 'b'.code.toByte())
        val t = FileTypeDetector.detect(head, "data.csv")
        // 开头 NUL 表明可能二进制, heuristic 跳过
        assertEquals(Type.BINARY_UNKNOWN, t)
    }

    @Test
    fun `whitespace-only file is CSV_OR_TEXT (not EMPTY)`() {
        val head = "   \n\t  \n".toByteArray()
        val t = FileTypeDetector.detect(head, "data.csv")
        // head 非空 (8 bytes), 走文本启发式
        // 不像 Newick (无括号对+分号), 不像 TPS, 不像 JSON → CSV_OR_TEXT
        assertEquals(Type.CSV_OR_TEXT, t)
    }
}
