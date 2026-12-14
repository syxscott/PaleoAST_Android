package com.paleoast.android.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.SsidChart
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.annotation.StringRes
import com.paleoast.android.R
import com.paleoast.android.data.AnalysisRepository
import com.paleoast.android.data.AppRepository
import com.paleoast.android.data.AnalysisResult
import com.paleoast.android.data.DemoData
import com.paleoast.android.ui.components.AnalysisTab
import com.paleoast.android.ui.components.Chip2
import com.paleoast.android.ui.components.ParamRow
import com.paleoast.android.ui.components.ScreenHeader
import com.paleoast.android.ui.theme.Amber500
import com.paleoast.android.ui.theme.InfoBlue
import com.paleoast.android.ui.theme.SuccessGreen
import com.paleoast.android.ui.theme.Teal500
import com.paleoast.android.ui.theme.Teal700

/**
 * 高级分析 — 24 个进阶分析工具的集合 (与 desktop PaleoAST 一一对齐)
 *
 * v0.5.0 重构:
 *  - 用通用 AnalysisTab 模板, 24 个 Tab 共享同一套状态机 (loading/error/empty/result)
 *  - 用 AnimatedContent 给 Tab 切换加渐变动画
 *  - 配合 DemoData 工具类消除内联随机数据生成
 *  - 总行数从 1659 → ~500
 *
 * v0.5.1 国际化:
 *  - 24 Tab 的 title/subtitle/runLabel/emptyDescription/loadingMessage 全部走 strings.xml
 *  - 默认 "未加载数据"/"请先到「数据」标签页加载或导入数据" 走 strings.xml
 *
 * v0.8.0 真实数据流 (去 demo 残留):
 *  - 全部 26 Tab 改为使用用户实际加载的数据 (AppRepository.data)
 *  - SHE/Impute/Transform/Subset/MissingSummary/Abundance/Spectral/RipleyK/RoseDiagram
 *    9 个 Tab: 直接使用 d.data
 *  - EFA: 取前 2 列作为 2D 轮廓
 *  - Eigenshape: 把每行视为 EFA 系数向量
 *  - RelWarps: 把每行 reshape 为 (n_landmarks × n_dims) 配置
 *  - Allometry: 把每行 reshape 为 (n_landmarks × n_dims) landmark 配置
 *  - Ancestral/PhyloAnova: 加 Newick + 特征 + 分组文本输入框
 *  - Anosim/PERMANOVA/LDA/Univariate/SIMPER/BetaDiv/Coniss/CCA 8 个本来就用真数据
 */
