package th.`in`.banktp.ohnoti.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.draw.clip
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import th.`in`.banktp.ohnoti.data.ANY_APP
import th.`in`.banktp.ohnoti.data.MatchField
import th.`in`.banktp.ohnoti.data.MatchMode
import th.`in`.banktp.ohnoti.data.Rule
import th.`in`.banktp.ohnoti.data.RuleMatcher
import th.`in`.banktp.ohnoti.data.RuleStore
import th.`in`.banktp.ohnoti.service.NotificationLog
import th.`in`.banktp.ohnoti.service.SoundPlayer

private val FIELD_LABELS = listOf(MatchField.TITLE to "Chat / title", MatchField.TEXT to "Message", MatchField.ANY to "Either")

/**
 * Full-screen rule editor. The app is fixed: it comes from the app card's "Add rule"
 * or from the notification tapped in the Watch tab.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RuleEditorDialog(
    initial: Rule,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (Rule) -> Unit,
    onDelete: () -> Unit,
    isPro: Boolean = true,
    onUpgrade: () -> Unit = {},
) {
    val context = LocalContext.current
    var rule by remember { mutableStateOf(initial) }
    var showMore by remember { mutableStateOf(initial.mode == MatchMode.REGEX || !initial.ignoreCase) }
    var modeMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val isAny = rule.packageName == ANY_APP
    val store = remember { RuleStore.get(context) }
    val watchedApps by store.watchedApps.collectAsStateWithLifecycle()
    val watched = rule.packageName in watchedApps
    val app = remember(rule.packageName) { SystemHelpers.appEntry(context, rule.packageName) }
    val pickers = rememberSoundPickers(rule.soundUri) { uri, name -> rule = rule.copy(soundUri = uri, soundName = name) }

    // Recent notifications for this app (all watched apps for "Any app"), to suggest names and test the rule.
    val log by NotificationLog.entries.collectAsStateWithLifecycle()
    val recent = remember(log, rule.packageName) {
        log.map { it.info }.filter { isAny || it.packageName == rule.packageName }
    }
    val suggestions = remember(recent, rule.field) {
        val src = if (rule.field == MatchField.TEXT) recent.map { it.text } else recent.map { it.title }
        src.map { it.trim() }.filter { it.isNotEmpty() && it.length <= 40 }.distinct().take(8)
    }
    val matchCount = remember(recent, rule) { recent.count { RuleMatcher.matches(rule, it) } }

    // An empty "Any app" rule would ring for every notification on the phone.
    val canSave = rule.soundUri != null && !(isAny && rule.pattern.isBlank())

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                // Top bar
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Close") }
                    Text(if (isNew) "New rule" else "Edit rule", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    Button(onClick = { onSave(rule.copy(label = rule.label?.trim()?.ifEmpty { null })) }, enabled = canSave, modifier = Modifier.padding(end = 8.dp)) { Text("Save") }
                }

                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // App, on its own line
                    Row(
                        Modifier.fillMaxWidth().clip16().background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(app, size = 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(app.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (isAny) "Checked for every app, before app rules" else if (isNew) "New rule for this app" else "Rule for this app",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    OutlinedTextField(
                        value = rule.label.orEmpty(),
                        onValueChange = { rule = rule.copy(label = it.ifBlank { null }) },
                        label = { Text("Label (optional)") },
                        placeholder = { Text(if (isAny) "e.g. Urgent anywhere" else "e.g. Family group") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    SectionLabel("When")
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        FIELD_LABELS.forEachIndexed { i, (field, label) ->
                            SegmentedButton(
                                selected = rule.field == field,
                                onClick = { rule = rule.copy(field = field) },
                                shape = SegmentedButtonDefaults.itemShape(i, FIELD_LABELS.size),
                            ) { Text(label, maxLines = 1) }
                        }
                    }
                    Box {
                        OutlinedTextField(
                            value = rule.pattern,
                            onValueChange = { rule = rule.copy(pattern = it) },
                            label = {
                                Text(
                                    when (rule.mode) {
                                        MatchMode.CONTAINS -> "contains"
                                        MatchMode.EXACT -> "is exactly"
                                        MatchMode.REGEX -> "matches regex"
                                    }
                                )
                            },
                            placeholder = { Text(if (isAny) "e.g. urgent, or your name" else "e.g. Family") },
                            trailingIcon = {
                                IconButton(onClick = { modeMenu = true }) { Icon(Icons.Default.ArrowDropDown, "How to match") }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        DropdownMenu(expanded = modeMenu, onDismissRequest = { modeMenu = false }) {
                            listOf(MatchMode.CONTAINS to "Contains", MatchMode.EXACT to "Is exactly", MatchMode.REGEX to "Matches regex").forEach { (m, l) ->
                                DropdownMenuItem(
                                    text = { Text(l) },
                                    leadingIcon = { if (rule.mode == m) Icon(Icons.Default.Check, null) },
                                    onClick = { rule = rule.copy(mode = m); modeMenu = false },
                                )
                            }
                        }
                    }

                    if (recent.isEmpty()) {
                        // Nothing seen yet: explain where suggestions come from, offer to watch the app.
                        Column(
                            Modifier.fillMaxWidth().clip16().background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                if (isAny) "No recent messages yet." else "No recent ${app.label} messages yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (!isAny && !watched) {
                                OutlinedButton(onClick = { store.addWatchedApp(rule.packageName) }) { Text("Watch ${app.label} for suggestions") }
                            }
                        }
                    } else {
                        if (suggestions.isNotEmpty()) {
                            Text(
                                "Recent from ${app.label}, tap to use:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                suggestions.forEach { s ->
                                    FilterChip(
                                        selected = rule.pattern == s,
                                        onClick = { rule = rule.copy(pattern = s) },
                                        label = { Text(s, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    )
                                }
                            }
                        }

                        // Live check against recent notifications
                        val (checkText, good) = when {
                            rule.pattern.isBlank() && !isAny -> "Matches every ${app.label} notification." to true
                            matchCount > 0 -> "✓ Matches $matchCount of the last ${recent.size} ${app.label} notifications" to true
                            else -> "Matches none of the last ${recent.size} ${app.label} notifications" to false
                        }
                        Text(
                            checkText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (good) Color(0xFF1D6B46) else MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth().clip16().background(
                                if (good) Color(0xFFEEF8F3) else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                            ).padding(12.dp),
                        )

                    }

                    SectionLabel("Play")
                    Row(
                        Modifier.fillMaxWidth().clip16().background(MaterialTheme.colorScheme.surfaceVariant).padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledIconButton(
                            onClick = { rule.soundUri?.let { SoundPlayer.play(context, Uri.parse(it)) } },
                            enabled = rule.soundUri != null,
                            shape = CircleShape,
                        ) { Icon(Icons.Default.PlayArrow, "Play") }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            rule.soundName ?: "No sound chosen yet",
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = pickers.pickPhoneSound, modifier = Modifier.weight(1f).height(56.dp)) { Text("🔔  Phone sounds") }
                        OutlinedButton(onClick = if (isPro) pickers.pickAudioFile else onUpgrade, modifier = Modifier.weight(1f).height(56.dp)) {
                            Text("📁  My audio files")
                            if (!isPro) { Spacer(Modifier.width(6.dp)); ProBadge() }
                        }
                    }

                    PlayWhenSilentSwitch(rule.playWhenSilent, locked = !isPro, onUpgrade = onUpgrade) { rule = rule.copy(playWhenSilent = it) }

                    HorizontalDivider(Modifier.padding(top = 4.dp))
                    Row(
                        Modifier.fillMaxWidth().clickable { showMore = !showMore }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("More options", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Icon(if (showMore) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null)
                    }
                    if (showMore) {
                        OptionSwitch("Match upper/lower case exactly", !rule.ignoreCase) { rule = rule.copy(ignoreCase = !it) }
                        OptionSwitch("Rule is on", rule.enabled) { rule = rule.copy(enabled = it) }
                    }
                    if (!isNew) {
                        Button(
                            onClick = { confirmDelete = true },
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            ),
                        ) { Text("Delete rule") }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this rule?") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

private fun Modifier.clip16() = this.then(Modifier.clip(RoundedCornerShape(16.dp)))

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun OptionSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
