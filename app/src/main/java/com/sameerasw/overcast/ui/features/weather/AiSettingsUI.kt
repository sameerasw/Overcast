package com.sameerasw.overcast.ui.features.weather

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.sameerasw.overcast.weather.ai.ChatGptLogin
import com.sameerasw.overcast.weather.ai.ChatGptLoginActivity
import com.sameerasw.overcast.weather.ai.ChatGptSession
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
fun AiSettingsUI() {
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

    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
        ProviderPickerItem(
            title = stringResource(R.string.ai_provider_title),
            iconRes = R.drawable.rounded_model_training_24,
            options = AiProviders.all.filter { !it.isOnDevice || onDeviceSupported || it.id == providerId }.map { option ->
                ProviderOption(
                    id = option.id,
                    name = label(option),
                    description = option.descriptionRes?.let { stringResource(it) },
                    facts = if (option.isOff) {
                        emptyList()
                    } else {
                        if (option.isChatGpt) listOf(apiKeyFact(false), ProviderFact(R.drawable.round_star_24, stringResource(R.string.provider_needs_subscription))) else listOf(apiKeyFact(option.requiresApiKey))
                    },
                )
            },
            selectedId = provider.id,
            onSelected = { id ->
                settings.setAiProvider(id)
                providerId = id
                if (!AiProviders.byId(id).isOff) shownProviderId = id
            },
        )
        AnimatedVisibility(
            visible = !provider.isOff,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            AiProviderConfig(AiProviders.byId(shownProviderId), settings)
        }
    }
}

