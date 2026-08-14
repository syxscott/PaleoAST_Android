package com.paleoast.android.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.paleoast.android.R
import com.paleoast.android.ui.components.NavDestination
import com.paleoast.android.ui.components.title
import com.paleoast.android.ui.screens.DataViewScreen
import com.paleoast.android.ui.screens.DiversityScreen
import com.paleoast.android.ui.screens.HomeScreen
import com.paleoast.android.ui.screens.MacroEvoScreen
import com.paleoast.android.ui.screens.MorphometricsScreen
import com.paleoast.android.ui.screens.OrdinationScreen
import com.paleoast.android.ui.screens.PhylogenyScreen
import com.paleoast.android.ui.screens.SettingsScreen
import com.paleoast.android.ui.screens.StratigraphyScreen
import com.paleoast.android.ui.screens.AboutScreen
import com.paleoast.android.ui.screens.AdvancedAnalysisScreen
import com.paleoast.android.ui.screens.ChangelogScreen
import com.paleoast.android.ui.screens.PrivacyScreen

/**
 * PaleoAST 根 Composable
 *
 *  - 窄屏 (Compact, < 600dp): 底部 NavigationBar
 *  - 中/宽屏 (Medium / Expanded, ≥ 600dp): NavigationRail (平板)
 */
@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
fun PaleoASTApp(
    themeMode: String = "system",
    onThemeChange: (String) -> Unit = {},
    languageMode: String = "system",
    onLanguageChange: (String) -> Unit = {},
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = context as? androidx.activity.ComponentActivity
    val widthSizeClass = activity?.let {
        androidx.compose.material3.windowsizeclass.calculateWindowSizeClass(it)
    }?.widthSizeClass ?: WindowWidthSizeClass.Compact

    var currentRoute by rememberSaveable { mutableStateOf("home") }

    // 整个 app 包一层 ErrorBoundary — 子屏 (PCA / 高级分析) 抛异常时
    // 不至于闪退整个 app, 而是显示错误面板 + 重试按钮
    com.paleoast.android.ui.components.ErrorBoundary(
        fallbackTitle = "${stringResource(R.string.error_compute)} — ${stringResource(R.string.error_unknown)}",
        onRetry = { currentRoute = "home" },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    // Esc 在非主屏时返回 home
                    if (event.key == Key.Escape && currentRoute != "home") {
                        currentRoute = "home"
                        true
                    } else {
                        false
                    }
                },
        ) {
            when (widthSizeClass) {
                WindowWidthSizeClass.Compact -> CompactLayout(
                    currentRoute,
                    onRouteChange = { currentRoute = it },
                    themeMode = themeMode,
                    onThemeChange = onThemeChange,
                    languageMode = languageMode,
                    onLanguageChange = onLanguageChange,
                )
                else -> ExpandedLayout(
                    currentRoute,
                    onRouteChange = { currentRoute = it },
                    themeMode = themeMode,
                    onThemeChange = onThemeChange,
                    languageMode = languageMode,
                    onLanguageChange = onLanguageChange,
                )
            }
        }
    }
}

@Composable
private fun CompactLayout(
    currentRoute: String,
    onRouteChange: (String) -> Unit,
    themeMode: String,
    onThemeChange: (String) -> Unit,
    languageMode: String,
    onLanguageChange: (String) -> Unit,
) {
    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                primaryDestinations.forEach { dest ->
                    val title = dest.title()
                    NavigationBarItem(
                        selected = currentRoute == dest.route,
                        onClick = { onRouteChange(dest.route) },
                        icon = {
                            Icon(
                                dest.icon,
                                contentDescription = androidx.compose.ui.res.stringResource(com.paleoast.android.R.string.a11y_navigate_to, title),
                                tint = if (currentRoute == dest.route) dest.tint
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        label = { Text(title, style = MaterialTheme.typography.labelSmall) },
                        alwaysShowLabel = false,
                    )
                }
            }
        }
    ) { padding ->
        ContentArea(currentRoute, onRouteChange, padding, themeMode, onThemeChange, languageMode, onLanguageChange)
    }
}

@Composable
private fun ExpandedLayout(
    currentRoute: String,
    onRouteChange: (String) -> Unit,
    themeMode: String,
    onThemeChange: (String) -> Unit,
    languageMode: String,
    onLanguageChange: (String) -> Unit,
) {
    Row(modifier = Modifier.fillMaxSize()) {
        NavigationRail(
            modifier = Modifier.fillMaxHeight(),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            primaryDestinations.forEach { dest ->
                val title = dest.title()
                NavigationRailItem(
                    selected = currentRoute == dest.route,
                    onClick = { onRouteChange(dest.route) },
                    icon = {
                        Icon(
                            dest.icon,
                            contentDescription = androidx.compose.ui.res.stringResource(com.paleoast.android.R.string.a11y_navigate_to, title),
                            tint = if (currentRoute == dest.route) dest.tint
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    label = { Text(title, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }
        Box(modifier = Modifier.fillMaxSize()) {
            ContentArea(currentRoute, onRouteChange, PaddingValues(0.dp), themeMode, onThemeChange, languageMode, onLanguageChange)
        }
    }
}

@Composable
private fun ContentArea(
    currentRoute: String,
    onRouteChange: (String) -> Unit,
    contentPadding: PaddingValues,
    themeMode: String,
    onThemeChange: (String) -> Unit,
    languageMode: String,
    onLanguageChange: (String) -> Unit,
) {
    when (currentRoute) {
        "home" -> HomeScreen(
            onOpenModule = { onRouteChange(it) },
            contentPadding = contentPadding,
        )
        // "pca" route 已废弃 (v0.7.4 删 PCADemoScreen) — 回退到 OrdinationScreen
        "pca" -> OrdinationScreen(contentPadding = contentPadding)
        "data" -> DataViewScreen(contentPadding = contentPadding)
        "statistics" -> OrdinationScreen(contentPadding = contentPadding)
        "morpho" -> MorphometricsScreen(contentPadding = contentPadding)
        "phylogeny" -> PhylogenyScreen(contentPadding = contentPadding)
        "strat" -> StratigraphyScreen(contentPadding = contentPadding)
        "macro" -> MacroEvoScreen(contentPadding = contentPadding)
        "diversity" -> DiversityScreen(contentPadding = contentPadding)
        "advanced" -> AdvancedAnalysisScreen(contentPadding = contentPadding)
        "settings" -> SettingsScreen(
            contentPadding = contentPadding,
            themeMode = themeMode,
            onThemeChange = onThemeChange,
            languageMode = languageMode,
            onLanguageChange = onLanguageChange,
            onOpenAbout = { onRouteChange("about") },
            onOpenChangelog = { onRouteChange("changelog") },
            onOpenPrivacy = { onRouteChange("privacy") },
        )
        "about" -> AboutScreen(
            contentPadding = contentPadding,
            onShowPrivacy = { onRouteChange("privacy") },
            onShowChangelog = { onRouteChange("changelog") },
        )
        "changelog" -> ChangelogScreen(contentPadding = contentPadding)
        "privacy" -> PrivacyScreen(contentPadding = contentPadding)
        else -> Column(modifier = Modifier.fillMaxSize().padding(contentPadding)) {
            Text(currentRoute, style = MaterialTheme.typography.displayMedium)
        }
    }
}

private val primaryDestinations = listOf(
    NavDestination.Home,
    NavDestination.Data,
    NavDestination.Statistics,
    NavDestination.Morpho,
    NavDestination.Phylogeny,
    NavDestination.Stratigraphy,
    NavDestination.MacroEvo,
    NavDestination.Diversity,
    NavDestination.Settings,
)
