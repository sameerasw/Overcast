package com.sameerasw.overcast.ui.features.weather

import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.ui.core.sheets.OvercastBottomSheet
import com.sameerasw.overcast.utils.HapticUtil
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private val MOVABLE_TABS = WeatherTab.entries - WeatherTab.HOME

private fun SettingsRepository.tabOrder(): List<WeatherTab> {
    val saved = getTabOrder().mapNotNull { name -> MOVABLE_TABS.firstOrNull { it.name == name } }.distinct()
    return saved + (MOVABLE_TABS - saved.toSet())
}

@Composable
internal fun rememberTabOrder(): List<WeatherTab> {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    var order by remember { mutableStateOf(settings.tabOrder()) }
    DisposableEffect(settings) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> order = settings.tabOrder() }
        settings.registerChangeListener(listener)
        onDispose { settings.unregisterChangeListener(listener) }
    }
    return order
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TabOrderSheet(available: List<WeatherTab>, onDismissRequest: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val settings = remember { SettingsRepository(context) }
    val entries = remember { mutableStateListOf<WeatherTab>().apply { addAll(available - WeatherTab.HOME) } }
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        if (from.index in entries.indices && to.index in entries.indices) {
            entries.add(to.index, entries.removeAt(from.index))
            HapticUtil.performSliderHaptic(view)
        }
    }

    fun commit() {
        val moved = entries.iterator()
        val order = settings.tabOrder().map { if (it in entries) moved.next() else it }
        settings.setTabOrder(order.map { it.name })
    }

    OvercastBottomSheet(onDismissRequest = onDismissRequest) {
        Text(
            stringResource(R.string.reorder_tabs_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 24.dp, bottom = 16.dp),
        )
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(entries, key = { it.name }) { tab ->
                ReorderableItem(reorderState, key = tab.name) { dragging ->
                    val index = entries.indexOf(tab)
                    val top = if (dragging || index == 0) 24.dp else 4.dp
                    val bottom = if (dragging || index == entries.lastIndex) 24.dp else 4.dp
                    ListItem(
                        headlineContent = { Text(stringResource(tab.titleRes)) },
                        trailingContent = {
                            val earlier = stringResource(R.string.spoken_move_earlier)
                            val later = stringResource(R.string.spoken_move_later)
                            fun move(label: String, by: Int): CustomAccessibilityAction? {
                                if (index + by !in entries.indices) return null
                                return CustomAccessibilityAction(label) {
                                    entries.add(index + by, entries.removeAt(index))
                                    commit()
                                    true
                                }
                            }
                            IconButton(
                                onClick = {},
                                modifier = Modifier
                                    .semantics { customActions = listOfNotNull(move(earlier, -1), move(later, 1)) }
                                    .draggableHandle(
                                        onDragStarted = { HapticUtil.performVirtualKeyHaptic(view) },
                                        onDragStopped = { commit() },
                                    ),
                            ) {
                                Icon(
                                    painterResource(R.drawable.rounded_drag_handle_24),
                                    contentDescription = "${stringResource(tab.titleRes)}, ${stringResource(R.string.content_desc_drag_reorder)}",
                                    modifier = Modifier.size(24.dp),
                                )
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
