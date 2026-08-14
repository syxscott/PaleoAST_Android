package com.paleoast.android.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paleoast.android.R
import com.paleoast.android.data.AnalysisRepository
import com.paleoast.android.data.AnalysisResult
import com.paleoast.android.data.AppRepository
import com.paleoast.android.ui.components.AnalysisTab
import com.paleoast.android.ui.components.Chip2
import com.paleoast.android.ui.components.EmptyState
import com.paleoast.android.ui.components.ErrorCard
import com.paleoast.android.ui.components.LoadingState
import com.paleoast.android.ui.components.PaleoCard
import com.paleoast.android.ui.components.ParamRow
import com.paleoast.android.ui.components.ScreenHeader
import com.paleoast.android.ui.components.StatChipRow
import com.paleoast.android.ui.theme.Amber500
import com.paleoast.android.ui.theme.Amber600
import com.paleoast.android.ui.theme.InfoBlue
import com.paleoast.android.ui.theme.Mono
import com.paleoast.android.ui.theme.Teal500
import com.paleoast.android.ui.theme.Teal700
import kotlinx.coroutines.launch

/**
 * StratigraphyScreen — 地层学分析 (v0.8.0 真实数据流)
 *
 * 5 个 Tab:
 *  - CONISS: 约束增量聚类 (用户数据矩阵)
 *  - Spectral: Lomb-Scargle 周期图 (用户时间序列)
 *  - Isotope: 同位素趋势 + 异常检测 (用户 d13C/d18O)
 *  - Markov: 马尔可夫链岩相分析 (用户序列)
 *  - Rose: 玫瑰图方位分析 (用户角度)
 */
@Composable
fun StratigraphyScreen(contentPadding: PaddingValues = PaddingValues(0.dp)) {
    var tab by remember { mutableStateOf(0) }
    val tabs = listOf(
        stringResource(R.string.strat_tab_coniss),
        stringResource(R.string.strat_tab_spectral),
        stringResource(R.string.strat_tab_isotope),
        stringResource(R.string.strat_tab_markov),
        stringResource(R.string.strat_tab_rose),
        stringResource(R.string.strat_tab_correlation),
        stringResource(R.string.strat_tab_biostrat),
        stringResource(R.string.strat_tab_arma),
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            ScreenHeader(
                icon = Icons.Filled.Layers,
                iconTint = Amber500,
                title = stringResource(R.string.strat_title),
                subtitle = stringResource(R.string.strat_subtitle),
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
                0 -> ConissStratTab()
                1 -> SpectralStratTab()
                2 -> IsotopeStratTab()
                3 -> MarkovStratTab()
                4 -> RoseStratTab()
                5 -> CorrelationTab()
                6 -> BiostratTab()
                7 -> ArmaTab()
            }
        }
    }
}

@Composable
private fun ConissStratTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val nCols = data?.nCols ?: 0
    var nZones by remember { mutableStateOf(3) }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Timeline,
        title = stringResource(R.string.strat_coniss_title),
        subtitle = stringResource(R.string.strat_user_matrix, nRows, nCols),
        runLabel = stringResource(R.string.strat_coniss_run),
        emptyDescription = stringResource(R.string.strat_coniss_empty),
        isReady = data != null,
        parameters = {
            ParamRow(stringResource(R.string.strat_n_zones)) {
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
private fun SpectralStratTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val nCols = data?.nCols ?: 0
    var nFrequencies by remember { mutableStateOf(100) }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Timeline,
        title = stringResource(R.string.strat_spectral_title),
        subtitle = stringResource(R.string.strat_spectral_user, nRows, nCols),
        runLabel = stringResource(R.string.strat_spectral_run),
        emptyDescription = stringResource(R.string.strat_spectral_empty),
        isReady = data != null && nCols >= 2,
        parameters = {
            ParamRow(stringResource(R.string.strat_n_freqs)) {
                listOf(50, 100, 200, 500).forEach { n -> Chip2("$n", nFrequencies == n) { nFrequencies = n } }
            }
        },
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            val times = d.data.map { it[0] }
            val values = d.data.map { it[1] }
            repo.spectralRun(times, values, nFrequencies = nFrequencies)
        },
    )
}

