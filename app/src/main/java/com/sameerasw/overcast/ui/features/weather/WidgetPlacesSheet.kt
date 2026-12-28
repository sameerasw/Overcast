package com.sameerasw.overcast.ui.features.weather

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.core.cards.IconToggleItem
import com.sameerasw.overcast.ui.core.cards.SettingIcon
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.ui.core.sheets.OvercastBottomSheet
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.DemoMode
import com.sameerasw.overcast.weather.location.WeatherPlaces
import com.sameerasw.overcast.weather.widget.MAX_WIDGET_PLACES
import com.sameerasw.overcast.weather.widget.WidgetLocation
import com.sameerasw.overcast.weather.widget.withPlaces
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
internal fun widgetLocationName(location: WidgetLocation): String = when (location) {
    WidgetLocation.App -> stringResource(R.string.widget_location_app)
    WidgetLocation.Device -> stringResource(R.string.weather_location_device)
    is WidgetLocation.Place -> DemoMode.name(location.place.name)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WidgetPlacesSheet(places: List<WidgetLocation>, onChange: (List<WidgetLocation>) -> Unit, onAdd: () -> Unit, onDismissRequest: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val saved = remember(places) { WeatherPlaces(context).saved().map { WidgetLocation.Place(it) } }
    val withSaved = places.withPlaces(saved)
    var entries by remember(places) { mutableStateOf(places) }
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        if (from.index in entries.indices && to.index in entries.indices) {
            entries = entries.moved(from.index, to.index)
            HapticUtil.performSliderHaptic(view)
        }
    }

    OvercastBottomSheet(onDismissRequest = onDismissRequest) {
        Text(
            stringResource(R.string.widget_config_places),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 24.dp, bottom = 16.dp),
        )
        RoundedCardContainer(modifier = Modifier.padding(horizontal = 16.dp), spacing = 2.dp, cornerRadius = 24.dp) {
            IconToggleItem(
                iconRes = R.drawable.rounded_location_on_24,
                title = stringResource(R.string.widget_places_add),
                enabled = places.size < MAX_WIDGET_PLACES,
                showToggle = false,
                onClick = onAdd,
            )
            if (saved.isNotEmpty()) {
                IconToggleItem(
                    iconRes = R.drawable.rounded_bookmark_24,
                    title = stringResource(R.string.widget_places_add_saved),
                    enabled = withSaved.size > places.size,
                    showToggle = false,
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        onChange(withSaved)
                    },
                )
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            itemsIndexed(entries, key = { _, location -> location.key }) { index, location ->
                ReorderableItem(reorderState, key = location.key) { dragging ->
                    val name = widgetLocationName(location)
                    val top = if (dragging || index == 0) 24.dp else 4.dp
                    val bottom = if (dragging || index == entries.lastIndex) 24.dp else 4.dp
                    val earlier = stringResource(R.string.spoken_move_earlier)
                    val later = stringResource(R.string.spoken_move_later)
                    fun move(label: String, by: Int): CustomAccessibilityAction? {
                        if (index + by !in entries.indices) return null
                        return CustomAccessibilityAction(label) {
                            onChange(entries.moved(index, index + by))
                            true
                        }
                    }
                    ListItem(
                        headlineContent = { Text(name) },
                        leadingContent = {
                            SettingIcon(
                                if (location == WidgetLocation.Device) R.drawable.rounded_my_location_24 else R.drawable.rounded_location_on_24,
                                contentDescription = null,
                            )
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        HapticUtil.performVirtualKeyHaptic(view)
                                        onChange(entries - location)
                                    },
                                    enabled = entries.size > 1,
                                ) {
                                    Icon(
                                        painterResource(R.drawable.rounded_close_24),
                                        contentDescription = "$name, ${stringResource(R.string.weather_place_remove_recent)}",
                                    )
                                }
                                IconButton(
                                    onClick = {},
                                    modifier = Modifier
                                        .semantics { customActions = listOfNotNull(move(earlier, -1), move(later, 1)) }
                                        .draggableHandle(
                                            onDragStarted = { HapticUtil.performVirtualKeyHaptic(view) },
                                            onDragStopped = { onChange(entries) },
                                        ),
                                ) {
                                    Icon(
                                        painterResource(R.drawable.rounded_drag_handle_24),
                                        contentDescription = "$name, ${stringResource(R.string.content_desc_drag_reorder)}",
                                    )
                                }
                            }
                        },
                        colors = ListItemDefaults.colors(
                            containerColor = if (dragging) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceBright,
                        ),
                        modifier = Modifier.clip(RoundedCornerShape(top, top, bottom, bottom)),
                    )
                }
            }
        }
    }
}

private fun List<WidgetLocation>.moved(from: Int, to: Int): List<WidgetLocation> = toMutableList().apply { add(to, removeAt(from)) }
