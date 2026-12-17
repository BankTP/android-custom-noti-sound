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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalView
import android.view.HapticFeedbackConstants
import sh.calvin.reorderable.ReorderableColumn
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import th.`in`.banktp.notisound.data.ANY_APP
import th.`in`.banktp.notisound.data.AppSettings
import th.`in`.banktp.notisound.data.MatchField
import th.`in`.banktp.notisound.data.MatchMode
import th.`in`.banktp.notisound.data.Rule
import th.`in`.banktp.notisound.data.RuleStore
import th.`in`.banktp.notisound.service.NotificationLog
import java.text.DateFormat
import java.util.Date

private enum class Tab(val label: String, val icon: ImageVector) {
    RULES("Rules", Icons.Default.List),
    NOTIFICATIONS("Watch", Icons.Default.Notifications),
    SETTINGS("Settings", Icons.Default.Settings),
}

@Composable
fun KnowThatNotiApp() {
    val scheme = if (androidx.compose.foundation.isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
    MaterialTheme(colorScheme = scheme) { MainScreen() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreen() {
    val context = LocalContext.current
    val store = remember { RuleStore.get(context) }
    val rules by store.rules.collectAsStateWithLifecycle()
    val enabled by store.enabled.collectAsStateWithLifecycle()

    var hasAccess by remember { mutableStateOf(SystemHelpers.hasNotificationAccess(context)) }
    var batteryOk by remember { mutableStateOf(SystemHelpers.isIgnoringBatteryOptimizations(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasAccess = SystemHelpers.hasNotificationAccess(context)
        batteryOk = SystemHelpers.isIgnoringBatteryOptimizations(context)
    }

    var tab by rememberSaveable { mutableStateOf(Tab.RULES) }
    var editing by remember { mutableStateOf<Rule?>(null) }
    var guide by remember { mutableStateOf<Perm?>(null) }
    var addingApp by remember { mutableStateOf(false) }
    val missing = Perm.missing(hasAccess, batteryOk)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (tab == Tab.RULES) "KnowThatNoti" else tab.label) },
                actions = {
                    if (tab == Tab.RULES) {
                        // Global on/off for all custom sounds.
                        Text(
                            if (enabled) "On" else "Off",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        )
                        Spacer(Modifier.width(8.dp))
                        Switch(checked = enabled, onCheckedChange = store::setEnabled)
                        Spacer(Modifier.width(12.dp))
                    } else if (!enabled) {
                        AssistChip(
                            onClick = { store.setEnabled(true) },
                            label = { Text("Paused · tap to resume") },
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = {
                            BadgedBox(badge = {
                                if (t == Tab.SETTINGS && (!hasAccess || !batteryOk)) Badge()
                            }) { Icon(t.icon, null) }
                        },
                        label = { Text(t.label) },
                    )
                }
            }
        },
        floatingActionButton = {
            if (tab == Tab.RULES) {
                ExtendedFloatingActionButton(
                    onClick = { addingApp = true },
                    icon = { Icon(Icons.Default.Add, null) },
                    text = { Text("Add app") },
                )
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (tab) {
                Tab.RULES -> RulesTab(
                    store, rules, missing,
                    onGuide = { guide = it },
                    onEdit = { editing = it },
                    onNewRule = { pkg, label -> editing = newRule(pkg, label) },
                )
                Tab.NOTIFICATIONS -> NotificationsTab(
                    store, rules, missing,
                    onGuide = { guide = it },
                    onMakeRule = { pkg, label, title ->
                        editing = newRule(pkg, label).copy(pattern = title)
                    },
                )
                Tab.SETTINGS -> SettingsTab(store, hasAccess, batteryOk, onGuide = { guide = it })
            }
        }
    }

    guide?.let { perm -> PermissionGuideDialog(perm, onDismiss = { guide = null }) }

    if (addingApp) {
        AppPickerDialog(onDismiss = { addingApp = false }) { app ->
            store.addWatchedApp(app.packageName); addingApp = false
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
}

// ---------------------------------------------------------------- Rules tab

@Composable
private fun RulesTab(
    store: RuleStore,
    rules: List<Rule>,
    missing: List<Perm>,
    onGuide: (Perm) -> Unit,
    onEdit: (Rule) -> Unit,
    onNewRule: (pkg: String, label: String) -> Unit,
) {
    val context = LocalContext.current
    val watched by store.watchedApps.collectAsStateWithLifecycle()
    val appSettings by store.appSettings.collectAsStateWithLifecycle()
    var defaultSoundFor by remember { mutableStateOf<AppEntry?>(null) }
    var removing by remember { mutableStateOf<AppEntry?>(null) }

    // "Any app" first, then every app that is watched or has rules, by name.
    val apps = remember(watched, rules) {
        val pkgs = (watched + rules.map { it.packageName }).filter { it != ANY_APP && it.isNotEmpty() }.toSet()
        listOf(SystemHelpers.appEntry(context, ANY_APP)) +
            pkgs.map { SystemHelpers.appEntry(context, it) }.sortedBy { it.label.lowercase() }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (missing.isNotEmpty()) item { PermissionBanners(missing, onGuide) }
        item {
            Hint("Tap an app to open it. Any app rules are checked first, then the app's rules top to bottom (hold ≡ and drag to reorder), then its default sound.")
        }
        items(apps, key = { "group:${it.packageName}" }) { app ->
            AppGroupCard(
                app = app,
                settings = appSettings[app.packageName] ?: AppSettings(),
                rules = rules.filter { it.packageName == app.packageName },
                onToggleApp = { on -> store.updateApp(app.packageName) { it.copy(enabled = on) } },
                onDefaultSound = { defaultSoundFor = app },
                onRemove = { removing = app },
                onAddRule = { onNewRule(app.packageName, app.label) },
                onEdit = onEdit,
                onToggleRule = { r, on -> store.upsert(r.copy(enabled = on)) },
                onReorder = { from, to -> store.reorder(app.packageName, from, to) },
            )
        }
        if (apps.size == 1) item {
            Text(
                "Tap Add app to start, for example LINE or your calendar. You can also tap a message in the Watch tab to make a rule for it.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }

    defaultSoundFor?.let { app ->
        val cur = appSettings[app.packageName] ?: AppSettings()
        DefaultSoundDialog(
            appLabel = app.label,
            currentUri = cur.defaultSoundUri,
            currentName = cur.defaultSoundName,
            onDismiss = { defaultSoundFor = null },
            onSave = { uri, name ->
                store.updateApp(app.packageName) { it.copy(defaultSoundUri = uri, defaultSoundName = name) }
                defaultSoundFor = null
            },
        )
    }
    removing?.let { app ->
        val count = rules.count { it.packageName == app.packageName }
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove ${app.label}?") },
            text = { Text(if (count == 0) "It stops being watched." else "Its $count rule(s) and default sound will be deleted, and it stops being watched.") },
            confirmButton = {
                TextButton(onClick = { store.removeApp(app.packageName); removing = null }) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AppGroupCard(
    app: AppEntry,
    settings: AppSettings,
    rules: List<Rule>,
    onToggleApp: (Boolean) -> Unit,
    onDefaultSound: () -> Unit,
    onRemove: () -> Unit,
    onAddRule: () -> Unit,
    onEdit: (Rule) -> Unit,
    onToggleRule: (Rule, Boolean) -> Unit,
    onReorder: (from: Int, to: Int) -> Unit,
) {
    val isAny = app.packageName == ANY_APP
    // Collapsed by default; remembered while the app is open.
    var expanded by rememberSaveable(app.packageName) { mutableStateOf(false) }
    val view = LocalView.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(app)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(app.label, style = MaterialTheme.typography.titleMedium)
                    val count = "${rules.size} rule${if (rules.size == 1) "" else "s"}"
                    Text(
                        when {
                            isAny && rules.isEmpty() -> "Keyword rules for every app"
                            isAny -> "$count for every app"
                            settings.defaultSoundUri != null -> "$count · else ♪ ${settings.defaultSoundName ?: "sound"}"
                            else -> count
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    if (expanded) "Collapse" else "Expand",
                )
                Spacer(Modifier.width(4.dp))
                Switch(checked = settings.enabled, onCheckedChange = onToggleApp)
            }

            if (expanded) Column(Modifier.alpha(if (settings.enabled) 1f else 0.45f)) {
                ReorderableColumn(
                    list = rules,
                    onSettle = { from, to -> onReorder(from, to) },
                    onMove = { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) },
                ) { _, rule, isDragging ->
                    key(rule.id) {
                        ReorderableItem {
                            Surface(
                                tonalElevation = if (isDragging) 6.dp else 0.dp,
                                shadowElevation = if (isDragging) 4.dp else 0.dp,
                                color = if (isDragging) MaterialTheme.colorScheme.surface else androidx.compose.ui.graphics.Color.Transparent,
                            ) {
                                RuleRow(
                                    rule,
                                    dragHandle = Modifier.draggableHandle(
                                        onDragStarted = { view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) },
                                    ),
                                    showHandle = rules.size > 1,
                                    onClick = { onEdit(rule) },
                                    onToggle = { onToggleRule(rule, it) },
                                )
                            }
                        }
                    }
                }
                if (!isAny) {
                    ListItem(
                        modifier = Modifier.clickable(onClick = onDefaultSound),
                        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                        headlineContent = {
                            Text(
                                if (settings.defaultSoundUri == null) "Everything else: stay quiet"
                                else "Everything else: ♪ ${settings.defaultSoundName ?: "sound"}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        supportingContent = { Text("Default sound when no rule matches. Tap to change.") },
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onAddRule, modifier = Modifier.padding(start = 4.dp)) {
                        Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Add rule")
                    }
                    Spacer(Modifier.weight(1f))
                    if (!isAny) TextButton(onClick = onRemove) {
                        Text("Remove app", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------- Notifications tab

@Composable
private fun NotificationsTab(
    store: RuleStore,
    rules: List<Rule>,
    missing: List<Perm>,
    onGuide: (Perm) -> Unit,
    onMakeRule: (pkg: String, label: String, title: String) -> Unit,
) {
    val context = LocalContext.current
    val watched by store.watchedApps.collectAsStateWithLifecycle()
    val log by NotificationLog.entries.collectAsStateWithLifecycle()
    var showAppPicker by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (missing.isNotEmpty()) item { PermissionBanners(missing, onGuide) }
        item { SectionHeader("Watched apps", "New notifications from these apps appear below.") }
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
            ListItem(
                modifier = Modifier.clickable {
                    onMakeRule(entry.info.packageName, entry.info.appLabel, entry.info.title)
                },
                overlineContent = {
                    Text("${entry.info.appLabel} · ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(entry.info.postTime))}")
                },
                headlineContent = { Text(entry.info.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = {
                    Column {
                        Text(entry.info.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            when {
                                entry.soundName == null -> "No rule matched"
                                entry.viaDefault -> "Default sound: ${entry.soundName}"
                                else -> "Matched: ${entry.soundName}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (entry.soundName != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        )
                    }
                },
            )
        }
    }

    if (showAppPicker) {
        AppPickerDialog(onDismiss = { showAppPicker = false }) { app ->
            store.addWatchedApp(app.packageName); showAppPicker = false
        }
    }
}

// --------------------------------------------------------------- Settings tab

private val COOLDOWNS = listOf(0 to "Off", 5 to "5 s", 15 to "15 s", 30 to "30 s", 60 to "1 min")

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsTab(store: RuleStore, hasAccess: Boolean, batteryOk: Boolean, onGuide: (Perm) -> Unit) {
    val context = LocalContext.current
    val enabled by store.enabled.collectAsStateWithLifecycle()
    val respectSilent by store.respectSilent.collectAsStateWithLifecycle()
    val respectDnd by store.respectDnd.collectAsStateWithLifecycle()
    val cooldown by store.cooldownSec.collectAsStateWithLifecycle()

    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item { SettingsHeader("General") }
        item {
            SwitchRow("Play custom sounds", "Turn off to pause KnowThatNoti without deleting rules.", enabled, store::setEnabled)
        }
        item {
            SwitchRow(
                "Stay quiet on silent or vibrate",
                if (respectSilent) "Sounds follow your ringer mode."
                else "Sounds play even when the phone is on silent, using alarm volume.",
                respectSilent, store::setRespectSilent,
            )
        }
        item {
            SwitchRow("Stay quiet during Do Not Disturb", null, respectDnd, store::setRespectDnd)
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("Busy chat cooldown", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Play at most once per chat in this time, so busy group chats don't keep ringing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    COOLDOWNS.forEach { (sec, label) ->
                        FilterChip(selected = cooldown == sec, onClick = { store.setCooldownSec(sec) }, label = { Text(label) })
                    }
                }
            }
        }

        item { SettingsHeader("Permissions") }
        item {
            StatusRow(
                "Notification access",
                if (hasAccess) "Granted" else "Not granted. Tap to see how to fix it.",
                ok = hasAccess,
            ) { if (hasAccess) Perm.NOTIFICATION_ACCESS.openSettings(context) else onGuide(Perm.NOTIFICATION_ACCESS) }
        }
        item {
            StatusRow(
                "Run in background",
                if (batteryOk) "Allowed" else "Not allowed. Tap to see how to fix it.",
                ok = batteryOk,
            ) { if (batteryOk) Perm.BATTERY.openSettings(context) else onGuide(Perm.BATTERY) }
        }

        item { SettingsHeader("Data") }
        item {
            ListItem(
                modifier = Modifier.clickable { NotificationLog.clear() },
                headlineContent = { Text("Clear recent notifications") },
                supportingContent = { Text("They're only kept in memory and vanish when the app restarts.") },
            )
        }

        item { SettingsHeader("About") }
        item {
            val version = remember {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
            }
            ListItem(
                headlineContent = { Text("KnowThatNoti ${version ?: ""}") },
                supportingContent = { Text(context.packageName) },
            )
        }
    }
}

@Composable
private fun SettingsHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp),
    )
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        modifier = Modifier.clickable { onChange(!checked) },
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
    )
}

@Composable
private fun StatusRow(title: String, subtitle: String, ok: Boolean, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = {
            if (ok) Icon(Icons.Default.CheckCircle, "OK", tint = MaterialTheme.colorScheme.primary)
            else Icon(Icons.Default.Warning, "Needs attention", tint = MaterialTheme.colorScheme.error)
        },
    )
}

// ------------------------------------------------------------------ shared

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
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SectionHeader(title: String, subtitle: String) {
    Column(Modifier.padding(top = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Hint(subtitle)
    }
}

@Composable
private fun RuleRow(
    rule: Rule,
    dragHandle: Modifier,
    showHandle: Boolean,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showHandle) {
            // Hold and drag to change the order.
            IconButton(onClick = {}, modifier = dragHandle) { Icon(Icons.Default.Menu, "Drag to reorder") }
        } else Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (rule.pattern.isEmpty()) "Any notification"
                else "${rule.field.label.substringBefore(" (")} ${rule.mode.label.lowercase()} \"${rule.pattern}\"",
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text("♪ ${rule.soundName ?: "No sound chosen"}", style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = rule.enabled, onCheckedChange = onToggle)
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
