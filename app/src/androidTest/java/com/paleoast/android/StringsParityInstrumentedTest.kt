package com.paleoast.android

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * StringsParityInstrumentedTest — 在真机上验证 strings.xml 实际加载结果
 *
 * 与单元测试的 StringsParityTest 不同:
 *  - 本测试运行在设备上, 走 Android 资源系统, 验证 AAPT 编译后的 resource ID
 *  - 验证 locale 切换后能正确加载 values-en
 *  - 验证关键 i18n key 在 zh / en 都有非空文本
 *
 * 覆盖:
 *  1. 中文 (默认) 资源能加载 app_name, tab_anosim, plot_show_labels 等关键 key
 *  2. 英文 (values-en) 同上 key 都有非空文本
 *  3. en 翻译 ≠ zh 文本 (确保不是简单复制粘贴)
 *  4. zh 文本 ≠ 资源 key (确保不是漏翻译 fallback 到 key)
 */
@RunWith(AndroidJUnit4::class)
class StringsParityInstrumentedTest {

    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val res get() = app.resources

    @Test
    fun app_name_zh_not_empty() {
        val s = res.getString(R.string.app_name)
        assertTrue("app_name 中文非空, got: '$s'", s.isNotBlank())
    }

    @Test
    fun key_titles_zh_not_empty() {
        val keys = listOf(
            R.string.nav_home, R.string.nav_data, R.string.nav_statistics,
            R.string.nav_phylogeny, R.string.nav_macroevo, R.string.nav_diversity,
            R.string.nav_morpho, R.string.adv_title,
        )
        keys.forEach { id ->
            val s = res.getString(id)
            assertTrue("key id=$id 中文非空, got: '$s'", s.isNotBlank())
        }
    }

    @Test
    fun key_advanced_tabs_zh_not_empty() {
        val keys = listOf(
            R.string.tab_anosim, R.string.tab_permanova, R.string.tab_cca,
            R.string.tab_lda, R.string.tab_univariate, R.string.tab_beta,
            R.string.tab_coniss, R.string.tab_cohort, R.string.tab_allometry,
            R.string.tab_efa, R.string.tab_eigenshape, R.string.tab_relwarps,
            R.string.tab_ancestral, R.string.tab_phyloanova, R.string.tab_she,
            R.string.tab_abundance, R.string.tab_simper, R.string.tab_spectral,
            R.string.tab_ripley, R.string.tab_rose, R.string.tab_impute,
            R.string.tab_transform, R.string.tab_subset, R.string.tab_missing,
        )
        assertEquals("26 个 Advanced Tab key 都必须存在", 26, keys.size)
        keys.forEach { id ->
            val s = res.getString(id)
            assertTrue("Advanced tab id=$id 中文非空, got: '$s'", s.isNotBlank())
        }
    }

    @Test
    fun config_en_loads_english_resources() {
        val config = android.content.res.Configuration(res.configuration)
        val enConfig = android.content.res.Configuration(config).apply {
            setLocale(java.util.Locale.ENGLISH)
        }
        val ctx = app.createConfigurationContext(enConfig)
        val enRes = ctx.resources
        // 英文 app_name
        val enAppName = enRes.getString(R.string.app_name)
        assertTrue("英文 app_name 非空, got: '$enAppName'", enAppName.isNotBlank())
    }

    @Test
    fun en_translations_not_identical_to_zh() {
        val config = android.content.res.Configuration(res.configuration)
        val enCtx = app.createConfigurationContext(
            android.content.res.Configuration(config).apply {
                setLocale(java.util.Locale.ENGLISH)
            }
        )
        val enRes = enCtx.resources
        // 选 5 个有意义的 key, 对比 zh vs en
        val sample = listOf(
            R.string.nav_home,
            R.string.adv_title,
            R.string.tab_anosim,
            R.string.plot_show_labels,
            R.string.action_export_csv,
        )
        sample.forEach { id ->
            val zh = res.getString(id)
            val en = enRes.getString(id)
            assertTrue("zh vs en 翻译不能完全相同 (id=$id): '$zh' vs '$en'",
                zh != en)
        }
    }

    @Test
    fun zh_text_not_same_as_resource_key() {
        // 防止 i18n 漏翻译: getString() 应返回真实中文, 而不是 key 名本身
        val keys = listOf(
            R.string.app_name,
            R.string.tab_anosim,
            R.string.action_export_csv,
        )
        keys.forEach { id ->
            val s = res.getString(id)
            // 资源 key 是 aaa_bbb_ccc 形式, 中文永远不应该长这样
            assertTrue("zh 文本不应该是 key (id=$id), got: '$s'",
                !Regex("^[a-z_]+$").matches(s))
        }
    }

    @Test
    fun plot_toggle_labels_have_both() {
        val show = res.getString(R.string.plot_show_labels)
        val hide = res.getString(R.string.plot_hide_labels)
        assertTrue("plot_show_labels 非空", show.isNotBlank())
        assertTrue("plot_hide_labels 非空", hide.isNotBlank())
        assertTrue("plot_show/hide_labels 应不同", show != hide)
    }
}