@Composable
private fun IsotopeStratTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val nCols = data?.nCols ?: 0
    var window by remember { mutableStateOf(5) }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Timeline,
        title = stringResource(R.string.strat_isotope_title),
        subtitle = stringResource(R.string.strat_isotope_user, nRows, nCols),
        runLabel = stringResource(R.string.strat_isotope_run),
        emptyDescription = stringResource(R.string.strat_isotope_empty),
        isReady = data != null && nCols >= 3,
        parameters = {
            ParamRow(stringResource(R.string.strat_window)) {
                listOf(3, 5, 7, 11).forEach { n -> Chip2("$n", window == n) { window = n } }
            }
        },
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            // 期望 3 列: time, d13C, d18O
            val times = d.data.map { it[0] }
            val d13c = d.data.map { it[1] }
            val d18o = d.data.map { it[2] }
            repo.isotopeSeries(times, d13c, d18o)
        },
    )
}

@Composable
private fun MarkovStratTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Timeline,
        title = stringResource(R.string.strat_markov_title),
        subtitle = stringResource(R.string.strat_markov_user, nRows),
        runLabel = stringResource(R.string.strat_markov_run),
        emptyDescription = stringResource(R.string.strat_markov_empty),
        isReady = data != null,
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            // 把第 0 列转 int 作为 facies 序列 (四舍五入, NaN/Inf 跳过)
            val sequence = d.data.mapNotNull { row ->
                val v = row.firstOrNull()
                if (v != null && v.isFinite()) Math.round(v).toInt() else null
            }
            repo.markovRun(sequence)
        },
    )
}

@Composable
private fun RoseStratTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val nCols = data?.nCols ?: 0
    var colIdx by remember { mutableStateOf(0) }
    var nBins by remember { mutableStateOf(12) }
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Layers,
        title = stringResource(R.string.strat_rose_title),
        subtitle = stringResource(R.string.strat_rose_user, nRows, nCols),
        runLabel = stringResource(R.string.strat_rose_run),
        emptyDescription = stringResource(R.string.strat_rose_empty),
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
            val angles = d.data.mapNotNull { row -> row.getOrNull(colIdx) }
            repo.roseDiagramRun(angles, nBins)
        },
    )
}

