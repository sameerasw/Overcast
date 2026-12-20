package com.sameerasw.overcast.ui.features.weather

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.components.WeatherIcon
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.extra.PlaceConditions
import com.sameerasw.overcast.weather.location.WeatherPlace
import com.sameerasw.overcast.weather.model.WeatherSnapshot

@Composable
internal fun LocationsRevealDrawer(
    snapshot: WeatherSnapshot?,
    places: List<PlaceConditions>,
    units: WeatherUnits,
    palette: WeatherPalette,
    drawerWidth: Dp,
    onOpenPicker: () -> Unit,
    onSelectPlace: (WeatherPlace) -> Unit,
) {
    val view = LocalView.current
    val drawerBackground = lerp(
        palette.base,
        palette.glowSecondary,
        if (palette.isLight) 0.14f else 0.36f,
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(drawerBackground),
    ) {
        Column(
            modifier = Modifier
                .width(drawerWidth)
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.rounded_location_on_24),
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(24.dp),
                )
                Text(
                    text = stringResource(R.string.places_title),
                    color = palette.onBase,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (places.isNotEmpty()) {
                    RoundedCardContainer(cornerRadius = 24.dp, spacing = 2.dp) {
                        places.forEach { item ->
                            val current = snapshot?.locationName == item.place.name
                            Surface(
                                onClick = {
                                    HapticUtil.performVirtualKeyHaptic(view)
                                    onSelectPlace(item.place)
                                },
                                color = if (current) {
                                    palette.accent.copy(alpha = 0.18f).compositeOver(palette.card)
                                } else {
                                    palette.card
                                },
                                shape = MaterialTheme.shapes.extraSmall,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = item.place.name,
                                        color = palette.onBase,
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    WeatherIcon(
                                        condition = item.condition,
                                        isDay = item.isDay,
                                        tint = palette.accent,
                                        modifier = Modifier.size(26.dp),
                                    )
                                    Text(
                                        text = WeatherFormat.temperature(item.tempC, units.temperature),
                                        color = palette.onBase,
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            RoundedCardContainer(cornerRadius = 24.dp, spacing = 2.dp) {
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
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.rounded_search_24),
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = stringResource(
                                if (places.isEmpty()) R.string.weather_choose_location else R.string.action_search,
                            ),
                            color = palette.onBase,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
