package com.paleoast.android.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.paleoast.android.R
import com.paleoast.android.data.AnalysisRepository
import com.paleoast.android.data.AnalysisResult
import com.paleoast.android.data.AppRepository
import com.paleoast.android.ui.components.AnalysisTab
import com.paleoast.android.ui.components.Chip2
import com.paleoast.android.ui.components.ParamRow
import com.paleoast.android.ui.components.ScreenHeader
import com.paleoast.android.ui.theme.Amber500
import com.paleoast.android.ui.theme.Amber600
import com.paleoast.android.ui.theme.InfoBlue
import com.paleoast.android.ui.theme.SuccessGreen
import com.paleoast.android.ui.theme.Teal500
import com.paleoast.android.ui.theme.Teal700

/**
 * MacroEvoScreen — 宏演化 (v0.8.0 真实数据 + 用户可配参数)
 *
 * 4 个 Tab:
 *  - FBD: 化石生灭过程模拟 (用户配置: 时间跨度/出生率/死亡率/采样率/seed)
 *  - Diversity Dynamics: 多样性动态曲线 (用户时间序列, log/exp/power 模型)
 *  - Evolution Rate: 多变量演化速率 (用户 times × traits 矩阵)
 *  - Extinction Confidence: 灭绝率置信区间 (用户 fossil records 文本)
 */
@Composable
fun MacroEvoScreen(contentPadding: PaddingValues = PaddingValues(0.dp)) {
    var tab by remember { mutableStateOf(0) }
    val tabs = listOf(
        stringResource(R.string.macro_tab_fbd),
        stringResource(R.string.macro_tab_dynamics),
        stringResource(R.string.macro_tab_evorate),
        stringResource(R.string.macro_tab_extinction),
        stringResource(R.string.macro_tab_survival),
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            ScreenHeader(
                icon = Icons.Filled.Timeline,
                iconTint = Amber600,
                title = stringResource(R.string.macro_title),
                subtitle = stringResource(R.string.macro_subtitle),
            )
            Spacer(Modifier.height(8.dp))
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 12.dp) {
                tabs.forEachIndexed { i, label ->
                    Tab(
                        selected = tab == i,
                        onClick = { tab = i },
                        text = { Text(label, fontWeight = FontWeight.SemiBold) },
                    )
                }
            }
        }
        Box(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
            when (tab) {
                0 -> FbdTab()
                1 -> DiversityDynamicsTab()
                2 -> EvolutionRateTab()
                3 -> ExtinctionConfidenceTab()
                4 -> SurvivalTab()
            }
        }
    }
}

@Composable
private fun FbdTab() {
    var timeSpan by remember { mutableStateOf(30.0) }
    var birthRate by remember { mutableStateOf(0.8) }
    var deathRate by remember { mutableStateOf(0.4) }
    var fossilRate by remember { mutableStateOf(0.1) }
    var seed by remember { mutableStateOf(42) }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Biotech,
        title = stringResource(R.string.macro_fbd_title),
        subtitle = stringResource(R.string.macro_fbd_params, timeSpan, birthRate, deathRate, fossilRate),
        runLabel = stringResource(R.string.macro_fbd_run),
        emptyDescription = stringResource(R.string.macro_fbd_empty),
        loadingMessage = stringResource(R.string.macro_fbd_loading),
        resultTitle = stringResource(R.string.macro_fbd_result_title),
        parameters = {
            ParamRow(stringResource(R.string.macro_time_span)) {
                listOf(20.0, 30.0, 50.0).forEach { v ->
                    Chip2("${v.toInt()}", timeSpan == v) { timeSpan = v }
                }
            }
            ParamRow(stringResource(R.string.macro_birth_rate)) {
                listOf(0.5, 0.8, 1.2).forEach { v ->
                    Chip2("$v", birthRate == v) { birthRate = v }
                }
            }
            ParamRow(stringResource(R.string.macro_death_rate)) {
                listOf(0.2, 0.4, 0.6).forEach { v ->
                    Chip2("$v", deathRate == v) { deathRate = v }
                }
            }
            ParamRow(stringResource(R.string.macro_fossil_rate)) {
                listOf(0.05, 0.1, 0.2).forEach { v ->
                    Chip2("$v", fossilRate == v) { fossilRate = v }
                }
            }
            ParamRow(stringResource(R.string.macro_seed)) {
                listOf(42, 7, 123).forEach { v ->
                    Chip2("$v", seed == v) { seed = v }
                }
            }
        },
        onRun = {
            repo.fbdDemo(timeSpan, birthRate, deathRate, fossilRate, seed)
        },
    )
}