@Composable
private fun AiProviderConfig(provider: AiProvider, settings: SettingsRepository) {
    if (provider.isChatGpt) {
        ChatGptSettings(settings)
        return
    }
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

@Composable
private fun ChatGptSettings(settings: SettingsRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var revision by remember { mutableStateOf(0) }
    val profiles = remember(revision) { ChatGptSession.profiles(context) }
    val active = remember(revision) { ChatGptSession.activeId(context) }
    val ready = remember(revision) { ChatGptSession.ready(context) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    var models by remember(active) { mutableStateOf<List<Pair<String,String>>>(emptyList()) }
    var managing by remember { mutableStateOf(false) }
    var model by remember(active) { mutableStateOf(settings.getAiModel(AiProviders.CHATGPT_ID) ?: ChatGptSession.DEFAULT_MODEL) }
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        revision++
        models=emptyList()
    }
    fun login(client: String? = null) {
        launcher.launch(ChatGptLoginActivity.intent(context, client))
    }
    fun refreshModels() {
        busy=true; error=null
        scope.launch {
            try {
                models=ChatGptSession.models(context)
                if(models.none { it.first==model } && models.isNotEmpty()) {
                    model=models.firstOrNull { it.first == ChatGptSession.DEFAULT_MODEL }?.first ?: models.first().first
                    settings.setAiModel(AiProviders.CHATGPT_ID,model)
                }
            } catch(e: CancellationException) { throw e }
            catch (_: Exception) { error=R.string.ai_chatgpt_models_failed }
            finally { busy=false }
        }
    }
    val loginState by ChatGptLogin.state.collectAsState()
    LaunchedEffect(loginState) { if (loginState == ChatGptLogin.State.SUCCEEDED) revision++ }
    LaunchedEffect(ready,active,revision) { if(ready && !busy) refreshModels() }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val selectedProfile = profiles.firstOrNull { it.client == active }
        fun profileLabel(profile: ChatGptSession.Profile): String {
            val email = profile.email.ifBlank { "ChatGPT" }
            return if (profiles.count { it.email == profile.email } > 1) {
                "$email · ${profiles.indexOf(profile) + 1}"
            } else email
        }
        if (profiles.size > 1) {
            ProviderPickerItem(
                title = stringResource(R.string.ai_chatgpt_account),
                iconRes = R.drawable.rounded_key_24,
                options = profiles.map { profile ->
                    ProviderOption(
                        id = profile.client,
                        name = profileLabel(profile),
                        description = if (!profile.connected) stringResource(R.string.ai_chatgpt_sign_in_required) else null,
                    )
                },
                selectedId = active.orEmpty(),
                enabled = !busy,
                onSelected = { client ->
                    ChatGptSession.select(context, client)
                    revision++
                    models = emptyList()
                },
            )
        } else if (selectedProfile != null) {
            IconToggleItem(
                iconRes = R.drawable.rounded_key_24,
                title = stringResource(R.string.ai_chatgpt_account),
                description = profileLabel(selectedProfile),
                showToggle = false,
                onClick = { managing = !managing },
                trailingContent = {
                    if (ready) Icon(painterResource(R.drawable.rounded_check_24), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                },
            )
        }
        if (!ready) {
            IconToggleItem(
                iconRes = R.drawable.rounded_key_24,
                title = stringResource(R.string.ai_chatgpt_continue),
                showToggle = false,
                enabled = !busy,
                onClick = { login(selectedProfile?.client) },
                trailingContent = { Icon(painterResource(R.drawable.rounded_arrow_outward_24), contentDescription = null) },
            )
        }
        if (ready) {
            ProviderPickerItem(
                title = stringResource(R.string.ai_model_title),
                iconRes = R.drawable.rounded_model_training_24,
                options = (if (models.isEmpty()) listOf(model to model) else models).map { (id, label) ->
                    ProviderOption(id = id, name = label)
                },
                selectedId = model,
                enabled = models.isNotEmpty() && !busy,
                onSelected = { id ->
                    model = id
                    settings.setAiModel(AiProviders.CHATGPT_ID, id)
                },
            )
        }
        if (profiles.isNotEmpty()) {
            IconToggleItem(
                iconRes = R.drawable.rounded_settings_24,
                title = stringResource(R.string.ai_chatgpt_manage_account),
                showToggle = false,
                onClick = { managing = !managing },
                trailingContent = {
                    Icon(
                        painterResource(if (managing) R.drawable.rounded_keyboard_arrow_up_24 else R.drawable.rounded_keyboard_arrow_down_24),
                        contentDescription = null,
                    )
                },
            )
            AnimatedVisibility(visible = managing, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconToggleItem(
                        title = stringResource(R.string.ai_chatgpt_add_account),
                        showToggle = false, enabled = !busy, onClick = { login() },
                    )
                    if (ready) {
                        IconToggleItem(
                            title = stringResource(R.string.ai_chatgpt_load_models),
                            showToggle = false, enabled = !busy, onClick = { refreshModels() },
                            trailingContent = { Icon(painterResource(R.drawable.rounded_refresh_24), contentDescription = null) },
                        )
                        IconToggleItem(
                            title = stringResource(R.string.ai_chatgpt_manage_usage),
                            showToggle = false, onClick = { openUrl(context, "https://chatgpt.com/#settings/usage") },
                            trailingContent = { Icon(painterResource(R.drawable.rounded_arrow_outward_24), contentDescription = null) },
                        )
                        IconToggleItem(
                            title = stringResource(R.string.ai_chatgpt_sign_out),
                            showToggle = false, enabled = !busy,
                            onClick = {
                                busy = true
                                error = null
                                scope.launch {
                                    try { if (!ChatGptSession.signOut(context)) error = R.string.ai_chatgpt_revoke_failed }
                                    catch (e: CancellationException) { throw e }
                                    catch (_: Exception) { error = R.string.ai_chatgpt_sign_in_failed }
                                    finally { revision++; busy = false }
                                }
                            },
                        )
                    }
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceBright, shape = MaterialTheme.shapes.extraSmall, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (busy) LoadingIndicator(Modifier.size(24.dp))
                else Icon(painterResource(R.drawable.rounded_info_24), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = stringResource(R.string.ai_chatgpt_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        error?.let {
            Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(it), color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(16.dp))
            }
        }
    }
}
