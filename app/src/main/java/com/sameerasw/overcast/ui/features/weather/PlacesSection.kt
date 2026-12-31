package com.sameerasw.overcast.ui.features.weather

import androidx.compose.runtime.derivedStateOf
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.BoxWithConstraints
import com.sameerasw.overcast.ui.activities.SettingsActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import android.content.SharedPreferences
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.saveable.rememberSaveable
import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.heightIn
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.ui.components.WeatherIcon
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.ui.modifiers.containHorizontalScroll
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.DemoMode
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.extra.PlaceConditions
import com.sameerasw.overcast.weather.location.WeatherPlace
import com.sameerasw.overcast.weather.model.WeatherError
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.provider.OpenMeteoModels
import com.sameerasw.overcast.weather.provider.WeatherProviders
import com.sameerasw.overcast.weather.scene.NightMoment
import com.sameerasw.overcast.weather.scene.SceneWeather
import kotlinx.coroutines.delay

private val DRAWER_APP_ICON_SIZE = 44.dp
private val CAROUSEL_ITEM_HEIGHT = 64.dp
private val ACTION_BUTTON_SIZE = 64.dp
private val PORTRAIT_ACTION_HEIGHT = 60.dp
private val CURRENT_BORDER = 2.dp

@Composable
internal fun rememberImmersiveMode(): Boolean {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    var enabled by remember { mutableStateOf(settings.isImmersiveModeEnabled()) }
    DisposableEffect(settings) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            enabled = settings.isImmersiveModeEnabled()
        }
        settings.registerChangeListener(listener)
        onDispose { settings.unregisterChangeListener(listener) }
    }
    return enabled
}

@Composable
private fun rememberSelectedWeatherModelLabel(snapshot: WeatherSnapshot?): String {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    var storedProvider by remember { mutableStateOf(settings.getWeatherProvider()) }
    var openMeteoModel by remember { mutableStateOf(settings.getWeatherOpenMeteoModel()) }
    DisposableEffect(settings) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            storedProvider = settings.getWeatherProvider()
            openMeteoModel = settings.getWeatherOpenMeteoModel()
        }
        settings.registerChangeListener(listener)
        onDispose { settings.unregisterChangeListener(listener) }
    }
    val providerId = snapshot?.providerId ?: storedProvider ?: WeatherProviders.default.id
    return if (providerId == "openmeteo" && openMeteoModel != null) {
        OpenMeteoModels.label(openMeteoModel)
    } else {
        providerLabel(providerId)
    }
}

@Composable
internal fun LocationsRevealDrawer(
    snapshot: WeatherSnapshot?,
    places: List<PlaceConditions>,
    units: WeatherUnits,
    palette: WeatherPalette,
    drawerWidth: Dp,
    immersiveMode: Boolean,
    isLandscape: Boolean,
    error: WeatherError?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onShare: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPicker: () -> Unit,
    onSelectPlace: (WeatherPlace) -> Unit,
    onDevice: Boolean,
    onSelectCurrent: () -> Unit,
    onMovePlace: (Int, Int) -> Unit,
) {
    val modelLabel = rememberSelectedWeatherModelLabel(snapshot)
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
        if (immersiveMode && isLandscape) {
            Row(
                modifier = Modifier
                    .width(drawerWidth)
                    .fillMaxHeight()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 6.dp, top = 16.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    DrawerHeader(palette = palette, subtitle = modelLabel)
                    LocationsCarousel(
                        snapshot = snapshot,
                        places = places,
                        units = units,
                        palette = palette,
                        onDevice = onDevice,
                        onSelectPlace = onSelectPlace,
                        onMovePlace = onMovePlace,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                    DrawerCurrentLocationButton(palette = palette, active = onDevice, onClick = onSelectCurrent)
                    DrawerMoreButton(palette = palette, onClick = onOpenPicker)
                }

                DrawerLandscapeActionColumn(
                    refreshing = refreshing,
                    shareEnabled = snapshot != null,
                    palette = palette,
                    onRefresh = onRefresh,
                    onShare = onShare,
                    onOpenSettings = onOpenSettings,
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .width(drawerWidth)
                    .fillMaxHeight()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DrawerHeader(palette = palette, subtitle = modelLabel)

                if (immersiveMode) {
                    DrawerPortraitActionRow(
                        refreshing = refreshing,
                        shareEnabled = snapshot != null,
                        palette = palette,
                        onRefresh = onRefresh,
                        onShare = onShare,
                        onOpenSettings = onOpenSettings,
                    )
                }

                LocationsCarousel(
                    snapshot = snapshot,
                    places = places,
                    units = units,
                    palette = palette,
                    onDevice = onDevice,
                    onSelectPlace = onSelectPlace,
                    onMovePlace = onMovePlace,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )

                DrawerCurrentLocationButton(palette = palette, active = onDevice, onClick = onSelectCurrent)
                DrawerMoreButton(palette = palette, onClick = onOpenPicker)
            }
        }
    }
}