@Composable
private fun CorrelationTab() {
    val ctx = LocalContext.current
    var s1Text by remember { mutableStateOf("10,1\n20,2\n30,3\n40,4\n50,5") }
    var s2Text by remember { mutableStateOf("11,1.1\n22,2.1\n28,2.8\n38,3.7\n52,5.2") }
    val repo = remember { AnalysisRepository() }

    fun parseSection(s: String): List<List<Double>> =
        s.split('\n', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { line ->
                line.split(',', '\t', ' ')
                    .mapNotNull { it.trim().toDoubleOrNull() }
            }
            .filter { it.size >= 2 }

    AnalysisTab(
        icon = Icons.Filled.Timeline,
        title = stringResource(R.string.strat_correlation_title),
        subtitle = stringResource(R.string.strat_correlation_user),
        runLabel = stringResource(R.string.strat_correlation_run),
        emptyDescription = stringResource(R.string.strat_correlation_empty),
        parameters = {
            androidx.compose.material3.OutlinedTextField(
                value = s1Text, onValueChange = { s1Text = it },
                label = { Text(stringResource(R.string.strat_correlation_s1_label)) },
                modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                minLines = 2, maxLines = 6,
            )
            androidx.compose.material3.OutlinedTextField(
                value = s2Text, onValueChange = { s2Text = it },
                label = { Text(stringResource(R.string.strat_correlation_s2_label)) },
                modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                minLines = 2, maxLines = 6,
            )
        },
        onRun = {
            val s1 = parseSection(s1Text)
            val s2 = parseSection(s2Text)
            if (s1.isEmpty() || s2.isEmpty()) {
                AnalysisResult.Failure(ctx.getString(R.string.error_correlation_min_sections), "InputError")
            } else {
                // 拼接 2 段为 1 个长 section
                val combined = s1 + s2
                repo.stratigraphicCorrelationRun(combined)
            }
        },
    )
}

@Composable
private fun BiostratTab() {
    val ctx = LocalContext.current
    var sub by remember { mutableStateOf(0) }
    val subs = listOf("UA", "RASC")
    var rangesText by remember { mutableStateOf("1,5,15\n2,8,12\n3,10,18\n4,14,22\n5,20,30") }
    var nZones by remember { mutableStateOf(4) }
    val repo = remember { AnalysisRepository() }

    fun parseRanges(s: String): List<List<Double>> =
        s.split('\n', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { line ->
                line.split(',', '\t', ' ')
                    .mapNotNull { it.trim().toDoubleOrNull() }
            }
            .filter { it.size >= 3 }

    AnalysisTab(
        icon = Icons.Filled.Timeline,
        title = stringResource(R.string.strat_biostrat_title) + " — " + subs[sub],
        subtitle = stringResource(R.string.strat_biostrat_user),
        runLabel = stringResource(R.string.strat_biostrat_run),
        emptyDescription = stringResource(R.string.strat_biostrat_empty),
        parameters = {
            ParamRow(stringResource(R.string.strat_biostrat_method)) {
                subs.forEachIndexed { i, name -> Chip2(name, sub == i) { sub = i } }
            }
            ParamRow(stringResource(R.string.strat_n_zones)) {
                listOf(2, 3, 4, 5, 6).forEach { n -> Chip2("$n", nZones == n) { nZones = n } }
            }
            androidx.compose.material3.OutlinedTextField(
                value = rangesText, onValueChange = { rangesText = it },
                label = { Text(stringResource(R.string.strat_biostrat_ranges_label)) },
                modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                minLines = 3, maxLines = 10,
            )
        },
        onRun = {
            val ranges = parseRanges(rangesText)
            if (ranges.isEmpty()) {
                AnalysisResult.Failure(ctx.getString(R.string.error_biostrat_min_taxa), "InputError")
            } else {
                if (sub == 0) repo.biostratUaRun(ranges, nZones)
                else repo.biostratRascRun(ranges, nZones)
            }
        },
    )
}

@Composable
private fun ArmaTab() {
    val ctx = LocalContext.current
    var seriesText by remember { mutableStateOf("1,1.2,1.1,1.3,1.2,1.4,1.3,1.5,1.4,1.6,1.5,1.7,1.6,1.8,1.7,1.9,1.8,2.0,1.9,2.1") }
    var p by remember { mutableStateOf(1) }
    var q by remember { mutableStateOf(1) }
    var nForecast by remember { mutableStateOf(10) }
    val repo = remember { AnalysisRepository() }

    fun parseSeries(s: String): List<Double> =
        s.split(',', ';', '\n', ' ', '\t', '\r')
            .mapNotNull { it.trim().toDoubleOrNull() }

    AnalysisTab(
        icon = Icons.Filled.Timeline,
        title = stringResource(R.string.strat_arma_title),
        subtitle = stringResource(R.string.strat_arma_user),
        runLabel = stringResource(R.string.strat_arma_run),
        emptyDescription = stringResource(R.string.strat_arma_empty),
        parameters = {
            androidx.compose.material3.OutlinedTextField(
                value = seriesText, onValueChange = { seriesText = it },
                label = { Text(stringResource(R.string.strat_arma_series_label)) },
                modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                minLines = 2, maxLines = 6,
            )
            ParamRow(stringResource(R.string.strat_arma_p_label)) { listOf(0, 1, 2).forEach { v -> Chip2("$v", p == v) { p = v } } }
            ParamRow(stringResource(R.string.strat_arma_q_label)) { listOf(0, 1, 2).forEach { v -> Chip2("$v", q == v) { q = v } } }
            ParamRow(stringResource(R.string.strat_n_freqs)) {
                listOf(5, 10, 20, 50).forEach { n -> Chip2("$n", nForecast == n) { nForecast = n } }
            }
        },
        onRun = {
            val s = parseSeries(seriesText)
            if (s.isEmpty()) {
                AnalysisResult.Failure(ctx.getString(R.string.error_arma_min_data), "InputError")
            } else {
                repo.armaForecastRun(s, p, q, nForecast)
            }
        },
    )
}
