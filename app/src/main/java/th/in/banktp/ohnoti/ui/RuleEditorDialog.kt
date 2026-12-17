package th.`in`.banktp.ohnoti.ui

import th.`in`.banktp.ohnoti.R
import androidx.compose.ui.res.stringResource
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import th.`in`.banktp.ohnoti.data.ANY_APP
import th.`in`.banktp.ohnoti.data.Condition
import th.`in`.banktp.ohnoti.data.MatchField
import th.`in`.banktp.ohnoti.data.MatchMode
import th.`in`.banktp.ohnoti.data.Rule
import th.`in`.banktp.ohnoti.data.RuleMatcher
import th.`in`.banktp.ohnoti.data.RuleStore
import th.`in`.banktp.ohnoti.service.NotificationLog
import th.`in`.banktp.ohnoti.service.SoundPlayer

private val FIELD_LABELS = listOf(MatchField.TITLE to R.string.ed_field_title, MatchField.TEXT to R.string.ed_field_text, MatchField.ANY to R.string.ed_field_any)
private val MODE_LABELS = listOf(MatchMode.CONTAINS to R.string.mode_contains, MatchMode.EXACT to R.string.mode_exact, MatchMode.REGEX to R.string.mode_regex_long)

@Composable
private fun AndDivider() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(Modifier.weight(1f))
        Text(stringResource(R.string.and), Modifier.padding(horizontal = 10.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        HorizontalDivider(Modifier.weight(1f))
    }
}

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
    var menuFor by remember { mutableStateOf<Int?>(null) }
    var active by remember { mutableIntStateOf(0) }
    var confirmDelete by remember { mutableStateOf(false) }
    var choosingSound by remember { mutableStateOf(false) }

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
    val conditions = rule.conditions
    val activeIdx = active.coerceIn(0, conditions.lastIndex)
    val activeCond = conditions[activeIdx]
    fun setCond(i: Int, c: Condition) { rule = rule.withConditions(conditions.toMutableList().also { it[i] = c }) }
    val suggestions = remember(recent, activeCond.field) {
        val src = if (activeCond.field == MatchField.TEXT) recent.map { it.text } else recent.map { it.title }
        src.map { it.trim() }.filter { it.isNotEmpty() && it.length <= 40 }.distinct().take(8)
    }
    val matchCount = remember(recent, rule) { recent.count { RuleMatcher.matches(rule, it) } }

    // An empty "Any app" rule would ring for every notification on the phone.
    val canSave = rule.soundUri != null && !(isAny && conditions.all { it.pattern.isBlank() })

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                // Top bar
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, stringResource(R.string.close)) }
                    Text(if (isNew) stringResource(R.string.new_rule) else stringResource(R.string.edit_rule), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    Button(onClick = { onSave(rule.copy(label = rule.label?.trim()?.ifEmpty { null })) }, enabled = canSave, modifier = Modifier.padding(end = 8.dp)) { Text(stringResource(R.string.save)) }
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
                                if (isAny) stringResource(R.string.ed_any_sub) else if (isNew) stringResource(R.string.ed_new_sub) else stringResource(R.string.ed_rule_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    OutlinedTextField(
                        value = rule.label.orEmpty(),
                        onValueChange = { rule = rule.copy(label = it.ifBlank { null }) },
                        label = { Text(stringResource(R.string.label_optional)) },
                        placeholder = { Text(if (isAny) stringResource(R.string.label_hint_any) else stringResource(R.string.label_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    SectionLabel(stringResource(R.string.when_label))
                    conditions.forEachIndexed { i, c ->
                        if (i > 0) AndDivider()
                        Box {
                            OutlinedTextField(
                                value = c.pattern,
                                onValueChange = { setCond(i, c.copy(pattern = it)) },
                                label = { Text("${stringResource(FIELD_LABELS.first { it.first == c.field }.second)} · ${stringResource(MODE_LABELS.first { it.first == c.mode }.second).lowercase()}") },
                                placeholder = { Text(if (c.field == MatchField.TEXT) stringResource(R.string.ph_text) else if (isAny) stringResource(R.string.ph_any) else stringResource(R.string.ph_title)) },
                                trailingIcon = {
                                    Row {
                                        IconButton(onClick = { menuFor = i }) { Icon(Icons.Default.ArrowDropDown, stringResource(R.string.what_to_check)) }
                                        if (conditions.size > 1) {
                                            IconButton(onClick = {
                                                rule = rule.withConditions(conditions.filterIndexed { j, _ -> j != i })
                                                active = 0
                                            }) { Icon(Icons.Default.Close, stringResource(R.string.remove_condition)) }
                                        }
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) active = i },
                            )
                            DropdownMenu(expanded = menuFor == i, onDismissRequest = { menuFor = null }) {
                                Text(stringResource(R.string.check), Modifier.padding(horizontal = 12.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                FIELD_LABELS.forEach { (f, l) ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(l)) },
                                        leadingIcon = { if (c.field == f) Icon(Icons.Default.Check, null) },
                                        onClick = { setCond(i, c.copy(field = f)); active = i; menuFor = null },
                                    )
                                }
                                HorizontalDivider()
                                Text(stringResource(R.string.how), Modifier.padding(horizontal = 12.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                MODE_LABELS.forEach { (m, l) ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(l)) },
                                        leadingIcon = { if (c.mode == m) Icon(Icons.Default.Check, null) },
                                        onClick = { setCond(i, c.copy(mode = m)); menuFor = null },
                                    )
                                }
                            }
                        }
                    }
                    TextButton(onClick = {
                        val f = if (conditions.any { it.field == MatchField.TEXT }) MatchField.TITLE else MatchField.TEXT
                        rule = rule.withConditions(conditions + Condition(field = f))
                        active = conditions.size
                    }) { Text(stringResource(R.string.and_also)) }

                    if (recent.isEmpty()) {
                        // Nothing seen yet: explain where suggestions come from, offer to watch the app.
                        Column(
                            Modifier.fillMaxWidth().clip16().background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                if (isAny) stringResource(R.string.no_recent_any) else stringResource(R.string.no_recent_app, app.label),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (!isAny && !watched) {
                                OutlinedButton(onClick = { store.addWatchedApp(rule.packageName) }) { Text(stringResource(R.string.watch_for_suggestions, app.label)) }
                            }
                        }
                    } else {
                        if (suggestions.isNotEmpty()) {
                            Text(
                                if (activeCond.field == MatchField.TEXT) stringResource(R.string.recent_messages_from, app.label) else stringResource(R.string.recent_from, app.label),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                suggestions.forEach { s ->
                                    FilterChip(
                                        selected = activeCond.pattern == s,
                                        onClick = { setCond(activeIdx, activeCond.copy(pattern = s)) },
                                        label = { Text(s, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    )
                                }
                            }
                        }

                        // Live check against recent notifications
                        val (checkText, good) = when {
                            conditions.all { it.pattern.isBlank() } && !isAny -> stringResource(R.string.matches_every, app.label) to true
                            matchCount > 0 -> stringResource(R.string.matches_n, matchCount, recent.size, app.label) to true
                            else -> stringResource(R.string.matches_none, recent.size, app.label) to false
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

                    SectionLabel(stringResource(R.string.play))
                    Row(
                        Modifier.fillMaxWidth().clip16().background(MaterialTheme.colorScheme.surfaceVariant).padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledIconButton(
                            onClick = { rule.soundUri?.let { SoundPlayer.play(context, Uri.parse(it)) } },
                            enabled = rule.soundUri != null,
                            shape = CircleShape,
                        ) { Icon(Icons.Default.PlayArrow, stringResource(R.string.play)) }
                        Spacer(Modifier.width(4.dp))
                        // Tap the sound name to open the picker popup.
                        Row(
                            Modifier.weight(1f).clip16().clickable { choosingSound = true }.padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                rule.soundName ?: stringResource(R.string.no_sound_yet),
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                stringResource(if (rule.soundUri == null) R.string.choose_arrow else R.string.change_arrow),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    if (choosingSound) SoundSourceDialog(pickers, locked = !isPro, onUpgrade = onUpgrade) { choosingSound = false }

                    PlayWhenSilentSwitch(rule.playWhenSilent, locked = !isPro, onUpgrade = onUpgrade) { rule = rule.copy(playWhenSilent = it) }

                    HorizontalDivider(Modifier.padding(top = 4.dp))
                    Row(
                        Modifier.fillMaxWidth().clickable { showMore = !showMore }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.more_options), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Icon(if (showMore) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null)
                    }
                    if (showMore) {
                        OptionSwitch(stringResource(R.string.match_case), !rule.ignoreCase) { rule = rule.copy(ignoreCase = !it) }
                        OptionSwitch(stringResource(R.string.rule_on), rule.enabled) { rule = rule.copy(enabled = it) }
                    }
                    if (!isNew) {
                        Button(
                            onClick = { confirmDelete = true },
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            ),
                        ) { Text(stringResource(R.string.delete_rule)) }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_rule_q)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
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
