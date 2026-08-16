package com.paleoast.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.paleoast.android.R
import com.paleoast.android.data.AnalysisRepository
import com.paleoast.android.data.AnalysisResult
import com.paleoast.android.data.AppRepository
import com.paleoast.android.data.DiversityResult
import com.paleoast.android.data.RarefactionCurve
import com.paleoast.android.ui.components.DiversityCurve
import com.paleoast.android.ui.components.DiversityPlot
import com.paleoast.android.ui.components.EmptyState
import com.paleoast.android.ui.components.ErrorCard
import com.paleoast.android.ui.components.LoadingState
import com.paleoast.android.ui.components.PaleoCard
import com.paleoast.android.ui.components.ScreenHeader
import com.paleoast.android.ui.components.StatChipRow
import com.paleoast.android.ui.theme.Amber500
import com.paleoast.android.ui.theme.InfoBlue
import com.paleoast.android.ui.theme.Mono
import com.paleoast.android.ui.theme.SuccessGreen
import com.paleoast.android.ui.theme.Teal500
import com.paleoast.android.ui.theme.Teal600
import kotlinx.coroutines.launch

/**
 * 生态分析 — 多样性指数 + 稀疏化曲线
 */
@Composable
fun DiversityScreen(contentPadding: PaddingValues = PaddingValues(0.dp)) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val repo = remember { AnalysisRepository() }
    val scope = rememberCoroutineScope()
    val data by AppRepository.data.collectAsState()
    val results by AppRepository.diversityResults.collectAsState()
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var rarefaction by remember { mutableStateOf<RarefactionCurve?>(null) }
    val scroll = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .verticalScroll(scroll)
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            ScreenHeader(
                icon = Icons.Filled.Eco,
                iconTint = SuccessGreen,
                title = stringResource(R.string.div_title),
                subtitle = stringResource(R.string.div_subtitle),
            )
        }

        if (data == null) {
            Box(modifier = Modifier.fillMaxSize().padding(40.dp), contentAlignment = Alignment.Center) {
                EmptyState(
                    icon = Icons.Filled.Eco,
                    title = stringResource(R.string.div_no_data_title),
                    description = stringResource(R.string.div_no_data_desc),
                )
            }
            return
        }
        // P1.6.3 fix: 集中提取本地 val, 避免在 5+ 处重复 data!!
        // 上面 if (data == null) return 保证此处 data 非空
        val d = data!!

        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            // 控件
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            loading = true
                            error = null
                            // P1.6.3 fix: 用提取的本地 val, 不用 data!!
                            val r = repo.diversityCompute(d.data)
                            when (r) {
                                is AnalysisResult.Success -> AppRepository.setDiversityResults(r.data)
                                is AnalysisResult.Failure -> error = com.paleoast.android.bridge.ErrorMessages.format(ctx, r)
                            }
                            // 同时算第一行的 rarefaction
                            if (r is AnalysisResult.Success) {
                                val firstRow = r.data.firstOrNull()
                                if (firstRow != null) {
                                    // v0.8.0+: rarefaction 是丰度数据, 不应含负数.
                                    // 显式拒绝, 不静默替换为 0 — 静默改数据会让用户
                                    // 拿到错误结果而不知情.
                                    val firstData = d.data.first()
                                    val negCount = firstData.count { it < 0 }
                                    if (negCount > 0) {
                                        error = ctx.getString(R.string.err_app_negative_abundance, 1, negCount)
                                        rarefaction = null
                                    } else {
                                        val rareRes = repo.rarefactionCompute(
                                            firstData,
                                            nSteps = 30,
                                        )
                                        when (rareRes) {
                                            is AnalysisResult.Success -> rarefaction = rareRes.data
                                            is AnalysisResult.Failure -> error = com.paleoast.android.bridge.ErrorMessages.format(ctx, rareRes)
                                        }
                                    }
                                }
                            }
                            loading = false
                        }
                    },
                    enabled = !loading,
                    colors = ButtonDefaults.buttonColors(containerColor = Teal600),
                ) {
                    if (loading) {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
                    } else {
                        Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.div_run))
                }
                FilledTonalButton(
                    onClick = {
                        AppRepository.setDiversityResults(null)
                        rarefaction = null
                        error = null
                    }
                ) { Text(stringResource(R.string.div_reset)) }
            }
            error?.let { Spacer(Modifier.height(8.dp)); ErrorCard(message = it, onRetry = { error = null }) }
            Spacer(Modifier.height(12.dp))
        }

        when {
            loading -> LoadingState(stringResource(R.string.div_loading))
            results != null -> {
                val avg = results!!.let {
                    if (it.isEmpty()) DiversityResult()
                    else DiversityResult(
                        shannon = it.map { d -> d.shannon }.average(),
                        simpson = it.map { d -> d.simpson }.average(),
                        chao1 = it.map { d -> d.chao1 }.average(),
                        observed = (it.map { d -> d.observed }.sum() / it.size).toInt(),
                        fisherAlpha = it.map { d -> d.fisherAlpha }.average(),
                        pielou = it.map { d -> d.pielou }.average(),
                        margalef = it.map { d -> d.margalef }.average(),
                    )
                }
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    PaleoCard {
                        Text(
                            stringResource(R.string.div_avg_title),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            stringResource(R.string.div_avg_subtitle, results!!.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        StatChipRow(
                            chips = listOf(
                                Triple(stringResource(R.string.div_chip_shannon), "%.3f".format(avg.shannon), Teal500),
                                Triple(stringResource(R.string.div_chip_simpson), "%.3f".format(avg.simpson), Amber500),
                                Triple(stringResource(R.string.div_chip_chao1), "%.1f".format(avg.chao1), InfoBlue),
                                Triple(stringResource(R.string.div_chip_pielou), "%.3f".format(avg.pielou), SuccessGreen),
                                Triple(stringResource(R.string.div_chip_margalef), "%.2f".format(avg.margalef), Teal600),
                            )
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    PaleoCard {
                        Text(
                            stringResource(R.string.div_per_sample),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Spacer(Modifier.height(8.dp))
                        val first10 = results!!.take(10)
                        first10.forEachIndexed { i, diversity ->
                            // P1.6.3 fix: 用提取的本地 val (避免与 diversity 重名)
                            DiversityRow(i, d.rowLabels.getOrNull(i) ?: "#$i", diversity)
                            if (i < first10.size - 1) {
                                Spacer(Modifier.height(4.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    // v1.6.0+: 多样本多样性曲线 (Rank-Abundance Whittaker 1965 + Rarefaction Hurlbert 1971)
                    // 用 DiversityPlot 组件替换原单曲线 RarefactionChart, 同时展示所有样本的
                    // rank-abundance 曲线 + 第 1 个样本的稀疏化曲线.
                    DiversityCurvesCard(
                        // P1.6.3 fix: 用提取的本地 val
                        matrix = d.data,
                        rowLabels = d.rowLabels,
                        rarefaction = rarefaction,
                    )
                    Spacer(Modifier.height(20.dp))
                }
            }
            else -> EmptyState(
                icon = Icons.Filled.Eco,
                title = stringResource(R.string.div_wait_title),
                description = stringResource(R.string.div_wait_desc),
            )
        }
    }
}

@Composable
private fun DiversityRow(idx: Int, label: String, d: DiversityResult) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            "${idx + 1}.",
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.size(4.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.fillMaxWidth(0.4f),
        )
        Spacer(Modifier.size(8.dp))
        Text(
            stringResource(
                R.string.div_row_format,
                "%.2f".format(d.shannon),
                "%.2f".format(d.simpson),
                d.observed,
            ),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
        )
    }
}

@Composable
private fun DiversityCurvesCard(
    matrix: List<List<Double>>,
    rowLabels: List<String>,
    rarefaction: RarefactionCurve?,
) {
    // 每个样本一条 rank-abundance 曲线 (丰度降序).
    // 数据源: 已加载的丰度矩阵 (data.data, 行=样本, 列=物种).
    // 与 diversityResults 解耦 — diversityResults 是指标, 不含原始丰度.
    val rankCurves: List<DiversityCurve> = matrix.mapIndexed { i, row ->
        DiversityCurve(
            name = rowLabels.getOrNull(i) ?: "Sample ${i + 1}",
            abundances = row.filter { it > 0.0 }.sortedDescending(),
        )
    }
    // 稀疏化曲线只有 1 条 (第 1 个样本), 来自本地 rarefaction state.
    // data.RarefactionCurve.sampleSizes 是 List<Double>, DiversityPlot 期望 List<Int>.
    val rareCurves: List<DiversityCurve> = if (rarefaction != null) {
        listOf(
            DiversityCurve(
                name = rowLabels.firstOrNull() ?: "Sample 1",
                sampleSizes = rarefaction.sampleSizes.map { it.toInt() },
                expectedRichness = rarefaction.expectedRichness,
            )
        )
    } else emptyList()

    val allCurves = rankCurves + rareCurves
    if (allCurves.isEmpty()) return

    PaleoCard(contentPadding = PaddingValues(0.dp)) {
        Column {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        stringResource(R.string.div_plot_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        stringResource(R.string.div_plot_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        stringResource(
                            R.string.div_plot_samples_shown_format,
                            rankCurves.size,
                            matrix.size,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (rareCurves.isEmpty()) {
                        Text(
                            stringResource(R.string.div_plot_rarefaction_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    // v0.8.0+: 自适应 — 平板可更大, 小屏不至于压扁.
                    // 高度需容纳 2 个子图 (rank + rarefaction), 略大于原单图卡片.
                    .heightIn(min = 240.dp, max = 460.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                DiversityPlot(
                    curves = allCurves,
                    showRankAbundance = rankCurves.any { it.abundances.isNotEmpty() },
                    showRarefaction = rareCurves.isNotEmpty(),
                    contentDesc = stringResource(R.string.div_plot_subtitle),
                )
            }
        }
    }
}
