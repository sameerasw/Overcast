package com.sameerasw.overcast.ui.features.weather

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.components.WeatherIcon
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.extra.PlaceConditions
import com.sameerasw.overcast.weather.location.WeatherPlace
import com.sameerasw.overcast.weather.model.WeatherSnapshot

private val DRAWER_APP_ICON_SIZE = 44.dp
private val CAROUSEL_ITEM_HEIGHT = 64.dp

@OptIn(ExperimentalMaterial3Api::class)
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
    val context = LocalContext.current
    val view = LocalView.current
    val versionName = remember(context) {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        } catch (_: Exception) {
            null
        }
    }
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(DRAWER_APP_ICON_SIZE)
                        .clip(CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painterResource(R.drawable.ic_launcher_background),
                        contentDescription = null,
                        modifier = Modifier.requiredSize(DRAWER_APP_ICON_SIZE * 1.5f),
                    )
                    Image(
                        painterResource(R.drawable.ic_launcher_foreground),
                        contentDescription = null,
                        modifier = Modifier.requiredSize(DRAWER_APP_ICON_SIZE * 1.5f),
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        color = palette.onBase,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!versionName.isNullOrBlank()) {
                        Text(
                            text = "v$versionName",
                            color = palette.onBaseMuted,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.BottomStart,
            ) {
                if (places.isNotEmpty()) {
                    val carouselState = key(places.size) { rememberCarouselState { places.size } }
                    val itemShape = RoundedCornerShape(24.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .layout { measurable, constraints ->
                                val rotatedConstraints = Constraints(
                                    minWidth = constraints.minHeight,
                                    maxWidth = constraints.maxHeight,
                                    minHeight = constraints.minWidth,
                                    maxHeight = constraints.maxWidth,
                                )
                                val placeable = measurable.measure(rotatedConstraints)
                                layout(placeable.height, placeable.width) {
                                    placeable.placeWithLayer(
                                        x = -(placeable.width - placeable.height) / 2,
                                        y = (placeable.width - placeable.height) / 2,
                                    ) {
                                        rotationZ = -90f
                                    }
                                }
                            },
                    ) {
                        HorizontalMultiBrowseCarousel(
                            state = carouselState,
                            preferredItemWidth = CAROUSEL_ITEM_HEIGHT,
                            itemSpacing = 4.dp,
                            modifier = Modifier.fillMaxSize(),
                        ) { index ->
                            val item = places[index]
                            val current = snapshot?.locationName == item.place.name
                            val cardColor = if (current) {
                                palette.accent.copy(alpha = 0.18f).compositeOver(palette.card)
                            } else {
                                palette.card
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .maskClip(itemShape)
                                    .background(cardColor)
                                    .clickable {
                                        HapticUtil.performVirtualKeyHaptic(view)
                                        onSelectPlace(item.place)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .layout { measurable, constraints ->
                                            val rotatedConstraints = Constraints(
                                                minWidth = constraints.minHeight,
                                                maxWidth = constraints.maxHeight,
                                                minHeight = constraints.minWidth,
                                                maxHeight = constraints.maxWidth,
                                            )
                                            val placeable = measurable.measure(rotatedConstraints)
                                            layout(placeable.height, placeable.width) {
                                                placeable.placeWithLayer(
                                                    x = -(placeable.width - placeable.height) / 2,
                                                    y = (placeable.width - placeable.height) / 2,
                                                ) {
                                                    rotationZ = 90f
                                                }
                                            }
                                        }
                                        .padding(horizontal = 16.dp),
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

            Surface(
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    onOpenPicker()
                },
                color = palette.card,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.rounded_location_on_24),
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.action_more),
                        color = palette.onBase,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        painter = painterResource(R.drawable.rounded_arrow_forward_24),
                        contentDescription = null,
                        tint = palette.onBaseMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
