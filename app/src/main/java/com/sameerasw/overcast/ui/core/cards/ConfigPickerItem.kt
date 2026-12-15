/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: UI Core Components
 * File: ConfigPickerItem.kt
 * Description: Reusable core UI component for ConfigPickerItem.kt.
 */

package com.sameerasw.overcast.ui.core.cards

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.ui.components.menus.LocalDropdownMenuDismiss
import com.sameerasw.overcast.ui.components.menus.SegmentedDropdownMenu
import com.sameerasw.overcast.utils.HapticUtil

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ConfigPickerItem(
    title: String,
    selectedValue: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    iconRes: Int? = null,
    isEnabled: Boolean = true,
    onDisabledClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val view = LocalView.current
    val context = LocalContext.current

    var isMenuExpanded by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier.fillMaxWidth()) {
    val valueMaxWidth = maxWidth * VALUE_MAX_WIDTH_FRACTION
    ListItem(
        onClick = {
            if (isEnabled) {
                HapticUtil.performVirtualKeyHaptic(view)
                isMenuExpanded = true
            } else if (onDisabledClick != null) {
                HapticUtil.performVirtualKeyHaptic(view)
                onDisabledClick()
            }
        },
        enabled = isEnabled,
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        leadingContent =
            if (iconRes != null && iconRes != 0) {
                {
                    Icon(
                        painter = painterResource(id = iconRes),
                        contentDescription = title,
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            } else {
                null
            },
        contentPadding =
            PaddingValues(
                horizontal = 16.dp,
                vertical = 16.dp,
            ),
        supportingContent =
            if (description != null) {
                {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                null
            },
        trailingContent = {
            Box {
                Surface(
                    onClick = {
                        if (isEnabled) {
                            HapticUtil.performVirtualKeyHaptic(view)
                            isMenuExpanded = true
                        }
                    },
                    enabled = isEnabled,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.widthIn(max = valueMaxWidth),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Text(
                        text = selectedValue,
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }

                SegmentedDropdownMenu(
                    expanded = isMenuExpanded,
                    onDismissRequest = { isMenuExpanded = false },
                ) {
                    CompositionLocalProvider(
                        LocalDropdownMenuDismiss provides { isMenuExpanded = false },
                    ) {
                        content()
                    }
                }
            }
        },
        colors =
            ListItemDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surfaceBright,
            ),
        content = {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
    )
    }
}

private const val VALUE_MAX_WIDTH_FRACTION = 0.45f
