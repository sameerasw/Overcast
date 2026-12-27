package com.sameerasw.overcast.ui.features.weather

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.core.cards.IconToggleItem
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.ui.core.sheets.OvercastBottomSheet
import com.sameerasw.overcast.utils.HapticUtil
import kotlinx.coroutines.launch

internal class ProviderFact(@param:DrawableRes val iconRes: Int, val label: String)

@Composable
internal fun apiKeyFact(required: Boolean): ProviderFact =
    if (required) {
        ProviderFact(R.drawable.rounded_key_24, stringResource(R.string.provider_needs_key))
    } else {
        ProviderFact(R.drawable.rounded_check_24, stringResource(R.string.provider_no_key))
    }

internal class ProviderOption(
    val id: String,
    val name: String,
    val description: String? = null,
    val facts: List<ProviderFact> = emptyList(),
    val available: Boolean = true,
)

@Composable
internal fun ProviderPickerItem(
    title: String,
    iconRes: Int,
    options: List<ProviderOption>,
    selectedId: String,
    onSelected: (String) -> Unit,
    onOpen: () -> Unit = {},
    enabled: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    IconToggleItem(
        iconRes = iconRes,
        title = title,
        showToggle = false,
        enabled = enabled,
        onClick = {
            onOpen()
            open = true
        },
        trailingContent = {
            Text(
                text = options.firstOrNull { it.id == selectedId }?.name.orEmpty(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        },
    )
    if (open) {
        ProviderPickerSheet(title, options, selectedId, onSelected, onDismiss = { open = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProviderPickerSheet(
    title: String,
    options: List<ProviderOption>,
    selectedId: String,
    onSelected: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    OvercastBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, scrollState = rememberScrollState()) {
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            RoundedCardContainer {
                options.forEach { option ->
                    ProviderRow(
                        option = option,
                        selected = option.id == selectedId,
                        onClick = {
                            if (option.id != selectedId) onSelected(option.id)
                            scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ProviderRow(option: ProviderOption, selected: Boolean, onClick: () -> Unit) {
    val view = LocalView.current
    ListItem(
        onClick = {
            HapticUtil.performVirtualKeyHaptic(view)
            onClick()
        },
        modifier = Modifier.fillMaxWidth().semantics { this.selected = selected },
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(16.dp),
        supportingContent = if (option.description == null && option.facts.isEmpty() && option.available) {
            null
        } else {
            {
                Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    option.description?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        option.facts.forEach { fact ->
                            FactChip(
                                fact = fact,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                        if (!option.available) {
                            FactChip(
                                fact = ProviderFact(R.drawable.rounded_warning_24, stringResource(R.string.provider_unavailable_here)),
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }
        },
        trailingContent = if (selected) {
            {
                Icon(
                    painter = painterResource(R.drawable.rounded_check_24),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
            }
        } else {
            null
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceBright),
        content = { Text(option.name, style = MaterialTheme.typography.titleMedium) },
    )
}

@Composable
private fun FactChip(fact: ProviderFact, containerColor: Color, contentColor: Color) {
    Surface(color = containerColor, contentColor = contentColor, shape = CircleShape) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(painterResource(fact.iconRes), contentDescription = null, modifier = Modifier.size(14.dp))
            Text(fact.label, style = MaterialTheme.typography.labelMedium)
        }
    }
}
