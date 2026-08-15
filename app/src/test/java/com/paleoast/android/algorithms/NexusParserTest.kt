package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * NexusParserTest — NEXUS 格式解析测试
 *
 * 工业级数据格式 — PAUP* / Mesquite / MrBayes / BEAST 通用
 */
class NexusParserTest {

    @Test
    fun nexus_simple_data_block() {
        val text = """
            #NEXUS
            [simple morphology matrix]
            BEGIN TAXA;
              NTAX=4;
              TAXLABELS A B C D;
            END;

            BEGIN CHARACTERS;
              NTAX=4;
              NCHAR=5;
              DATATYPE=STANDARD;
              SYMBOLS="012";
              MATRIX
                A  0 1 0 1 0
                B  1 0 1 0 1
                C  0 1 0 1 0
                D  1 0 1 0 1
              ;
            END;
        """.trimIndent()
        val r = NexusParser.parse(text).orFail("nexus_parse")
        assertEquals(listOf("A", "B", "C", "D"), r.taxa)
        assertEquals(1, r.matrices.size)
        val m = r.matrices[0]
        assertEquals("data", m.name)
        assertEquals(5, m.nChar)
        assertEquals(4, m.nTax)
        assertEquals("STANDARD", m.dataType)
        assertEquals(4, m.data.size)
        // 第一行 A
        assertEquals(listOf("0", "1", "0", "1", "0"), m.data[0])
        assertEquals(listOf("1", "0", "1", "0", "1"), m.data[1])
    }

    @Test
    fun nexus_polymorphism() {
        val text = """
            #NEXUS
            BEGIN TAXA;
              NTAX=2;
              TAXLABELS A B;
            END;
            BEGIN CHARACTERS;
              NTAX=2;
              NCHAR=3;
              SYMBOLS="01";
              MATRIX
                A  0 (0,1) ?
                B  1  1     0
              ;
            END;
        """.trimIndent()
        val r = NexusParser.parse(text).orFail("nexus_parse")
        val m = r.matrices[0]
        // data 主矩阵: 多态编码为 "0/1"
        assertEquals(listOf("0", "0/1", "?"), m.data[0])
        assertEquals(listOf("1", "1", "0"), m.data[1])
        // polymorphism 平行矩阵: 多态位置是原始 list
        assertNotNull(m.polymorphism)
        assertEquals(emptyList<String>(), m.polymorphism!![0][0])  // 单态 0
        assertEquals(listOf("0", "1"), m.polymorphism!![0][1])  // 多态 (0,1)
        assertEquals(emptyList<String>(), m.polymorphism!![0][2])  // missing
    }

    @Test
    fun nexus_trees_block_with_translate() {
        val text = """
            #NEXUS
            BEGIN TAXA;
              NTAX=3;
              TAXLABELS sp1 sp2 sp3;
            END;
            BEGIN TREES;
              TRANSLATE 1 sp1, 2 sp2, 3 sp3;
              TREE tree1 = ((1,2),3);
              TREE tree2 = (1,(2,3));
            END;
        """.trimIndent()
        val r = NexusParser.parse(text).orFail("nexus_parse")
        assertEquals(2, r.trees.size)
        val leaves1 = r.trees[0].leaves().map { it.name }
        assertEquals(setOf("sp1", "sp2", "sp3"), leaves1.toSet())
        assertEquals(3, r.trees[0].leaves().size)
        // 第二棵树
        val leaves2 = r.trees[1].leaves().map { it.name }
        assertEquals(3, leaves2.size)
    }

    @Test
    fun nexus_assumptions_charset() {
        val text = """
            #NEXUS
            BEGIN TAXA;
              NTAX=2;
              TAXLABELS A B;
            END;
            BEGIN CHARACTERS;
              NTAX=2;
              NCHAR=10;
              MATRIX
                A  0 0 0 0 0 1 1 1 1 1
                B  1 1 1 1 1 0 0 0 0 0
              ;
            END;
            BEGIN ASSUMPTIONS;
              CHARSET head = 1-5;
              CHARSET body = 6-10;
              TAXSET ingroup = 1;
            END;
        """.trimIndent()
        val r = NexusParser.parse(text).orFail("nexus_parse")
        assertEquals(2, r.matrices[0].nTax)
        assertEquals(3, r.assumptions.size)
        val charset = r.assumptions.find { it.name == "head" }
        assertNotNull(charset)
        assertEquals("CHARSET", charset!!.type)
        // "1-5" 切分
        assertTrue(charset.items.contains("1-5") || charset.items.contains("1"))
    }

    @Test
    fun nexus_data_block_alias() {
        val text = """
            #NEXUS
            BEGIN TAXA;
              NTAX=2;
              TAXLABELS A B;
            END;
            BEGIN DATA;
              NTAX=2;
              NCHAR=2;
              MATRIX
                A  0 1
                B  1 0
              ;
            END;
        """.trimIndent()
        val r = NexusParser.parse(text).orFail("nexus_parse")
        assertEquals(1, r.matrices.size)
        assertEquals(2, r.matrices[0].nChar)
    }

    @Test
    fun nexus_skip_comments_inline() {
        val text = """
            #NEXUS
            [这是注释]
            BEGIN TAXA;
              NTAX=2; [行内注释]
              TAXLABELS A B;
            END;
        """.trimIndent()
        val r = NexusParser.parse(text).orFail("nexus_parse")
        assertEquals(listOf("A", "B"), r.taxa)
    }

    @Test
    fun nexus_empty_input_returns_empty() {
        val r = NexusParser.parse("").orFail("nexus_parse")
        assertEquals(0, r.taxa.size)
        assertEquals(0, r.matrices.size)
        assertEquals(0, r.trees.size)
    }

    @Test
    fun nexus_multiple_matrices() {
        val text = """
            #NEXUS
            BEGIN TAXA;
              NTAX=2;
              TAXLABELS A B;
            END;
            BEGIN CHARACTERS;
              NTAX=2;
              NCHAR=3;
              MATRIX
                A  0 1 0
                B  1 0 1
              ;
            END;
            BEGIN CHARACTERS;
              NTAX=2;
              NCHAR=2;
              MATRIX
                A  5.5 6.6
                B  7.7 8.8
              ;
            END;
        """.trimIndent()
        val r = NexusParser.parse(text).orFail("nexus_parse")
        assertEquals(2, r.matrices.size)
        assertEquals(3, r.matrices[0].nChar)
        assertEquals(2, r.matrices[1].nChar)
        // 连续矩阵
        assertEquals(listOf("0", "1", "0"), r.matrices[0].data[0])
    }

    @Test
    fun nexus_toMap_shape() {
        val text = """
            #NEXUS
            BEGIN TAXA;
              NTAX=2;
              TAXLABELS A B;
            END;
            BEGIN CHARACTERS;
              NTAX=2;
              NCHAR=2;
              MATRIX
                A  0 1
                B  1 0
              ;
            END;
        """.trimIndent()
        val r = NexusParser.parse(text).orFail("nexus_parse")
        val m = r.toMap()
        assertEquals(true, m["ok"])
        assertEquals(2, m["n_taxa"])
        assertEquals(1, m["n_matrices"])
    }
}
