package com.sameerasw.overcast.supporter

import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.core.cards.IconToggleItem
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.ui.features.weather.SectionTitle
import com.sameerasw.overcast.utils.HapticUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private val ICON_SIZE = 56.dp

@Composable
fun SupporterSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    val state by Supporter.state.collectAsState()
    var nothingFound by rememberSaveable { mutableStateOf(false) }
    var enteringOrder by rememberSaveable { mutableStateOf(false) }
    var icon by remember(state.active) { mutableStateOf(AppIcon.current(context)) }

    fun toast(message: Int) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    fun buy() {
        if (activity == null || !Supporter.buy(activity)) toast(R.string.supporter_unavailable)
    }

    LaunchedEffect(Unit) {
        if (!Supporter.isSupporter) Supporter.refresh()
    }

    if (enteringOrder) {
        EarlyBuyerSheet(
            onActivate = {
                enteringOrder = false
                Supporter.activateEarly()
                toast(R.string.supporter_restored)
            },
            onDismiss = { enteringOrder = false },
        )
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionTitle(R.string.supporter_section)
        RoundedCardContainer {
            IconToggleItem(
                iconRes = R.drawable.rounded_heart_smile_24,
                title = stringResource(if (state.active) R.string.supporter_active else R.string.supporter_buy),
                showToggle = false,
                onClick = { if (!state.active && !state.pending) buy() },
                trailingContent = {
                    val label = if (state.pending) stringResource(R.string.supporter_pending) else state.price
                    if (!state.active && label != null) {
                        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                },
            )
            if (!state.active) {
                IconToggleItem(
                    iconRes = R.drawable.rounded_history_24,
                    title = stringResource(R.string.supporter_restore),
                    showToggle = false,
                    onClick = {
                        Supporter.refresh { restored ->
                            scope.launch(Dispatchers.Main) {
                                nothingFound = restored == false
                                toast(
                                    when (restored) {
                                        true -> R.string.supporter_restored
                                        false -> R.string.supporter_none_found
                                        null -> R.string.supporter_unavailable
                                    },
                                )
                            }
                        }
                    },
                )
            }
            if (!state.active && nothingFound) {
                IconToggleItem(
                    iconRes = R.drawable.rounded_heart_smile_24,
                    title = stringResource(R.string.supporter_bought_app),
                    showToggle = false,
                    onClick = { enteringOrder = true },
                )
            }
            AppIconPicker(
                selected = icon,
                unlocked = state.active,
                onSelected = { picked ->
                    if (state.active) {
                        picked.apply(context)
                        icon = picked
                    } else if (picked != AppIcon.DEFAULT && !state.pending) {
                        buy()
                    }
                },
            )
        }
    }
}

@Composable
private fun AppIconPicker(selected: AppIcon, unlocked: Boolean, onSelected: (AppIcon) -> Unit) {
    val view = LocalView.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceBright,
        shape = MaterialTheme.shapes.extraSmall,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(R.string.app_icon_title),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppIcon.entries.forEach { icon ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.alpha(if (unlocked || icon == AppIcon.DEFAULT) 1f else 0.5f),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .border(2.dp, if (icon == selected) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
                                .padding(5.dp)
                                .size(ICON_SIZE)
                                .clip(CircleShape)
                                .clickable(onClickLabel = stringResource(icon.label)) {
                                    HapticUtil.performVirtualKeyHaptic(view)
                                    onSelected(icon)
                                },
                        ) {
                            Image(painterResource(icon.background), contentDescription = null, modifier = Modifier.requiredSize(ICON_SIZE * 1.5f))
                            Image(painterResource(icon.foreground), contentDescription = null, modifier = Modifier.requiredSize(ICON_SIZE * 1.5f))
                        }
                        Text(stringResource(icon.label), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
