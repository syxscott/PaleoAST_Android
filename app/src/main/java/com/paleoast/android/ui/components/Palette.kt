package com.paleoast.android.ui.components

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SsidChart
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.paleoast.android.R
import com.paleoast.android.ui.theme.Amber500
import com.paleoast.android.ui.theme.Amber600
import com.paleoast.android.ui.theme.InfoBlue
import com.paleoast.android.ui.theme.SuccessGreen
import com.paleoast.android.ui.theme.Teal400
import com.paleoast.android.ui.theme.Teal500
import com.paleoast.android.ui.theme.Teal600
import com.paleoast.android.ui.theme.Teal700

/**
 * 导航/分析模块定义
 *
 * `titleRes` 指向 strings.xml 中的 nav_* 键, 在 Composable 中通过 `title()` 解析.
 * 这样 i18n 切换时所有 nav 文案会自动跟随.
 */
enum class NavDestination(
    val route: String,
    @StringRes val titleRes: Int,
    val icon: ImageVector,
    val tint: Color,
) {
    Home("home", R.string.nav_home, Icons.Filled.Hub, Teal500),
    Data("data", R.string.nav_data, Icons.Filled.Storage, Teal600),
    Statistics("statistics", R.string.nav_statistics, Icons.Filled.Analytics, Teal500),
    Morpho("morpho", R.string.nav_morpho, Icons.Filled.Biotech, Teal700),
    Phylogeny("phylogeny", R.string.nav_phylogeny, Icons.Filled.SsidChart, InfoBlue),
    Stratigraphy("strat", R.string.nav_strat, Icons.Filled.Layers, Amber500),
    MacroEvo("macro", R.string.nav_macroevo, Icons.Filled.Timeline, Amber600),
    Diversity("diversity", R.string.nav_diversity, Icons.Filled.Eco, SuccessGreen),
    Settings("settings", R.string.nav_settings, Icons.Filled.Settings, Teal400),
}

@Composable
fun NavDestination.title(): String = stringResource(id = titleRes)