@Composable
private fun DiversityDynamicsTab() {

    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val nCols = data?.nCols ?: 0
    var model by remember { mutableStateOf("logistic") }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Analytics,
        title = stringResource(R.string.macro_dynamics_title),
        subtitle = stringResource(R.string.macro_dynamics_user, nRows, nCols),
        runLabel = stringResource(R.string.macro_dynamics_run),
        emptyDescription = stringResource(R.string.macro_dynamics_empty),
        isReady = data != null && nCols >= 2,
        parameters = {
            ParamRow(stringResource(R.string.macro_model)) {
                listOf("logistic", "exponential", "linear").forEach { m ->
                    Chip2(m, model == m) { model = m }
                }
            }
        },
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            val times = d.data.map { it[0] }
            val diversities = d.data.map { it[1] }
            repo.diversityDynamics(times, diversities, model)
        },
    )
}

@Composable
private fun EvolutionRateTab() {

    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val nCols = data?.nCols ?: 0
    var colIdx by remember { mutableStateOf(1) }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Analytics,
        title = stringResource(R.string.macro_evorate_title),
        subtitle = stringResource(R.string.macro_evorate_user, nRows, nCols, colIdx),
        runLabel = stringResource(R.string.macro_evorate_run),
        emptyDescription = stringResource(R.string.macro_evorate_empty),
        isReady = data != null && nCols >= 2,
        parameters = {
            ParamRow(stringResource(R.string.adv_param_column)) {
                (1 until nCols).take(4).forEach { c ->
                    Chip2("#$c", colIdx == c) { colIdx = c }
                }
            }
        },
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            val times = d.data.map { it[0] }
            // 取指定列作单变量 trait (1D); Python 端会 flatten
            val traits = d.data.mapNotNull { row -> row.getOrNull(colIdx) }
            repo.evolutionRateRun(times, traits)
        },
    )
}

@Composable
private fun ExtinctionConfidenceTab() {

    val ctx = LocalContext.current
    var ladsText by remember { mutableStateOf("10.0, 8.0, 12.0, 7.0, 15.0") }
    var samplingInterval by remember { mutableStateOf(1.0) }
    var detectionProb by remember { mutableStateOf(0.5) }
    var confidenceLevel by remember { mutableStateOf(0.95) }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Analytics,
        title = stringResource(R.string.macro_extinction_title),
        subtitle = stringResource(R.string.macro_extinction_user, ladsText.split(",").size),
        runLabel = stringResource(R.string.macro_extinction_run),
        emptyDescription = stringResource(R.string.macro_extinction_empty),
        parameters = {
            Text(
                stringResource(R.string.macro_lads_hint, ladsText),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(vertical = 2.dp),
            )
            Text(
                ladsText,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ParamRow(stringResource(R.string.macro_sampling_interval)) {
                listOf(0.5, 1.0, 2.0).forEach { v ->
                    Chip2("$v", samplingInterval == v) { samplingInterval = v }
                }
            }
            ParamRow(stringResource(R.string.macro_detection_prob)) {
                listOf(0.3, 0.5, 0.8).forEach { v ->
                    Chip2("$v", detectionProb == v) { detectionProb = v }
                }
            }
        },
        onRun = {
            try {
                val lads = ladsText.split(",")
                    .mapNotNull { it.trim().toDoubleOrNull() }
                if (lads.isEmpty()) {
                    AnalysisResult.Failure(ctx.getString(R.string.error_extinction_min_lads), "InputError")
                } else {
                    repo.extinctionConfidence(lads, samplingInterval, detectionProb, confidenceLevel)
                }
            } catch (e: Exception) {
                AnalysisResult.Failure(
                    e.message ?: e.javaClass.simpleName,
                    e.javaClass.simpleName,
                )
            }
        },
    )
}

