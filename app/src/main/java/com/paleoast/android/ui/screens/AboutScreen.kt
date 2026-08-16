package com.paleoast.android.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.core.net.toUri
import androidx.compose.ui.unit.dp
import com.paleoast.android.BuildConfig
import com.paleoast.android.R
import com.paleoast.android.data.AppRepository
import com.paleoast.android.ui.components.PaleoCard
import com.paleoast.android.ui.theme.Amber500
import com.paleoast.android.ui.theme.InfoBlue
import com.paleoast.android.ui.theme.Mono
import com.paleoast.android.ui.theme.Neutral400
import com.paleoast.android.ui.theme.Neutral900
import com.paleoast.android.ui.theme.SuccessGreen
import com.paleoast.android.ui.theme.Teal500
import com.paleoast.android.ui.theme.Teal700
import com.paleoast.android.ui.theme.Teal900
import androidx.compose.material.icons.filled.Brush

/**
 * AboutScreen — 关于 PaleoAST Android
 *
 * 独立的屏幕 (从 Settings 进入), 显示:
 *  - 应用版本 + 算法版本 + Python/numpy/scipy 版本
 *  - 数据规模 (已加载的样本数 / 矩阵维度)
 *  - 核心特性
 *  - 依赖与开源许可
 *  - GitHub / 文档链接
 */
@Composable
fun AboutScreen(
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onShowPrivacy: () -> Unit = {},
    onShowChangelog: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val recent by AppRepository.recentProjects.collectAsState()
    val scroll = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .verticalScroll(scroll),
    ) {
        // Hero
        Box(
            modifier = Modifier
                .fillMaxWidth()
                // v0.8.0+: 自适应 hero
                .heightIn(min = 180.dp, max = 280.dp)
                .background(
                    Brush.linearGradient(listOf(Teal700, Teal900, Neutral900))
                ),
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // v0.9.0+: 用真正的菊石 ammonite vector 替换 Science icon
                    Surface(
                        color = Amber500.copy(alpha = 0.18f),
                        shape = CircleShape,
                        modifier = Modifier.size(64.dp),
                    ) {
                        Icon(
                            painter = androidx.compose.ui.res.painterResource(R.drawable.ic_launcher_foreground),
                            contentDescription = null,
                            tint = androidx.compose.ui.graphics.Color.Unspecified,
                            modifier = Modifier.padding(6.dp),
                        )
                    }
                    Column {
                        Text(
                            stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            color = Amber500,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            stringResource(R.string.about_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Neutral400,
                        )
                    }
                }
                Text(
                    stringResource(R.string.app_subtitle_format, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                    color = Neutral400,
                )
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 数据概况
            PaleoCard {
                Text(
                    stringResource(R.string.about_data_stats),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatPill(
                        label = stringResource(R.string.about_data_stats),
                        value = if (data != null) stringResource(R.string.data_dim_format, data!!.nRows, data!!.nCols)
                                else stringResource(R.string.about_no_data),
                        tint = Teal500,
                    )
                    StatPill(
                        label = stringResource(R.string.about_recent_count),
                        value = "${recent.size}",
                        tint = Amber500,
                    )
                    StatPill(
                        label = stringResource(R.string.about_platform),
                        value = stringResource(R.string.about_platform_value),
                        tint = SuccessGreen,
                    )
                }
            }

            // 核心特性
            PaleoCard {
                Text(
                    stringResource(R.string.about_features),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                Spacer(Modifier.height(8.dp))
                FeatureRow(
                    Icons.Filled.Storage,
                    stringResource(R.string.about_feature_matrix),
                    stringResource(R.string.about_feature_matrix_desc),
                )
                FeatureRow(
                    Icons.Filled.Science,
                    stringResource(R.string.about_feature_morpho),
                    stringResource(R.string.about_feature_morpho_desc),
                )
                FeatureRow(
                    Icons.Filled.Description,
                    stringResource(R.string.about_feature_strat),
                    stringResource(R.string.about_feature_strat_desc),
                )
                FeatureRow(
                    Icons.Filled.Code,
                    stringResource(R.string.about_feature_offline),
                    stringResource(R.string.about_feature_offline_desc),
                )
            }

            // 技术栈
            PaleoCard {
                Text(
                    stringResource(R.string.about_tech),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                Spacer(Modifier.height(8.dp))
                TechRow(stringResource(R.string.about_tech_kotlin), stringResource(R.string.about_tech_kotlin_desc))
                TechRow(stringResource(R.string.about_tech_chaquopy), stringResource(R.string.about_tech_chaquopy_desc))
                TechRow(stringResource(R.string.about_tech_algo), stringResource(R.string.about_tech_algo_desc))
                TechRow(stringResource(R.string.about_tech_arch), stringResource(R.string.about_tech_arch_desc))
                TechRow(stringResource(R.string.about_tech_sdk), stringResource(R.string.about_tech_sdk_desc))
            }

            // v1.6.0+ PhyloPic 致谢
            PaleoCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = Amber500.copy(alpha = 0.18f),
                        shape = CircleShape,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            Icons.Filled.Brush, null,
                            tint = Amber500,
                            modifier = Modifier.padding(6.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        stringResource(R.string.about_phylopic_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.about_phylopic_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.about_phylopic_credit),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                LinkRow(
                    icon = Icons.Filled.Brush,
                    text = stringResource(R.string.about_phylopic_visit),
                    onClick = { openUrl(ctx, "https://www.phylopic.org/") },
                )
            }

            // 法律 + 链接
            PaleoCard {
                Text(
                    stringResource(R.string.about_legal),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                Spacer(Modifier.height(8.dp))
                LinkRow(
                    icon = Icons.Filled.Description,
                    text = stringResource(R.string.settings_changelog),
                    onClick = onShowChangelog,
                )
                LinkRow(
                    icon = Icons.Filled.PrivacyTip,
                    // P1.6.3 fix: 之前 .let { _ -> ... } 把 settings_about_app 字符串立即丢弃, 显示的是 privacy_title.
                    // 按钮图标是 PrivacyTip, 语义上应是 privacy_title 没错, 但代码逻辑上应该直白.
                    text = stringResource(R.string.privacy_title),
                    onClick = onShowPrivacy,
                )
                LinkRow(
                    icon = Icons.Filled.Code,
                    text = stringResource(R.string.about_github_link),
                    onClick = { openUrl(ctx, "https://github.com/MiniMax719030/PaleoAST") },
                )
                LinkRow(
                    icon = Icons.Filled.Code,
                    text = stringResource(R.string.about_desktop_link),
                    onClick = { openUrl(ctx, "https://github.com/MiniMax719030/PaleoAST") },
                )
            }

            // 版权
            Text(
                stringResource(R.string.about_copyright),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun StatPill(label: String, value: String, tint: Color) {
    Surface(
        color = tint.copy(alpha = 0.10f),
        shape = RoundedCornerShape(8.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = tint)
            Text(
                value,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono, fontWeight = FontWeight.SemiBold),
                color = tint,
            )
        }
    }
}

@Composable
private fun FeatureRow(icon: ImageVector, title: String, desc: String) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Surface(
            color = Teal500.copy(alpha = 0.10f),
            shape = CircleShape,
            modifier = Modifier.size(32.dp),
        ) {
            Icon(
                icon, null,
                tint = Teal500,
                modifier = Modifier.padding(6.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
                desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TechRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun LinkRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
        ) {
            Icon(
                icon, null,
                tint = InfoBlue,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

private fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, url.toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (_: Throwable) {
        // ignore: no browser, no internet
    }
}
