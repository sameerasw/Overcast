/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Core UI Components
 * File: PastelIcon.kt
 * Description: Icon on a pastel circle, and the switch that makes setting rows use it.
 */

package com.sameerasw.overcast.ui.core.cards

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.utils.ColorUtil

val LocalPastelIcons = staticCompositionLocalOf { false }

@Composable
fun PastelIcon(@DrawableRes iconRes: Int, contentDescription: String?, modifier: Modifier = Modifier, colorKey: Any = iconName(iconRes)) {
    Box(
        modifier = modifier
            .size(40.dp)
            .background(ColorUtil.getPastelColorFor(colorKey), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = ColorUtil.getVibrantColorFor(colorKey),
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
fun SettingIcon(@DrawableRes iconRes: Int, contentDescription: String?) {
    if (LocalPastelIcons.current) {
        PastelIcon(iconRes, contentDescription)
    } else {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
    }
}

// Resource ids change between builds, names don't.
@Composable
private fun iconName(@DrawableRes iconRes: Int): String {
    val resources = LocalResources.current
    return remember(iconRes) { resources.getResourceEntryName(iconRes) }
}
