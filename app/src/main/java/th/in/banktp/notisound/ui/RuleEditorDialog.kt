package th.`in`.banktp.notisound.ui

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import th.`in`.banktp.notisound.data.MatchField
import th.`in`.banktp.notisound.data.MatchMode
import th.`in`.banktp.notisound.data.Rule
import th.`in`.banktp.notisound.service.SoundPlayer

@Composable
fun RuleEditorDialog(
    initial: Rule,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (Rule) -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var rule by remember { mutableStateOf(initial) }
    var pickApp by remember { mutableStateOf(false) }

    // Option 1: any audio file on the phone. We keep read permission across reboots.
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            rule = rule.copy(soundUri = uri.toString(), soundName = SystemHelpers.displayName(context, uri))
        }
    }
    // Option 2: the phone's built-in notification sounds.
    val tonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = res.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            if (uri != null) {
                val name = RingtoneManager.getRingtone(context, uri)?.getTitle(context) ?: "System sound"
                rule = rule.copy(soundUri = uri.toString(), soundName = name)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "New rule" else "Edit rule") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("App", style = MaterialTheme.typography.labelLarge)
                OutlinedCard(Modifier.fillMaxWidth().clickable { pickApp = true }) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (rule.packageName.isNotEmpty()) {
                            AppIcon(SystemHelpers.appEntry(context, rule.packageName))
                            Spacer(Modifier.width(12.dp))
                            Text(rule.appLabel)
                        } else Text("Choose an app…")
                    }
                }

                Text("Match", style = MaterialTheme.typography.labelLarge)
                ChipRow(MatchField.entries, rule.field, { it.label }) { rule = rule.copy(field = it) }
                ChipRow(MatchMode.entries, rule.mode, { it.label }) { rule = rule.copy(mode = it) }
                OutlinedTextField(
                    value = rule.pattern,
                    onValueChange = { rule = rule.copy(pattern = it) },
                    label = { Text("Chat room, sender or words") },
                    supportingText = { Text("Leave empty to match every notification from the app.") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = rule.ignoreCase, onCheckedChange = { rule = rule.copy(ignoreCase = it) })
                    Text("Ignore upper/lower case")
                }

                Text("Sound", style = MaterialTheme.typography.labelLarge)
                Text(rule.soundName ?: "None chosen")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        tonePicker.launch(
                            Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, rule.soundUri?.let(Uri::parse))
                        )
                    }) { Text("Phone sounds") }
                    OutlinedButton(onClick = { filePicker.launch(arrayOf("audio/*")) }) { Text("Audio file") }
                }
                if (rule.soundUri != null) {
                    TextButton(onClick = { SoundPlayer.play(context, Uri.parse(rule.soundUri)) }) { Text("▶ Test sound") }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = rule.packageName.isNotEmpty() && rule.soundUri != null,
                onClick = { onSave(rule) },
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (!isNew) TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )

    if (pickApp) {
        AppPickerDialog(onDismiss = { pickApp = false }) { app ->
            rule = rule.copy(packageName = app.packageName, appLabel = app.label)
            pickApp = false
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChipRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { opt ->
            FilterChip(selected = opt == selected, onClick = { onSelect(opt) }, label = { Text(label(opt)) })
        }
    }
}