@Composable
fun AdvancedAnalysisScreen(contentPadding: PaddingValues = PaddingValues(0.dp)) {
    var tab by remember { mutableStateOf(0) }
    val tabs = remember { ADV_TABS }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionRight -> {
                        tab = (tab + 1) % tabs.size
                        true
                    }
                    Key.DirectionLeft -> {
                        tab = if (tab == 0) tabs.size - 1 else tab - 1
                        true
                    }
                    else -> false
                }
            },
    ) {
        ScreenHeader(
            icon = Icons.Filled.Analytics,
            iconTint = Teal700,
            title = stringResource(R.string.adv_title),
            subtitle = stringResource(R.string.adv_subtitle),
        )
        ScrollableTabRow(
            selectedTabIndex = tab,
            edgePadding = 12.dp,
        ) {
            tabs.forEachIndexed { i, t ->
                Tab(
                    selected = tab == i,
                    onClick = { tab = i },
                    text = {
                        Text(
                            "${t.name} · ${stringResource(t.subtitleRes)}",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }
        Text(
            text = stringResource(R.string.adv_kbd_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
        )
        Box(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "AdvancedTab",
            ) { i ->
                when (i) {
                    0  -> AnosimTab()
                    1  -> PermanovaTab()
                    2  -> CcaTab()
                    3  -> LdaTab()
                    4  -> UnivariateTab()
                    5  -> BetaDivTab()
                    6  -> ConissTab()
                    7  -> CohortTab()
                    8  -> AllometryTab()
                    9  -> EfaTab()
                    10 -> EigenshapeTab()
                    11 -> RelWarpsTab()
                    12 -> AncestralTab()
                    13 -> PhyloAnovaTab()
                    14 -> SheTab()
                    15 -> AbundanceTab()
                    16 -> SimperTab()
                    17 -> SpectralTab()
                    18 -> RipleyKTab()
                    19 -> RoseDiagramTab()
                    20 -> ImputeTab()
                    21 -> TransformTab()
                    22 -> SubsetTab()
                    23 -> MissingSummaryTab()
                    24 -> DtwTab()
                    25 -> PaleoenvTab()
                }
            }
        }
    }
}

private data class AdvTab(
    val name: String,
    val icon: ImageVector,
    val tint: Color,
    @StringRes val subtitleRes: Int,
)

private val ADV_TABS = listOf(
    AdvTab("ANOSIM",    Icons.Filled.Analytics,  Teal500,     com.paleoast.android.R.string.adv_tab_anosim_subtitle),
    AdvTab("PERMANOVA", Icons.Filled.Analytics,  Teal700,     com.paleoast.android.R.string.adv_tab_permanova_subtitle),
    AdvTab("CCA",       Icons.Filled.Science,    SuccessGreen,com.paleoast.android.R.string.adv_tab_cca_subtitle),
    AdvTab("LDA",       Icons.Filled.Science,    SuccessGreen,com.paleoast.android.R.string.adv_tab_lda_subtitle),
    AdvTab("Univariate",Icons.Filled.Storage,    Teal500,     com.paleoast.android.R.string.adv_tab_univariate_subtitle),
    AdvTab("Beta",      Icons.Filled.Hub,        InfoBlue,    com.paleoast.android.R.string.adv_tab_beta_subtitle),
    AdvTab("CONISS",    Icons.Filled.Timeline,   Amber500,    com.paleoast.android.R.string.adv_tab_coniss_subtitle),
    AdvTab("Cohort",    Icons.Filled.Timeline,   Amber500,    com.paleoast.android.R.string.adv_tab_cohort_subtitle),
    AdvTab("Allometry", Icons.Filled.Biotech,    Teal500,     com.paleoast.android.R.string.adv_tab_allometry_subtitle),
    AdvTab("EFA",       Icons.Filled.Biotech,    Teal700,     com.paleoast.android.R.string.adv_tab_efa_subtitle),
    AdvTab("Eigenshape",Icons.Filled.Biotech,    Teal700,     com.paleoast.android.R.string.adv_tab_eigenshape_subtitle),
    AdvTab("RelWarps",  Icons.Filled.Biotech,    Teal700,     com.paleoast.android.R.string.adv_tab_relwarps_subtitle),
    AdvTab("Ancestral", Icons.Filled.SsidChart,  InfoBlue,    com.paleoast.android.R.string.adv_tab_ancestral_subtitle),
    AdvTab("PhyloANOVA",Icons.Filled.SsidChart,  InfoBlue,    com.paleoast.android.R.string.adv_tab_phyloanova_subtitle),
    AdvTab("SHE",       Icons.Filled.Eco,        SuccessGreen,com.paleoast.android.R.string.adv_tab_she_subtitle),
    AdvTab("Abundance", Icons.Filled.Eco,        SuccessGreen,com.paleoast.android.R.string.adv_tab_abundance_subtitle),
    AdvTab("SIMPER",    Icons.Filled.Analytics,  Teal500,     com.paleoast.android.R.string.adv_tab_simper_subtitle),
    AdvTab("Spectral",  Icons.Filled.Timeline,   Amber500,    com.paleoast.android.R.string.adv_tab_spectral_subtitle),
    AdvTab("Ripley K",  Icons.Filled.Hub,        InfoBlue,    com.paleoast.android.R.string.adv_tab_ripley_subtitle),
    AdvTab("Rose",      Icons.Filled.Layers,     Amber500,    com.paleoast.android.R.string.adv_tab_rose_subtitle),
    AdvTab("Impute",    Icons.Filled.Storage,    Teal500,     com.paleoast.android.R.string.adv_tab_impute_subtitle),
    AdvTab("Transform", Icons.Filled.Storage,    Teal500,     com.paleoast.android.R.string.adv_tab_transform_subtitle),
    AdvTab("Subset",    Icons.Filled.Storage,    Teal500,     com.paleoast.android.R.string.adv_tab_subset_subtitle),
    AdvTab("Missing",   Icons.Filled.Storage,    Teal500,     com.paleoast.android.R.string.adv_tab_missing_subtitle),
    AdvTab("DTW",       Icons.Filled.Timeline,   Amber500,    com.paleoast.android.R.string.adv_tab_dtw_subtitle),
    AdvTab("Paleoenv",  Icons.Filled.Eco,        SuccessGreen,com.paleoast.android.R.string.adv_tab_paleoenv_subtitle),
)

// =============================================================================
// 26 个 Tab — 每个都是 AnalysisTab(...) 一行配置
// v0.8.0: 全部使用用户实际加载的数据 (AppRepository.data)
// =============================================================================

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun AnosimTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    var metric by remember { mutableStateOf("bray_curtis") }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Analytics,
        title = stringResource(R.string.tab_anosim),
        subtitle = stringResource(R.string.tab_anosim_subtitle_format, nRows),
        runLabel = stringResource(R.string.tab_anosim_run),
        emptyDescription = stringResource(R.string.tab_anosim_empty_format, nRows),
        isReady = data != null,
        parameters = {
            ParamRow(stringResource(R.string.adv_param_distance)) {
                Chip2("bray_curtis", metric == "bray_curtis") { metric = "bray_curtis" }
                Chip2("euclidean",   metric == "euclidean")   { metric = "euclidean" }
                Chip2("jaccard",     metric == "jaccard")     { metric = "jaccard" }
            }
        },
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            repo.anosimRun(d.data, DemoData.inferBinaryGroups(d.rowLabels, d.nRows), metric, 99)
        },
    )
}

