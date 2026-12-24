package com.sameerasw.overcast.ui.features.weather

import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.carousel.CarouselItemScope
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.components.WeatherIcon
import com.sameerasw.overcast.ui.core.sheets.OvercastBottomSheet
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.WeatherIconSlot
import com.sameerasw.overcast.weather.WeatherIconStyle
import com.sameerasw.overcast.weather.icons.IconPackException
import com.sameerasw.overcast.weather.icons.WeatherIconPack
import com.sameerasw.overcast.weather.icons.WeatherIconPacks
import com.sameerasw.overcast.weather.icons.WeatherIconSet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val CYCLE_MS = 3_000L
private const val ICON_PACK_GUIDE_URL = "https://github.com/sameerasw/Overcast/blob/main/docs/ICON_PACKS.md"
private val SLOTS = WeatherIconSlot.entries
private val ZIP_TYPES = arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")

@Composable
fun WeatherIconStyleCarousel(
    selected: WeatherIconSet,
    onSelected: (WeatherIconSet) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val loadedPacks by WeatherIconPacks.packs.collectAsState()
    val packs = loadedPacks.orEmpty()
    val selectedPack = packs.firstOrNull { pack -> pack.styles.any { it.id == selected.id } }
    var importing by remember { mutableStateOf(false) }
    var showImportNotice by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<WeatherIconPack?>(null) }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { WeatherIconPacks.load(context) } }
    // One shared clock so every style shows the same weather at the same moment.
    var slotIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(CYCLE_MS)
            slotIndex = (slotIndex + 1) % SLOTS.size
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        importing = true
        scope.launch {
            try {
                onSelected(WeatherIconPacks.import(context, uri).styles.first())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(context, importErrorText(context, e), Toast.LENGTH_LONG).show()
            } finally {
                importing = false
            }
        }
    }
    val builtIn = WeatherIconStyle.entries

    Column(modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.weather_icon_style_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        IconCarousel(count = builtIn.size + packs.size + 1, itemWidth = 148.dp, height = 156.dp) { index ->
            val pack = packs.getOrNull(index - builtIn.size)
            when {
                index < builtIn.size -> StyleTile(builtIn[index], builtIn[index].label(context), builtIn[index].id == selected.id, slotIndex, 64.dp) {
                    onSelected(builtIn[index])
                }
                pack != null -> {
                    val active = pack.id == selectedPack?.id
                    StyleTile(if (active) selected else pack.styles.first(), pack.name, active, slotIndex, 64.dp) {
                        if (!active) onSelected(pack.styles.first())
                    }
                }
                else -> Tile(selected = false, label = stringResource(R.string.icon_pack_import), onClick = { if (!importing) showImportNotice = true }) {
                    ImportMark(importing)
                }
            }
        }
        if (selectedPack != null) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(selectedPack.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    selectedPack.author?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                IconButton(
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        deleting = selectedPack
                    },
                ) {
                    Icon(painterResource(R.drawable.rounded_delete_24), contentDescription = stringResource(R.string.icon_pack_delete))
                }
            }
            if (selectedPack.styles.size > 1) {
                key(selectedPack.id) {
                    IconCarousel(count = selectedPack.styles.size, itemWidth = 120.dp, height = 124.dp) { index ->
                        val style = selectedPack.styles[index]
                        StyleTile(style, style.label(context), style.id == selected.id, slotIndex, 48.dp) { onSelected(style) }
                    }
                }
            }
        }
    }

    if (showImportNotice) {
        ImportNoticeSheet(
            onChooseFile = {
                showImportNotice = false
                picker.launch(ZIP_TYPES)
            },
            onDismiss = { showImportNotice = false },
        )
    }
    deleting?.let { pack ->
        DeletePackDialog(
            pack = pack,
            onConfirm = {
                onSelected(WeatherIconStyle.Default)
                scope.launch { WeatherIconPacks.delete(context, pack) }
            },
            onDismiss = { deleting = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IconCarousel(count: Int, itemWidth: Dp, height: Dp, content: @Composable CarouselItemScope.(Int) -> Unit) {
    HorizontalMultiBrowseCarousel(
        state = rememberCarouselState { count },
        preferredItemWidth = itemWidth,
        itemSpacing = 8.dp,
        contentPadding = PaddingValues(horizontal = 16.dp),
        modifier = Modifier.fillMaxWidth().height(height),
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CarouselItemScope.StyleTile(style: WeatherIconSet, label: String, selected: Boolean, slotIndex: Int, iconSize: Dp, onClick: () -> Unit) {
    Tile(selected, label, onClick) {
        Crossfade(targetState = slotIndex, animationSpec = tween(500), label = "iconCycle") { current ->
            WeatherIcon(
                slot = SLOTS[current],
                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                style = style,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CarouselItemScope.Tile(selected: Boolean, label: String, onClick: () -> Unit, icon: @Composable ColumnScope.() -> Unit) {
    val view = LocalView.current
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxSize()
            .maskClip(MaterialTheme.shapes.extraLarge)
            .semantics { this.selected = selected }
            .clickable {
                HapticUtil.performVirtualKeyHaptic(view)
                onClick()
            },
    ) {
        Column(
            Modifier.fillMaxSize().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            icon()
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ImportMark(importing: Boolean) {
    if (importing) {
        LoadingIndicator(Modifier.size(64.dp))
    } else {
        Icon(
            painterResource(R.drawable.rounded_download_24),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(12.dp).size(40.dp),
        )
    }
}

@Composable
private fun ImportNoticeSheet(onChooseFile: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    OvercastBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.icon_pack_import), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.icon_pack_notice),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        openUrl(context, ICON_PACK_GUIDE_URL)
                    },
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.icon_pack_guide)) }
                Button(
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        onChooseFile()
                    },
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.icon_pack_choose_file)) }
            }
        }
    }
}

@Composable
private fun DeletePackDialog(pack: WeatherIconPack, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val view = LocalView.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.icon_pack_delete)) },
        text = { Text(stringResource(R.string.icon_pack_delete_message, pack.name)) },
        confirmButton = {
            TextButton(
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    onDismiss()
                    onConfirm()
                },
            ) { Text(stringResource(R.string.icon_pack_delete_action)) }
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

private fun importErrorText(context: Context, error: Exception): String {
    val pack = error as? IconPackException ?: return context.getString(R.string.icon_pack_error)
    return when (pack.reason) {
        IconPackException.Reason.NOT_A_ZIP -> context.getString(R.string.icon_pack_error_zip)
        IconPackException.Reason.TOO_LARGE -> context.getString(R.string.icon_pack_error_size)
        IconPackException.Reason.NO_ICONS -> context.getString(R.string.icon_pack_error_no_icons)
        IconPackException.Reason.BAD_MANIFEST -> context.getString(R.string.icon_pack_error_manifest)
        IconPackException.Reason.MISSING_FILE -> context.getString(R.string.icon_pack_error_missing, pack.detail)
        IconPackException.Reason.UNSUPPORTED_FILE -> context.getString(R.string.icon_pack_error_type, pack.detail)
        IconPackException.Reason.UNREADABLE_IMAGE -> context.getString(R.string.icon_pack_error_image, pack.detail)
    }
}
