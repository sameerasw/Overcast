package com.sameerasw.overcast.ui.features.weather

import androidx.compose.ui.draw.clip
import android.content.SharedPreferences
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.repgem.pixelglow.PixelGlowShape
import com.repgem.pixelglow.isPixelGlowSupported
import com.repgem.pixelglow.pixelGlowLoading
import com.repgem.pixelglow.pixelGlowReveal
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.utils.CompatibilityMode
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.ai.AiAdvisor
import com.sameerasw.overcast.weather.ai.AiException
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
private fun rememberAiConfigVersion(): Int {
    val context = LocalContext.current
    var configVersion by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val settings = SettingsRepository(context)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key?.startsWith("ai_") == true) configVersion++
        }
        settings.registerChangeListener(listener)
        settings.registerApiKeyListener(listener)
        onDispose {
            settings.unregisterChangeListener(listener)
            settings.unregisterApiKeyListener(listener)
        }
    }
    return configVersion
}

@Composable
internal fun rememberAiAvailable(): Boolean {
    val context = LocalContext.current
    val configVersion = rememberAiConfigVersion()
    return remember(configVersion) { SettingsRepository(context).isAiAdviceAvailable() }
}

@Composable
fun rememberAiAdvice(snapshot: WeatherSnapshot?, units: WeatherUnits): String? {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    val configVersion = rememberAiConfigVersion()
    val adviceVersion by AiAdvisor.version.collectAsState()
    val available = remember(configVersion) { settings.isAiAdviceAvailable() }
    var advice by remember {
        mutableStateOf(snapshot?.takeIf { available }?.let { AiAdvisor.cached(context, it, units) })
    }

    LaunchedEffect(available, configVersion, snapshot?.updatedAt, snapshot?.locationName, units, adviceVersion) {
        if (!available || snapshot == null) {
            advice = null
            return@LaunchedEffect
        }
        AiAdvisor.cached(context, snapshot, units)?.let {
            advice = it
            return@LaunchedEffect
        }
        try {
            advice = AiAdvisor.advise(context, snapshot, units)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }
    return advice
}

private const val BRIEF_INTRO_MS = 1600L

internal object BriefIntro {
    var opens by mutableIntStateOf(0)
        private set
    var played by mutableIntStateOf(-1)

    fun replay() {
        opens++
    }
}

@Composable
internal fun WeatherBriefCard(summary: String?, palette: WeatherPalette, modifier: Modifier = Modifier, onAsk: (() -> Unit)? = null) {
    if (summary == null && onAsk == null) return
    val view = LocalView.current
    val generating by AiAdvisor.generating.collectAsState()
    val open = BriefIntro.opens
    val intro = BriefIntro.played < open && isPixelGlowSupported && !CompatibilityMode.reducedMotion
    LaunchedEffect(open, summary != null, generating) {
        if (!generating) {
            if (summary == null) return@LaunchedEffect
            delay(BRIEF_INTRO_MS)
        }
        BriefIntro.played = open
    }
    val glowing = generating || (intro && summary != null)
    Column(
        modifier
            .rainSurface("brief")
            .fillMaxWidth()
            .animateContentSize(if (CompatibilityMode.reducedMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow))
            .clip(MaterialTheme.shapes.extraLarge)
            .background(palette.card)
            .pixelGlowLoading(
                isActive = glowing,
                shape = PixelGlowShape.Custom(MaterialTheme.shapes.extraLarge),
                darkTheme = !palette.isLight,
            )
            .then(
                if (onAsk == null) {
                    Modifier
                } else {
                    Modifier.clickable(onClickLabel = stringResource(R.string.ask_title), role = Role.Button) {
                        HapticUtil.performVirtualKeyHaptic(view)
                        onAsk()
                    }
                },
            )
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(R.drawable.rounded_auto_awesome_24), contentDescription = null, tint = palette.onBase, modifier = Modifier.size(20.dp))
            Text(
                stringResource(if (summary == null) R.string.ask_title else R.string.ai_brief_title),
                color = palette.onBase,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        if (summary != null) {
            key(open) {
                Text(adviceLines(summary).joinToString(" "), color = palette.onBase, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.pixelGlowReveal(!glowing))
            }
        }
    }
}

private val HEADING_MARKER = Regex("^#+\\s*")
private val LIST_MARKER = Regex("^(?:[*\\-•+]|\\d+[.)])\\s+")
private val BOLD = Regex("\\*\\*(.+?)\\*\\*|__(.+?)__")

internal fun adviceLines(text: String): List<AnnotatedString> =
    text.lines()
        .map { it.trim().replace(HEADING_MARKER, "").replace(LIST_MARKER, "").trim() }
        .filter { it.isNotBlank() }
        .map { line ->
            buildAnnotatedString {
                var last = 0
                BOLD.findAll(line).forEach { match ->
                    append(line.substring(last, match.range.first).replace("*", ""))
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                        append(match.groupValues[1].ifEmpty { match.groupValues[2] })
                    }
                    last = match.range.last + 1
                }
                append(line.substring(last).replace("*", ""))
            }
        }

@Composable
internal fun aiErrorText(error: AiException): String {
    val base = stringResource(
        when (error.reason) {
            AiException.Reason.AUTHENTICATION -> R.string.ai_chatgpt_sign_in_failed
            AiException.Reason.INVALID_KEY -> R.string.ai_error_invalid_key
            AiException.Reason.MODEL_NOT_FOUND -> R.string.ai_error_model
            AiException.Reason.UNSUPPORTED -> R.string.ai_error_unsupported
            AiException.Reason.DOWNLOAD_FAILED -> R.string.ai_error_download
            AiException.Reason.RATE_LIMITED -> R.string.ai_error_rate_limited
            AiException.Reason.UNAVAILABLE -> R.string.ai_error_unavailable
            AiException.Reason.NETWORK -> R.string.ai_error_network
            AiException.Reason.NOT_CONFIGURED, AiException.Reason.BAD_RESPONSE -> R.string.ai_error_unknown
        },
    )
    val detail = error.message?.takeIf { it.isNotBlank() }
    return if (detail != null) "$base: $detail" else base
}
