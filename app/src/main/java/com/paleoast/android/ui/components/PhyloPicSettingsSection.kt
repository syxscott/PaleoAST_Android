package com.paleoast.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.paleoast.android.R
import com.paleoast.android.data.phylo.LicenseCatalog
import com.paleoast.android.data.phylo.PhyloPicConfig
import com.paleoast.android.ui.theme.InfoBlue
import com.paleoast.android.ui.theme.Mono
import com.paleoast.android.ui.theme.Neutral400
import com.paleoast.android.ui.theme.SuccessGreen
import com.paleoast.android.ui.theme.Teal500
import com.paleoast.android.ui.theme.Teal700

/**
 * v1.6.0+ PhyloPic Settings 子面板
 *
 * 显示在 SettingsScreen "高级" section 下面.
 * 包含:
 *  - 启用 / 禁用网络下载 (Switch)
 *  - 许可筛选 (CC BY / CC BY-SA / CC0 / Public Domain)
 *  - 缓存信息 + 清空按钮
 *  - 状态描述
 */
@Composable
fun PhyloPicSettingsSection(
    config: PhyloPicConfig,
    onConfigChange: (PhyloPicConfig) -> Unit,
    onClearCache: () -> Unit,
    cacheSizeBytes: Long,
    cacheFileCount: Int,
    modifier: Modifier = Modifier,
) {
    var showClearConfirm by remember { mutableStateOf(false) }
    var snackMessage by remember { mutableStateOf<String?>(null) }
    // P1.6.3 fix: 提前 hoist stringResource, 避免在 onClick (非 Composable) 里调用
    val phylopicClearedMessage = stringResource(R.string.settings_phylopic_cleared_toast)

    PaleoCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                color = Teal500.copy(alpha = 0.12f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.size(36.dp),
            ) {
                Icon(Icons.Filled.Brush, null, tint = Teal500, modifier = Modifier.padding(8.dp))
            }
            Spacer(Modifier.size(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.settings_phylopic_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                    stringResource(R.string.settings_phylopic_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Status row
        Surface(
            color = if (config.enabled) SuccessGreen.copy(alpha = 0.12f)
            else Neutral400.copy(alpha = 0.12f),
            shape = RoundedCornerShape(6.dp),
        ) {
            Text(
                text = if (config.enabled) stringResource(R.string.settings_phylopic_status_enabled)
                else stringResource(R.string.settings_phylopic_status_disabled),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = if (config.enabled) SuccessGreen else Neutral400,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }

        Spacer(Modifier.height(14.dp))

        // 启用开关
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.settings_phylopic_enable),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                )
                Text(
                    stringResource(R.string.settings_phylopic_enable_desc),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = config.enabled,
                onCheckedChange = { onConfigChange(config.copy(enabled = it)) },
            )
        }

        Spacer(Modifier.height(14.dp))

        // 许可筛选
        Text(
            stringResource(R.string.settings_phylopic_licenses),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
        )
        Text(
            stringResource(R.string.settings_phylopic_licenses_desc),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LicenseCatalog.ALL.forEach { license ->
                LicenseToggleRow(
                    license = license,
                    checked = license in config.allowedLicenses,
                    onToggle = { checked ->
                        val updated = if (checked) {
                            config.allowedLicenses + license
                        } else {
                            config.allowedLicenses - license
                        }
                        onConfigChange(config.copy(allowedLicenses = updated))
                    },
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // 缓存信息
        Text(
            stringResource(R.string.settings_phylopic_cache_label),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(
                R.string.settings_phylopic_cache_size_format,
                humanSize(cacheSizeBytes),
                cacheFileCount,
            ),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (config.lastSyncAt > 0L) {
            Text(
                stringResource(
                    R.string.settings_phylopic_last_sync,
                    config.lastSyncRelative(),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        FilledTonalButton(onClick = { showClearConfirm = true }) {
            Icon(Icons.Filled.Delete, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.size(4.dp))
            Text(stringResource(R.string.settings_phylopic_cache_clear))
        }

        // 一次性提示
        snackMessage?.let { msg ->
            Spacer(Modifier.height(6.dp))
            Surface(
                color = InfoBlue.copy(alpha = 0.12f),
                shape = RoundedCornerShape(6.dp),
            ) {
                Text(
                    msg,
                    style = MaterialTheme.typography.labelSmall,
                    color = InfoBlue,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(stringResource(R.string.settings_phylopic_clear_confirm_title)) },
            text = { Text(stringResource(R.string.settings_phylopic_clear_confirm_message)) },
            confirmButton = {
                TextButton(onClick = {
                    onClearCache()
                    showClearConfirm = false
                    // P1.6.3 fix: 硬编码 "已清空" → getString (R.string 已经在外层注册)
                    snackMessage = phylopicClearedMessage  // override on next state update
                }) {
                    Text(
                        stringResource(R.string.settings_phylopic_clear_confirm_action),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun LicenseToggleRow(
    license: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Surface(
        onClick = { onToggle(!checked) },
        color = if (checked) Teal500.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Icon(
                imageVector = if (checked) Icons.Filled.Check else Icons.Filled.Close,
                contentDescription = null,
                tint = if (checked) Teal700 else Neutral400,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.size(8.dp))
            Text(
                text = licenseLabel(license),
                style = MaterialTheme.typography.bodySmall,
                color = if (checked) Teal700 else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun licenseLabel(license: String): String = when (license) {
    LicenseCatalog.CC_BY_3 -> stringResource(R.string.phylopic_license_cc_by_3)
    LicenseCatalog.CC_BY_SA_3 -> stringResource(R.string.phylopic_license_cc_by_sa_3)
    LicenseCatalog.CC_BY_4 -> stringResource(R.string.phylopic_license_cc_by_4)
    LicenseCatalog.CC_BY_SA_4 -> stringResource(R.string.phylopic_license_cc_by_sa_4)
    LicenseCatalog.CC0_1 -> stringResource(R.string.phylopic_license_cc0)
    LicenseCatalog.PUBLIC_DOMAIN -> stringResource(R.string.phylopic_license_public_domain)
    else -> license
}

private fun humanSize(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "%.1f KB".format(bytes / 1024.0)
    bytes < 1024L * 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    else -> "%.2f GB".format(bytes / (1024.0 * 1024.0 * 1024.0))
}
