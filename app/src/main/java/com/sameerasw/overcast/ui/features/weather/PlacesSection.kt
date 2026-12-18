package com.sameerasw.overcast.ui.features.weather

import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material3.Icon
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.components.WeatherIcon
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.extra.PlaceConditions
import com.sameerasw.overcast.weather.extra.PlacesRepository
import com.sameerasw.overcast.weather.location.WeatherPlace
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import kotlinx.coroutines.CancellationException

@Composable
internal fun MenuLocationCard(
    snapshot: WeatherSnapshot,
    units: WeatherUnits,
    palette: WeatherPalette,
    onOpenPicker: () -> Unit,
    onSelect: (WeatherPlace) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val placesVisible = MainSection.PLACES in rememberVisibleSections()
    var places by remember { mutableStateOf<List<PlaceConditions>>(emptyList()) }
    LaunchedEffect(snapshot.updatedAt, placesVisible) {
        places = try {
            if (placesVisible) PlacesRepository.saved(context) else emptyList()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            places
        }
    }
    val expandedByDefault = remember {
        val settings = SettingsRepository(context)
        !settings.isLocationAtTopEnabled() && settings.isLocationsExpandedByDefault()
    }
    var expanded by rememberSaveable { mutableStateOf(expandedByDefault) }
    RoundedCardContainer(cornerRadius = 24.dp, spacing = 2.dp) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Surface(
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    onOpenPicker()
                },
                color = palette.card,
                shape = MaterialTheme.shapes.extraSmall,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Icon(painterResource(R.drawable.rounded_location_on_24), contentDescription = null, tint = palette.accent, modifier = Modifier.size(24.dp))
                    Text(placeName(snapshot), color = palette.onBase, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (places.isNotEmpty()) {
                Surface(
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        expanded = !expanded
                    },
                    color = palette.card,
                    shape = MaterialTheme.shapes.extraSmall,
                    modifier = Modifier.width(64.dp).fillMaxHeight(),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painterResource(if (expanded) R.drawable.rounded_keyboard_arrow_up_24 else R.drawable.rounded_keyboard_arrow_down_24),
                            contentDescription = stringResource(R.string.places_title),
                            tint = palette.onBase,
                        )
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = expanded && places.isNotEmpty(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                places.forEach { item ->
                    val current = item.place.name == snapshot.locationName
                    Surface(
                        onClick = {
                            HapticUtil.performVirtualKeyHaptic(view)
                            if (!current) onSelect(item.place)
                        },
                        color = if (current) palette.accent.copy(alpha = 0.14f).compositeOver(palette.card) else palette.card,
                        shape = MaterialTheme.shapes.extraSmall,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                item.place.name,
                                color = palette.onBase,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            WeatherIcon(item.condition, item.isDay, palette.accent, Modifier.size(26.dp))
                            Text(
                                WeatherFormat.temperature(item.tempC, units.temperature),
                                color = palette.onBase,
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                }
                Surface(
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        onOpenPicker()
                    },
                    color = palette.card,
                    shape = MaterialTheme.shapes.extraSmall,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(painterResource(R.drawable.rounded_search_24), contentDescription = null, tint = palette.accent, modifier = Modifier.size(24.dp))
                        Text(stringResource(R.string.action_search), color = palette.onBase, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}