@Composable
private fun PermanovaTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    var metric by remember { mutableStateOf("bray_curtis") }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Analytics,
        title = stringResource(R.string.tab_permanova),
        subtitle = stringResource(R.string.tab_permanova_subtitle_format, nRows),
        runLabel = stringResource(R.string.tab_permanova_run),
        emptyDescription = stringResource(R.string.tab_permanova_empty),
        isReady = data != null,
        parameters = {
            ParamRow(stringResource(R.string.adv_param_distance)) {
                Chip2("bray_curtis", metric == "bray_curtis") { metric = "bray_curtis" }
                Chip2("euclidean",   metric == "euclidean")   { metric = "euclidean" }
                Chip2("jaccard",     metric == "jaccard")     { metric = "jaccard" }
            }
        },
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            repo.permanovaRun(d.data, DemoData.inferBinaryGroups(d.rowLabels, d.nRows), metric, 99)
        },
    )
}

@Composable
private fun CcaTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    var nEnv by remember { mutableStateOf(2) }
    var envText by remember { mutableStateOf("") }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Science,
        title = stringResource(R.string.tab_cca),
        subtitle = stringResource(R.string.tab_cca_subtitle_format, nRows),
        runLabel = stringResource(R.string.tab_cca_run),
        emptyDescription = stringResource(R.string.tab_cca_empty),
        isReady = data != null,
        parameters = {
            ParamRow(stringResource(R.string.adv_param_n_env)) {
                listOf(2, 3).forEach { n -> Chip2("$n", nEnv == n) { nEnv = n } }
            }
            ParamRow(stringResource(R.string.adv_param_env_hint)) {
                OutlinedTextField(
                    value = envText,
                    onValueChange = { envText = it },
                    label = { Text(stringResource(R.string.adv_param_env_label)) },
                    placeholder = { Text(stringResource(R.string.adv_param_env_placeholder)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
            }
        },
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            // 解析用户输入的环境变量, 失败则回退到用前 nEnv 列真数据
            val parsed = parseMatrixText(envText, d.nRows, nEnv)
            val env = parsed ?: run {
                // P0 fix: 数据不足 nEnv 列时拒绝运行, 不静默用 Math.random() 填充
                // Math.random() 会产生伪随机环境变量, 使 CCA 结果完全失去生态学意义
                val rowsWithEnoughCols = d.data.take(d.nRows).filter { it.size >= nEnv }
                if (rowsWithEnoughCols.size < d.nRows) {
                    return@AnalysisTab AnalysisResult.Failure(
                        ctx.getString(R.string.error_cca_insufficient_env, d.nCols, nEnv),
                        "CCAInsufficientEnvData",
                    )
                }
                d.data.take(d.nRows).map { row -> row.take(nEnv).map { it as Double } }
            }
            repo.ccaRun(d.data, env, 2)
        },
    )
}

@Composable
private fun LdaTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Science,
        title = stringResource(R.string.tab_lda),
        subtitle = stringResource(R.string.tab_lda_subtitle_format, nRows),
        runLabel = stringResource(R.string.tab_lda_run),
        emptyDescription = stringResource(R.string.tab_lda_empty),
        isReady = data != null,
        loadingMessage = stringResource(R.string.tab_lda_loading),
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            repo.ldaRun(d.data, DemoData.inferBinaryGroups(d.rowLabels, d.nRows), 1)
        },
    )
}

@Composable
private fun UnivariateTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    var sub by remember { mutableStateOf(0) }
    val subs = listOf(
        stringResource(R.string.uni_sub_describe),
        stringResource(R.string.uni_sub_ttest),
        stringResource(R.string.uni_sub_anova),
        stringResource(R.string.uni_sub_kruskal),
        stringResource(R.string.uni_sub_normality),
    )
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Storage,
        title = stringResource(R.string.tab_univariate) + " — " + subs.getOrElse(sub) { subs[0] },
        subtitle = stringResource(R.string.tab_univariate_sub_format, nRows, subs.getOrElse(sub) { subs[0] }),
        runLabel = stringResource(R.string.tab_univariate_run_format, subs.getOrElse(sub) { subs[0] }),
        emptyDescription = stringResource(R.string.tab_univariate_empty),
        isReady = data != null,
        parameters = {
            ParamRow(stringResource(R.string.adv_param_subanalysis)) {
                subs.forEachIndexed { i, name -> Chip2(name, sub == i) { sub = i } }
            }
        },
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            when (sub) {
                0    -> repo.univariateSummary(d.data)
                1    -> repo.univariateTTest(d.data, DemoData.inferBinaryGroups(d.rowLabels, d.nRows))
                2    -> repo.univariateAnova(d.data, DemoData.inferThreeGroups(d.rowLabels, d.nRows))
                3    -> repo.univariateKruskal(d.data, DemoData.inferThreeGroups(d.rowLabels, d.nRows))
                else -> repo.univariateNormality(d.data)
            }
        },
    )
}

