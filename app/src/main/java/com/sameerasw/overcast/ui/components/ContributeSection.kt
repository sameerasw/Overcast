package com.sameerasw.overcast.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.ui.features.weather.PlaceCardBackground
import com.sameerasw.overcast.ui.features.weather.SectionTitle
import com.sameerasw.overcast.ui.features.weather.WeatherPalette
import com.sameerasw.overcast.ui.features.weather.openUrl
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.scene.LocationScene
import com.sameerasw.overcast.weather.scene.SceneCatalog
import com.sameerasw.overcast.weather.scene.SceneType
import kotlinx.coroutines.delay

private const val CROWDIN_URL = "https://crowdin.com/project/overcast"
private const val CYCLE_MS = 5_000L
private const val FADE_MS = 1_200
private val CARD_HEIGHT = 136.dp
private val GREETINGS = listOf("ආයුබෝවන්", "Hola", "こんにちは", "Bonjour", "Привіт", "Olá", "안녕하세요", "Ciao", "你好", "Merhaba")

@Composable
fun ContributeSection(onOpenSceneGlobe: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(CYCLE_MS)
            step++
        }
    }
    val scenes by produceState<List<LocationScene>>(listOf(LocationScene.Generic(SceneType.MOUNTAINS))) {
        SceneCatalog.load(context).takeIf { it.isNotEmpty() }?.let { places -> value = places.shuffled().map { LocationScene.Place(it) } }
    }
    val palette = remember { WeatherPalette.from(WeatherCondition.CLEAR, isDay = true) }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionTitle(R.string.scene_contribute)
        RoundedCardContainer {
            ContributeCard(
                iconRes = R.drawable.rounded_landscape_24,
                title = R.string.contribute_scene,
                description = R.string.contribute_scene_description,
                containerColor = palette.glow,
                contentColor = palette.onBase,
                trailingIconRes = R.drawable.rounded_chevron_right_24,
                onClick = onOpenSceneGlobe,
            ) {
                Crossfade(scenes[step % scenes.size], Modifier.matchParentSize(), animationSpec = tween(FADE_MS), label = "contributeScene") { scene ->
                    Box(Modifier.fillMaxSize()) { PlaceCardBackground(palette, scene) }
                }
            }
            ContributeCard(
                iconRes = R.drawable.rounded_translate_24,
                title = R.string.contribute_translate,
                description = R.string.contribute_translate_description,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                trailingIconRes = R.drawable.rounded_arrow_outward_24,
                onClick = { openUrl(context, CROWDIN_URL) },
            ) {
                Crossfade(GREETINGS[step % GREETINGS.size], Modifier.matchParentSize(), animationSpec = tween(FADE_MS), label = "contributeGreeting") { greeting ->
                    Box(Modifier.fillMaxSize().padding(end = 56.dp, top = 8.dp), contentAlignment = Alignment.TopEnd) {
                        Text(
                            greeting,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.22f),
                            style = MaterialTheme.typography.displaySmall,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.clearAndSetSemantics {},
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContributeCard(
    iconRes: Int,
    title: Int,
    description: Int,
    containerColor: Color,
    contentColor: Color,
    trailingIconRes: Int,
    onClick: () -> Unit,
    background: @Composable BoxScope.() -> Unit,
) {
    val view = LocalView.current
    Surface(
        onClick = {
            HapticUtil.performUIHaptic(view)
            onClick()
        },
        color = containerColor,
        contentColor = contentColor,
        shape = MaterialTheme.shapes.extraSmall,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(Modifier.heightIn(min = CARD_HEIGHT)) {
            background()
            Row(Modifier.fillMaxWidth().padding(20.dp)) {
                Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(28.dp))
                Spacer(Modifier.weight(1f))
                Icon(painterResource(trailingIconRes), contentDescription = null, modifier = Modifier.size(24.dp))
            }
            Column(
                Modifier.align(Alignment.BottomStart).padding(start = 20.dp, end = 20.dp, top = 64.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(description), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