/**
 * Survival Analysis — Kaplan-Meier + Log-rank + Cox PH
 * 用户在文本框输入 2 组 (time, event) 数据, 分别做生存分析
 */
@Composable
private fun SurvivalTab() {

    val ctx = LocalContext.current
    var sub by remember { mutableStateOf(0) }
    val subs = listOf(
        stringResource(R.string.macro_survival_km),
        stringResource(R.string.macro_survival_logrank),
        stringResource(R.string.macro_survival_cox),
    )
    var g1TimesText by remember { mutableStateOf("5,10,15,20,25,30") }
    var g1EventsText by remember { mutableStateOf("1,0,1,1,0,1") }
    var g2TimesText by remember { mutableStateOf("7,12,18,22,28,33") }
    var g2EventsText by remember { mutableStateOf("1,1,0,1,0,0") }
    // Cox PH covariates: 每行 = 1 个 subject, 逗号分隔各协变量
    // 默认: 6 个 subject × 2 个 covariate (age, treatment)
    var covariatesText by remember {
        mutableStateOf(
            "45,0\n52,1\n48,0\n61,1\n55,0\n49,1"
        )
    }
    val repo = remember { AnalysisRepository() }

    fun parseInts(s: String): List<Int> =
        s.split(',', ';', ' ', '\n').mapNotNull { it.trim().toIntOrNull() }
    fun parseDoubles(s: String): List<Double> =
        s.split(',', ';', ' ', '\n').mapNotNull { it.trim().toDoubleOrNull() }

    /**
     * 解析 Cox PH 协变量矩阵: 每行 = 1 subject, 逗号分隔各协变量
     * 返回 n×k 矩阵 (n subjects, k covariates). k = 0 表示无法解析
     */
    fun parseCoxMatrix(text: String): List<List<Double>> =
        text.split('\n', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { row -> row.split(',', '\t', ' ').mapNotNull { it.trim().toDoubleOrNull() } }
            .filter { it.isNotEmpty() }

    /**
     * 解析 "1,2,3,4" → 找出所有 token 中**非数字**的部分
     * 用于 onRun 时把脏数据告诉用户, 避免静默丢弃
     */
    fun findDroppedTokens(s: String, type: String = "double"): List<String> {
        val tokens = s.split(',', ';', ' ', '\n').map { it.trim() }.filter { it.isNotEmpty() }
        return tokens.filterNot { tok ->
            when (type) {
                "int" -> tok.toIntOrNull() != null
                else -> tok.toDoubleOrNull() != null
            }
        }
    }

    AnalysisTab(
        icon = Icons.Filled.Analytics,
        title = stringResource(R.string.macro_survival_title) + " — " + subs[sub],
        subtitle = stringResource(R.string.macro_survival_user, subs[sub]),
        runLabel = stringResource(R.string.macro_survival_run),
        emptyDescription = stringResource(R.string.macro_survival_empty),
        parameters = {
            ParamRow(stringResource(R.string.macro_survival_subanalysis)) {
                subs.forEachIndexed { i, name -> Chip2(name, sub == i) { sub = i } }
            }
            Text(
                "G1 times: $g1TimesText",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                ),
            )
            androidx.compose.material3.OutlinedTextField(
                value = g1TimesText, onValueChange = { g1TimesText = it },
                label = { Text(stringResource(R.string.macro_survival_g1_times)) },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            androidx.compose.material3.OutlinedTextField(
                value = g1EventsText, onValueChange = { g1EventsText = it },
                label = { Text(stringResource(R.string.macro_survival_g1_events)) },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            if (sub >= 1) {
                androidx.compose.material3.OutlinedTextField(
                    value = g2TimesText, onValueChange = { g2TimesText = it },
                    label = { Text(stringResource(R.string.macro_survival_g2_times)) },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                )
                androidx.compose.material3.OutlinedTextField(
                    value = g2EventsText, onValueChange = { g2EventsText = it },
                    label = { Text(stringResource(R.string.macro_survival_g2_events)) },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                )
            }
            if (sub == 2) {
                androidx.compose.material3.OutlinedTextField(
                    value = covariatesText, onValueChange = { covariatesText = it },
                    label = { Text(stringResource(R.string.macro_survival_covariates)) },
                    placeholder = { Text("45,0\n52,1\n48,0\n61,1\n55,0\n49,1") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 8,
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    ),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "每行 = 1 个 subject, 逗号分隔各协变量. 例: '45,0\\n52,1' = 2 个 subject, 每人 2 个 covariate (age, treatment).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        onRun = {
            when (sub) {
                0 -> {
                    val t = parseDoubles(g1TimesText)
                    val e = parseInts(g1EventsText)
                    val droppedT = findDroppedTokens(g1TimesText, "double")
                    val droppedE = findDroppedTokens(g1EventsText, "int")
                    when {
                        t.isEmpty() || t.size != e.size ->
                            AnalysisResult.Failure(ctx.getString(R.string.error_survival_g1_mismatch), "InputError")
                        droppedT.isNotEmpty() || droppedE.isNotEmpty() ->
                            // P1.6.3 fix: 硬编码中文 → getString
                            AnalysisResult.Failure(
                                ctx.getString(
                                    R.string.macro_survival_dropped_times_events,
                                    droppedT.toString(),
                                    droppedE.toString(),
                                ),
                                "InputError",
                            )
                        else ->
                            repo.kaplanMeierRun(t, e)
                    }
                }
                1 -> {
                    val t1 = parseDoubles(g1TimesText); val e1 = parseInts(g1EventsText)
                    val t2 = parseDoubles(g2TimesText); val e2 = parseInts(g2EventsText)
                    val dropped = findDroppedTokens(g1TimesText) +
                        findDroppedTokens(g1EventsText, "int") +
                        findDroppedTokens(g2TimesText) +
                        findDroppedTokens(g2EventsText, "int")
                    if (dropped.isNotEmpty()) {
                        // P1.6.3 fix: 硬编码中文 → getString
                        AnalysisResult.Failure(
                            ctx.getString(R.string.macro_survival_dropped_tokens_check, dropped.toString()),
                            "InputError",
                        )
                    } else {
                        repo.logRankTestRun(t1, e1, t2, e2)
                    }
                }
                else -> {
                    val t = parseDoubles(g1TimesText); val e = parseInts(g1EventsText)
                    // Cox PH: covariates 必须是 n×k 矩阵 (n subjects × k covariates)
                    val cov = parseCoxMatrix(covariatesText)
                    val droppedCov = findDroppedTokens(covariatesText, "double")
                    when {
                        t.size != cov.size ->
                            AnalysisResult.Failure(ctx.getString(R.string.error_cox_mismatch), "InputError")
                        cov.isEmpty() || cov.any { it.isEmpty() } ->
                            AnalysisResult.Failure(
                                ctx.getString(R.string.error_cox_mismatch),
                                "InputError",
                            )
                        droppedCov.isNotEmpty() ->
                            // P1.6.3 fix: 硬编码中文 → getString
                            AnalysisResult.Failure(
                                ctx.getString(R.string.macro_survival_dropped_covariates, droppedCov.toString()),
                                "InputError",
                            )
                        else ->
                            repo.coxPhRun(t, e, cov)
                    }
                }
            }
        },
    )
}
