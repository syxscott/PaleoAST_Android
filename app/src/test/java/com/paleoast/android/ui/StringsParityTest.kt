package com.paleoast.android.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 验证中英文 strings.xml 的 key 完全对齐 (1:1) — v0.7.0
 *
 * 任何 i18n 漏改/漏译都会在 CI 失败, 保证 zh/en 永远同步
 */
class StringsParityTest {

    private fun extractKeys(file: File): Set<String> {
        val keys = HashSet<String>()
        if (!file.exists()) return keys
        file.useLines { lines ->
            for (raw in lines) {
                val line = raw.trim()
                if (!line.startsWith("<string ") && !line.startsWith("<plurals ")) continue
                val nameIdx = line.indexOf("name=\"")
                if (nameIdx < 0) continue
                val start = nameIdx + 6
                val end = line.indexOf('"', start)
                if (end > start) {
                    keys.add(line.substring(start, end))
                }
            }
        }
        return keys
    }

    @Test
    fun `zh and en keys are exactly aligned`() {
        val resDir = File("src/main/res")
        val zhFile = File(resDir, "values/strings.xml")
        val enFile = File(resDir, "values-en/strings.xml")
        assertTrue("zh strings.xml missing: ${zhFile.absolutePath}", zhFile.exists())
        assertTrue("en strings.xml missing: ${enFile.absolutePath}", enFile.exists())

        val zhKeys = extractKeys(zhFile)
        val enKeys = extractKeys(enFile)

        val missingInEn = zhKeys - enKeys
        val extraInEn = enKeys - zhKeys
        assertTrue(
            "keys present in zh but missing in en: $missingInEn",
            missingInEn.isEmpty(),
        )
        assertTrue(
            "keys present in en but missing in zh: $extraInEn",
            extraInEn.isEmpty(),
        )
        assertEquals("key count mismatch (zh=${zhKeys.size} en=${enKeys.size})", zhKeys.size, enKeys.size)
    }

    @Test
    fun `key count is at least 400 (industrial baseline)`() {
        val zhFile = File("src/main/res/values/strings.xml")
        val keys = extractKeys(zhFile)
        assertTrue(
            "i18n baseline regressed: ${keys.size} keys < 400 (v0.7.0 should have 500+)",
            keys.size >= 400,
        )
    }
}
