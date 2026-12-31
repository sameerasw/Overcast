package com.sameerasw.overcast.ui.activities

import com.sameerasw.overcast.ui.features.weather.rememberHiddenAlertIds
import com.sameerasw.overcast.utils.HapticUtil
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.BuildConfig
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.supporter.SupporterSection
import com.sameerasw.overcast.ui.components.ContributeSection
import com.sameerasw.overcast.ui.components.SettingsScaffold
import com.sameerasw.overcast.ui.components.SupportBanner
import com.sameerasw.overcast.ui.components.dialogs.AboutSection
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.ui.features.globe.SceneGlobeScreen
import com.sameerasw.overcast.ui.features.weather.SettingsPage
import com.sameerasw.overcast.ui.features.weather.SettingsPageList
import com.sameerasw.overcast.ui.features.weather.SettingsPageScreen

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val openDeveloperOptions = intent.getBooleanExtra(EXTRA_DEVELOPER_OPTIONS, false) &&
            SettingsRepository(this).isDeveloperModeEnabled()
        setContent {
            var page by rememberSaveable { mutableStateOf(SettingsPage.DEVELOPER.takeIf { openDeveloperOptions }) }
            var showGlobe by rememberSaveable { mutableStateOf(false) }
            val screens = rememberSaveableStateHolder()
            fun goBack() {
                when {
                    showGlobe -> showGlobe = false
                    openDeveloperOptions -> finish()
                    else -> page = null
                }
            }
            BackHandler(enabled = showGlobe || page != null) { goBack() }
            val shownPage = page
            screens.SaveableStateProvider(if (showGlobe) "globe" else shownPage?.name ?: "settings") {
                when {
                    showGlobe -> SceneGlobeScreen(onBack = ::goBack)
                    shownPage != null -> SettingsPageScreen(shownPage, onBack = ::goBack)
                    else -> SettingsScreen(
                        onBack = { finish() },
                        onOpenPage = { page = it },
                        onOpenSceneGlobe = { showGlobe = true },
                    )
                }
            }
        }
    }

    companion object {
        private const val EXTRA_DEVELOPER_OPTIONS = "developer_options"

        fun developerOptionsIntent(context: Context): Intent =
            Intent(context, SettingsActivity::class.java).putExtra(EXTRA_DEVELOPER_OPTIONS, true)
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit, onOpenPage: (SettingsPage) -> Unit, onOpenSceneGlobe: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    var developerMode by remember { mutableStateOf(settings.isDeveloperModeEnabled()) }
    val scrollState = rememberScrollState()

    SettingsScaffold(title = R.string.settings_activity_label, onBack = onBack, scrollState = scrollState) {
        val itemModifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)
        if (!BuildConfig.PLAY_BUILD) {
            SupportBanner(itemModifier)
        }
        if (rememberHiddenAlertIds().isNotEmpty()) {
            val view = LocalView.current
            Button(
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    settings.unhideAlerts()
                },
                modifier = itemModifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.alerts_unhide))
            }
        }
        SupporterSection(itemModifier)
        ContributeSection(onOpenSceneGlobe, itemModifier)
        Spacer(Modifier.height(16.dp))
        SettingsPageList(developerMode, onOpenPage, itemModifier)
        Spacer(Modifier.height(32.dp))
        RoundedCardContainer(modifier = Modifier.padding(horizontal = 16.dp)) {
            AboutSection(
                scrollState = scrollState,
                onAvatarLongClick = {
                    developerMode = !developerMode
                    settings.setDeveloperModeEnabled(developerMode)
                    Toast.makeText(
                        context,
                        if (developerMode) R.string.developer_options_enabled else R.string.developer_options_disabled,
                        Toast.LENGTH_SHORT,
                    ).show()
                },
            )
        }
    }
}
