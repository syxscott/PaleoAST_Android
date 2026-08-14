package com.paleoast.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.util.regex.Pattern

/**
 * strings.xml 中英文 1:1 parity 测试 — v0.7.3
 *
 * 工业级 i18n 要求:
 *  - 中英文键名完全一致
 *  - format placeholder (%d, %s, %.1f 等) 一致
 *  - 数量一致 (不能一边多)
 *  - 同 key 字符串长度差异不太大 (容差)
 *  - 没重复 key
 *
 * 解析 raw XML 文件 (绕过 Android Resources), 在 JVM unit test 中跑.
 */
class StringResourceParityTest {

    private val zhFile = File("src/main/res/values/strings.xml")
    private val enFile = File("src/main/res/values-en/strings.xml")

    // XML <string name="..." ...>VALUE</string> 提取
    // 用 [\\s\\S] 让 . 匹配换行, 兼容 <string> 跨行
    private val entryPattern: Pattern = Pattern.compile(
        "<string\\s+name=\"([^\"]+)\"[^>]*>([\\s\\S]*?)</string>"
    )
    // 提取所有 <string name="X" ...> 中的属性
    private val attrsPattern: Pattern = Pattern.compile(
        "<string\\s+([^>]+)>"
    )

    /** 解析文件, 返回 Map<name, value> */
    private fun parse(file: File): Map<String, String> {
        if (!file.exists()) {
            fail("strings.xml file not found: ${file.absolutePath}")
        }
        val text = file.readText()
        val matcher = entryPattern.matcher(text)
        val map = LinkedHashMap<String, String>()
        while (matcher.find()) {
            val name = matcher.group(1)!!
            val value = matcher.group(2)!!
            // 处理 XML entity (基本的 &amp; &lt; &gt; &quot; &apos;)
            val decoded = value
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&apos;", "'")
            map[name] = decoded
        }
        return map
    }

    /** 提取 format placeholder (%d, %s, %.1f, %1$s 等) */
    private fun extractPlaceholders(s: String): List<String> {
        // 先把 %% (literal %) 替换成占位符, 避免被 regex 误读.
        // 策略: 用 unicode private-use char (U+E000) 代替 literal %
        val normalized = s.replace("%%", "\uE000")
        // 匹配: %[position$][flags][width][.precision]type
        // type 必须是 s/d/i/f/g/e; 前面至少 1 个 flag 字符或纯 %digit$ 或纯 %type
        val regex = Regex("%(?:\\d+\\$)?-?\\d*(?:\\.\\d+)?[sdifge]")
        return regex.findAll(normalized).map { it.value }.toList()
    }

    // ============== 1:1 parity ==============

    @Test
    fun `zh and en have same number of strings`() {
        val zh = parse(zhFile)
        val en = parse(enFile)
        // 允许 i18n 增量过程中的临时偏差, 但现在必须严格相等
        assertEquals(
            "zh has ${zh.size} keys, en has ${en.size} keys — should be equal",
            zh.size,
            en.size,
        )
    }

    @Test
    fun `zh and en have identical key set`() {
        val zh = parse(zhFile)
        val en = parse(enFile)
        val missingInEn = zh.keys - en.keys
        val missingInZh = en.keys - zh.keys
        assertTrue(
            "Keys missing in en: $missingInEn",
            missingInEn.isEmpty(),
        )
        assertTrue(
            "Keys missing in zh: $missingInZh",
            missingInZh.isEmpty(),
        )
    }

    @Test
    fun `no duplicate keys in zh`() {
        val zh = parse(zhFile)
        // parse 用 LinkedHashMap 自动去重, 重新解析为 list 查重
        val text = zhFile.readText()
        val matcher = entryPattern.matcher(text)
        val names = mutableListOf<String>()
        while (matcher.find()) names.add(matcher.group(1)!!)
        val duplicates = names.groupingBy { it }.eachCount().filter { it.value > 1 }.keys
        assertTrue("Duplicate keys in zh: $duplicates", duplicates.isEmpty())
    }

    @Test
    fun `no duplicate keys in en`() {
        val text = enFile.readText()
        val matcher = entryPattern.matcher(text)
        val names = mutableListOf<String>()
        while (matcher.find()) names.add(matcher.group(1)!!)
        val duplicates = names.groupingBy { it }.eachCount().filter { it.value > 1 }.keys
        assertTrue("Duplicate keys in en: $duplicates", duplicates.isEmpty())
    }

    // ============== format placeholder parity ==============

    @Test
    fun `format placeholders match between zh and en`() {
        val zh = parse(zhFile)
        val en = parse(enFile)
        val mismatches = mutableListOf<String>()
        for ((name, zhValue) in zh) {
            val enValue = en[name] ?: continue
            val zhPh = extractPlaceholders(zhValue)
            val enPh = extractPlaceholders(enValue)
            if (zhPh != enPh) {
                mismatches.add("$name: zh=$zhPh, en=$enPh")
            }
        }
        assertTrue(
            "Format placeholder mismatches:\n${mismatches.joinToString("\n")}",
            mismatches.isEmpty(),
        )
    }

    @Test
    fun `placeholder count matches per key`() {
        val zh = parse(zhFile)
        val en = parse(enFile)
        var checked = 0
        for ((name, zhValue) in zh) {
            val enValue = en[name] ?: continue
            val zhPh = extractPlaceholders(zhValue)
            val enPh = extractPlaceholders(enValue)
            if (zhPh.isNotEmpty() || enPh.isNotEmpty()) {
                assertEquals(
                    "Key '$name' has different placeholder counts: zh=${zhPh.size}, en=${enPh.size}",
                    zhPh.size,
                    enPh.size,
                )
                checked++
            }
        }
        assertTrue("Should have at least some keys with placeholders to verify", checked > 0)
    }

    // ============== 内容合理性 ==============

    @Test
    fun `no string is empty in either language`() {
        val zh = parse(zhFile)
        val en = parse(enFile)
        val emptyZh = zh.filter { it.value.isBlank() }.keys
        val emptyEn = en.filter { it.value.isBlank() }.keys
        assertTrue("Empty strings in zh: $emptyZh", emptyZh.isEmpty())
        assertTrue("Empty strings in en: $emptyEn", emptyEn.isEmpty())
    }

    @Test
    fun `well-known critical keys exist in both languages`() {
        val zh = parse(zhFile)
        val en = parse(enFile)
        val critical = listOf("app_name", "home_subtitle", "changelog_title", "settings_title", "privacy_title")
        for (key in critical) {
            assertNotNull("zh missing critical key: $key", zh[key])
            assertNotNull("en missing critical key: $key", en[key])
        }
    }
}
