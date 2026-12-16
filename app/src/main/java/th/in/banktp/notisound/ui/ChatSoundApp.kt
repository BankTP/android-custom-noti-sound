package th.`in`.banktp.notisound.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import th.`in`.banktp.notisound.data.MatchField
import th.`in`.banktp.notisound.data.MatchMode
import th.`in`.banktp.notisound.data.Rule
import th.`in`.banktp.notisound.data.RuleStore
import th.`in`.banktp.notisound.service.NotificationLog
import java.text.DateFormat
import java.util.Date

@Composable
fun ChatSoundApp() {
    val scheme = if (androidx.compose.foundation.isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
    MaterialTheme(colorScheme = scheme) { HomeScreen() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen() {
    val context = LocalContext.current
    val store = remember { RuleStore.get(context) }
    val rules by store.rules.collectAsStateWithLifecycle()
    val watched by store.watchedApps.collectAsStateWithLifecycle()
    val enabled by store.enabled.collectAsStateWithLifecycle()
    val log by NotificationLog.entries.collectAsStateWithLifecycle()

    var hasAccess by remember { mutableStateOf(SystemHelpers.hasNotificationAccess(context)) }
    var batteryOk by remember { mutableStateOf(SystemHelpers.isIgnoringBatteryOptimizations(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasAccess = SystemHelpers.hasNotificationAccess(context)
        batteryOk = SystemHelpers.isIgnoringBatteryOptimizations(context)
    }

    var editing by remember { mutableStateOf<Rule?>(null) }
    var showAppPicker by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ChatSound") },
                actions = {
                    Text(if (enabled) "On" else "Off", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = enabled, onCheckedChange = store::setEnabled)
                    Spacer(Modifier.width(12.dp))
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editing = newRule(null, null) },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Add rule") },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp, padding.calculateTopPadding() + 8.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!hasAccess) item {
                SetupCard(
                    "Notification access needed",
                    "ChatSound needs to read notifications so it can play your sounds. Turn on ChatSound on the next screen.",
                    "Grant access",
                ) { SystemHelpers.openNotificationAccessSettings(context) }
            }
            if (hasAccess && !batteryOk) item {
                SetupCard(
                    "Keep ChatSound running",
                    "Some phones stop background apps to save battery. Allow ChatSound to run unrestricted so sounds aren't missed.",
                    "Allow",
                ) { SystemHelpers.requestIgnoreBatteryOptimizations(context) }
            }

            item { SectionHeader("Rules", "Checked top to bottom. The first match plays its sound.") }
            if (rules.isEmpty()) item {
                Text(
                    "No rules yet. Add one, or pick a notification below to make a rule from it.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            items(rules, key = { it.id }) { rule ->
                RuleRow(
                    rule,
                    onClick = { editing = rule },
                    onToggle = { store.upsert(rule.copy(enabled = it)) },
                    onUp = { store.move(rule.id, -1) },
                    onDown = { store.move(rule.id, 1) },
                )
            }

            item {
                SectionHeader("Watched apps", "Recent notifications from these apps appear below.")
            }
            items(watched.toList().sorted(), key = { "app:$it" }) { pkg ->
                WatchedAppRow(
                    SystemHelpers.appEntry(context, pkg),
                    onSilence = { SystemHelpers.openAppNotificationSettings(context, pkg) },
                    onRemove = { store.removeWatchedApp(pkg) },
                )
            }
            item {
                OutlinedButton(onClick = { showAppPicker = true }) {
                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Watch an app")
                }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        SectionHeader("Recent notifications", "Tap one to make a rule for that chat.")
                    }
                    if (log.isNotEmpty()) TextButton(onClick = NotificationLog::clear) { Text("Clear") }
                }
            }
            if (log.isEmpty()) item {
                Text(
                    if (watched.isEmpty()) "Watch an app first, then send yourself a message in it."
                    else "Nothing yet. New notifications from watched apps will show here.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            items(log) { entry ->
                val matched = rules.firstOrNull { it.id == entry.matchedRuleId }
                ListItem(
                    modifier = Modifier.clickable {
                        editing = newRule(entry.info.packageName, entry.info.appLabel).copy(pattern = entry.info.title)
                    },
                    overlineContent = {
                        Text("${entry.info.appLabel} · ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(entry.info.postTime))}")
                    },
                    headlineContent = { Text(entry.info.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Column {
                            Text(entry.info.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (matched != null) "Played: ${matched.soundName ?: "sound"}" else "No rule matched",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (matched != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            )
                        }
                    },
                )
            }
        }
    }

    editing?.let { rule ->
        RuleEditorDialog(
            initial = rule,
            isNew = rules.none { it.id == rule.id },
            onDismiss = { editing = null },
            onSave = { store.upsert(it); editing = null },
            onDelete = { store.delete(rule.id); editing = null },
        )
    }
    if (showAppPicker) {
        AppPickerDialog(onDismiss = { showAppPicker = false }) { app ->
            store.addWatchedApp(app.packageName); showAppPicker = false
        }
    }
}

private fun newRule(pkg: String?, label: String?) = Rule(
    packageName = pkg ?: "",
    appLabel = label ?: "",
    field = MatchField.TITLE,
    mode = MatchMode.CONTAINS,
    pattern = "",
    soundUri = null,
    soundName = null,
)

@Composable
private fun SectionHeader(title: String, subtitle: String) {
    Column(Modifier.padding(top = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SetupCard(title: String, body: String, action: String, onClick: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onClick) { Text(action) }
        }
    }
}

@Composable
private fun RuleRow(rule: Rule, onClick: () -> Unit, onToggle: (Boolean) -> Unit, onUp: () -> Unit, onDown: () -> Unit) {
    val context = LocalContext.current
    val app = remember(rule.packageName) { SystemHelpers.appEntry(context, rule.packageName) }
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(app)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(app.label, style = MaterialTheme.typography.labelMedium)
                Text(
                    if (rule.pattern.isEmpty()) "Any notification"
                    else "${rule.field.label.substringBefore(" (")} ${rule.mode.label.lowercase()} \"${rule.pattern}\"",
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text("♪ ${rule.soundName ?: "No sound chosen"}", style = MaterialTheme.typography.bodySmall)
            }
            Column {
                IconButton(onClick = onUp, Modifier.size(32.dp)) { Icon(Icons.Default.KeyboardArrowUp, "Move up") }
                IconButton(onClick = onDown, Modifier.size(32.dp)) { Icon(Icons.Default.KeyboardArrowDown, "Move down") }
            }
            Switch(checked = rule.enabled, onCheckedChange = onToggle)
        }
    }
}

@Composable
private fun WatchedAppRow(app: AppEntry, onSilence: () -> Unit, onRemove: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        AppIcon(app)
        Spacer(Modifier.width(12.dp))
        Text(app.label, Modifier.weight(1f))
        TextButton(onClick = onSilence) { Text("Mute its sound") }
        IconButton(onClick = onRemove) { Icon(Icons.Default.Close, "Stop watching") }
    }
}

@Composable
internal fun AppIcon(app: AppEntry) {
    val bitmap = remember(app.packageName) { app.icon?.toBitmap(96, 96)?.asImageBitmap() }
    if (bitmap != null) Image(bitmap, null, Modifier.size(36.dp))
    else Icon(Icons.Default.Notifications, null, Modifier.size(36.dp))
}
