/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Core UI Components
 * File: TogglePickerItem.kt
 * Description: Setting with a switch that reveals a value picker in the same card.
 */

package com.sameerasw.overcast.ui.core.cards

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.ui.components.menus.LocalDropdownMenuDismiss
import com.sameerasw.overcast.ui.components.menus.SegmentedDropdownMenu
import com.sameerasw.overcast.ui.core.controls.Switch
import com.sameerasw.overcast.utils.HapticUtil

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TogglePickerItem(
    title: String,
    @DrawableRes iconRes: Int,
    isChecked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    pickerTitle: String,
    selectedValue: String,
    modifier: Modifier = Modifier,
    options: @Composable ColumnScope.() -> Unit,
) {
    val view = LocalView.current
    val scheme = MaterialTheme.colorScheme
    val containerColor by animateColorAsState(if (isChecked) scheme.secondaryContainer else scheme.surfaceBright, label = "container")
    val corner by animateDpAsState(if (isChecked) 20.dp else 4.dp, label = "corner")

    Surface(color = containerColor, shape = RoundedCornerShape(corner), modifier = modifier.fillMaxWidth()) {
        Column {
            ListItem(
                checked = isChecked,
                onCheckedChange = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    onCheckedChange(it)
                },
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                leadingContent = { SettingIcon(iconRes, contentDescription = null) },
                trailingContent = { Switch(checked = isChecked, onCheckedChange = null) },
                colors = transparentColors(),
                contentPadding = PaddingValues(16.dp),
                content = { Text(title, style = settingTitleStyle(), color = scheme.onSurface) },
            )
            AnimatedVisibility(visible = isChecked) {
                var expanded by remember { mutableStateOf(false) }
                ListItem(
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        expanded = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    // Keeps the label in line with the title above.
                    leadingContent = { Spacer(Modifier.width(if (LocalPastelIcons.current) 40.dp else 24.dp)) },
                    trailingContent = {
                        Box {
                            Surface(color = scheme.primary, contentColor = scheme.onPrimary, shape = RoundedCornerShape(12.dp)) {
                                Text(
                                    text = selectedValue,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                )
                            }
                            SegmentedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                CompositionLocalProvider(LocalDropdownMenuDismiss provides { expanded = false }) { options() }
                            }
                        }
                    },
                    colors = transparentColors(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    content = { Text(pickerTitle, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant) },
                )
            }
        }
    }
}

@Composable
private fun transparentColors(): ListItemColors =
    ListItemDefaults.colors(containerColor = Color.Transparent, selectedContainerColor = Color.Transparent)
