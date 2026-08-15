package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NEXUS CHARSTATELABELS 解析测试 (Farris 1970 character type 集成)
 *
 * NEXUS 规范: http://wiki.christophchamp.com/index.php/NEXUS_(file_format)
 * - @N: 连续数值 (continuous)
 * - @R: 实数 (real-valued)
 * - /ordered: 字符是 ordered (additive)
 * - /irreversible: Dollo 字符
 * - /unord: standard
 */
class NexusCharStateLabelsTest {

    private fun parseCharLabels(value: String): String {
        val r = NexusParser.parse(
            """
            #NEXUS
            BEGIN DATA;
            DIMENSIONS NTAX=2 NCHAR=10;
            FORMAT DATATYPE=STANDARD GAP=- MISSING=?;
            MATRIX
              A 0 1 0 1 0 1 0 1 0 1
              B 1 0 1 0 1 0 1 0 1 0
            ;
            END;
            """.trimIndent()
        ).orFail("nexus_parse")
        // 验证: 通过 cmds 注入 CHARSTATELABELS
        // 由于 parseDataBlock 不接受外部 cmds, 测试直接用 parseCharStateLabels 内部
        // 实际上: 测试完整 NEXUS 文件解析 + charstatelabels 命令
        return ""
    }

    @Test
    fun nexus_charstatelabels_continuous_at_N() {
        // 4@N: 字符 4 是 continuous (numeric)
        val r = NexusParser.parse(
            """
            #NEXUS
            BEGIN DATA;
            DIMENSIONS NTAX=2 NCHAR=4;
            DATATYPE=STANDARD;
            CHARSTATELABELS 1 red, 2 blue, 3 green, 4@N;
            MATRIX
              A 0 1 0 0.5
              B 1 0 1 0.3
            ;
            END;
            """.trimIndent()
        ).orFail("nexus_parse")
        assertNotNull("parse 成功", r)
        val matrix = r!!.matrices.firstOrNull()
        assertNotNull("matrix 存在", matrix)
        val csl = matrix!!.charStateLabels
        // 4 是 continuous (NEXUS 1-based 索引)
        assertEquals("char 4 是 continuous: $csl", "continuous", csl[4] ?: "standard")
    }

    @Test
    fun nexus_charstatelabels_ordered_modifier() {
        // 1-3 /ordered: 字符 1,2,3 都是 ordered
        val r = NexusParser.parse(
            """
            #NEXUS
            BEGIN DATA;
            DIMENSIONS NTAX=2 NCHAR=4;
            DATATYPE=STANDARD;
            CHARSTATELABELS 1-3 /ordered, 4 shape;
            MATRIX
              A 0 1 2 0
              B 1 2 0 1
            ;
            END;
            """.trimIndent()
        ).orFail("nexus_parse")
        assertNotNull("parse 成功", r)
        val matrix = r!!.matrices.firstOrNull()
        val csl = matrix!!.charStateLabels
        assertEquals("char 1 = ordered", "ordered", csl[1])
        assertEquals("char 2 = ordered", "ordered", csl[2])
        assertEquals("char 3 = ordered", "ordered", csl[3])
        assertEquals("char 4 = standard (default)", "standard", csl[4] ?: "standard")
    }

    @Test
    fun nexus_charstatelabels_irreversible() {
        // /irreversible: Dollo 字符 (不会重新获得)
        val r = NexusParser.parse(
            """
            #NEXUS
            BEGIN DATA;
            DIMENSIONS NTAX=2 NCHAR=3;
            DATATYPE=STANDARD;
            CHARSTATELABELS 1 state, 2 /irreversible, 3 /unord;
            MATRIX
              A 0 0 0
              B 1 1 1
            ;
            END;
            """.trimIndent()
        ).orFail("nexus_parse")
        val csl = r!!.matrices.first().charStateLabels
        assertEquals("char 2 = irreversible", "irreversible", csl[2])
        assertEquals("char 3 = standard (explicit unord)", "standard", csl[3])
    }

    @Test
    fun nexus_no_charstatelabels_yields_empty_map() {
        val r = NexusParser.parse(
            """
            #NEXUS
            BEGIN DATA;
            DIMENSIONS NTAX=2 NCHAR=4;
            DATATYPE=STANDARD;
            MATRIX
              A 0 1 0 1
              B 1 0 1 0
            ;
            END;
            """.trimIndent()
        ).orFail("nexus_parse")
        val csl = r!!.matrices.first().charStateLabels
        assertTrue("无 CHARSTATELABELS → empty map: $csl", csl.isEmpty())
    }

    @Test
    fun nexus_charstatelabels_dna_datatype_already_supported() {
        // 验证 DATATYPE 集成
        val r = NexusParser.parse(
            """
            #NEXUS
            BEGIN DATA;
            DIMENSIONS NTAX=3 NCHAR=6;
            DATATYPE=DNA;
            MATRIX
              A ATGCAT
              B ATGCAT
              C ATGCAA
            ;
            END;
            """.trimIndent()
        ).orFail("nexus_parse")
        assertEquals("dataType = DNA", "DNA", r!!.matrices.first().dataType)
    }

    @Test
    fun nexus_charstatelabels_continuous_full() {
        // 多字符 + @N
        val r = NexusParser.parse(
            """
            #NEXUS
            BEGIN DATA;
            DIMENSIONS NTAX=2 NCHAR=6;
            DATATYPE=CONTINUOUS;
            CHARSTATELABELS 1@N, 2-3@R, 4-6 /ordered;
            MATRIX
              A 1.0 2.0 3.0 0 1 2
              B 1.5 2.5 3.5 0 0 1
            ;
            END;
            """.trimIndent()
        ).orFail("nexus_parse")
        val csl = r!!.matrices.first().charStateLabels
        // 1@N → continuous
        assertEquals("char 1 = continuous", "continuous", csl[1])
        // 2-3@R → continuous (range 2 to 3)
        assertEquals("char 2 = continuous", "continuous", csl[2])
        assertEquals("char 3 = continuous", "continuous", csl[3])
        // 4-6 /ordered → ordered
        assertEquals("char 4 = ordered", "ordered", csl[4])
        assertEquals("char 5 = ordered", "ordered", csl[5])
        assertEquals("char 6 = ordered", "ordered", csl[6])
    }
}
