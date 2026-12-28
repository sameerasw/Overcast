package com.sameerasw.overcast.ui.features.weather

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.core.cards.SettingIcon
import com.sameerasw.overcast.ui.core.sheets.OvercastBottomSheet
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.widget.StackPage
import com.sameerasw.overcast.weather.widget.StackPages
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private const val DIVIDER_KEY = "hidden_pages"
private const val HIDDEN_ALPHA = 0.5f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StackPagesSheet(initial: StackPages, onChange: (StackPages) -> Unit, onDismissRequest: () -> Unit) {
    val view = LocalView.current
    var entries by remember { mutableStateOf(initial.entries) }
    val listState = rememberLazyListState()

    fun commit(pages: StackPages) {
        entries = pages.entries
        onChange(pages)
    }

    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        if (from.index in entries.indices && to.index in entries.indices) {
            entries = entries.moved(from.index, to.index)
            HapticUtil.performSliderHaptic(view)
        }
    }

    OvercastBottomSheet(onDismissRequest = onDismissRequest) {
        Text(
            stringResource(R.string.widget_config_pages),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 24.dp, bottom = 16.dp),
        )
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(entries, key = { it?.name ?: DIVIDER_KEY }) { page ->
                ReorderableItem(reorderState, key = page?.name ?: DIVIDER_KEY) { dragging ->
                    if (page == null) {
                        Text(
                            stringResource(R.string.widget_pages_hidden),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 16.dp, bottom = 8.dp),
                        )
                    } else {
                        PageRow(
                            page = page,
                            entries = entries,
                            dragging = dragging,
                            onToggle = {
                                HapticUtil.performVirtualKeyHaptic(view)
                                commit(StackPages.from(entries).toggle(page))
                            },
                            onMove = { from, to -> commit(StackPages.from(entries.moved(from, to))) },
                            onDrop = { commit(StackPages.from(entries)) },
                        )
                    }
                }
            }
        }
    }
}

private fun List<StackPage?>.moved(from: Int, to: Int): List<StackPage?> = toMutableList().apply { add(to, removeAt(from)) }

@Composable
private fun ReorderableCollectionItemScope.PageRow(
    page: StackPage,
    entries: List<StackPage?>,
    dragging: Boolean,
    onToggle: () -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    onDrop: () -> Unit,
) {
    val view = LocalView.current
    val index = entries.indexOf(page)
    val divider = entries.indexOf(null)
    val visible = index < divider
    val title = stringResource(page.titleRes)
    val top = if (dragging || entries.getOrNull(index - 1) == null) 24.dp else 4.dp
    val bottom = if (dragging || entries.getOrNull(index + 1) == null) 24.dp else 4.dp
    val contentAlpha = Modifier.alpha(if (visible) 1f else HIDDEN_ALPHA)
    ListItem(
        headlineContent = { Text(title, modifier = contentAlpha) },
        leadingContent = { Box(contentAlpha) { SettingIcon(page.iconRes, contentDescription = null) } },
        trailingContent = {
            val earlier = stringResource(R.string.spoken_move_earlier)
            val later = stringResource(R.string.spoken_move_later)
            fun move(label: String, by: Int): CustomAccessibilityAction? {
                if (entries.getOrNull(index + by) == null) return null
                return CustomAccessibilityAction(label) {
                    onMove(index, index + by)
                    true
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggle, enabled = !visible || divider > 1) {
                    Icon(
                        painterResource(if (visible) R.drawable.rounded_visibility_24 else R.drawable.rounded_visibility_off_24),
                        contentDescription = "$title, ${stringResource(if (visible) R.string.widget_page_hide else R.string.widget_page_show)}",
                    )
                }
                IconButton(
                    onClick = {},
                    modifier = Modifier
                        .semantics { customActions = listOfNotNull(move(earlier, -1), move(later, 1)) }
                        .draggableHandle(
                            onDragStarted = { HapticUtil.performVirtualKeyHaptic(view) },
                            onDragStopped = { onDrop() },
                        ),
                ) {
                    Icon(
                        painterResource(R.drawable.rounded_drag_handle_24),
                        contentDescription = "$title, ${stringResource(R.string.content_desc_drag_reorder)}",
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
