package com.sameerasw.overcast.ui.features.weather

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsBackup
import com.sameerasw.overcast.ui.core.cards.IconToggleItem
import com.sameerasw.overcast.utils.HapticUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun BackupSettingsItems() {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    var confirmBackup by remember { mutableStateOf(false) }
    var restoreFrom by remember { mutableStateOf<Uri?>(null) }

    fun run(done: Int, failed: Int, action: suspend () -> Unit) {
        scope.launch {
            val message = try {
                action()
                done
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    val createFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(SettingsBackup.MIME_TYPE)) { uri ->
        if (uri != null) run(R.string.backup_done, R.string.backup_failed) { SettingsBackup.export(context, uri) }
    }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> restoreFrom = uri }

    IconToggleItem(
        iconRes = R.drawable.rounded_download_24,
        title = stringResource(R.string.backup_title),
        showToggle = false,
        onClick = { confirmBackup = true },
    )
    IconToggleItem(
        iconRes = R.drawable.rounded_refresh_24,
        title = stringResource(R.string.restore_title),
        showToggle = false,
        onClick = { openFile.launch(arrayOf(SettingsBackup.MIME_TYPE, "text/*", "application/octet-stream")) },
    )

    if (confirmBackup) {
        ConfirmDialog(
            title = R.string.backup_title,
            text = R.string.backup_message,
            confirm = R.string.backup_action,
            onConfirm = { createFile.launch(SettingsBackup.FILE_NAME) },
            onDismiss = { confirmBackup = false },
        )
    }
    restoreFrom?.let { uri ->
        ConfirmDialog(
            title = R.string.restore_title,
            text = R.string.restore_message,
            confirm = R.string.restore_action,
            onConfirm = {
                run(R.string.restore_done, R.string.restore_failed) {
                    SettingsBackup.restore(context, uri)
                    activity?.recreate()
                }
            },
            onDismiss = { restoreFrom = null },
        )
    }
}

@Composable
private fun ConfirmDialog(title: Int, text: Int, confirm: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val view = LocalView.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(text)) },
        confirmButton = {
            TextButton(
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    onDismiss()
                    onConfirm()
                },
            ) { Text(stringResource(confirm)) }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    onDismiss()
                },
            ) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}
