package com.sameerasw.overcast.ui.features.globe

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.core.cards.IconToggleItem
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.ui.core.sheets.OvercastBottomSheet
import com.sameerasw.overcast.ui.features.weather.LocationSearchField
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.model.CityResult
import com.sameerasw.overcast.weather.provider.ProviderHttp
import com.sameerasw.overcast.weather.scene.PlaceScene
import com.sameerasw.overcast.weather.scene.nearestTo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ContributeSceneSheet(
    scenes: List<PlaceScene>,
    onDismiss: () -> Unit,
    onContribute: (CityResult) -> Unit,
    onShowExisting: (PlaceScene) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<CityResult>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(query) {
        val trimmed = query.trim()
        message = null
        if (trimmed.isEmpty()) {
            results = emptyList()
            searching = false
            return@LaunchedEffect
        }
        searching = true
        delay(SEARCH_DEBOUNCE_MS)
        try {
            results = ProviderHttp.searchCities(trimmed)
            if (results.isEmpty()) message = R.string.weather_search_no_results
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            results = emptyList()
            message = R.string.scene_contribute_search_failed
        }
        searching = false
    }

    fun close(afterClose: () -> Unit) {
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            onDismiss()
            afterClose()
        }
    }

    OvercastBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        LocationSearchField(
            query = query,
            searching = searching,
            onQueryChange = { query = it },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).padding(horizontal = 16.dp)) {
            if (results.isNotEmpty()) {
                item {
                    RoundedCardContainer {
                        results.forEach { city ->
                            val existing = scenes.nearestTo(city.latitude, city.longitude)
                            IconToggleItem(
                                iconRes = R.drawable.rounded_location_city_24,
                                title = city.name,
                                description = listOf(city.region, city.country).filter { it.isNotBlank() }.distinct().joinToString(", ")
                                    .takeIf { it.isNotBlank() },
                                showToggle = false,
                                onClick = { close { if (existing != null) onShowExisting(existing) else onContribute(city) } },
                                trailingContent = if (existing != null) {
                                    {
                                        Icon(
                                            painter = painterResource(R.drawable.rounded_check_24),
                                            contentDescription = stringResource(R.string.scene_contribute_exists),
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
            }
            message?.let {
                item {
                    Text(
                        text = stringResource(it),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 8.dp),
                    )
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
internal fun ContributeSceneDialog(place: CityResult, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val view = LocalView.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.brand_github), contentDescription = null) },
        title = { Text(place.name) },
        text = { Text(stringResource(R.string.scene_contribute_message)) },
        confirmButton = {
            TextButton(
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    onDismiss()
                    onConfirm()
                },
            ) { Text(stringResource(R.string.scene_contribute_open)) }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    onDismiss()
                },
            ) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}

private const val SEARCH_DEBOUNCE_MS = 400L
