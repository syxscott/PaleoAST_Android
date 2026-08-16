package com.paleoast.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Copyright
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.paleoast.android.R
import com.paleoast.android.data.phylo.models.Attribution
import com.paleoast.android.ui.theme.Amber500
import com.paleoast.android.ui.theme.InfoBlue
import com.paleoast.android.ui.theme.Mono
import com.paleoast.android.ui.theme.Neutral400
import com.paleoast.android.ui.theme.Teal500
import com.paleoast.android.ui.theme.Teal700
import android.content.Intent

/**
 * 归属卡片 (v1.6.0+)
 *
 * 显示 PhyloPic 剪影的作者 / 许可 / 来源链接.
 * 法律要求: 每个 PhyloPic 剪影都需要明确的 attribution.
 *
 * 用于:
 *  - 长按 NewickCladogram 节点 → 弹 attribution
 *  - Settings → PhyloPic → 当前 cache 列表
 *  - 剪影详情页 (未来 v1.7+)
 */
@Composable
fun AttributionCard(
    attribution: Attribution,
    modifier: Modifier = Modifier,
    taxonName: String? = null,
    onDismiss: (() -> Unit)? = null,
) {
    val ctx = LocalContext.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        tonalElevation = 2.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = Amber500.copy(alpha = 0.18f),
                    shape = CircleShape,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        Icons.Filled.Copyright, null,
                        tint = Amber500,
                        modifier = Modifier.padding(6.dp),
                    )
                }
                Spacer(Modifier.size(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.phylopic_attribution_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        text = attribution.formatAttribution(taxonName),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Author
            AttributionRow(
                icon = Icons.Filled.Person,
                label = stringResource(R.string.phylopic_attribution_author),
                value = attribution.authorName ?: stringResource(R.string.phylopic_attribution_anonymous),
            )

            // License chip
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = licenseColor(attribution.license).copy(alpha = 0.15f),
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        text = attribution.shortLicense,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = licenseColor(attribution.license),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            // Links
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.phylopic_attribution_links),
                style = MaterialTheme.typography.labelSmall,
                color = Neutral400,
            )
            attribution.licenseUrl?.let { url ->
                LinkRow(label = stringResource(R.string.phylopic_attribution_license_link), url = url) {
                    openUrl(ctx, url)
                }
            }
            attribution.contributorUrl?.let { url ->
                LinkRow(label = stringResource(R.string.phylopic_attribution_contributor_link), url = url) {
                    openUrl(ctx, url)
                }
            }
            attribution.phylopicUrl?.let { url ->
                LinkRow(label = stringResource(R.string.phylopic_attribution_page_link), url = url) {
                    openUrl(ctx, url)
                }
            }
            if (attribution.contributorUrl == null && attribution.phylopicUrl == null && attribution.licenseUrl == null) {
                Text(
                    stringResource(R.string.phylopic_attribution_no_links),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (onDismiss != null) {
                Spacer(Modifier.height(4.dp))
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            }
        }
    }
}

@Composable
private fun AttributionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Teal500, modifier = Modifier.size(16.dp))
        Spacer(Modifier.size(8.dp))
        Text(
            "$label: ",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
        )
    }
}

@Composable
private fun LinkRow(label: String, url: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(vertical = 4.dp),
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = InfoBlue,
                fontWeight = FontWeight.Medium,
            )
            Text(
                url.take(50) + if (url.length > 50) "…" else "",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun licenseColor(license: String?): Color = when (license?.uppercase()) {
    "CC0 1.0", "CC0", "PUBLIC DOMAIN" -> Teal500
    "CC BY 3.0", "CC BY 4.0" -> Teal700
    "CC BY-SA 3.0", "CC BY-SA 4.0" -> Amber500
    else -> Teal500
}

private fun openUrl(context: android.content.Context, url: String) {
    try {
        // v1.6.2+: scheme 白名单 — 阻止 intent://, tel:, market:, file:, content:// 等非 http(s) scheme
        // URL 来源: PhyloPic 服务端 _links 字段,不可完全信任
        val uri = url.toUri()
        if (uri.scheme !in setOf("http", "https")) {
            android.util.Log.w("AttributionCard", "blocked non-http url: $url")
            return
        }
        context.startActivity(
            Intent(Intent.ACTION_VIEW, uri)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (e: android.content.ActivityNotFoundException) {
        // 无浏览器 — 静默
    } catch (e: Throwable) {
        // 其他意外 (权限/SecurityException) — log 后静默
        android.util.Log.w("AttributionCard", "openUrl failed for $url", e)
    }
}
