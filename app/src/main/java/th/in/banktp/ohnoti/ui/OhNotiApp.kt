package th.`in`.banktp.ohnoti.ui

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import android.os.Build
import th.`in`.banktp.ohnoti.R
import th.`in`.banktp.ohnoti.BuildConfig
import th.`in`.banktp.ohnoti.pro.FreeLimits
import th.`in`.banktp.ohnoti.pro.Pro
import androidx.compose.material.icons.filled.Lock
import th.`in`.banktp.ohnoti.service.StatusNotification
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
import th.`in`.banktp.ohnoti.data.ANY_APP
import th.`in`.banktp.ohnoti.data.AppSettings
import th.`in`.banktp.ohnoti.data.MatchField
import th.`in`.banktp.ohnoti.data.MatchMode
import th.`in`.banktp.ohnoti.data.Rule
import th.`in`.banktp.ohnoti.data.RuleStore
import th.`in`.banktp.ohnoti.service.NotificationLog
import java.text.DateFormat
import java.util.Date

private enum class Tab(val label: String, val icon: ImageVector) {
    RULES("Rules", Icons.Default.List),
    NOTIFICATIONS("Watch", Icons.Default.Notifications),
    SETTINGS("Settings", Icons.Default.Settings),
}

@Composable
fun OhNotiApp() {
    val context = LocalContext.current
    val mode by remember { RuleStore.get(context) }.themeMode.collectAsStateWithLifecycle()
    val dark = when (mode) {
        "light" -> false
        "dark" -> true
        else -> androidx.compose.foundation.isSystemInDarkTheme()
    }
    val scheme = if (dark) darkColorScheme() else lightColorScheme()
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
    var focusApp by remember { mutableStateOf<String?>(null) }
    var showPro by remember { mutableStateOf(false) }
    val isPro by remember { Pro.get(context) }.isPro.collectAsStateWithLifecycle()
    val ruleApps by store.ruleApps.collectAsStateWithLifecycle()
    // Free limits: apps in Rules (besides Any app) and rules per app.
    val appCount = (ruleApps + rules.map { it.packageName }).filter { it != ANY_APP && it.isNotEmpty() }.toSet().size
    val canAddApp = isPro || appCount < FreeLimits.APPS
    fun canAddRule(pkg: String) = isPro || (pkg != ANY_APP && rules.count { it.packageName == pkg } < FreeLimits.RULES_PER_APP)
    val missing = Perm.missing(hasAccess, batteryOk)

    Scaffold(
        topBar = {
            // Pink header in the icon's colours, with the white bubble (no circle) next to the title.
            TopAppBar(
                modifier = Modifier.background(Brush.linearGradient(listOf(Color(0xFFFF5C8A), Color(0xFFC2378F)))),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = Color.White,
                    actionIconContentColor = Color.White,
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_title_bubble), null, tint = Color.Unspecified)
                        Spacer(Modifier.width(12.dp))
                        Text(if (tab == Tab.RULES) "Oh!Noti" else tab.label, fontWeight = FontWeight.SemiBold)
                    }
                },
                actions = {
                    if (tab == Tab.RULES) {
                        // Global on/off for all custom sounds.
                        Text(
                            if (enabled) "On" else "Off",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = if (enabled) 1f else 0.75f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = enabled,
                            onCheckedChange = store::setEnabled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFFC2378F),
                                checkedTrackColor = Color.White,
                                checkedBorderColor = Color.White,
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = Color.White.copy(alpha = 0.25f),
                                uncheckedBorderColor = Color.White.copy(alpha = 0.8f),
                            ),
                        )
                        Spacer(Modifier.width(12.dp))
                    } else if (!enabled) {
                        AssistChip(
                            onClick = { store.setEnabled(true) },
                            label = { Text("Paused · tap to resume", color = Color.White) },
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.8f)),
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
                    onClick = { if (canAddApp) addingApp = true else showPro = true },
                    icon = { if (canAddApp) Icon(Icons.Default.Add, null) else Icon(Icons.Default.Lock, "Pro") },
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
                    onNewRule = { pkg, label -> if (canAddRule(pkg)) editing = newRule(pkg, label) else showPro = true },
                    isPro = isPro,
                    appCount = appCount,
                    onUpgrade = { showPro = true },
                    focusApp = focusApp,
                    onFocused = { focusApp = null },
                )
                Tab.NOTIFICATIONS -> NotificationsTab(
                    store, rules, missing,
                    onGuide = { guide = it },
                    onMakeRule = { pkg, label, title ->
                        val newApp = pkg !in ruleApps && rules.none { it.packageName == pkg }
                        if ((newApp && !canAddApp) || !canAddRule(pkg)) showPro = true
                        else editing = newRule(pkg, label).copy(pattern = title)
                    },
                )
                Tab.SETTINGS -> SettingsTab(store, hasAccess, batteryOk, onGuide = { guide = it }, onUpgrade = { showPro = true })
            }
        }
    }

    guide?.let { perm -> PermissionGuideDialog(perm, onDismiss = { guide = null }) }

    if (addingApp) {
        AppPickerDialog(onDismiss = { addingApp = false }) { app ->
            store.addRuleApp(app.packageName); addingApp = false
            focusApp = app.packageName
        }
    }

    editing?.let { rule ->
        RuleEditorDialog(
            initial = rule,
            isNew = rules.none { it.id == rule.id },
            onDismiss = { editing = null },
            onSave = { store.upsert(it); editing = null },
            onDelete = { store.delete(rule.id); editing = null },
            isPro = isPro,
            onUpgrade = { showPro = true },
        )
    }

    // Last, so it shows above the rule editor when opened from a locked option.
    if (showPro) ProScreen(onDismiss = { showPro = false })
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
    focusApp: String?,
    onFocused: () -> Unit,
    isPro: Boolean,
    appCount: Int,
    onUpgrade: () -> Unit,
) {
    val context = LocalContext.current
    val ruleApps by store.ruleApps.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    // Which app cards are open. All start collapsed.
    var expanded by rememberSaveable { mutableStateOf(listOf<String>()) }
    val appSettings by store.appSettings.collectAsStateWithLifecycle()
    var defaultSoundFor by remember { mutableStateOf<AppEntry?>(null) }
    var removing by remember { mutableStateOf<AppEntry?>(null) }

    // "Any app" first, then every app added to Rules (or with rules), by name.
    val apps = remember(ruleApps, rules) {
        val pkgs = (ruleApps + rules.map { it.packageName }).filter { it != ANY_APP && it.isNotEmpty() }.toSet()
        listOf(SystemHelpers.appEntry(context, ANY_APP)) +
            pkgs.map { SystemHelpers.appEntry(context, it) }.sortedBy { it.label.lowercase() }
    }

    // After "Add app": open the new card and scroll to it so "Add rule" is in view.
    LaunchedEffect(focusApp, apps) {
        val pkg = focusApp ?: return@LaunchedEffect
        val idx = apps.indexOfFirst { it.packageName == pkg }
        if (idx < 0) return@LaunchedEffect
        if (pkg !in expanded) expanded = expanded + pkg
        val itemsBefore = 1 + (if (missing.isNotEmpty()) 1 else 0) // status + banners
        listState.animateScrollToItem(itemsBefore + idx)
        onFocused()
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ListeningStatus(store, hasAccess = Perm.NOTIFICATION_ACCESS !in missing, onGuide = onGuide) }
        if (missing.isNotEmpty()) item { PermissionBanners(missing, onGuide) }
        items(apps, key = { "group:${it.packageName}" }) { app ->
            AppGroupCard(
                app = app,
                settings = appSettings[app.packageName] ?: AppSettings(),
                rules = rules.filter { it.packageName == app.packageName },
                locked = !isPro && app.packageName == ANY_APP,
                ruleLimit = if (isPro) null else FreeLimits.RULES_PER_APP,
                onUpgrade = onUpgrade,
                expanded = app.packageName in expanded,
                onToggleExpanded = {
                    expanded = if (app.packageName in expanded) expanded - app.packageName else expanded + app.packageName
                },
                onToggleApp = { on -> store.updateApp(app.packageName) { it.copy(enabled = on) } },
                onDefaultSound = { defaultSoundFor = app },
                onRemove = { removing = app },
                onAddRule = { onNewRule(app.packageName, app.label) },
                onEdit = onEdit,
                onToggleRule = { r, on -> store.upsert(r.copy(enabled = on)) },
                onReorder = { from, to -> store.reorder(app.packageName, from, to) },
            )
        }
        if (!isPro) item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Free: ${appCount.coerceAtMost(FreeLimits.APPS)} of ${FreeLimits.APPS} apps",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onUpgrade) { Text("Get Pro ›", color = ProPink) }
            }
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
            currentPlayWhenSilent = cur.defaultPlayWhenSilent,
            isPro = isPro,
            onUpgrade = onUpgrade,
            onDismiss = { defaultSoundFor = null },
            onSave = { uri, name, always ->
                store.updateApp(app.packageName) { it.copy(defaultSoundUri = uri, defaultSoundName = name, defaultPlayWhenSilent = always) }
                defaultSoundFor = null
            },
        )
    }
    removing?.let { app ->
        val count = rules.count { it.packageName == app.packageName }
        val watched by store.watchedApps.collectAsStateWithLifecycle()
        val isWatched = app.packageName in watched
        var alsoWatch by remember(app.packageName) { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove ${app.label}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (count == 0) "It is removed from Rules." else "Its $count rule(s) and default sound will be deleted.")
                    if (isWatched) {
                        Row(
                            Modifier.fillMaxWidth().clickable { alsoWatch = !alsoWatch },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = alsoWatch, onCheckedChange = { alsoWatch = it })
                            Text("Also remove from Watch")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    store.removeApp(app.packageName)
                    if (isWatched && alsoWatch) store.removeWatchedApp(app.packageName)
                    removing = null
                }) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
}

