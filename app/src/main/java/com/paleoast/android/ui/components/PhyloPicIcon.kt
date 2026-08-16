package com.paleoast.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.paleoast.android.data.phylo.PhyloPicRepository
import com.paleoast.android.data.phylo.models.Attribution
import java.io.File

/**
 * PhyloPic 剪影加载 + 展示 (v1.6.2+)
 *
 * 加载流程:
 *  1. 异步调用 PhyloPic API 搜索第一个匹配节点
 *  2. 拿到 imageUuid 后调 fetchSilhouette() 下载 SVG 到 cache
 *  3. 失败 → 用 PhyloPicGen 内置剪影 (offline fallback)
 *  4. 仍失败 → 灰色占位圆 + 化石 emoji
 *
 * 点击行为:
 *  - 有 attribution → 弹 AttributionCard
 *  - 无 (内置或网络失败) → 不响应点击
 *
 * 加载状态:
 *  - 显示小转圈 (不影响主显示)
 *  - 完成后自动更新 UI
 *
 * 许可证合规:
 *  - PhyloPicRepository.fetchSilhouette() 内部会过滤用户禁用 license
 *  - 拿不到合规图片时自然走 fallback, 不显示归属
 */
@Composable
fun PhyloPicIcon(
    taxonName: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    showLoadingIndicator: Boolean = true,
) {
    var silhouetteFile by remember(taxonName) { mutableStateOf<File?>(null) }
    var attribution by remember(taxonName) { mutableStateOf<Attribution?>(null) }
    var loading by remember(taxonName) { mutableStateOf(false) }
    var attempted by remember(taxonName) { mutableStateOf(false) }
    // v1.6.2+: showDialog 也要随 taxonName 重置,避免 taxon A 弹窗开着切到 B 后还显示 A 的归属
    var showDialog by remember(taxonName) { mutableStateOf(false) }

    // 异步加载 (只在首次组合 + taxonName 变化时)
    LaunchedEffect(taxonName) {
        if (attempted) return@LaunchedEffect
        attempted = true
        val cfg = PhyloPicRepository.config()
        if (!cfg.enabled) return@LaunchedEffect
        loading = true
        // v1.6.2+: 30s 总超时, 避免 API 永远 hang 导致转圈转一辈子
        try {
            kotlinx.coroutines.withTimeoutOrNull(30_000L) {
                // P1.6.3 fix: 之前把 firstNode.uuid (节点 UUID) 直接传给 fetchSilhouette (要 image UUID) → 100% 404.
                // 正确流程:
                //  1. searchNode → 拿 node (silhouettes 字段空, 因为 searchNode 不带 embed)
                //  2. getNode(node.uuid, embed=silhouettes) → 拿完整 node (含 silhouettes 列表 = image UUIDs)
                //  3. node.silhouettes.first() → 拿 image UUID
                //  4. fetchSilhouette(imageUuid) → 拿 file
                val searchRes = PhyloPicRepository.searchNode(taxonName).getOrNull()
                val firstNode = searchRes?.firstOrNull() ?: return@withTimeoutOrNull
                val fullNode = PhyloPicRepository.getNodeWithSilhouettes(firstNode.uuid).getOrNull()
                    ?: return@withTimeoutOrNull
                val imageUuid = fullNode.silhouettes.firstOrNull() ?: return@withTimeoutOrNull
                val fetchRes = PhyloPicRepository.fetchSilhouette(imageUuid, widthPx = 256).getOrNull()
                if (fetchRes != null) {
                    silhouetteFile = fetchRes.file
                    attribution = fetchRes.attribution
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            // v1.6.2+: 协程取消必须向上传播, 不能吞 — 否则破坏结构化并发契约
            throw e
        } catch (e: Throwable) {
            // 静默失败, 走 fallback; 但记一条 warn 方便 debug
            android.util.Log.w("PhyloPicIcon", "fetch failed for $taxonName", e)
        } finally {
            loading = false
        }
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        if (silhouetteFile != null) {
            // 真实剪影 (从 cache)
            SilhouetteView(
                svgFile = silhouetteFile,
                taxonName = taxonName,
                size = size,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)),
            )
            // 点击查看归属
            if (attribution != null) {
                Surface(
                    onClick = { showDialog = true },
                    color = androidx.compose.ui.graphics.Color.Transparent,
                    modifier = Modifier.size(size),
                ) {}
            }
        } else {
            // fallback 到内置剪影 / 占位
            SilhouetteView(
                taxonName = taxonName,
                size = size,
            )
        }
        // 加载小转圈
        if (loading && showLoadingIndicator) {
            Box(
                modifier = Modifier
                    .size(size)
                    .background(
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                        RoundedCornerShape(8.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    strokeWidth = 1.5.dp,
                    modifier = Modifier.size(size / 2),
                )
            }
        }
    }

    // Attribution 弹窗
    if (showDialog && attribution != null) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            confirmButton = {
                TextButton(onClick = { showDialog = false }) {
                    Text(stringResource(com.paleoast.android.R.string.action_cancel))
                }
            },
            title = { Text(stringResource(com.paleoast.android.R.string.phylopic_attribution_title)) },
            text = {
                AttributionCard(
                    attribution = attribution!!,
                    taxonName = taxonName,
                )
            },
        )
    }
}

/**
 * 横排剪影条 — 给 PhylogenyScreen 用于在树下方显示叶节点剪影 (v1.6.2+)
 *
 * 行为:
 *  - 横向排列所有 leaf
 *  - 每个 leaf 下方显示物种名
 *  - 可滚动 (横向)
 *  - 没有 PhyloPic 时只显示内置剪影 (offline)
 */
@Composable
fun PhyloPicLeafStrip(
    leafNames: List<String>,
    modifier: Modifier = Modifier,
    iconSize: Dp = 40.dp,
) {
    if (leafNames.isEmpty()) return
    val scrollState = rememberScrollState()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        leafNames.forEach { name ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(vertical = 4.dp),
            ) {
                PhyloPicIcon(
                    taxonName = name,
                    size = iconSize,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
