package com.sameerasw.overcast.ui.features.weather

import com.sameerasw.overcast.ui.core.pickers.SegmentedPicker
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.ui.components.menus.SegmentedDropdownMenuItem
import com.sameerasw.overcast.ui.core.cards.ConfigPickerItem
import com.sameerasw.overcast.ui.core.cards.IconToggleItem
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.ai.AiAdvisor
import com.sameerasw.overcast.weather.ai.AiProvider
import com.sameerasw.overcast.weather.ai.AiProviders
import com.sameerasw.overcast.weather.ai.OnDeviceAi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiSettingsUI(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    var providerId by remember { mutableStateOf(AiProviders.byId(settings.getAiProvider()).id) }
    val provider = AiProviders.byId(providerId)
    var shownProviderId by remember { mutableStateOf(providerId.takeIf { !provider.isOff } ?: AiProviders.gemini.id) }
    val offLabel = stringResource(R.string.widget_forecast_off)
    val onDeviceLabel = stringResource(R.string.ai_provider_on_device)
    var onDeviceSupported by remember { mutableStateOf(OnDeviceAi.isSupportedCached() ?: false) }
    LaunchedEffect(Unit) { onDeviceSupported = OnDeviceAi.isSupported() }
    fun label(option: AiProvider) = when {
        option.isOff -> offLabel
        option.isOnDevice -> onDeviceLabel
        else -> option.displayName
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionTitle(R.string.ai_section_title)
        RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
            ConfigPickerItem(
                title = stringResource(R.string.ai_provider_title),
                selectedValue = label(provider),
                iconRes = R.drawable.rounded_model_training_24,
                modifier = Modifier.fillMaxWidth(),
            ) {
                AiProviders.all.filter { !it.isOnDevice || onDeviceSupported || it.id == providerId }.forEach { option ->
                    SegmentedDropdownMenuItem(
                        text = { Text(label(option)) },
                        onClick = {
                            if (option.id != providerId) {
                                settings.setAiProvider(option.id)
                                providerId = option.id
                                if (!option.isOff) shownProviderId = option.id
                            }
                        },
                    )
                }
            }
            AnimatedVisibility(
                visible = !provider.isOff,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    AiSummaryPlacement(settings)
                    AiProviderConfig(AiProviders.byId(shownProviderId), settings)
                }
            }
        }
    }
}

