package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * ParsersTest — TPS 解析器 + Newick 文件加载
 *
 * 验证文本解析的健壮性 (无 Python 参考, 但匹配标准格式)
 */
class ParsersTest {

    @Test
    fun tps_parses_simple_file() {
        val tmp = File.createTempFile("paleo_tps_", ".tps")
        tmp.deleteOnExit()
        tmp.writeText("""
            LM=4
            ID=spec1
            1 0.0 0.0
            2 1.0 0.0
            3 1.0 1.0
            4 0.0 1.0
            ID=spec2
            1 0.1 0.0
            2 1.1 0.0
            3 1.1 1.0
            4 0.0 1.1
        """.trimIndent())

        val r = TpsParser.parse(tmp.absolutePath).orFail("tps")
        assertEquals(2, r.specimens.size)
        assertEquals("spec1", r.specimens[0].id)
        assertEquals("spec2", r.specimens[1].id)
        assertEquals(4, r.specimens[0].landmarks.size)
        // First landmark of spec1
        assertEquals(0.0, r.specimens[0].landmarks[0][0], 1e-9)
        assertEquals(0.0, r.specimens[0].landmarks[0][1], 1e-9)
        // Second landmark
        assertEquals(1.0, r.specimens[0].landmarks[1][0], 1e-9)
    }

    @Test
    fun tps_parses_with_image_metadata() {
        val tmp = File.createTempFile("paleo_tps_img_", ".tps")
        tmp.deleteOnExit()
        tmp.writeText("""
            ID=sp1
            IMAGE=spec1.png
            1 0.0 0.0
            2 1.0 1.0
        """.trimIndent())
        val r = TpsParser.parse(tmp.absolutePath).orFail("tps")
        assertEquals(1, r.specimens.size)
        assertEquals("spec1.png", r.specimens[0].image)
        assertEquals(2, r.specimens[0].landmarks.size)
    }

    @Test
    fun tps_handles_scientific_notation() {
        val tmp = File.createTempFile("paleo_tps_sci_", ".tps")
        tmp.deleteOnExit()
        tmp.writeText("""
            ID=sp1
            1 1.5e-1 2.0E+0
            2 -1.0 3.5
        """.trimIndent())
        val r = TpsParser.parse(tmp.absolutePath).orFail("tps")
        assertEquals(0.15, r.specimens[0].landmarks[0][0], 1e-9)
        assertEquals(2.0, r.specimens[0].landmarks[0][1], 1e-9)
        assertEquals(-1.0, r.specimens[0].landmarks[1][0], 1e-9)
    }

    @Test
    fun tps_toMap_shape() {
        val tmp = File.createTempFile("paleo_tps_map_", ".tps")
        tmp.deleteOnExit()
        tmp.writeText("ID=a\n1 0 0\n2 1 0\n")
        val r = TpsParser.parse(tmp.absolutePath).orFail("tps")
        val m = r.toMap()
        assertEquals(true, m["ok"])
        assertNotNull(m["specimens"])
    }

    @Test
    fun newickFile_loads_single_tree() {
        val tmp = File.createTempFile("paleo_nwk_", ".nwk")
        tmp.deleteOnExit()
        tmp.writeText("((A:0.1,B:0.2):0.3,C:0.4);")
        val r = NewickFile.load(tmp.absolutePath).orFail("newickfile")
        assertEquals(1, r.nTrees)
        assertEquals(3, r.trees[0].leaves().size)
    }

    @Test
    fun newickFile_loads_multiple_trees() {
        val tmp = File.createTempFile("paleo_nwk_multi_", ".nwk")
        tmp.deleteOnExit()
        tmp.writeText("(A,B);\n((A,B),C);")
        val r = NewickFile.load(tmp.absolutePath).orFail("newickfile")
        assertEquals(2, r.nTrees)
    }

    @Test
    fun newickFile_toMap_shape() {
        val tmp = File.createTempFile("paleo_nwk_map_", ".nwk")
        tmp.deleteOnExit()
        tmp.writeText("(A,B);")
        val r = NewickFile.load(tmp.absolutePath).orFail("newickfile")
        val m = r.toMap()
        assertEquals(true, m["ok"])
        assertEquals(1, m["n_trees"])
        assertNotNull(m["trees"])
    }
}
