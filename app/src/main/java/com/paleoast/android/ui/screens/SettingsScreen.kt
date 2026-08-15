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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.paleoast.android.data.AppRepository
import com.paleoast.android.data.PreferencesRepository
import com.paleoast.android.data.phylo.PhyloPicConfig
import com.paleoast.android.data.phylo.PhyloPicRepository
import com.paleoast.android.ui.CoreStatus
import com.paleoast.android.ui.components.PaleoCard
import com.paleoast.android.ui.components.PhyloPicSettingsSection
import com.paleoast.android.ui.components.ScreenHeader
import com.paleoast.android.ui.theme.Amber500
import com.paleoast.android.ui.theme.InfoBlue
import com.paleoast.android.ui.theme.Mono
import com.paleoast.android.ui.theme.Teal400
import com.paleoast.android.ui.theme.Teal500
import com.paleoast.android.ui.theme.Teal600
import kotlinx.coroutines.launch
import java.io.File

/**
 * 设置 — 内核信息 / 主题 / 语言 / 数据管理 / 关于
 */
@Composable
fun SettingsScreen(
    contentPadding: PaddingValues = PaddingValues(0.dp),
    themeMode: String = "system",
    onThemeChange: (String) -> Unit = {},
    languageMode: String = "system",
    onLanguageChange: (String) -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenChangelog: () -> Unit = {},
    onOpenPrivacy: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    // v0.9.0+ (Phase 1): 弃 Python kernel, 用静态 CoreStatus
    val coreStatus = remember { CoreStatus() }
    var refreshing by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    // v1.6.0+ PhyloPic config 持久化
    val phylopicConfig by PreferencesRepository.phylopicConfigFlow()
        .collectAsState(initial = PhyloPicConfig.DEFAULT)
    var cacheSizeBytes by remember { mutableStateOf(0L) }
    var cacheFileCount by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        // 拉一次 cache 统计
        cacheSizeBytes = PhyloPicRepository.cacheSizeBytes()
        cacheFileCount = (PhyloPicRepository.cache()?.cacheDir?.listFiles()?.size ?: 0) +
            (PhyloPicRepository.cache()?.let {
                File(it.cacheDir, "meta").listFiles()?.size ?: 0
            } ?: 0)
    }

    Column(modifier = Modifier.fillMaxSize().padding(contentPadding).verticalScroll(scroll)) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            ScreenHeader(
                icon = Icons.Filled.Settings,
                iconTint = Teal400,
                title = stringResource(R.string.settings_title),
                subtitle = stringResource(R.string.settings_subtitle),
            )
        }
        Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // v0.9.0+: 算法核心信息 (取代 Python kernel info)
            PaleoCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = Teal500.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(Icons.Filled.Info, null, tint = Teal500, modifier = Modifier.padding(8.dp))
                    }
                    Spacer(Modifier.size(12.dp))
                    Column {
                        Text(
                            stringResource(R.string.settings_core_title),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            stringResource(R.string.settings_core_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Box(modifier = Modifier.weight(1f))
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                refreshing = true
                                kotlinx.coroutines.delay(300)
                                refreshing = false
                            }
                        },
                    ) {
                        Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(stringResource(R.string.settings_refresh))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KernelInfo(stringResource(R.string.settings_kernel_label_runtime), coreStatus.runtime, Teal500)
                    KernelInfo(stringResource(R.string.settings_kernel_label_math), coreStatus.mathBackend.removePrefix("Apache "), Amber500)
                    KernelInfo(stringResource(R.string.settings_kernel_label_progress), coreStatus.progressLabel, InfoBlue)
                    KernelInfo(stringResource(R.string.settings_kernel_label_version), coreStatus.version, Teal600)
                }
            }
            // 主题
            PaleoCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = Teal500.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(Icons.Filled.DarkMode, null, tint = Teal500, modifier = Modifier.padding(8.dp))
                    }
                    Spacer(Modifier.size(12.dp))
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            stringResource(R.string.settings_theme_title),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            stringResource(R.string.settings_theme_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeChip(stringResource(R.string.theme_light), "light", themeMode, Icons.Filled.LightMode) { onThemeChange("light") }
                    ThemeChip(stringResource(R.string.theme_dark), "dark", themeMode, Icons.Filled.DarkMode) { onThemeChange("dark") }
                    ThemeChip(stringResource(R.string.settings_theme_system_short), "system", themeMode, Icons.Filled.Smartphone) { onThemeChange("system") }
                }
            }
            // 语言
            PaleoCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = Teal500.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(Icons.Filled.Language, null, tint = Teal500, modifier = Modifier.padding(8.dp))
                    }
                    Spacer(Modifier.size(12.dp))
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            stringResource(R.string.settings_language_title),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            stringResource(R.string.settings_language_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LanguageChip(stringResource(R.string.settings_language_follow_system), "system", languageMode) { onLanguageChange("system") }
                    LanguageChip(stringResource(R.string.settings_language_zh), "zh", languageMode) { onLanguageChange("zh") }
                    LanguageChip(stringResource(R.string.settings_language_en), "en", languageMode) { onLanguageChange("en") }
                }
            }
            // 数据
            PaleoCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = Teal500.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(Icons.Filled.Storage, null, tint = Teal500, modifier = Modifier.padding(8.dp))
                    }
                    Spacer(Modifier.size(12.dp))
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            stringResource(R.string.settings_data_title),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            stringResource(R.string.settings_data_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                FilledTonalButton(onClick = { showClearConfirm = true }) {
                    Text(stringResource(R.string.settings_data_clear))
                }
            }
            // v1.6.0+ PhyloPic 集成面板
            PhyloPicSettingsSection(
                config = phylopicConfig,
                onConfigChange = { newConfig ->
                    scope.launch {
                        PreferencesRepository.setPhylopicConfig(newConfig)
                        PhyloPicRepository.setConfig(newConfig)
                    }
                },
                onClearCache = {
                    PhyloPicRepository.clearCache()
                    cacheSizeBytes = 0L
                    cacheFileCount = 0
                },
                cacheSizeBytes = cacheSizeBytes,
                cacheFileCount = cacheFileCount,
            )
            // 关于
            PaleoCard {
                Text(
                    stringResource(R.string.settings_about_section),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(
                        R.string.settings_version_value_format,
                        com.paleoast.android.BuildConfig.VERSION_NAME,
                        coreStatus.version,
                    ),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                SettingsNavRow(
                    icon = Icons.Filled.Info,
                    text = stringResource(R.string.settings_about_app),
                    onClick = onOpenAbout,
                )
                Spacer(Modifier.size(6.dp))
                SettingsNavRow(
                    icon = Icons.Filled.Description,
                    text = stringResource(R.string.settings_changelog),
                    onClick = onOpenChangelog,
                )
                Spacer(Modifier.size(6.dp))
                SettingsNavRow(
                    icon = Icons.Filled.PrivacyTip,
                    text = stringResource(R.string.settings_privacy_short),
                    onClick = onOpenPrivacy,
                )
            }
            Spacer(Modifier.height(20.dp))
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(stringResource(R.string.settings_clear_confirm_title)) },
            text = { Text(stringResource(R.string.settings_clear_confirm_message)) },
            confirmButton = {
                TextButton(onClick = {
                    AppRepository.clearData()
                    showClearConfirm = false
                }) {
                    Text(
                        stringResource(R.string.settings_clear_confirm_action),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(R.string.settings_clear_confirm_cancel))
                }
            },
        )
    }
}

@Composable
private fun SettingsNavRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    onClick: () -> Unit,
) {
    androidx.compose.material3.Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Icon(icon, null, tint = Teal500, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(10.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Icon(
                Icons.Filled.ChevronRight,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * v0.9.0+ (Phase 1): CoreStatus 定义在 com.paleoast.android.ui.CoreStatus (共享)
 */

@Composable
private fun KernelInfo(label: String, value: String, tint: androidx.compose.ui.graphics.Color) {
    Surface(
        color = tint.copy(alpha = 0.10f),
        shape = RoundedCornerShape(8.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = tint)
            Text(value, style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono), color = tint)
        }
    }
}

@Composable
private fun ThemeChip(
    label: String,
    mode: String,
    currentMode: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    val selected = mode == currentMode
    Surface(
        color = if (selected) Teal500.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(8.dp),
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Icon(
                icon, null,
                tint = if (selected) Teal500 else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.size(6.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = if (selected) Teal500 else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun LanguageChip(
    label: String,
    mode: String,
    currentMode: String,
    onClick: () -> Unit,
) {
    val selected = mode == currentMode
    Surface(
        color = if (selected) Teal500.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(8.dp),
        onClick = onClick,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            color = if (selected) Teal500 else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}
