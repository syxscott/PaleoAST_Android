package com.paleoast.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FileTypeDetector — v0.7.0+ magic number 嗅探单元测试
 *
 * 覆盖:
 *  1. ZIP/XLSX (PK\x03\x04) 检测
 *  2. OLE2/XLS 检测
 *  3. Newick 检测 (3 个特征: () + ;)
 *  4. TPS 检测 (ID=/LM=)
 *  5. JSON 检测 ({ 起头)
 *  6. 空文件 / 未知二进制
 *  7. CSV/TXT 默认
 *  8. 兼容性矩阵 (扩展名 × 检测类型 → 是否通过)
 *  9. 边界: Newick-like CSV 不被误判
 */
class FileTypeDetectorTest {

    // ============ detect() ============

    @Test
    fun detect_empty() {
        assertEquals(FileTypeDetector.Type.EMPTY,
            FileTypeDetector.detect(ByteArray(0)))
    }

    @Test
    fun detect_xlsx_by_zip_lfh() {
        val head = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00)  // PK\x03\x04 + version
        assertEquals(FileTypeDetector.Type.XLSX, FileTypeDetector.detect(head))
    }

    @Test
    fun detect_xlsx_by_eocd() {
        val head = byteArrayOf(0x50, 0x4B, 0x05, 0x06)  // empty archive
        assertEquals(FileTypeDetector.Type.XLSX, FileTypeDetector.detect(head))
    }

    @Test
    fun detect_xls_by_ole2() {
        val head = byteArrayOf(
            0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),
            0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte(),
        )
        assertEquals(FileTypeDetector.Type.XLS, FileTypeDetector.detect(head))
    }

    @Test
    fun detect_newick_minimal() {
        val nwk = "(A:0.1,B:0.2,(C:0.3,D:0.4):0.5);"
        assertEquals(FileTypeDetector.Type.NEWICK,
            FileTypeDetector.detect(nwk.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun detect_newick_with_spaces() {
        val nwk = "(A: 0.1, B: 0.2);\n"
        assertEquals(FileTypeDetector.Type.NEWICK,
            FileTypeDetector.detect(nwk.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun detect_not_newick_when_only_two_features() {
        // 只有 ; 没括号 → 不算 Newick
        val text = "A;B;C\n"
        assertEquals(FileTypeDetector.Type.CSV_OR_TEXT,
            FileTypeDetector.detect(text.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun detect_not_newick_when_csv_like() {
        // 含 4 个逗号, 像 CSV
        val csv = "a,b,c,d\ne,f,g,h\n"
        assertEquals(FileTypeDetector.Type.CSV_OR_TEXT,
            FileTypeDetector.detect(csv.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun detect_tps_id_line() {
        val tps = "ID=specimen_1\nLM=2 0 0 0 1 1 0 1\n"
        assertEquals(FileTypeDetector.Type.TPS,
            FileTypeDetector.detect(tps.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun detect_tps_lm_after_newline() {
        val tps = "specimen_1\nLM=2 0 0 0 1 1 0 1\n"
        assertEquals(FileTypeDetector.Type.TPS,
            FileTypeDetector.detect(tps.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun detect_json_object() {
        val json = """{"key": "value", "arr": [1,2,3]}"""
        assertEquals(FileTypeDetector.Type.JSON,
            FileTypeDetector.detect(json.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun detect_json_array() {
        val json = """[1, 2, 3, {"a":1}]"""
        assertEquals(FileTypeDetector.Type.JSON,
            FileTypeDetector.detect(json.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun detect_csv_default() {
        val csv = "name,age,score\nAlice,30,95.5\nBob,25,87.0\n"
        assertEquals(FileTypeDetector.Type.CSV_OR_TEXT,
            FileTypeDetector.detect(csv.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun detect_binary_unknown_when_not_utf8() {
        // 含 NUL byte 的 binary 内容 (如 PNG/EXE) → BINARY_UNKNOWN
        val junk = byteArrayOf(0x00, 0x00, 0x00, 0x20, 0x49, 0x44, 0x41, 0x54)  // IDAT 似 PNG chunk
        assertEquals(FileTypeDetector.Type.BINARY_UNKNOWN,
            FileTypeDetector.detect(junk))
    }

    // ============ expectedTypeFor() ============

    @Test
    fun expected_csv_extensions() {
        assertEquals(FileTypeDetector.Type.CSV_OR_TEXT,
            FileTypeDetector.expectedTypeFor("csv"))
        assertEquals(FileTypeDetector.Type.CSV_OR_TEXT,
            FileTypeDetector.expectedTypeFor("CSV"))
        assertEquals(FileTypeDetector.Type.CSV_OR_TEXT,
            FileTypeDetector.expectedTypeFor(""))
    }

    @Test
    fun expected_excel_extensions() {
        assertEquals(FileTypeDetector.Type.XLSX, FileTypeDetector.expectedTypeFor("xlsx"))
        assertEquals(FileTypeDetector.Type.XLS, FileTypeDetector.expectedTypeFor("xls"))
    }

    @Test
    fun expected_tps_newick_extensions() {
        assertEquals(FileTypeDetector.Type.TPS, FileTypeDetector.expectedTypeFor("tps"))
        assertEquals(FileTypeDetector.Type.NEWICK, FileTypeDetector.expectedTypeFor("nwk"))
        assertEquals(FileTypeDetector.Type.NEWICK, FileTypeDetector.expectedTypeFor("tre"))
        assertEquals(FileTypeDetector.Type.NEWICK, FileTypeDetector.expectedTypeFor("nhx"))
    }

    @Test
    fun expected_unknown_extension() {
        assertEquals(null, FileTypeDetector.expectedTypeFor("xyz"))
    }

    // ============ isCompatible() 兼容性矩阵 ============

    @Test
    fun compatible_csv_with_text() {
        assertTrue(FileTypeDetector.isCompatible("csv", FileTypeDetector.Type.CSV_OR_TEXT))
        assertTrue(FileTypeDetector.isCompatible("tsv", FileTypeDetector.Type.CSV_OR_TEXT))
        assertTrue(FileTypeDetector.isCompatible("", FileTypeDetector.Type.CSV_OR_TEXT))
    }

    @Test
    fun compatible_xlsx_with_xlsx() {
        assertTrue(FileTypeDetector.isCompatible("xlsx", FileTypeDetector.Type.XLSX))
        assertFalse(FileTypeDetector.isCompatible("xlsx", FileTypeDetector.Type.XLS))
    }

    @Test
    fun compatible_xls_with_xls() {
        assertTrue(FileTypeDetector.isCompatible("xls", FileTypeDetector.Type.XLS))
        assertFalse(FileTypeDetector.isCompatible("xls", FileTypeDetector.Type.XLSX))
    }

    @Test
    fun compatible_nwk_with_newick() {
        assertTrue(FileTypeDetector.isCompatible("nwk", FileTypeDetector.Type.NEWICK))
        assertTrue(FileTypeDetector.isCompatible("tre", FileTypeDetector.Type.NEWICK))
    }

    @Test
    fun incompatible_csv_with_newick_content() {
        // 关键: Newick 文件被命名为 .csv → 拒绝
        assertFalse(FileTypeDetector.isCompatible("csv", FileTypeDetector.Type.NEWICK))
    }

    @Test
    fun incompatible_csv_with_xlsx_content() {
        // XLSX 文件被命名为 .csv → 拒绝
        assertFalse(FileTypeDetector.isCompatible("csv", FileTypeDetector.Type.XLSX))
    }

    @Test
    fun incompatible_tps_with_csv() {
        // CSV 文件被命名为 .tps → 拒绝
        assertFalse(FileTypeDetector.isCompatible("tps", FileTypeDetector.Type.CSV_OR_TEXT))
    }

    @Test
    fun empty_always_incompatible() {
        assertFalse(FileTypeDetector.isCompatible("csv", FileTypeDetector.Type.EMPTY))
        assertFalse(FileTypeDetector.isCompatible("nwk", FileTypeDetector.Type.EMPTY))
    }

    @Test
    fun binary_unknown_always_incompatible() {
        assertFalse(FileTypeDetector.isCompatible("csv", FileTypeDetector.Type.BINARY_UNKNOWN))
    }

    @Test
    fun unknown_extension_always_passes() {
        // .xyz → 任何检测类型都放行 (走默认 csv_load)
        assertTrue(FileTypeDetector.isCompatible("xyz", FileTypeDetector.Type.CSV_OR_TEXT))
        assertTrue(FileTypeDetector.isCompatible("xyz", FileTypeDetector.Type.JSON))
    }

    // ============ typeDisplayName() ============

    @Test
    fun typeDisplayName_xlsx() {
        assertEquals("Excel (XLSX)", FileTypeDetector.typeDisplayName(FileTypeDetector.Type.XLSX))
    }

    @Test
    fun typeDisplayName_newick() {
        assertEquals("Newick 树", FileTypeDetector.typeDisplayName(FileTypeDetector.Type.NEWICK))
    }
}
