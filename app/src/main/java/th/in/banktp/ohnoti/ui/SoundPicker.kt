package th.`in`.banktp.ohnoti.ui

import th.`in`.banktp.ohnoti.R
import androidx.compose.ui.res.stringResource
import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import th.`in`.banktp.ohnoti.service.SoundPlayer

/** Launchers for the two ways to pick a sound. */
class SoundPickers(val pickPhoneSound: () -> Unit, val pickAudioFile: () -> Unit)

/** [onPicked] gets the chosen sound's uri and display name. */
@Composable
fun rememberSoundPickers(currentUri: String?, onPicked: (uri: String, name: String) -> Unit): SoundPickers {
    val context = LocalContext.current
    val latest by rememberUpdatedState(onPicked)

    // Any audio file on the phone. We keep read permission across reboots.
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            latest(uri.toString(), SystemHelpers.displayName(context, uri))
        }
    }
    // The phone's built-in notification sounds.
    val tonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = res.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            if (uri != null) {
                val name = RingtoneManager.getRingtone(context, uri)?.getTitle(context) ?: context.getString(R.string.system_sound)
                latest(uri.toString(), name)
            }
        }
    }
    return SoundPickers(
        pickPhoneSound = {
            tonePicker.launch(
                Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, currentUri?.let(Uri::parse))
            )
        },
        pickAudioFile = { filePicker.launch(arrayOf("audio/*")) },
    )
}

/** Popup with the two ways to pick a sound, each on its own line. "My audio files" is Pro. */
@Composable
fun SoundSourceDialog(pickers: SoundPickers, locked: Boolean, onUpgrade: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.choose_sound)) },
        text = {
            Column {
                ListItem(
                    modifier = Modifier.clickable { onDismiss(); pickers.pickPhoneSound() },
                    leadingContent = { Text("🔔", style = MaterialTheme.typography.titleLarge) },
                    headlineContent = { Text(stringResource(R.string.phone_sounds)) },
                    supportingContent = { Text(stringResource(R.string.phone_sounds_sub)) },
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                )
                ListItem(
                    modifier = Modifier.clickable { onDismiss(); if (locked) onUpgrade() else pickers.pickAudioFile() },
                    leadingContent = { Text("📁", style = MaterialTheme.typography.titleLarge) },
                    headlineContent = {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text(stringResource(R.string.my_audio))
                            if (locked) { Spacer(Modifier.width(8.dp)); ProBadge() }
                        }
                    },
                    supportingContent = { Text(stringResource(R.string.my_audio_sub)) },
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                )
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** "Choose / Change" button that opens [SoundSourceDialog], plus a test button. */
@Composable
fun SoundPickerButtons(currentUri: String?, locked: Boolean = false, onUpgrade: () -> Unit = {}, onPicked: (uri: String, name: String) -> Unit) {
    val context = LocalContext.current
    val pickers = rememberSoundPickers(currentUri, onPicked)
    var choosing by remember { mutableStateOf(false) }
    if (choosing) SoundSourceDialog(pickers, locked, onUpgrade) { choosing = false }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { choosing = true }) {
            Text(stringResource(if (currentUri == null) R.string.choose_arrow else R.string.change_arrow))
        }
        if (currentUri != null) {
            TextButton(onClick = { SoundPlayer.play(context, Uri.parse(currentUri)) }) { Text(stringResource(R.string.test_sound)) }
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
    currentPlayWhenSilent: Boolean,
    isPro: Boolean = true,
    onUpgrade: () -> Unit = {},
    onSave: (uri: String?, name: String?, playWhenSilent: Boolean) -> Unit,
) {
    var uri by remember { mutableStateOf(currentUri) }
    var name by remember { mutableStateOf(currentName) }
    var always by remember { mutableStateOf(currentPlayWhenSilent) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.default_sound_for, appLabel)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.default_sound_desc, appLabel))
                Text(if (uri == null) stringResource(R.string.stay_quiet_own) else "♪ ${name ?: stringResource(R.string.sound_cap)}", style = MaterialTheme.typography.titleSmall)
                SoundPickerButtons(uri, locked = !isPro, onUpgrade = onUpgrade) { u, n -> uri = u; name = n }
                if (uri != null) {
                    PlayWhenSilentSwitch(always, locked = !isPro, onUpgrade = onUpgrade) { always = it }
                    TextButton(onClick = { uri = null; name = null }, modifier = Modifier.padding(0.dp)) { Text(stringResource(R.string.stay_quiet_instead)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(uri, name, always) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** "Play even on silent" switch, used by rules and by the Everything else sound. */
@Composable
fun PlayWhenSilentSwitch(checked: Boolean, locked: Boolean = false, onUpgrade: () -> Unit = {}, onChange: (Boolean) -> Unit) {
    // When locked, a switch that is already on can still be turned off; turning it on asks for Pro.
    val toggle: (Boolean) -> Unit = { v -> if (locked && v) onUpgrade() else onChange(v) }
    Row(
        Modifier.fillMaxWidth().clickable { toggle(!checked) },
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(stringResource(R.string.play_even_silent), style = MaterialTheme.typography.bodyLarge)
                if (locked) { Spacer(Modifier.width(8.dp)); ProBadge() }
            }
            Text(
                stringResource(R.string.play_even_silent_sub),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = toggle)
    }
}