@Composable
private fun BetaDivTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    var method by remember { mutableStateOf("jaccard") }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Hub,
        title = stringResource(R.string.tab_beta),
        subtitle = stringResource(R.string.tab_beta_subtitle_format, nRows),
        runLabel = stringResource(R.string.tab_beta_run),
        emptyDescription = stringResource(R.string.tab_beta_empty),
        isReady = data != null,
        loadingMessage = stringResource(R.string.tab_beta_loading),
        parameters = {
            ParamRow(stringResource(R.string.adv_param_method)) {
                Chip2("jaccard",  method == "jaccard")  { method = "jaccard" }
                Chip2("sorensen", method == "sorensen") { method = "sorensen" }
            }
        },
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            repo.betaDiversity(d.data, method)
        },
    )
}

@Composable
private fun ConissTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    var nZones by remember { mutableStateOf(3) }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Timeline,
        title = stringResource(R.string.tab_coniss),
        subtitle = stringResource(R.string.tab_coniss_subtitle_format, nRows),
        runLabel = stringResource(R.string.tab_coniss_run),
        emptyDescription = stringResource(R.string.tab_coniss_empty),
        isReady = data != null,
        loadingMessage = stringResource(R.string.tab_coniss_loading),
        resultTitle = stringResource(R.string.tab_coniss_result_format, nZones),
        parameters = {
            ParamRow(stringResource(R.string.adv_param_n_zones)) {
                listOf(2, 3, 4, 5).forEach { n -> Chip2("$n", nZones == n) { nZones = n } }
            }
        },
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            repo.conissRun(d.data, nZones)
        },
    )
}

@Composable
private fun CohortTab() {
    var recordsText by remember { mutableStateOf("(10,5),(8,3),(12,6),(7,1),(15,9)") }
    var intervalsText by remember { mutableStateOf("(0,5),(5,10),(10,15)") }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Timeline,
        title = stringResource(R.string.tab_cohort),
        subtitle = stringResource(R.string.tab_cohort_subtitle),
        runLabel = stringResource(R.string.tab_cohort_run),
        emptyDescription = stringResource(R.string.tab_cohort_empty),
        parameters = {
            Text(
                stringResource(R.string.adv_records_format, recordsText),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(vertical = 2.dp),
            )
            Text(
                recordsText,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.adv_intervals_format, intervalsText),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(vertical = 2.dp),
            )
            Text(
                intervalsText,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        onRun = {
            try {
                val records = DemoData.parseTupleList(recordsText)
                val intervals = DemoData.parseTupleList(intervalsText)
                repo.cohortSurvivorship(records, intervals)
            } catch (e: Exception) {
                AnalysisResult.Failure(
                    e.message ?: e.javaClass.simpleName,
                    e.javaClass.simpleName,
                )
            }
        },
    )
}

@Composable
private fun AllometryTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val nCols = data?.nCols ?: 0
    var nDims by remember { mutableStateOf(2) }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Biotech,
        title = stringResource(R.string.tab_allometry),
        subtitle = stringResource(R.string.tab_allometry_subtitle_user, nRows, nCols, nDims),
        runLabel = stringResource(R.string.tab_allometry_run),
        emptyDescription = stringResource(R.string.tab_allometry_empty),
        loadingMessage = stringResource(R.string.tab_allometry_loading),
        isReady = data != null,
        parameters = {
            ParamRow(stringResource(R.string.adv_param_dim)) {
                listOf(2, 3).forEach { n -> Chip2("${n}D", nDims == n) { nDims = n } }
            }
        },
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            // 把每行 reshape 为 (n_cols / nDims, nDims) landmark 配置
            val lms = reshapeRowsToLandmarks(d.data, nDims)
            repo.allometryRun(lms, 2)
        },
    )
}

@Composable
private fun EfaTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val nCols = data?.nCols ?: 0
    var nHarmonics by remember { mutableStateOf(10) }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Biotech,
        title = stringResource(R.string.tab_efa),
        subtitle = stringResource(R.string.tab_efa_subtitle_user, nRows, nCols),
        runLabel = stringResource(R.string.tab_efa_run),
        emptyDescription = stringResource(R.string.tab_efa_empty),
        loadingMessage = stringResource(R.string.tab_efa_loading),
        isReady = data != null && (data?.nCols ?: 0) >= 2,
        parameters = {
            ParamRow(stringResource(R.string.adv_param_harmonics)) {
                listOf(5, 10, 15, 20).forEach { n -> Chip2("$n", nHarmonics == n) { nHarmonics = n } }
            }
        },
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            // 取前 2 列作为 2D 轮廓 (所有数据点连成轮廓)
            val contour = d.data.map { listOf(it[0], it[1]) }
            repo.efaRun(contour, nHarmonics)
        },
    )
}

