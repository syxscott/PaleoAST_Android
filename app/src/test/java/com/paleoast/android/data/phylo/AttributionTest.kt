package com.paleoast.android.data.phylo

import com.paleoast.android.data.phylo.models.Attribution
import com.paleoast.android.data.phylo.models.SilhouetteImage
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Attribution + LicenseCatalog 单元测试 (v1.6.0+)
 *
 * 覆盖:
 *  - formatAttribution() 各种组合 (有/无作者, 有/无 license)
 *  - shortLicense 短名归一化
 *  - fromImage() 派生
 *  - JSON 序列化 roundtrip
 *  - LicenseCatalog.normalize() 各种 license 字符串变体
 *  - LicenseCatalog.DEFAULT_ALLOWED 内容
 */
class AttributionTest {

    @Test
    fun `format with author and license`() {
        val attr = Attribution(
            authorName = "Jane Doe",
            license = "CC BY 3.0",
            silhouetteUuid = "abc-123",
        )
        val text = attr.formatAttribution("Ammonitida")
        assertTrue("text contains taxon: $text", text.contains("Ammonitida"))
        assertTrue("text contains author: $text", text.contains("Jane Doe"))
        assertTrue("text contains license: $text", text.contains("CC BY 3.0"))
        assertTrue("text contains PhyloPic: $text", text.contains("PhyloPic"))
    }

    @Test
    fun `format without author (public domain)`() {
        val attr = Attribution(license = "CC0 1.0", silhouetteUuid = "abc-123")
        val text = attr.formatAttribution("Trilobita")
        assertTrue(text.contains("Trilobita"))
        assertTrue(text.contains("CC0 1.0"))
        assertTrue(text.contains("PhyloPic"))
        assertTrue("no 'by ' prefix for anonymous: $text", !text.contains("by "))
    }

    @Test
    fun `format with no author and no license (degraded)`() {
        val attr = Attribution(silhouetteUuid = "abc-123")
        val text = attr.formatAttribution()
        assertEquals("Silhouette via PhyloPic", text)
    }

    @Test
    fun `format with blank author treated as anonymous`() {
        val attr = Attribution(authorName = "  ", license = "Public Domain", silhouetteUuid = "abc")
        val text = attr.formatAttribution("Dinosauria")
        assertTrue(text.contains("Public Domain"))
        assertTrue(!text.contains("by  "))
    }

    @Test
    fun `shortLicense CC0`() {
        val attr = Attribution(license = "CC0 1.0", silhouetteUuid = "abc")
        assertEquals("CC0", attr.shortLicense)
    }

    @Test
    fun `shortLicense Public Domain`() {
        val attr = Attribution(license = "Public Domain", silhouetteUuid = "abc")
        assertEquals("Public Domain", attr.shortLicense)
    }

    @Test
    fun `shortLicense CC BY 3`() {
        val attr = Attribution(license = "CC BY 3.0", silhouetteUuid = "abc")
        assertEquals("CC BY 3.0", attr.shortLicense)
    }

    @Test
    fun `shortLicense CC BY-SA 4`() {
        val attr = Attribution(license = "CC BY-SA 4.0", silhouetteUuid = "abc")
        assertEquals("CC BY-SA 4.0", attr.shortLicense)
    }

    @Test
    fun `shortLicense unknown returns raw`() {
        val attr = Attribution(license = "MPL 2.0", silhouetteUuid = "abc")
        assertEquals("MPL 2.0", attr.shortLicense)
    }

    @Test
    fun `shortLicense null returns Unknown`() {
        val attr = Attribution(silhouetteUuid = "abc")
        assertEquals("Unknown", attr.shortLicense)
    }

    @Test
    fun `fromImage constructs attribution`() {
        val image = SilhouetteImage(
            uuid = "img-uuid",
            contributor = "Scott Hartman",
            license = "CC BY 3.0",
            licenseUrl = "https://example.com/license",
            contributorUrl = "https://example.com/scott",
            phylopicUrl = "https://phylopic.org/image/img-uuid",
        )
        val attr = Attribution.fromImage(image)
        assertEquals("Scott Hartman", attr.authorName)
        assertEquals("CC BY 3.0", attr.license)
        assertEquals("https://example.com/license", attr.licenseUrl)
        assertEquals("https://example.com/scott", attr.contributorUrl)
        assertEquals("https://phylopic.org/image/img-uuid", attr.phylopicUrl)
        assertEquals("img-uuid", attr.silhouetteUuid)
        assertTrue("cachedAt populated", attr.cachedAt > 0L)
    }

    @Test
    fun `attribution json roundtrip`() {
        val original = Attribution(
            authorName = "T. Michael Keesey",
            license = "CC BY 3.0",
            licenseUrl = "https://creativecommons.org/licenses/by/3.0/",
            contributorUrl = "https://phylopic.org/contributor/tmk",
            phylopicUrl = "https://phylopic.org/image/uuid-1",
            silhouetteUuid = "uuid-1",
            cachedAt = 1700000000000L,
        )
        val json = Json.encodeToString(original)
        val restored = Json.decodeFromString<Attribution>(json)
        assertEquals(original, restored)
    }

