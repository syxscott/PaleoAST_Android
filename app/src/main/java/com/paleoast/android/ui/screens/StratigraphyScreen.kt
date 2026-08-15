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
import com.paleoast.android.ui.components.ConissMerge
import com.paleoast.android.ui.components.EmptyState
import com.paleoast.android.ui.components.ErrorCard
import com.paleoast.android.ui.components.LoadingState
import com.paleoast.android.ui.components.PaleoCard
import com.paleoast.android.ui.components.ParamRow
import com.paleoast.android.ui.components.ScreenHeader
import com.paleoast.android.ui.components.StatChipRow
import com.paleoast.android.ui.components.StratigraphyData
import com.paleoast.android.ui.components.StratigraphyPlot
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
    val sampleNames: List<String> = remember(data, nRows) {
        val labels = data?.rowLabels.orEmpty()
        if (labels.size == nRows && nRows > 0) labels
        else (0 until nRows).map { "S${it + 1}" }
    }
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
        // v1.6.0+: 渲染 StratigraphyPlot 树状图 (替代默认 AutoChart)
        resultContent = { result -> ConissDendrogramView(result, sampleNames) },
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

// ============================================================================
// CONISS 树状图辅助 (v1.6.0 StratigraphyPlot 接入)
// ============================================================================
//
// 把 AnalysisRepository.conissRun() 返回的 Map (含 merge_history: List<List<Double>>)
// 转成 StratigraphyPlot 需要的 List<ConissMerge>, 按 dissimilarity 升序.
//
// 算法:
//   1. merge_history[i] = [a, b, dispersion, size]
//      - a, b 是 clusterId (constrained Ward 顺序合并, 0..n-1 为初始, n..2n-2 为合并产生)
//      - 合并 i 产生的新簇 id = n + i (与 Coniss.constrainedWard() 内部一致)
//   2. 维护 clusterMembers[clusterId] = List<sampleId>
//   3. 模拟合并: 每次把 a, b 的成员合并成新簇
//   4. 输出 ConissMerge(dispersion, |a|, |b|, combinedMembers), 按 disp 升序
//
// CONISS 约束 Ward 始终合并相邻簇, 所以 combinedMembers 是连续 sampleId 区间.
// ============================================================================

/**
 * 把 conissRun 的 Map 结果转成 StratigraphyPlot 需要的 merges + cutHeight.
 *
 * @return Pair(merges 按 disp 升序, cutHeight); 缺数据时 merges 为空.
 */
private fun Map<String, Any?>.toConissData(nSamples: Int): Pair<List<ConissMerge>, Double?> {
    if (nSamples < 2) return emptyList<ConissMerge>() to null
    @Suppress("UNCHECKED_CAST")
    val raw = this["merge_history"] as? List<List<Double>> ?: return emptyList<ConissMerge>() to null
    if (raw.isEmpty()) return emptyList<ConissMerge>() to null

    // 1. 按执行顺序重建每步合并的 memberIds
    val clusterMembers = HashMap<Int, List<Int>>()
    for (i in 0 until nSamples) clusterMembers[i] = listOf(i)

    val ordered = ArrayList<ConissMerge>(raw.size)
    for ((idx, row) in raw.withIndex()) {
        if (row.size < 4) continue
        val a = row[0].toInt()
        val b = row[1].toInt()
        val disp = row[2]
        val size = row[3].toInt()
        val membersA = clusterMembers[a] ?: listOf(a)
        val membersB = clusterMembers[b] ?: listOf(b)
        val combined = membersA + membersB
        val newId = nSamples + idx
        clusterMembers[newId] = combined
        ordered.add(
            ConissMerge(
                dissimilarity = disp,
                leftSize = membersA.size,
                rightSize = membersB.size,
                memberIds = combined,
            ),
        )
        // sanity: size 一致性
        if (combined.size != size) {
            // 不抛错, 仅记日志 (Constrained Ward 不会触发, 留作防御)
        }
    }

    // 2. 按 dissimilarity 升序
    val sorted = ordered.sortedBy { it.dissimilarity }

    // 3. cutHeight = broken_stick_k 对应的 merge 高度
    val brokenK = (this["broken_stick_k"] as? Number)?.toInt() ?: 1
    val cutHeight: Double? = if (brokenK in 2..nSamples) {
        // 切到 k 簇 = 应用前 n-k 次合并, cut 在第 (n-k) 次合并的高度
        val cutIdx = (nSamples - brokenK).coerceIn(0, ordered.size - 1)
        ordered[cutIdx].dissimilarity
    } else {
        null
    }

    return sorted to cutHeight
}

/**
 * CONISS 结果区: 渲染 StratigraphyPlot 树状图 (替代默认 AutoChart).
 * - sampleNames 来自 AppRepository.data.rowLabels, 缺则用 "S1..Sn"
 * - cutHeight 来自 broken_stick_k 判定的最优分区数对应的合并高度
 */
@Composable
private fun ConissDendrogramView(
    result: Map<String, Any?>,
    sampleNames: List<String>,
) {
    val nSamples = sampleNames.size
    val (merges, cutHeight) = remember(result, nSamples) { result.toConissData(nSamples) }
    val title = stringResource(R.string.strat_coniss_dendro_title)
    if (merges.isEmpty()) {
        Text(
            text = stringResource(R.string.strat_coniss_dendro_empty),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val brokenK = (result["broken_stick_k"] as? Number)?.toInt() ?: 1
    val cutNote = if (cutHeight != null) {
        stringResource(R.string.strat_coniss_cut_note, brokenK, "%.3f".format(cutHeight))
    } else {
        stringResource(R.string.strat_coniss_cut_note_none)
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = cutNote,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.size(4.dp))
        PaleoCard(modifier = Modifier.fillMaxWidth().height(320.dp)) {
            StratigraphyPlot(
                data = StratigraphyData(
                    title = title,
                    sampleNames = sampleNames,
                    merges = merges,
                    cutHeight = cutHeight,
                ),
                modifier = Modifier.fillMaxSize().padding(4.dp),
                contentDesc = title,
            )
        }
    }
}