@Composable
private fun EigenshapeTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val nCols = data?.nCols ?: 0
    val repo = remember { AnalysisRepository() }
    var nComponents by remember { mutableStateOf(2) }
    AnalysisTab(
        icon = Icons.Filled.Biotech,
        title = stringResource(R.string.tab_eigenshape),
        subtitle = stringResource(R.string.tab_eigenshape_subtitle_user, nRows, nCols),
        runLabel = stringResource(R.string.tab_eigenshape_run),
        emptyDescription = stringResource(R.string.tab_eigenshape_empty),
        loadingMessage = stringResource(R.string.tab_eigenshape_loading),
        isReady = data != null && (data?.nRows ?: 0) >= 3,
        parameters = {
            ParamRow(stringResource(R.string.adv_param_n_components)) {
                listOf(2, 3, 4).forEach { n -> Chip2("$n", nComponents == n) { nComponents = n } }
            }
        },
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            // 每行视为一个标本的 EFA 系数向量, 整个数据矩阵作为一个 EFA coefficient list
            repo.eigenshapeRun(listOf(d.data), nComponents)
        },
    )
}

@Composable
private fun RelWarpsTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val nCols = data?.nCols ?: 0
    var nDims by remember { mutableStateOf(2) }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Biotech,
        title = stringResource(R.string.tab_relwarps),
        subtitle = stringResource(R.string.tab_relwarps_subtitle_user, nRows, nCols),
        runLabel = stringResource(R.string.tab_relwarps_run),
        emptyDescription = stringResource(R.string.tab_relwarps_empty),
        loadingMessage = stringResource(R.string.tab_relwarps_loading),
        isReady = data != null && (data?.nCols ?: 0) >= 4,
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            // 每行 reshape 为 (n_cols/nDims, nDims) 的 landmark 配置
            val configs = d.data.map { row -> reshapeRowToLandmarks(row, nDims) }
            repo.relativeWarpsRun(configs, 2)
        },
    )
}

