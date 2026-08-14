package com.paleoast.android.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.paleoast.android.BuildConfig
import com.paleoast.android.R
import com.paleoast.android.ui.components.PaleoCard
import com.paleoast.android.ui.components.ScreenHeader
import com.paleoast.android.ui.theme.Mono
import com.paleoast.android.ui.theme.Teal500
import com.paleoast.android.ui.theme.Teal700

/**
 * ChangelogScreen — "What's New" 更新日志
 *
 * v0.5.0 起从代码同步 (而不是 docs 文件), 保证运行时可见.
 * v0.7.2+ 增强:
 *  - 顶部最新版本 (v0.7.2) 带 NEW badge + Share 按钮
 *  - v0.7.2 entry 全文 i18n
 *  - 旧版本保持 hardcoded (历史快照, 不变)
 */
@Composable
fun ChangelogScreen(
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onBack: () -> Unit = {},
) {
    val scroll = rememberScrollState()
    val ctx = LocalContext.current
    val versionName = BuildConfig.VERSION_NAME
    val newBadge = stringResource(R.string.changelog_badge_new)
    val shareLabel = stringResource(R.string.changelog_share)
    val shareSubject = stringResource(R.string.changelog_share_subject_format, versionName)
    val shareBody = stringResource(R.string.changelog_share_body_format, versionName)

    Column(
        modifier = Modifier.fillMaxSize().padding(contentPadding).verticalScroll(scroll),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            ScreenHeader(
                icon = Icons.Filled.Description,
                iconTint = Teal500,
                title = stringResource(R.string.changelog_title),
                subtitle = stringResource(R.string.changelog_subtitle),
            )
        }
        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ============ v0.8.0 — 最新 (全部修复: 24 Tab 真数据 + 14 P2 算法 + 7 孤儿 API) ============
            ChangelogEntry(
                version = "0.8.0",
                date = "2026-08-13",
                title = stringResource(R.string.changelog_v080_title),
                badge = newBadge,
                onShare = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, shareSubject)
                        putExtra(Intent.EXTRA_TEXT, shareBody)
                    }
                    ctx.startActivity(Intent.createChooser(intent, shareLabel))
                },
                shareLabel = shareLabel,
                sections = listOf(
                    stringResource(R.string.changelog_v080_section1) to listOf(
                        stringResource(R.string.changelog_v080_item1),
                        stringResource(R.string.changelog_v080_item2),
                        stringResource(R.string.changelog_v080_item3),
                    ),
                    stringResource(R.string.changelog_v080_section2) to listOf(
                        stringResource(R.string.changelog_v080_item4),
                        stringResource(R.string.changelog_v080_item5),
                        stringResource(R.string.changelog_v080_item6),
                        stringResource(R.string.changelog_v080_item7),
                        stringResource(R.string.changelog_v080_item8),
                    ),
                    stringResource(R.string.changelog_v080_section3) to listOf(
                        stringResource(R.string.changelog_v080_item9),
                        stringResource(R.string.changelog_v080_item10),
                    ),
                ),
            )
            // ============ v0.7.4 — 工业级真用: 去 demo + 真实 catch + 真实 group ============
            ChangelogEntry(
                version = "0.7.4",
                date = "2026-08-12",
                title = stringResource(R.string.changelog_v074_title),
                badge = newBadge,
                onShare = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, shareSubject)
                        putExtra(Intent.EXTRA_TEXT, shareBody)
                    }
                    ctx.startActivity(Intent.createChooser(intent, shareLabel))
                },
                shareLabel = shareLabel,
                sections = listOf(
                    stringResource(R.string.changelog_v074_section1) to listOf(
                        stringResource(R.string.changelog_v074_item1),
                        stringResource(R.string.changelog_v074_item2),
                        stringResource(R.string.changelog_v074_item3),
                    ),
                    stringResource(R.string.changelog_v074_section2) to listOf(
                        stringResource(R.string.changelog_v074_item4),
                        stringResource(R.string.changelog_v074_item5),
                        stringResource(R.string.changelog_v074_item6),
                        stringResource(R.string.changelog_v074_item7),
                    ),
                    stringResource(R.string.changelog_v074_section3) to listOf(
                        stringResource(R.string.changelog_v074_item8),
                        stringResource(R.string.changelog_v074_item9),
                    ),
                ),
            )
            // ============ v0.7.3 (CI / detekt / 329 case) ============
            ChangelogEntry(
                version = "0.7.3",
                date = "2026-08-12",
                title = stringResource(R.string.changelog_v073_title),
                badge = newBadge,
                onShare = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, shareSubject)
                        putExtra(Intent.EXTRA_TEXT, shareBody)
                    }
                    ctx.startActivity(Intent.createChooser(intent, shareLabel))
                },
                shareLabel = shareLabel,
                sections = listOf(
                    stringResource(R.string.changelog_v073_section1) to listOf(
                        stringResource(R.string.changelog_v073_item1),
                        stringResource(R.string.changelog_v073_item2),
                        stringResource(R.string.changelog_v073_item3),
                        stringResource(R.string.changelog_v073_item4),
                    ),
                    stringResource(R.string.changelog_v073_section2) to listOf(
                        stringResource(R.string.changelog_v073_item5),
                        stringResource(R.string.changelog_v073_item6),
                        stringResource(R.string.changelog_v073_item7),
                        stringResource(R.string.changelog_v073_item8),
                        stringResource(R.string.changelog_v073_item9),
                    ),
                    stringResource(R.string.changelog_v073_section3) to listOf(
                        stringResource(R.string.changelog_v073_item10),
                        stringResource(R.string.changelog_v073_item11),
                    ),
                ),
            )
            // ============ v0.7.2 (i18n + NEW badge + share) ============
            ChangelogEntry(
                version = "0.7.2",
                date = "2026-08-12",
                title = stringResource(R.string.changelog_v072_title),
                badge = newBadge,
                onShare = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, shareSubject)
                        putExtra(Intent.EXTRA_TEXT, shareBody)
                    }
                    ctx.startActivity(Intent.createChooser(intent, shareLabel))
                },
                shareLabel = shareLabel,
                sections = listOf(
                    stringResource(R.string.changelog_v072_section1) to listOf(
                        stringResource(R.string.changelog_v072_item1),
                        stringResource(R.string.changelog_v072_item2),
                        stringResource(R.string.changelog_v072_item3),
                    ),
                    stringResource(R.string.changelog_v072_section2) to listOf(
                        stringResource(R.string.changelog_v072_item4),
                        stringResource(R.string.changelog_v072_item5),
                        stringResource(R.string.changelog_v072_item6),
                        stringResource(R.string.changelog_v072_item7),
                        stringResource(R.string.changelog_v072_item8),
                    ),
                    stringResource(R.string.changelog_v072_section3) to listOf(
                        stringResource(R.string.changelog_v072_item9),
                        stringResource(R.string.changelog_v072_item10),
                        stringResource(R.string.changelog_v072_item11),
                    ),
                ),
            )
            // ============ v0.7.1 (i18n) ============
            ChangelogEntry(
                version = "0.7.1",
                date = "2026-08-11",
                title = stringResource(R.string.changelog_v071_title),
                sections = listOf(
                    stringResource(R.string.changelog_v071_section1) to listOf(
                        stringResource(R.string.changelog_v071_item1),
                        stringResource(R.string.changelog_v071_item2),
                        stringResource(R.string.changelog_v071_item3),
                    ),
                    stringResource(R.string.changelog_v071_section2) to listOf(
                        stringResource(R.string.changelog_v071_item4),
                        stringResource(R.string.changelog_v071_item5),
                        stringResource(R.string.changelog_v071_item6),
                    ),
                    stringResource(R.string.changelog_v071_section3) to listOf(
                        stringResource(R.string.changelog_v071_item7),
                        stringResource(R.string.changelog_v071_item8),
                    ),
                    stringResource(R.string.changelog_v071_section4) to listOf(
                        stringResource(R.string.changelog_v071_item9),
                        stringResource(R.string.changelog_v071_item10),
                        stringResource(R.string.changelog_v071_item11),
                    ),
                ),
            )
            // ============ v0.7.0 (i18n) ============
            ChangelogEntry(
                version = "0.7.0",
                date = "2026-08-11",
                title = stringResource(R.string.changelog_v070_title),
                sections = listOf(
                    stringResource(R.string.changelog_v070_section1) to listOf(
                        stringResource(R.string.changelog_v070_item1),
                        stringResource(R.string.changelog_v070_item2),
                    ),
                    stringResource(R.string.changelog_v070_section2) to listOf(
                        stringResource(R.string.changelog_v070_item3),
                        stringResource(R.string.changelog_v070_item4),
                    ),
                    stringResource(R.string.changelog_v070_section3) to listOf(
                        stringResource(R.string.changelog_v070_item5),
                        stringResource(R.string.changelog_v070_item6),
                    ),
                    stringResource(R.string.changelog_v070_section4) to listOf(
                        stringResource(R.string.changelog_v070_item7),
                        stringResource(R.string.changelog_v070_item8),
                    ),
                    stringResource(R.string.changelog_v070_section5) to listOf(
                        stringResource(R.string.changelog_v070_item9),
                        stringResource(R.string.changelog_v070_item10),
                    ),
                ),
            )
            // ============ v0.6.0 (i18n) ============
            ChangelogEntry(
                version = "0.6.0",
                date = "2026-08-10",
                title = stringResource(R.string.changelog_v060_title),
                sections = listOf(
                    stringResource(R.string.changelog_v060_section1) to listOf(
                        stringResource(R.string.changelog_v060_item1),
                        stringResource(R.string.changelog_v060_item2),
                    ),
                ),
            )
            // ============ v0.5.0 (i18n) ============
            ChangelogEntry(
                version = "0.5.0",
                date = "2026-08-10",
                title = stringResource(R.string.changelog_v050_title),
                sections = listOf(
                    stringResource(R.string.changelog_v050_section1) to listOf(
                        stringResource(R.string.changelog_v050_item1),
                        stringResource(R.string.changelog_v050_item2),
                        stringResource(R.string.changelog_v050_item3),
                        stringResource(R.string.changelog_v050_item4),
                        stringResource(R.string.changelog_v050_item5),
                        stringResource(R.string.changelog_v050_item6),
                        stringResource(R.string.changelog_v050_item7),
                    ),
                    stringResource(R.string.changelog_v050_section2) to listOf(
                        stringResource(R.string.changelog_v050_item8),
                        stringResource(R.string.changelog_v050_item9),
                        stringResource(R.string.changelog_v050_item10),
                    ),
                    stringResource(R.string.changelog_v050_section3) to listOf(
                        stringResource(R.string.changelog_v050_item11),
                        stringResource(R.string.changelog_v050_item12),
                        stringResource(R.string.changelog_v050_item13),
                    ),
                ),
            )
            // ============ v0.4.1 (i18n) ============
            ChangelogEntry(
                version = "0.4.1",
                date = "2026-08-10",
                title = stringResource(R.string.changelog_v041_title),
                sections = listOf(
                    stringResource(R.string.changelog_v041_section1) to listOf(
                        stringResource(R.string.changelog_v041_item1),
                        stringResource(R.string.changelog_v041_item2),
                        stringResource(R.string.changelog_v041_item3),
                        stringResource(R.string.changelog_v041_item4),
                    ),
                    stringResource(R.string.changelog_v041_section2) to listOf(
                        stringResource(R.string.changelog_v041_item5),
                        stringResource(R.string.changelog_v041_item6),
                    ),
                ),
            )
            // ============ v0.4.0 (i18n) ============
            ChangelogEntry(
                version = "0.4.0",
                date = "2026-08-10",
                title = stringResource(R.string.changelog_v040_title),
                sections = listOf(
                    stringResource(R.string.changelog_v040_section1) to listOf(
                        stringResource(R.string.changelog_v040_item1),
                        stringResource(R.string.changelog_v040_item2),
                    ),
                    stringResource(R.string.changelog_v040_section2) to listOf(
                        stringResource(R.string.changelog_v040_item3),
                        stringResource(R.string.changelog_v040_item4),
                        stringResource(R.string.changelog_v040_item5),
                        stringResource(R.string.changelog_v040_item6),
                        stringResource(R.string.changelog_v040_item7),
                        stringResource(R.string.changelog_v040_item8),
                        stringResource(R.string.changelog_v040_item9),
                    ),
                ),
            )
            // ============ v0.3.0 (i18n) ============
            ChangelogEntry(
                version = "0.3.0",
                date = "2026-08-09",
                title = stringResource(R.string.changelog_v030_title),
                sections = listOf(
                    stringResource(R.string.changelog_v030_section1) to listOf(
                        stringResource(R.string.changelog_v030_item1),
                        stringResource(R.string.changelog_v030_item2),
                    ),
                ),
            )
            // ============ v0.1.0 (i18n) ============
            ChangelogEntry(
                version = "0.1.0",
                date = "2026-08-08",
                title = stringResource(R.string.changelog_v010_title),
                sections = listOf(
                    stringResource(R.string.changelog_v010_section1) to listOf(
                        stringResource(R.string.changelog_v010_item1),
                        stringResource(R.string.changelog_v010_item2),
                        stringResource(R.string.changelog_v010_item3),
                        stringResource(R.string.changelog_v010_item4),
                    ),
                ),
            )
        }
    }
}

