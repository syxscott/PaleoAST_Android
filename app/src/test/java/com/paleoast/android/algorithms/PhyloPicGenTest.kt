package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PhyloPicGenTest — 古生物剪影 SVG 生成器测试 (v1.1.1)
 */
class PhyloPicGenTest {

    @Test
    fun svg_has_valid_structure() {
        val svg = PhyloPicGen.generate("ammonite")
        assertTrue("Has svg tag: $svg", svg.startsWith("<svg"))
        assertTrue("Has viewBox: $svg", svg.contains("viewBox=\"0 0 200 200\""))
        assertTrue("Has xmlns: $svg", svg.contains("xmlns=\"http://www.w3.org/2000/svg\""))
        assertTrue("Has path: $svg", svg.contains("<path"))
        assertTrue("Ends with svg: $svg", svg.trim().endsWith("</svg>"))
    }

    @Test
    fun all_built_in_silhouettes_render() {
        for (name in PhyloPicGen.availableSilhouettes()) {
            val svg = PhyloPicGen.generate(name)
            assertTrue("[$name] valid: $svg", svg.startsWith("<svg") && svg.contains("<path"))
        }
    }

    @Test
    fun custom_viewbox_size() {
        val svg = PhyloPicGen.generate("trilobite", viewBox = 100)
        assertTrue("viewBox 100: $svg", svg.contains("viewBox=\"0 0 100 100\""))
        assertTrue("width 100: $svg", svg.contains("width=\"100\""))
    }

    @Test
    fun custom_fill_color() {
        val svg = PhyloPicGen.generate("fish", fillColor = "#FF0000")
        assertTrue("Custom fill: $svg", svg.contains("fill=\"#FF0000\""))
    }

    @Test
    fun custom_silhouette_path() {
        // 用户自定义 path 数据
        val customPath = "M 10 10 L 90 90 L 10 90 z"
        val svg = PhyloPicGen.generate(customPath)
        assertTrue("Custom path used: $svg", svg.contains("d=\"$customPath\""))
    }

    @Test
    fun title_attribute_included() {
        val svg = PhyloPicGen.generate("ammonite", title = "Ammonite sp.")
        assertTrue("Title: $svg", svg.contains("<title>Ammonite sp.</title>"))
        assertTrue("aria-label: $svg", svg.contains("aria-label=\"Ammonite sp.\""))
    }

    @Test
    fun guess_silhouette_ammonite() {
        assertEquals("ammonite", PhyloPicGen.guessSilhouette("Ceratites nodosus"))
        assertEquals("ammonite", PhyloPicGen.guessSilhouette("Baculites compressus"))
    }

    @Test
    fun guess_silhouette_trilobite() {
        assertEquals("trilobite", PhyloPicGen.guessSilhouette("Phacops rana"))
        assertEquals("trilobite", PhyloPicGen.guessSilhouette("Calymene blumenbachii"))
    }

    @Test
    fun guess_silhouette_fish() {
        assertEquals("fish", PhyloPicGen.guessSilhouette("Carcharodon megalodon"))
        assertEquals("fish", PhyloPicGen.guessSilhouette("Knightia eocaena"))
    }

    @Test
    fun guess_silhouette_unknown_falls_back() {
        assertEquals("generic", PhyloPicGen.guessSilhouette("Ammonoides sp."))  // no ammonite
        assertEquals("generic", PhyloPicGen.guessSilhouette("Fossil123"))
    }

    @Test
    fun batch_generation_unique() {
        val species = listOf("Ammonite A", "Trilobite B", "Fish C", "Unknown D")
        val svgs = PhyloPicGen.generateBatch(species, viewBox = 50)
        assertEquals(4, svgs.size)
        // 每个 species 都有对应 svg
        for (s in species) {
            assertTrue("[$s] has svg", svgs.containsKey(s))
            assertTrue("[$s] valid", svgs[s]!!.startsWith("<svg"))
        }
        // 不同 silhouette 产生不同 path
        assertNotEquals(svgs["Ammonite A"], svgs["Trilobite B"])
        assertNotEquals(svgs["Ammonite A"], svgs["Fish C"])
    }
}