@Composable
private fun AncestralTab() {
    var model by remember { mutableStateOf("bm") }
    val newickDefault = stringResource(R.string.adv_newick_default)
    val traitsDefault = stringResource(R.string.adv_traits_default)
    var newickText by remember { mutableStateOf(newickDefault) }
    var traitsText by remember { mutableStateOf(traitsDefault) }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.SsidChart,
        title = stringResource(R.string.tab_ancestral),
        subtitle = stringResource(R.string.tab_ancestral_subtitle),
        runLabel = stringResource(R.string.tab_ancestral_run),
        emptyDescription = stringResource(R.string.tab_ancestral_empty),
        loadingMessage = stringResource(R.string.tab_ancestral_loading),
        resultTitle = "Ancestral States (${model.uppercase()})",
        parameters = {
            ParamRow(stringResource(R.string.adv_param_method_name)) {
                Chip2("BM", model == "bm") { model = "bm" }
                Chip2("OU", model == "ou") { model = "ou" }
            }
            ParamRow(stringResource(R.string.adv_param_newick)) {
                OutlinedTextField(
                    value = newickText,
                    onValueChange = { newickText = it },
                    label = { Text(stringResource(R.string.adv_param_newick_label)) },
                    placeholder = { Text(stringResource(R.string.adv_param_newick_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                )
            }
            ParamRow(stringResource(R.string.adv_param_traits)) {
                OutlinedTextField(
                    value = traitsText,
                    onValueChange = { traitsText = it },
                    label = { Text(stringResource(R.string.adv_param_traits_label)) },
                    placeholder = { Text(stringResource(R.string.adv_param_traits_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                )
            }
        },
        onRun = {
            val traits = parseTraitsText(traitsText)
            repo.ancestralStatesRun(newickText, traits, model)
        },
    )
}

@Composable
private fun PhyloAnovaTab() {
    val newickDefault = stringResource(R.string.adv_newick_default)
    val traitsDefault = stringResource(R.string.adv_traits_default)
    val groupsDefault = stringResource(R.string.adv_groups_default)
    var newickText by remember { mutableStateOf(newickDefault) }
    var traitsText by remember { mutableStateOf(traitsDefault) }
    var groupsText by remember { mutableStateOf(groupsDefault) }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.SsidChart,
        title = stringResource(R.string.tab_phyloanova),
        subtitle = stringResource(R.string.tab_phyloanova_subtitle),
        runLabel = stringResource(R.string.tab_phyloanova_run),
        emptyDescription = stringResource(R.string.tab_phyloanova_empty),
        loadingMessage = stringResource(R.string.tab_phyloanova_loading),
        resultTitle = stringResource(R.string.tab_phyloanova_result),
        parameters = {
            ParamRow(stringResource(R.string.adv_param_newick)) {
                OutlinedTextField(
                    value = newickText,
                    onValueChange = { newickText = it },
                    label = { Text(stringResource(R.string.adv_param_newick_label)) },
                    placeholder = { Text(stringResource(R.string.adv_param_newick_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                )
            }
            ParamRow(stringResource(R.string.adv_param_traits)) {
                OutlinedTextField(
                    value = traitsText,
                    onValueChange = { traitsText = it },
                    label = { Text(stringResource(R.string.adv_param_traits_label)) },
                    placeholder = { Text(stringResource(R.string.adv_param_traits_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                )
            }
            ParamRow(stringResource(R.string.adv_param_groups)) {
                OutlinedTextField(
                    value = groupsText,
                    onValueChange = { groupsText = it },
                    label = { Text(stringResource(R.string.adv_param_groups_label)) },
                    placeholder = { Text(stringResource(R.string.adv_param_groups_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                )
            }
        },
        onRun = {
            val traits = parseTraitsText(traitsText)
            val groups = parseGroupsText(groupsText)
            repo.phyloAnovaRun(newickText, traits, groups, 99)
        },
    )
}

@Composable
private fun SheTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Eco,
        title = stringResource(R.string.tab_she),
        subtitle = stringResource(R.string.tab_she_subtitle_format, nRows),
        runLabel = stringResource(R.string.tab_she_run),
        emptyDescription = stringResource(R.string.tab_she_empty),
        loadingMessage = stringResource(R.string.tab_she_loading),
        isReady = data != null,
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            // SHE 接受丰度矩阵 (n_samples × n_species)
            repo.sheRun(d.data)
        },
    )
}

@Composable
private fun AbundanceTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val nCols = data?.nCols ?: 0
    var colIdx by remember { mutableStateOf(0) }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Eco,
        title = stringResource(R.string.tab_abundance),
        subtitle = stringResource(R.string.tab_abundance_subtitle_user, nRows, nCols),
        runLabel = stringResource(R.string.tab_abundance_run),
        emptyDescription = stringResource(R.string.tab_abundance_empty),
        loadingMessage = stringResource(R.string.tab_abundance_loading),
        resultTitle = stringResource(R.string.tab_abundance_result),
        isReady = data != null && nCols > 0,
        parameters = {
            ParamRow(stringResource(R.string.adv_param_column)) {
                listOf(0, 1, 2, 3).forEach { c ->
                    if (c < nCols) Chip2("#$c", colIdx == c) { colIdx = c }
                }
            }
        },
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            // 取用户选定的列作为丰度向量
            val abundances = d.data.mapNotNull { row -> row.getOrNull(colIdx) }
            repo.abundanceModelsRun(abundances)
        },
    )
}

@Composable
private fun SimperTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    var metric by remember { mutableStateOf("bray_curtis") }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Analytics,
        title = stringResource(R.string.tab_simper),
        subtitle = stringResource(R.string.tab_simper_subtitle),
        runLabel = stringResource(R.string.tab_simper_run),
        emptyDescription = stringResource(R.string.tab_simper_empty),
        loadingMessage = stringResource(R.string.tab_simper_loading),
        isReady = data != null,
        parameters = {
            ParamRow(stringResource(R.string.adv_param_distance)) {
                Chip2("bray_curtis", metric == "bray_curtis") { metric = "bray_curtis" }
                Chip2("euclidean",   metric == "euclidean")   { metric = "euclidean" }
                Chip2("jaccard",     metric == "jaccard")     { metric = "jaccard" }
            }
        },
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            repo.simperRun(d.data, DemoData.inferBinaryGroups(d.rowLabels, d.nRows), null, metric)
        },
    )
}

@Composable
private fun SpectralTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val nCols = data?.nCols ?: 0
    var nFrequencies by remember { mutableStateOf(100) }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Timeline,
        title = stringResource(R.string.tab_spectral),
        subtitle = stringResource(R.string.tab_spectral_subtitle_user, nRows, nCols),
        runLabel = stringResource(R.string.tab_spectral_run),
        emptyDescription = stringResource(R.string.tab_spectral_empty),
        loadingMessage = stringResource(R.string.tab_spectral_loading),
        isReady = data != null && nCols >= 2,
        parameters = {
            ParamRow(stringResource(R.string.adv_param_n_freqs)) {
                listOf(50, 100, 200, 500).forEach { n -> Chip2("$n", nFrequencies == n) { nFrequencies = n } }
            }
        },
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            // 取前 2 列作为 (time, value)
            val times = d.data.map { it[0] }
            val values = d.data.map { it[1] }
            repo.spectralRun(times, values, nFrequencies = nFrequencies)
        },
    )
}

@Composable
private fun RipleyKTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val nCols = data?.nCols ?: 0
    var nRValues by remember { mutableStateOf(20) }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Hub,
        title = stringResource(R.string.tab_ripley),
        subtitle = stringResource(R.string.tab_ripley_subtitle_user, nRows, nCols),
        runLabel = stringResource(R.string.tab_ripley_run),
        emptyDescription = stringResource(R.string.tab_ripley_empty),
        loadingMessage = stringResource(R.string.tab_ripley_loading),
        isReady = data != null && nCols >= 2,
        parameters = {
            ParamRow(stringResource(R.string.adv_param_n_radii)) {
                listOf(10, 20, 30, 50).forEach { n -> Chip2("$n", nRValues == n) { nRValues = n } }
            }
        },
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            // 取前 2 列作为 (x, y) 坐标
            val coords = d.data.map { listOf(it[0], it[1]) }
            repo.ripleyKRun(coords, nRValues = nRValues)
        },
    )
}

