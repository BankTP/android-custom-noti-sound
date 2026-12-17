package th.`in`.banktp.notisound.ui

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import th.`in`.banktp.notisound.service.SoundPlayer

/**
 * "Phone sounds" / "Audio file" buttons plus a test button.
 * [onPicked] gets the sound's uri and display name.
 */
@Composable
fun SoundPickerButtons(currentUri: String?, onPicked: (uri: String, name: String) -> Unit) {
    val context = LocalContext.current

    // Any audio file on the phone. We keep read permission across reboots.
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            onPicked(uri.toString(), SystemHelpers.displayName(context, uri))
        }
    }
    // The phone's built-in notification sounds.
    val tonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = res.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            if (uri != null) {
                val name = RingtoneManager.getRingtone(context, uri)?.getTitle(context) ?: "System sound"
                onPicked(uri.toString(), name)
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                tonePicker.launch(
                    Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, currentUri?.let(Uri::parse))
                )
            }) { Text("Phone sounds") }
            OutlinedButton(onClick = { filePicker.launch(arrayOf("audio/*")) }) { Text("Audio file") }
        }
        if (currentUri != null) {
            TextButton(onClick = { SoundPlayer.play(context, Uri.parse(currentUri)) }) { Text("▶ Test sound") }
        }
    }
}

/** Picks the sound an app plays when none of its rules match. */
@Composable
fun DefaultSoundDialog(
    appLabel: String,
    currentUri: String?,
    currentName: String?,
    onDismiss: () -> Unit,
    onSave: (uri: String?, name: String?) -> Unit,
) {
    var uri by remember { mutableStateOf(currentUri) }
    var name by remember { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Default sound for $appLabel") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Plays for any $appLabel notification that none of its rules match.")
                Text(if (uri == null) "Stay quiet (the app's own sound only)" else "♪ ${name ?: "Sound"}", style = MaterialTheme.typography.titleSmall)
                SoundPickerButtons(uri) { u, n -> uri = u; name = n }
                if (uri != null) {
                    TextButton(onClick = { uri = null; name = null }, modifier = Modifier.padding(0.dp)) { Text("Stay quiet instead") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(uri, name) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