    // ============ LicenseCatalog ============

    @Test
    fun `license catalog contains all 6 known licenses`() {
        assertEquals(6, LicenseCatalog.ALL.size)
        assertTrue(LicenseCatalog.ALL.contains(LicenseCatalog.CC_BY_3))
        assertTrue(LicenseCatalog.ALL.contains(LicenseCatalog.CC_BY_SA_3))
        assertTrue(LicenseCatalog.ALL.contains(LicenseCatalog.CC_BY_4))
        assertTrue(LicenseCatalog.ALL.contains(LicenseCatalog.CC_BY_SA_4))
        assertTrue(LicenseCatalog.ALL.contains(LicenseCatalog.CC0_1))
        assertTrue(LicenseCatalog.ALL.contains(LicenseCatalog.PUBLIC_DOMAIN))
    }

    @Test
    fun `default allowed is the full set`() {
        assertEquals(LicenseCatalog.ALL.toSet(), LicenseCatalog.DEFAULT_ALLOWED)
    }

    @Test
    fun `normalize CC BY 3 variants`() {
        assertEquals(LicenseCatalog.CC_BY_3, LicenseCatalog.normalize("CC BY 3.0"))
        assertEquals(LicenseCatalog.CC_BY_3, LicenseCatalog.normalize("cc by 3.0"))
        assertEquals(LicenseCatalog.CC_BY_3, LicenseCatalog.normalize("CC-BY 3"))
        assertEquals(LicenseCatalog.CC_BY_3, LicenseCatalog.normalize("Creative Commons Attribution 3.0"))
    }

    @Test
    fun `normalize CC BY-SA variants`() {
        assertEquals(LicenseCatalog.CC_BY_SA_3, LicenseCatalog.normalize("CC BY-SA 3.0"))
        assertEquals(LicenseCatalog.CC_BY_SA_4, LicenseCatalog.normalize("CC BY-SA 4.0"))
    }

    @Test
    fun `normalize CC0 and public domain`() {
        assertEquals(LicenseCatalog.CC0_1, LicenseCatalog.normalize("CC0"))
        assertEquals(LicenseCatalog.CC0_1, LicenseCatalog.normalize("CC0 1.0"))
        assertEquals(LicenseCatalog.CC0_1, LicenseCatalog.normalize("Creative Commons Public Domain Dedication"))
        assertEquals(LicenseCatalog.PUBLIC_DOMAIN, LicenseCatalog.normalize("Public Domain"))
    }

    @Test
    fun `normalize null or blank returns null`() {
        assertEquals(null, LicenseCatalog.normalize(null))
        assertEquals(null, LicenseCatalog.normalize(""))
        assertEquals(null, LicenseCatalog.normalize("   "))
    }

    @Test
    fun `normalize unknown returns trimmed raw`() {
        assertEquals("MIT", LicenseCatalog.normalize("MIT"))
        assertEquals("BSD-3-Clause", LicenseCatalog.normalize("  BSD-3-Clause  "))
    }

    // ============ SilhouetteImage.isAllowed ============

    @Test
    fun `silhouette allowed in whitelist`() {
        val image = SilhouetteImage(uuid = "x", license = "CC BY 3.0")
        assertTrue(image.isAllowed(setOf("CC BY 3.0")))
        assertTrue(image.isAllowed(setOf("CC BY 3.0", "CC0 1.0")))
    }

    @Test
    fun `silhouette blocked if license missing`() {
        val image = SilhouetteImage(uuid = "x", license = null)
        assertTrue(!image.isAllowed(setOf("CC BY 3.0")))
    }

    @Test
    fun `silhouette hasAttribution needs both author and license`() {
        val full = SilhouetteImage(uuid = "x", contributor = "Jane", license = "CC BY 3.0")
        assertTrue(full.hasAttribution)
        val noContributor = SilhouetteImage(uuid = "x", license = "CC BY 3.0")
        assertTrue(!noContributor.hasAttribution)
        val noLicense = SilhouetteImage(uuid = "x", contributor = "Jane")
        assertTrue(!noLicense.hasAttribution)
    }

    @Test
    fun `silhouette json roundtrip`() {
        val original = SilhouetteImage(
            uuid = "img-1",
            svgUrl = "https://api.phylopic.org/images/img-1/thumbnail",
            contributor = "Jane",
            license = "CC BY 3.0",
            licenseUrl = "https://creativecommons.org/licenses/by/3.0/",
            contributorUrl = "https://phylopic.org/contributor/jane",
            phylopicUrl = "https://phylopic.org/image/img-1",
        )
        val json = Json.encodeToString(original)
        val restored = Json.decodeFromString<SilhouetteImage>(json)
        assertEquals(original, restored)
    }

    @Test
    fun `attribution cachedAt defaults to recent`() {
        val before = System.currentTimeMillis()
        val attr = Attribution(silhouetteUuid = "x")
        val after = System.currentTimeMillis()
        assertNotNull(attr)
        assertTrue("cachedAt in range", attr.cachedAt in before..after)
    }
}
