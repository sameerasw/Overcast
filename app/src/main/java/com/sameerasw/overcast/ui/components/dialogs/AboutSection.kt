/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: UI Module
 * File: AboutSection.kt
 * Description: UI layout element for AboutSection.kt.
 */

package com.sameerasw.overcast.ui.components.dialogs

import android.content.ActivityNotFoundException
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.compose.material3.toShape
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.core.sheets.LicensesBottomSheet
import com.sameerasw.overcast.ui.modifiers.progressiveBlurDownTo
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.utils.InlineInstall

@Composable
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
fun AboutSection(
    modifier: Modifier = Modifier,
    appName: String = stringResource(R.string.app_name),
    developerName: String = stringResource(R.string.app_developer_name),
    description: String = stringResource(R.string.app_description),
    onAvatarLongClick: () -> Unit = {},
    onAvatarLongClickWithPosition: ((Offset) -> Unit)? = null,
    scrollState: ScrollState? = null,
) {
    val context = LocalContext.current
    val view = LocalView.current
    var showLicensesSheet by remember { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val fade by animateFloatAsState(if (expanded) 0f else 1f, tween(400), label = "about_fade")
    // Distance from the page's end while the card opens, null once it's done.
    var endGap by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(endGap) {
        val gap = endGap ?: return@LaunchedEffect
        if (scrollState != null) snapshotFlow { scrollState.maxValue }.collect { scrollState.scrollTo(it - gap) }
    }
    val versionName =
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        } catch (_: Exception) {
            context.getString(R.string.app_version_unknown)
        }

    Surface(
        modifier =
            modifier
                .fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceBright,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .animateContentSize { _, _ -> endGap = null }
                    .padding(top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "$appName v$versionName",
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            var avatarCenterOffset by remember { mutableStateOf(Offset.Zero) }

            val infiniteTransition = rememberInfiniteTransition(label = "avatar_cookie_rotation")
            val rotationDegrees by infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 30000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "cookie_rotation",
            )

            Box(
                modifier =
                    Modifier
                        .size(180.dp)
                        .onGloballyPositioned { coords ->
                            val pos = coords.positionInRoot()
                            val size = coords.size
                            avatarCenterOffset = Offset(
                                x = pos.x + (size.width / 2f),
                                y = pos.y + (size.height / 2f)
                            )
                        }
                        .graphicsLayer { rotationZ = rotationDegrees }
                        .clip(MaterialShapes.Cookie12Sided.toShape())
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .combinedClickable(
                            onClick = {},
                            onLongClick = {
                                onAvatarLongClick()
                                onAvatarLongClickWithPosition?.invoke(avatarCenterOffset)
                            },
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(id = R.drawable.avatar),
                    contentDescription = stringResource(R.string.developer_avatar_description),
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .size(180.dp)
                            .graphicsLayer { rotationZ = -rotationDegrees },
                )
            }

            Text(
                text = stringResource(R.string.developed_by_format, developerName),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            var isOtherAppsExpanded by remember { mutableStateOf(false) }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Button(
                        onClick = {
                            HapticUtil.performUIHaptic(view)
                            val websiteUrl = "https://sameerasw.com"
                            val intent = Intent(Intent.ACTION_VIEW, websiteUrl.toUri())
                            context.startActivity(intent)
                        },
                        modifier = Modifier.weight(1f),
                        shape =
                            RoundedCornerShape(
                                topStart = 20.dp,
                                bottomStart = 20.dp,
                                topEnd = 6.dp,
                                bottomEnd = 6.dp,
                            ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.rounded_globe_24),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.action_website))
                    }

                    Button(
                        onClick = {
                            HapticUtil.performUIHaptic(view)
                            val mailUri = "mailto:mail@sameerasw.com".toUri()
                            val emailIntent =
                                Intent(Intent.ACTION_SENDTO, mailUri).apply {
                                    putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.contact_email_subject))
                                }
                            try {
                                context.startActivity(
                                    Intent.createChooser(
                                        emailIntent,
                                        context.getString(R.string.send_email_chooser_title),
                                    ),
                                )
                            } catch (e: ActivityNotFoundException) {
                                Log.w("AboutSection", "No email app available", e)
                                Toast
                                    .makeText(context, R.string.error_no_email_app, Toast.LENGTH_SHORT)
                                    .show()
                            }
                        },
                        shape = RoundedCornerShape(6.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.rounded_mail_24),
                            contentDescription = stringResource(R.string.action_contact),
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    Button(
                        onClick = {
                            HapticUtil.performUIHaptic(view)
                            val websiteUrl = "https://t.me/tidwib"
                            val intent = Intent(Intent.ACTION_VIEW, websiteUrl.toUri())
                            context.startActivity(intent)
                        },
                        shape =
                            RoundedCornerShape(
                                topStart = 6.dp,
                                bottomStart = 6.dp,
                                topEnd = 20.dp,
                                bottomEnd = 20.dp,
                            ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.brand_telegram),
                            contentDescription = stringResource(R.string.action_telegram),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }

            Box(modifier = if (expanded) Modifier else Modifier.height(COLLAPSED_PEEK).clipToBounds()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight(Alignment.Top, unbounded = true)
                        .then(if (expanded) Modifier else Modifier.clearAndSetSemantics {})
                        .fadeBelow(COLLAPSED_PEEK) { fade }
                        .progressiveBlurDownTo(COLLAPSED_PEEK, COLLAPSED_BLUR * fade)
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                ) {
                    RepoDetailsRow()
                    ContributorsCarousel(modifier = Modifier.padding(top = 12.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                HapticUtil.performUIHaptic(view)
                                isOtherAppsExpanded = !isOtherAppsExpanded
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 6.dp, bottomEnd = 6.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.rounded_apps_24),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.label_other_apps))
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                painter = painterResource(
                                    id = if (isOtherAppsExpanded) R.drawable.rounded_keyboard_arrow_up_24 else R.drawable.rounded_keyboard_arrow_down_24,
                                ),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                HapticUtil.performUIHaptic(view)
                                showLicensesSheet = true
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 20.dp, bottomEnd = 20.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.rounded_code_24),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.action_licenses_and_credits))
                        }
                    }
                    AnimatedVisibility(
                        visible = isOtherAppsExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            maxItemsInEachRow = 3,
                        ) {
                            OtherAppButton(R.drawable.app_icon_essentials, R.string.app_essentials, "https://github.com/sameerasw/essentials", "com.sameerasw.essentials", false)
                            OtherAppButton(R.drawable.app_icon_airsync, R.string.app_airsync, "https://play.google.com/store/apps/details?id=com.sameerasw.airsync&hl=en", "com.sameerasw.airsync", true)
                            OtherAppButton(R.drawable.app_icon_zenzero, R.string.app_zenzero, "https://sameerasw.com/zen")
                            OtherAppButton(R.drawable.app_icon_canvas, R.string.app_canvas, "https://github.com/sameerasw/canvas")
                            OtherAppButton(R.drawable.app_icon_tasks, R.string.app_tasks, "https://github.com/sameerasw/tasks")
                        }
                    }
                }
                if (fade > 0f) {
                    Icon(
                        painter = painterResource(R.drawable.rounded_keyboard_arrow_down_24),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = COLLAPSED_PEEK - 28.dp)
                            .size(24.dp)
                            .graphicsLayer { alpha = fade },
                    )
                }
                if (!expanded) {
                    val expandLabel = stringResource(R.string.action_expand)
                    Box(
                        Modifier
                            .matchParentSize()
                            .semantics { contentDescription = expandLabel }
                            .clickable(interactionSource = null, indication = null, role = Role.Button) {
                                HapticUtil.performUIHaptic(view)
                                endGap = scrollState?.let { it.maxValue - it.value }
                                expanded = true
                            },
                    )
                }
            }
        }
    }

    if (showLicensesSheet) {
        LicensesBottomSheet(
            onDismissRequest = { showLicensesSheet = false },
        )
    }
}

private val COLLAPSED_PEEK = 84.dp
private val COLLAPSED_BLUR = 12.dp

private fun Modifier.fadeBelow(height: Dp, amount: () -> Float): Modifier =
    graphicsLayer { compositingStrategy = if (amount() > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
        .drawWithContent {
            drawContent()
            if (amount() > 0f) {
                drawRect(
                    Brush.verticalGradient(
                        0.25f to Color.Black,
                        1f to Color.Black.copy(alpha = 1f - amount()),
                        endY = height.toPx(),
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
        }

@Composable
private fun OtherAppButton(iconRes: Int, nameRes: Int, url: String, appPackage: String? = null, onPlay: Boolean = false) {
    val context = LocalContext.current
    val view = LocalView.current
    OutlinedButton(
        onClick = {
            HapticUtil.performUIHaptic(view)
            if (appPackage != null) {
                InlineInstall.openOrInstall(context, appPackage, url, onPlay)
            } else {
                context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
            }
        },
        modifier = Modifier.padding(horizontal = 4.dp),
    ) {
        Image(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            modifier = Modifier.size(20.dp).clip(RoundedCornerShape(5.dp)),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(stringResource(nameRes))
    }
}