@Composable
private fun AiSummaryPlacement(settings: SettingsRepository) {
    val context = LocalContext.current
    var inCard by remember { mutableStateOf(settings.isAiSummaryInCard()) }
    Surface(
        color = MaterialTheme.colorScheme.surfaceBright,
        shape = MaterialTheme.shapes.extraSmall,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Text(
                stringResource(R.string.ai_summary_placement_title),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
            )
            SegmentedPicker(
                items = listOf(false, true),
                selectedItem = inCard,
                onItemSelected = {
                    inCard = it
                    settings.setAiSummaryInCard(it)
                },
                labelProvider = { context.getString(if (it) R.string.ai_summary_card else R.string.ai_summary_button) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun AiProviderConfig(provider: AiProvider, settings: SettingsRepository) {
    val context = LocalContext.current
    val view = LocalView.current
    var savedKey by remember(provider.id) { mutableStateOf(settings.getAiApiKey(provider.id).orEmpty()) }
    var savedModel by remember(provider.id) { mutableStateOf(settings.getAiModel(provider.id).orEmpty()) }
    var savedBaseUrl by remember(provider.id) { mutableStateOf(settings.getAiBaseUrl(provider.id).orEmpty()) }
    var keyInput by remember(provider.id) { mutableStateOf(savedKey) }
    var modelInput by remember(provider.id) { mutableStateOf(savedModel) }
    var baseUrlInput by remember(provider.id) { mutableStateOf(savedBaseUrl) }
    var keyVisible by remember { mutableStateOf(false) }
    var advancedExpanded by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val weatherState by WeatherRepository.state.collectAsState()
    var testing by remember { mutableStateOf(false) }
    val lastError by AiAdvisor.lastError.collectAsState()
    val changed = keyInput != savedKey || modelInput != savedModel || (provider.needsBaseUrl && baseUrlInput != savedBaseUrl)

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (provider.requiresApiKey) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceBright,
                shape = MaterialTheme.shapes.extraSmall,
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it.trim() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    singleLine = true,
                    label = { Text(stringResource(R.string.weather_api_key_title)) },
                    leadingIcon = { Icon(painterResource(R.drawable.rounded_key_24), contentDescription = null) },
                    trailingIcon = {
                        Row {
                            IconButton(onClick = {
                                HapticUtil.performVirtualKeyHaptic(view)
                                clipboardText(context)?.let { keyInput = it.trim() }
                            }) {
                                Icon(painterResource(R.drawable.rounded_content_paste_24), contentDescription = stringResource(R.string.shorten_paste_button))
                            }
                            IconButton(onClick = {
                                HapticUtil.performVirtualKeyHaptic(view)
                                keyVisible = !keyVisible
                            }) {
                                Icon(
                                    painterResource(if (keyVisible) R.drawable.rounded_visibility_off_24 else R.drawable.rounded_visibility_24),
                                    contentDescription = null,
                                )
                            }
                        }
                    },
                    visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                    shape = RoundedCornerShape(16.dp),
                )
            }
            IconToggleItem(
                iconRes = R.drawable.rounded_tune_24,
                title = stringResource(R.string.ai_advanced_title),
                showToggle = false,
                onClick = { advancedExpanded = !advancedExpanded },
                trailingContent = {
                    Icon(
                        painter = painterResource(if (advancedExpanded) R.drawable.rounded_keyboard_arrow_up_24 else R.drawable.rounded_keyboard_arrow_down_24),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )
            AnimatedVisibility(
                visible = advancedExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceBright,
                    shape = MaterialTheme.shapes.extraSmall,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = modelInput,
                            onValueChange = { modelInput = it.trim() },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text(stringResource(R.string.ai_model_title)) },
                            placeholder = { Text(provider.defaultModel) },
                            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
                            shape = RoundedCornerShape(16.dp),
                        )
                        if (provider.needsBaseUrl) {
                            OutlinedTextField(
                                value = baseUrlInput,
                                onValueChange = { baseUrlInput = it.trim() },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text(stringResource(R.string.ai_base_url_title)) },
                                placeholder = { Text(provider.defaultBaseUrl.orEmpty()) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                                shape = RoundedCornerShape(16.dp),
                            )
                        }
                    }
                }
            }
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceBright,
            shape = MaterialTheme.shapes.extraSmall,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                provider.signupUrl?.let { url ->
                    TextButton(onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        openUrl(context, url)
                    }) {
                        Text(stringResource(R.string.weather_get_api_key))
                    }
                }
                Spacer(Modifier.weight(1f))
                FilledTonalIconButton(
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        val snapshot = weatherState.snapshot ?: return@FilledTonalIconButton
                        testing = true
                        scope.launch {
                            try {
                                AiAdvisor.advise(context, snapshot, WeatherUnits.from(settings), force = true)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                            } finally {
                                testing = false
                            }
                        }
                    },
                    enabled = !testing && !changed && (!provider.requiresApiKey || savedKey.isNotEmpty()) && weatherState.snapshot != null,
                ) {
                    if (testing) {
                        LoadingIndicator(Modifier.size(24.dp))
                    } else {
                        Icon(painterResource(R.drawable.rounded_refresh_24), contentDescription = stringResource(R.string.weather_refresh))
                    }
                }
                if (provider.requiresApiKey) {
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            HapticUtil.performVirtualKeyHaptic(view)
                            settings.setAiApiKey(provider.id, keyInput)
                            settings.setAiModel(provider.id, modelInput)
                            if (provider.needsBaseUrl) settings.setAiBaseUrl(provider.id, baseUrlInput)
                            savedKey = keyInput
                            savedModel = modelInput
                            savedBaseUrl = baseUrlInput
                        },
                        enabled = changed,
                    ) {
                        Text(stringResource(R.string.action_save))
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = lastError != null,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            val shownError = remember { mutableStateOf(lastError) }
            if (lastError != null) shownError.value = lastError
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = MaterialTheme.shapes.extraSmall,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        painterResource(R.drawable.rounded_warning_24),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Text(
                        text = shownError.value?.let { aiErrorText(it) }.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }
    }
}