private val HOW_TO = listOf(
    "Get ready" to "Grant notification access when asked (Settings > Permissions shows the status).",
    "Add an app" to "In Rules, tap Add app, then Add rule inside its card.",
    "Make a rule" to "Pick what to check (chat / title or message), type the name or word, choose a sound.",
    "Order" to "Any app rules are checked first, then the app's rules top to bottom. Hold ≡ and drag to reorder. First match plays.",
    "Everything else" to "Optional sound for that app's notifications no rule matches.",
    "Watch" to "Watch an app to see its recent notifications. Tap one to make a rule for it.",
    "Hear only yours" to "In Watch, tap Mute its sound and silence the app's own notifications.",
    "Is it working?" to "Check the status line at the top of Rules, or add the Oh!Noti Quick Settings tile.",
)

@Composable
private fun HowToUseDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("How to use Oh!Noti") },
        text = {
            Column(
                Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HOW_TO.forEachIndexed { i, (title, body) ->
                    Row {
                        Text("${i + 1}.", Modifier.width(24.dp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(title, fontWeight = FontWeight.SemiBold)
                            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Got it") } },
    )
}

/** One-line "is it working?" indicator: green when listening, grey when paused, red when it can't hear anything. */
@Composable
private fun ListeningStatus(store: RuleStore, hasAccess: Boolean, onGuide: (Perm) -> Unit) {
    val enabled by store.enabled.collectAsStateWithLifecycle()
    val connected by store.listenerConnected.collectAsStateWithLifecycle()
    val lastHeard by store.lastHeardAt.collectAsStateWithLifecycle()
    // Re-render every 30 s so "last heard" stays current.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) { kotlinx.coroutines.delay(30_000); now = System.currentTimeMillis() }
    }
    val heard = if (lastHeard == 0L) "nothing heard yet" else "last heard ${ago(now - lastHeard)}"
    val green = Color(0xFF1E9E55)
    val (color, text) = when {
        !hasAccess -> MaterialTheme.colorScheme.error to "Not listening: notification access is off"
        !enabled -> MaterialTheme.colorScheme.outline to "Paused · $heard"
        !connected -> Color(0xFFE0A100) to "Starting up… · $heard"
        else -> green to "Listening · $heard"
    }
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.10f))
            .clickable(enabled = !hasAccess) { onGuide(Perm.NOTIFICATION_ACCESS) }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        if (!hasAccess) Text("Fix", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
    }
}

private fun ago(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return when {
        s < 60 -> "just now"
        s < 3600 -> "${s / 60} min ago"
        s < 86_400 -> "${s / 3600} h ago"
        else -> "${s / 86_400} d ago"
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
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    locked: Boolean = false,
    ruleLimit: Int? = null,
    onUpgrade: () -> Unit = {},
) {
    val isAny = app.packageName == ANY_APP
    if (locked) {
        // Free version: Any app is visible but locked; tapping opens the Pro screen.
        Card(Modifier.fillMaxWidth().clickable(onClick = onUpgrade)) {
            Row(Modifier.padding(12.dp).alpha(0.6f), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(app.label, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.width(8.dp)); ProBadge()
                    }
                    Text("Keyword rules for every app", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Default.Lock, "Pro only")
            }
        }
        return
    }
    val canAdd = ruleLimit == null || rules.size < ruleLimit
    val view = LocalView.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onToggleExpanded).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(app)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(app.label, style = MaterialTheme.typography.titleMedium)
                    val count = if (ruleLimit != null && !isAny) "${rules.size} of $ruleLimit rules"
                        else "${rules.size} rule${if (rules.size == 1) "" else "s"}"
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

            if (expanded) Column(
                Modifier.alpha(if (settings.enabled) 1f else 0.45f).padding(start = 10.dp, end = 10.dp, top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Each rule is its own white tile with an outline, so it stands apart from the card and from its neighbours.
                ReorderableColumn(
                    list = rules,
                    onSettle = { from, to -> onReorder(from, to) },
                    onMove = { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) },
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) { _, rule, isDragging ->
                    key(rule.id) {
                        ReorderableItem {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                shadowElevation = if (isDragging) 8.dp else 1.dp,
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
                    // Quiet on purpose: no fill, faint outline and muted text, so rules stay the focus.
                    // The chevron still shows it can be tapped.
                    Surface(
                        onClick = onDefaultSound,
                        shape = RoundedCornerShape(14.dp),
                        color = androidx.compose.ui.graphics.Color.Transparent,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Everything else: " + if (settings.defaultSoundUri == null) "stay quiet" else "♪ ${settings.defaultSoundName ?: "sound"}" + if (settings.defaultPlayWhenSilent) " · 🔔 even on silent" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                Icons.Default.KeyboardArrowRight, "Change default sound",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = if (canAdd) onAddRule else onUpgrade) {
                        Icon(if (canAdd) Icons.Default.Add else Icons.Default.Lock, null); Spacer(Modifier.width(6.dp)); Text("Add rule")
                        if (!canAdd) { Spacer(Modifier.width(6.dp)); ProBadge() }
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
                                else -> "Matched${rules.firstOrNull { it.id == entry.matchedRuleId }?.label?.let { " \"$it\"" } ?: ""}: ${entry.soundName}"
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

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun SettingsTab(store: RuleStore, hasAccess: Boolean, batteryOk: Boolean, onGuide: (Perm) -> Unit, onUpgrade: () -> Unit) {
    val context = LocalContext.current
    val enabled by store.enabled.collectAsStateWithLifecycle()
    val respectSilent by store.respectSilent.collectAsStateWithLifecycle()
    val respectDnd by store.respectDnd.collectAsStateWithLifecycle()
    val cooldown by store.cooldownSec.collectAsStateWithLifecycle()
    val showStatus by store.showStatusNotification.collectAsStateWithLifecycle()
    var showHelp by remember { mutableStateOf(false) }
    if (showHelp) HowToUseDialog(onDismiss = { showHelp = false })
    // Android 13+ needs permission before we may post the running notification.
    val askNotifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) store.setShowStatusNotification(true)
    }

    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item { SettingsHeader("General") }
        item {
            SwitchRow("Play custom sounds", "Turn off to pause Oh!Noti without deleting rules.", enabled, store::setEnabled)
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
            SwitchRow(
                "Show running notification",
                "Keeps a quiet notification in the shade showing Oh!Noti is listening.",
                showStatus,
            ) { on ->
                if (on && !StatusNotification.canPost(context) && Build.VERSION.SDK_INT >= 33) {
                    askNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else store.setShowStatusNotification(on)
            }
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

        item { SettingsHeader("Appearance") }
        item {
            val themeMode by store.themeMode.collectAsStateWithLifecycle()
            val options = listOf("system" to "System", "light" to "Light", "dark" to "Dark")
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text("Theme", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    options.forEachIndexed { i, (value, label) ->
                        SegmentedButton(
                            selected = themeMode == value,
                            onClick = { store.setThemeMode(value) },
                            shape = SegmentedButtonDefaults.itemShape(i, options.size),
                        ) { Text(label) }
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

        item { SettingsHeader("Oh!Noti Pro") }
        item {
            val pro = remember { Pro.get(context) }
            val isPro by pro.isPro.collectAsStateWithLifecycle()
            ListItem(
                modifier = Modifier.clickable(onClick = onUpgrade),
                headlineContent = { Text(if (isPro) "Pro ✓  Thank you!" else "Unlock Pro") },
                supportingContent = { Text(if (isPro) "All features unlocked" else "Unlimited apps and rules, Any app, play on silent, your own sounds") },
                trailingContent = { if (!isPro) ProBadge() },
            )
            if (BuildConfig.DEBUG) {
                val debug by pro.debugUnlock.collectAsStateWithLifecycle()
                SwitchRow("Pretend Pro is bought", "Test builds only. Not in the Play Store version.", debug, pro::setDebugUnlock)
            }
        }

        item { SettingsHeader("Help") }
        item {
            ListItem(
                modifier = Modifier.clickable { showHelp = true },
                headlineContent = { Text("How to use Oh!Noti") },
                supportingContent = { Text("Quick guide to rules, order and the Watch tab") },
                trailingContent = { Icon(Icons.Default.KeyboardArrowRight, null) },
            )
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
                headlineContent = { Text("Oh!Noti ${version ?: ""}") },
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
            val condition = rule.conditions.filter { it.pattern.isNotEmpty() }
                .mapIndexed { i, c ->
                    val f = c.field.label.substringBefore(" (")
                    "${if (i == 0) f else f.lowercase()} ${c.mode.label.lowercase()} \"${c.pattern}\""
                }
                .joinToString(" and ").ifEmpty { "Any notification" }
            if (rule.label != null) {
                // Label first, condition underneath, so the list says what each rule is for.
                Text(rule.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(condition, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                Text(condition, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text(
                "♪ ${rule.soundName ?: "No sound chosen"}" + if (rule.playWhenSilent) "  ·  🔔 even on silent" else "",
                style = MaterialTheme.typography.bodySmall,
            )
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

/** Our launcher icon drawn from its two vector layers (adaptive icons can't be loaded as a painter). */
@Composable
private fun AppLogo(size: androidx.compose.ui.unit.Dp) {
    Box(Modifier.size(size).clip(CircleShape), contentAlignment = Alignment.Center) {
        // The icon's visible area is the middle 66 of 108 units, so draw the layers larger.
        val full = size * 108f / 66f
        Image(painterResource(R.drawable.ic_launcher_background), null, Modifier.requiredSize(full))
        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(full))
    }
}

@Composable
internal fun AppIcon(app: AppEntry, size: androidx.compose.ui.unit.Dp = 36.dp) {
    val bitmap = remember(app.packageName) { app.icon?.toBitmap(144, 144)?.asImageBitmap() }
    if (bitmap != null) Image(bitmap, null, Modifier.size(size))
    else Icon(Icons.Default.Notifications, null, Modifier.size(size))
}