@Composable
private fun RoseDiagramTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val nCols = data?.nCols ?: 0
    var colIdx by remember { mutableStateOf(0) }
    var nBins by remember { mutableStateOf(12) }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Layers,
        title = stringResource(R.string.tab_rose),
        subtitle = stringResource(R.string.tab_rose_subtitle_user, nRows, nCols),
        runLabel = stringResource(R.string.tab_rose_run),
        emptyDescription = stringResource(R.string.tab_rose_empty),
        loadingMessage = stringResource(R.string.tab_rose_loading),
        isReady = data != null && nCols > 0,
        parameters = {
            ParamRow(stringResource(R.string.adv_param_column)) {
                listOf(0, 1, 2, 3).forEach { c ->
                    if (c < nCols) Chip2("#$c", colIdx == c) { colIdx = c }
                }
            }
            ParamRow(stringResource(R.string.adv_param_n_bins)) {
                listOf(8, 12, 18, 24, 36).forEach { n -> Chip2("$n", nBins == n) { nBins = n } }
            }
        },
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            // 取用户选定的列作为角度向量
            val angles = d.data.mapNotNull { row -> row.getOrNull(colIdx) }
            repo.roseDiagramRun(angles, nBins)
        },
    )
}

@Composable
private fun ImputeTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    var method by remember { mutableStateOf("knn") }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Storage,
        title = stringResource(R.string.tab_impute),
        subtitle = stringResource(R.string.tab_impute_subtitle_format, nRows),
        runLabel = stringResource(R.string.tab_impute_run),
        emptyDescription = stringResource(R.string.tab_impute_empty),
        loadingMessage = stringResource(R.string.tab_impute_loading),
        isReady = data != null,
        parameters = {
            ParamRow(stringResource(R.string.adv_param_method)) {
                listOf("knn", "mean", "median", "remove_rows").forEach { m -> Chip2(m, method == m) { method = m } }
            }
        },
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            repo.imputeMissingRun(d.data, method, 5)
        },
    )
}

@Composable
private fun TransformTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    var method by remember { mutableStateOf("hellinger") }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Storage,
        title = stringResource(R.string.tab_transform),
        subtitle = stringResource(R.string.tab_transform_subtitle_format, nRows),
        runLabel = stringResource(R.string.tab_transform_run),
        emptyDescription = stringResource(R.string.tab_transform_empty),
        loadingMessage = stringResource(R.string.tab_transform_loading),
        isReady = data != null,
        parameters = {
            ParamRow(stringResource(R.string.adv_param_method)) {
                listOf("hellinger", "zscore", "log", "sqrt").forEach { m -> Chip2(m, method == m) { method = m } }
            }
        },
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            repo.transformRun(d.data, method)
        },
    )
}

@Composable
private fun SubsetTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val nCols = data?.nCols ?: 0
    var rowSel by remember { mutableStateOf("0,1,2,3") }
    var colSel by remember { mutableStateOf("0,1") }
    val repo = remember { AnalysisRepository() }
    val colLabel = stringResource(R.string.adv_param_col)
    val subsetRowsLabel = stringResource(R.string.adv_param_subset_rows)
    val subsetColsLabel = stringResource(R.string.adv_param_subset_cols)
    val subsetFormat = stringResource(R.string.adv_param_subset_format)
    val rows = rowSel.split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 0 until nRows }
    val cols = colSel.split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 0 until nCols }
    AnalysisTab(
        icon = Icons.Filled.Storage,
        title = stringResource(R.string.tab_subset),
        subtitle = stringResource(R.string.tab_subset_subtitle),
        runLabel = stringResource(R.string.tab_subset_run),
        emptyDescription = stringResource(R.string.tab_subset_empty),
        loadingMessage = stringResource(R.string.tab_subset_loading),
        isReady = data != null,
        parameters = {
            ParamRow(subsetRowsLabel) {
                OutlinedTextField(
                    value = rowSel,
                    onValueChange = { rowSel = it },
                    label = { Text("$subsetRowsLabel (${subsetFormat.format(rows.size, nRows)})") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
            }
            ParamRow(subsetColsLabel) {
                OutlinedTextField(
                    value = colSel,
                    onValueChange = { colSel = it },
                    label = { Text("$subsetColsLabel (${subsetFormat.format(cols.size, nCols)})") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
            }
        },
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            repo.subsetDataRun(d.data, rows, cols)
        },
    )
}

@Composable
private fun MissingSummaryTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Storage,
        title = stringResource(R.string.tab_missing),
        subtitle = stringResource(R.string.tab_missing_subtitle_format, nRows),
        runLabel = stringResource(R.string.tab_missing_run),
        emptyDescription = stringResource(R.string.tab_missing_empty),
        loadingMessage = stringResource(R.string.tab_missing_loading),
        isReady = data != null,
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            repo.missingSummaryRun(d.data)
        },
    )
}