@Composable
internal fun MenuLocationCard(
    snapshot: WeatherSnapshot,
    places: List<PlaceConditions>,
    units: WeatherUnits,
    palette: WeatherPalette,
    onOpenPicker: () -> Unit,
    onSelect: (WeatherPlace) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val shownPlaces = if (MainSection.PLACES in rememberVisibleSections()) places else emptyList()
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
            if (shownPlaces.isNotEmpty()) {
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
                            contentDescription = "${stringResource(R.string.places_title)}, ${stringResource(if (expanded) R.string.action_collapse else R.string.action_expand)}",
                            tint = palette.onBase,
                        )
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = expanded && shownPlaces.isNotEmpty(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                shownPlaces.forEach { item ->
                    val current = item.place.name == snapshot.locationName
                    Surface(
                        onClick = {
                            HapticUtil.performVirtualKeyHaptic(view)
                            onSelect(item.place)
                        },
                        color = if (current) palette.accent.copy(alpha = 0.14f).compositeOver(palette.card) else palette.card,
                        shape = MaterialTheme.shapes.extraSmall,
                        modifier = Modifier.fillMaxWidth().semantics { selected = current },
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                DemoMode.name(item.place.name),
                                color = palette.onBase,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            WeatherIcon(item.condition, item.isDay, palette.accent, Modifier.size(26.dp), contentDescription = conditionLabel(context, item.condition))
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

@Composable
private fun rememberPlacePalette(item: PlaceConditions, screen: WeatherPalette): WeatherPalette =
    remember(item.condition, item.isDay, screen.isLight) { WeatherPalette.from(item.condition, item.isDay, screen.isLight) }

@Composable
private fun DrawerHeader(
    palette: WeatherPalette,
    subtitle: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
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
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = palette.onBaseMuted,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DrawerSettingsButton(palette: WeatherPalette, onOpenSettings: () -> Unit, modifier: Modifier) {
    val view = LocalView.current
    Surface(color = palette.card, shape = MaterialTheme.shapes.extraSmall, modifier = modifier) {
        Box(
            modifier = Modifier.combinedClickable(
                role = Role.Button,
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    onOpenSettings()
                },
                onLongClick = {
                    HapticUtil.performUIHaptic(view)
                    if (SettingsRepository(view.context).isDeveloperModeEnabled()) {
                        view.context.startActivity(SettingsActivity.developerOptionsIntent(view.context))
                    } else {
                        onOpenSettings()
                    }
                },
            ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.rounded_settings_24),
                contentDescription = stringResource(R.string.weather_open_settings),
                tint = palette.accent,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun DrawerPortraitActionRow(
    refreshing: Boolean,
    shareEnabled: Boolean,
    palette: WeatherPalette,
    onRefresh: () -> Unit,
    onShare: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val view = LocalView.current
    RoundedCardContainer(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 24.dp,
        spacing = 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(PORTRAIT_ACTION_HEIGHT),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Surface(
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    onRefresh()
                },
                color = palette.card,
                shape = MaterialTheme.shapes.extraSmall,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    RefreshIcon(refreshing, palette.accent)
                }
            }
            if (shareEnabled) {
                Surface(
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        onShare()
                    },
                    color = palette.card,
                    shape = MaterialTheme.shapes.extraSmall,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.rounded_share_24),
                            contentDescription = stringResource(R.string.share_action),
                            tint = palette.accent,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
            DrawerSettingsButton(palette, onOpenSettings, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun DrawerLandscapeActionColumn(
    refreshing: Boolean,
    shareEnabled: Boolean,
    palette: WeatherPalette,
    onRefresh: () -> Unit,
    onShare: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val view = LocalView.current
    Column(
        modifier = Modifier.fillMaxHeight(),
        verticalArrangement = Arrangement.Bottom,
    ) {
        RoundedCardContainer(
            modifier = Modifier.width(ACTION_BUTTON_SIZE),
            cornerRadius = 24.dp,
            spacing = 2.dp,
        ) {
            Surface(
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    onRefresh()
                },
                color = palette.card,
                shape = MaterialTheme.shapes.extraSmall,
                modifier = Modifier.size(ACTION_BUTTON_SIZE),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    RefreshIcon(refreshing, palette.accent)
                }
            }
            if (shareEnabled) {
                Surface(
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        onShare()
                    },
                    color = palette.card,
                    shape = MaterialTheme.shapes.extraSmall,
                    modifier = Modifier.size(ACTION_BUTTON_SIZE),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.rounded_share_24),
                            contentDescription = stringResource(R.string.share_action),
                            tint = palette.accent,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
            DrawerSettingsButton(palette, onOpenSettings, Modifier.size(ACTION_BUTTON_SIZE))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LocationsCarousel(
    snapshot: WeatherSnapshot?,
    places: List<PlaceConditions>,
    units: WeatherUnits,
    palette: WeatherPalette,
    onDevice: Boolean,
    onSelectPlace: (WeatherPlace) -> Unit,
    onMovePlace: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val reorder = remember { ReorderState() }
    val cards = remember { mutableMapOf<Int, Rect>() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    // The carousel starts at the bottom, so the list shown while dragging is in reverse.
    val last = places.lastIndex
    BoxWithConstraints(
        modifier = modifier
            .onGloballyPositioned { origin = it.positionInRoot() }
            .longPressReorder(
                state = reorder,
                count = places.size,
                indexAt = { point ->
                    val inRoot = point + origin
                    cards.entries.filter { it.value.contains(inRoot) }
                        .minByOrNull { (it.value.center - inRoot).getDistance() }
                        ?.let { last - it.key } ?: ReorderState.NONE
                },
                onMove = { from, to -> onMovePlace(last - from, last - to) },
            ),
        contentAlignment = Alignment.BottomStart,
    ) {
        if (places.isNotEmpty()) {
            val carouselState = key(places.size) { rememberCarouselState { places.size } }
            val itemShape = RoundedCornerShape(24.dp)
            val scenes = rememberKnownScenes(remember(places) { places.map { it.place } })
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = if (reorder.active) 0f else 1f }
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
                    modifier = Modifier.fillMaxSize().containHorizontalScroll(),
                ) { index ->
                    val item = places[index]
                    val current = !onDevice && snapshot?.locationName == item.place.name
                    val cardColor = if (current) {
                        palette.accent.copy(alpha = 0.18f).compositeOver(palette.card)
                    } else {
                        palette.card
                    }
                    val itemPalette = scenes?.let { rememberPlacePalette(item, palette) }
                    val textPalette = itemPalette ?: palette
                    DisposableEffect(index) { onDispose { cards.remove(index) } }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned { cards[index] = it.boundsInRoot() }
                            .maskClip(itemShape)
                            .background(cardColor)
                            .then(if (itemPalette != null && current) Modifier.maskBorder(BorderStroke(CURRENT_BORDER, palette.accent), itemShape) else Modifier)
                            .semantics { selected = current }
                            .clickable {
                                HapticUtil.performVirtualKeyHaptic(view)
                                onSelectPlace(item.place)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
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
                                .fillMaxSize(),
                        ) {
                            if (itemPalette != null) {
                                val moment = remember(item) {
                                    if (item.isDay) null else NightMoment.at(item.place.latitude, item.place.longitude, System.currentTimeMillis())
                                }
                                PlaceCardBackground(itemPalette, scenes?.get(item.place.id), moment, SceneWeather.of(item.condition, humidity = null).snow)
                            }
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = DemoMode.name(item.place.name),
                                    color = textPalette.onBase,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                WeatherIcon(
                                    condition = item.condition,
                                    isDay = item.isDay,
                                    tint = textPalette.accent,
                                    modifier = Modifier.size(26.dp),
                                    contentDescription = conditionLabel(LocalContext.current, item.condition),
                                )
                                Text(
                                    text = WeatherFormat.temperature(item.tempC, units.temperature),
                                    color = textPalette.onBase,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                        }
                    }
                }
            }
        }
        if (reorder.active) {
            val spacing = 4.dp
            val itemHeight = minOf(CAROUSEL_ITEM_HEIGHT, maxHeight / places.size - spacing)
            reorder.stride = with(LocalDensity.current) { (itemHeight + spacing).toPx() }
            ReorderingPlaces(places.asReversed(), reorder, itemHeight, spacing, units, palette)
        }
    }
}

@Composable
private fun ReorderingPlaces(
    places: List<PlaceConditions>,
    state: ReorderState,
    itemHeight: Dp,
    spacing: Dp,
    units: WeatherUnits,
    palette: WeatherPalette,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing)) {
        places.forEachIndexed { index, item ->
            val lifted = state.from == index
            val target by remember(index) { derivedStateOf { if (state.from == index) 0f else state.translation(index) } }
            val shift by animateFloatAsState(target, spring(stiffness = Spring.StiffnessMediumLow), label = "reorderShift")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(itemHeight)
                    .zIndex(if (lifted) 1f else 0f)
                    .graphicsLayer {
                        translationY = if (lifted) state.translation(index) else shift
                        val scale = if (lifted) 1.04f else 1f
                        scaleX = scale
                        scaleY = scale
                    }
                    .background(
                        if (lifted) palette.accent.copy(alpha = 0.3f).compositeOver(palette.card) else palette.card.compositeOver(palette.base),
                        RoundedCornerShape(24.dp),
                    )
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = DemoMode.name(item.place.name),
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
                    contentDescription = conditionLabel(LocalContext.current, item.condition),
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

@Composable
private fun DrawerCurrentLocationButton(palette: WeatherPalette, active: Boolean, onClick: () -> Unit) = DrawerPill(
    iconRes = R.drawable.rounded_my_location_24,
    title = stringResource(R.string.weather_location_device),
    palette = palette,
    active = active,
    onClick = onClick,
) {
    if (active) SelectedMark(palette.accent)
}

@Composable
private fun DrawerMoreButton(palette: WeatherPalette, onClick: () -> Unit) = DrawerPill(
    iconRes = R.drawable.rounded_location_on_24,
    title = stringResource(R.string.action_more),
    palette = palette,
    onClick = onClick,
) {
    Icon(
        painter = painterResource(R.drawable.rounded_arrow_forward_24),
        contentDescription = null,
        tint = palette.onBaseMuted,
        modifier = Modifier.size(20.dp),
    )
}

@Composable
private fun DrawerPill(
    @DrawableRes iconRes: Int,
    title: String,
    palette: WeatherPalette,
    active: Boolean = false,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit,
) {
    val view = LocalView.current
    Surface(
        onClick = {
            HapticUtil.performVirtualKeyHaptic(view)
            onClick()
        },
        color = if (active) palette.accent.copy(alpha = 0.18f).compositeOver(palette.card) else palette.card,
        shape = CircleShape,
        modifier = Modifier.fillMaxWidth().semantics { selected = active },
    ) {
        Row(
            modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(painter = painterResource(iconRes), contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
            Text(
                text = title,
                color = palette.onBase,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            trailing()
        }
    }
}