@Composable
private fun ChangelogEntry(
    version: String,
    date: String,
    title: String,
    sections: List<Pair<String, List<String>>>,
    badge: String? = null,           // v0.7.2+ 顶部 NEW 徽章
    onShare: (() -> Unit)? = null,    // v0.7.2+ Share 按钮回调
    shareLabel: String? = null,
) {
    PaleoCard {
        Column(
            modifier = Modifier.padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = Teal500.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        "v$version",
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = Mono, fontWeight = FontWeight.SemiBold),
                        color = Teal700,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    date,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (badge != null) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = Teal500,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            badge,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.weight(1f),
                )
                if (onShare != null && shareLabel != null) {
                    FilledTonalButton(
                        onClick = onShare,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 10.dp, vertical = 4.dp
                        ),
                    ) {
                        Icon(
                            Icons.Filled.Share,
                            contentDescription = shareLabel,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(shareLabel, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            sections.forEach { (header, items) ->
                Text(
                    header,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Teal500,
                )
                Spacer(Modifier.height(2.dp))
                items.forEach { item ->
                    Row(
                        modifier = Modifier.padding(start = 4.dp, top = 1.dp, bottom = 1.dp),
                    ) {
                        Text(
                            "·",
                            style = MaterialTheme.typography.bodySmall,
                            color = Teal500,
                            modifier = Modifier.width(12.dp),
                        )
                        Text(
                            item,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}
