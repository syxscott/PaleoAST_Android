package com.paleoast.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.paleoast.android.R
import com.paleoast.android.ui.components.PaleoCard
import com.paleoast.android.ui.components.ScreenHeader
import com.paleoast.android.ui.theme.SuccessGreen
import com.paleoast.android.ui.theme.Teal700

/**
 * PrivacyScreen — 隐私政策 (从 docs/PRIVACY.md 同步)
 *
 * PaleoAST Android 100% 离线, 不收集任何数据.
 * 这一点是这个 app 最重要的承诺, 单独一个屏幕强调.
 */
@Composable
fun PrivacyScreen(
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val scroll = rememberScrollState()
    Column(
        modifier = Modifier.fillMaxSize().padding(contentPadding).verticalScroll(scroll),
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            ScreenHeader(
                icon = Icons.Filled.PrivacyTip,
                iconTint = SuccessGreen,
                title = stringResource(R.string.privacy_title),
                subtitle = stringResource(R.string.privacy_subtitle),
            )
        }
        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 大字承诺
            Surface(
                color = SuccessGreen.copy(alpha = 0.08f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        stringResource(R.string.privacy_offline_badge),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = SuccessGreen,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.privacy_offline_desc),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            PaleoCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    SectionTitle(stringResource(R.string.privacy_network))
                    Text(
                        stringResource(R.string.privacy_network_desc),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            PaleoCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    SectionTitle(stringResource(R.string.privacy_storage))
                    Text(
                        stringResource(R.string.privacy_storage_desc),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            PaleoCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    SectionTitle(stringResource(R.string.privacy_analytics))
                    Text(
                        stringResource(R.string.privacy_analytics_desc),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            PaleoCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    SectionTitle(stringResource(R.string.privacy_dependencies))
                    Text(
                        stringResource(R.string.privacy_dependencies_desc),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            PaleoCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    SectionTitle(stringResource(R.string.privacy_opensource))
                    Text(
                        stringResource(R.string.privacy_opensource_desc),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        color = Teal700,
    )
    Spacer(Modifier.height(6.dp))
}
