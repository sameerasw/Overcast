package com.sameerasw.overcast.supporter

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.core.cards.IconToggleItem
import com.sameerasw.overcast.ui.core.containers.RoundedCardContainer
import com.sameerasw.overcast.ui.core.sheets.OvercastBottomSheet
import com.sameerasw.overcast.ui.features.weather.clipboardText
import com.sameerasw.overcast.utils.HapticUtil
import kotlinx.coroutines.launch

@Composable
internal fun EarlyBuyerSheet(onActivate: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val canCheck = remember { Supporter.canRedeemOrders() }
    var order by rememberSaveable { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var matched by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val complete = EarlyOrders.isComplete(order)

    fun enter(value: String) {
        order = value
        matched = null
    }

    OvercastBottomSheet(onDismissRequest = onDismiss, scrollState = rememberScrollState()) {
        Text(
            stringResource(R.string.supporter_find_order),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        RoundedCardContainer(Modifier.padding(16.dp)) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceBright,
                shape = MaterialTheme.shapes.extraSmall,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = order,
                        onValueChange = ::enter,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !checking,
                        singleLine = true,
                        isError = matched == false,
                        label = { Text(stringResource(R.string.supporter_order_number)) },
                        placeholder = { Text("GPA.0000-0000-0000-00000") },
                        supportingText = if (matched == false) {
                            { Text(stringResource(R.string.supporter_order_not_found)) }
                        } else {
                            null
                        },
                        trailingIcon = {
                            IconButton(
                                enabled = !checking,
                                onClick = {
                                    HapticUtil.performVirtualKeyHaptic(view)
                                    clipboardText(context)?.let { enter(it.trim()) }
                                },
                            ) {
                                Icon(painterResource(R.drawable.rounded_content_paste_24), contentDescription = stringResource(R.string.shorten_paste_button))
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                    )
                    if (canCheck && matched != true) {
                        Button(
                            enabled = complete && !checking,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                HapticUtil.performVirtualKeyHaptic(view)
                                checking = true
                                scope.launch {
                                    matched = Supporter.isPaidOrder(order)
                                    checking = false
                                }
                            },
                        ) { Text(stringResource(R.string.supporter_check_order)) }
                    }
                }
            }
            if (matched == true) {
                IconToggleItem(
                    iconRes = R.drawable.rounded_heart_smile_24,
                    title = stringResource(R.string.supporter_activate_now),
                    description = stringResource(R.string.supporter_activate_now_description),
                    showToggle = false,
                    onClick = onActivate,
                )
            }
            if (matched == true || (!canCheck && complete)) {
                IconToggleItem(
                    iconRes = R.drawable.rounded_mail_24,
                    title = stringResource(R.string.supporter_contact_promo),
                    description = stringResource(R.string.supporter_contact_promo_description),
                    showToggle = false,
                    onClick = { requestPromoCode(context, EarlyOrders.format(order)) },
                )
            }
        }
    }
}

private fun requestPromoCode(context: Context, order: String) {
    val email = Intent(Intent.ACTION_SENDTO, "mailto:mail@sameerasw.com".toUri())
        .putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.supporter_email_subject))
        .putExtra(Intent.EXTRA_TEXT, context.getString(R.string.supporter_email_body, order))
    try {
        context.startActivity(Intent.createChooser(email, context.getString(R.string.send_email_chooser_title)))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.error_no_email_app, Toast.LENGTH_SHORT).show()
    }
}