@Composable
private fun DtwTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val nCols = data?.nCols ?: 0
    var col1 by remember { mutableStateOf(0) }
    var col2 by remember { mutableStateOf(1) }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Timeline,
        title = stringResource(R.string.tab_dtw),
        subtitle = stringResource(R.string.tab_dtw_user, nRows, nCols),
        runLabel = stringResource(R.string.tab_dtw_run),
        emptyDescription = stringResource(R.string.tab_dtw_empty),
        isReady = data != null && nCols >= 2,
        parameters = {
            ParamRow(stringResource(R.string.adv_param_col) + " #1") {
                (0 until nCols).take(4).forEach { c ->
                    Chip2("#$c", col1 == c) { col1 = c }
                }
            }
            ParamRow(stringResource(R.string.adv_param_col) + " #2") {
                (0 until nCols).take(4).forEach { c ->
                    if (c != col1) Chip2("#$c", col2 == c) { col2 = c }
                }
            }
        },
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            val s1 = d.data.mapNotNull { row -> row.getOrNull(col1) }
            val s2 = d.data.mapNotNull { row -> row.getOrNull(col2) }
            repo.dtwRun(s1, s2)
        },
    )
}

@Composable
private fun PaleoenvTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val nCols = data?.nCols ?: 0
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Eco,
        title = stringResource(R.string.tab_paleoenv),
        subtitle = stringResource(R.string.tab_paleoenv_user, nRows, nCols),
        runLabel = stringResource(R.string.tab_paleoenv_run),
        emptyDescription = stringResource(R.string.tab_paleoenv_empty),
        isReady = data != null && nCols >= 2,
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            repo.paleoenvRun(d.data)
        },
    )
}

// =============================================================================
// 辅助函数 — 真实数据流支持
// =============================================================================

/**
 * 把数据矩阵的每行 reshape 为 (n_cols / n_dims, n_dims) 的 landmark 配置。
 * 用于 Allometry / RelWarps: 每个 specimen (行) 是一个配置。
 */
private fun reshapeRowsToLandmarks(
    data: List<List<Double>>,
    nDims: Int,
): List<List<List<Double>>> {
    if (data.isEmpty()) return emptyList()
    return data.map { row -> reshapeRowToLandmarks(row, nDims) }
}

/**
 * 单行 reshape 为 (n_cols / n_dims, n_dims) 配置。
 * 若 n_cols 不整除 n_dims, 则截断到 n_dims * floor(n_cols / n_dims)。
 */
private fun reshapeRowToLandmarks(row: List<Double>, nDims: Int): List<List<Double>> {
    if (nDims <= 0) return emptyList()
    val usable = (row.size / nDims) * nDims
    val truncated = if (usable < row.size) row.take(usable) else row
    return truncated.chunked(nDims) { it }
}

/**
 * 解析 "A:0.1,B:0.2,C:0.3" 形式为 Map<String, Double>。
 * 也支持 "A 0.1\nB 0.2" 行分隔。
 */
private fun parseTraitsText(text: String): Map<String, Double> {
    val out = mutableMapOf<String, Double>()
    // 多种分隔符: 换行, 逗号, 分号
    val tokens = text.split(',', ';', '\n', '\t', ' ', '\r')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    for (token in tokens) {
        val parts = token.split(':', '=')
        if (parts.size == 2) {
            val name = parts[0].trim()
            val value = parts[1].trim().toDoubleOrNull()
            if (name.isNotEmpty() && value != null) {
                out[name] = value
            }
        }
    }
    return out
}

/**
 * 解析 "A:group1\nB:group1\nC:group2" 形式为 Map<String, String>。
 */
private fun parseGroupsText(text: String): Map<String, String> {
    val out = mutableMapOf<String, String>()
    val tokens = text.split(',', ';', '\n', '\t', '\r')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    for (token in tokens) {
        val parts = token.split(':', '=')
        if (parts.size == 2) {
            val name = parts[0].trim()
            val group = parts[1].trim()
            if (name.isNotEmpty() && group.isNotEmpty()) {
                out[name] = group
            }
        }
    }
    return out
}

/**
 * 解析 "1.0,2.0\n3.0,4.0" 形式为 List<List<Double>>, 行分隔为 \n, 列分隔为 ,。
 * 失败 (格式错误) 或为空时返回 null (让调用方回退到默认)。
 */
private fun parseMatrixText(text: String, expectedRows: Int, expectedCols: Int): List<List<Double>>? {
    if (text.isBlank()) return null
    return try {
        val rows = text.split('\n', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { row ->
                // A token that is not a number used to be dropped by
                // mapNotNull, which silently shortened the row and shifted the
                // remaining columns; that produces a matrix of the wrong shape
                // that still looks valid downstream.
                row.split(',', '\t', ' ')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .map { token ->
                        token.toDoubleOrNull()
                            ?: return null
                    }
            }
            .filter { it.isNotEmpty() }
        if (rows.isEmpty()) return null
        // Every row must describe the same number of variables, and the caller
        // relies on the shape it asked for: a mismatch is a user error that has
        // to surface, not a matrix to be reshaped.
        val nCols = rows.first().size
        if (rows.any { it.size != nCols }) return null
        if (expectedRows > 0 && rows.size != expectedRows) return null
        if (expectedCols > 0 && nCols != expectedCols) return null
        rows
    } catch (e: Exception) {
        null
    }
}
