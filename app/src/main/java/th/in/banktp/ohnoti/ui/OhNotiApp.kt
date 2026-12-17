package th.`in`.banktp.ohnoti.ui

import androidx.annotation.StringRes
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
import th.`in`.banktp.ohnoti.Lang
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
import androidx.compose.ui.unit.sp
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

private enum class Tab(@StringRes val label: Int, val icon: ImageVector) {
    RULES(R.string.tab_rules, Icons.Default.List),
    NOTIFICATIONS(R.string.tab_watch, Icons.Default.Notifications),
    SETTINGS(R.string.tab_settings, Icons.Default.Settings),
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
                        Text(if (tab == Tab.RULES) "Oh!Noti" else stringResource(tab.label), fontWeight = FontWeight.SemiBold)
                        if (BuildConfig.IS_TEST) {
                            // Test build: amber badge so it can't be mistaken for the real app.
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "TEST",
                                color = Color(0xFF3A2600), fontSize = 11.sp, fontWeight = FontWeight.Black,
                                modifier = Modifier.background(Color(0xFFFFB300), RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                },
                actions = {
                    if (tab == Tab.RULES) {
                        // Global on/off for all custom sounds.
                        Text(
                            if (enabled) stringResource(R.string.on) else stringResource(R.string.off),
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
                            label = { Text(stringResource(R.string.paused_tap_resume), color = Color.White) },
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
                        label = { Text(stringResource(t.label)) },
                    )
                }
            }
        },
        floatingActionButton = {
            if (tab == Tab.RULES) {
                ExtendedFloatingActionButton(
                    onClick = { if (canAddApp) addingApp = true else showPro = true },
                    icon = { if (canAddApp) Icon(Icons.Default.Add, null) else Icon(Icons.Default.Lock, "Pro") },
                    text = { Text(stringResource(R.string.add_app)) },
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
                    stringResource(R.string.free_apps_count, appCount.coerceAtMost(FreeLimits.APPS), FreeLimits.APPS),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onUpgrade) { Text(stringResource(R.string.get_pro), color = ProPink) }
            }
        }
        if (apps.size == 1) item {
            Text(
                stringResource(R.string.rules_empty_hint),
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
            title = { Text(stringResource(R.string.remove_app_title, app.label)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (count == 0) stringResource(R.string.remove_app_no_rules) else stringResource(R.string.remove_app_with_rules, count))
                    if (isWatched) {
                        Row(
                            Modifier.fillMaxWidth().clickable { alsoWatch = !alsoWatch },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = alsoWatch, onCheckedChange = { alsoWatch = it })
                            Text(stringResource(R.string.also_remove_watch))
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
                    Text(stringResource(R.string.remove), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private val HOW_TO = listOf(
    R.string.howto_1_t to R.string.howto_1_b, R.string.howto_2_t to R.string.howto_2_b,
    R.string.howto_3_t to R.string.howto_3_b, R.string.howto_4_t to R.string.howto_4_b,
    R.string.howto_5_t to R.string.howto_5_b, R.string.howto_6_t to R.string.howto_6_b,
    R.string.howto_7_t to R.string.howto_7_b, R.string.howto_8_t to R.string.howto_8_b,
)

@Composable
private fun HowToUseDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.howto_title)) },
        text = {
            Column(
                Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HOW_TO.forEachIndexed { i, (tId, bId) ->
                    val title = stringResource(tId)
                    val body = stringResource(bId)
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
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.got_it)) } },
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
    val heard = if (lastHeard == 0L) stringResource(R.string.heard_nothing) else stringResource(R.string.heard_last, ago(now - lastHeard))
    val green = Color(0xFF1E9E55)
    val (color, text) = when {
        !hasAccess -> MaterialTheme.colorScheme.error to stringResource(R.string.status_no_access)
        !enabled -> MaterialTheme.colorScheme.outline to stringResource(R.string.status_paused, heard)
        !connected -> Color(0xFFE0A100) to stringResource(R.string.status_starting, heard)
        else -> green to stringResource(R.string.status_listening, heard)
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
        if (!hasAccess) Text(stringResource(R.string.fix), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun ago(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return when {
        s < 60 -> stringResource(R.string.ago_now)
        s < 3600 -> stringResource(R.string.ago_min, (s / 60).toInt())
        s < 86_400 -> stringResource(R.string.ago_h, (s / 3600).toInt())
        else -> stringResource(R.string.ago_d, (s / 86_400).toInt())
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
                    Text(stringResource(R.string.any_app_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Default.Lock, stringResource(R.string.pro_only))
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
                    val count = if (ruleLimit != null && !isAny) stringResource(R.string.rules_of_limit, rules.size, ruleLimit)
                        else pluralStringResource(R.plurals.rules_count, rules.size, rules.size)
                    Text(
                        when {
                            isAny && rules.isEmpty() -> stringResource(R.string.any_app_sub)
                            isAny -> stringResource(R.string.count_every_app, count)
                            settings.defaultSoundUri != null -> stringResource(R.string.count_else, count, settings.defaultSoundName ?: stringResource(R.string.sound_generic))
                            else -> count
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    if (expanded) stringResource(R.string.collapse) else stringResource(R.string.expand),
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
                                (if (settings.defaultSoundUri == null) stringResource(R.string.everything_else_quiet) else stringResource(R.string.everything_else_sound, settings.defaultSoundName ?: stringResource(R.string.sound_generic)) + if (settings.defaultPlayWhenSilent) stringResource(R.string.even_on_silent_suffix) else ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                Icons.Default.KeyboardArrowRight, stringResource(R.string.change_default_sound),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = if (canAdd) onAddRule else onUpgrade) {
                        Icon(if (canAdd) Icons.Default.Add else Icons.Default.Lock, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.add_rule))
                        if (!canAdd) { Spacer(Modifier.width(6.dp)); ProBadge() }
                    }
                    Spacer(Modifier.weight(1f))
                    if (!isAny) TextButton(onClick = onRemove) {
                        Text(stringResource(R.string.remove_app), color = MaterialTheme.colorScheme.error)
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
        item { SectionHeader(stringResource(R.string.watched_apps), stringResource(R.string.watched_apps_sub)) }
        items(watched.toList().sorted(), key = { "app:$it" }) { pkg ->
            WatchedAppRow(
                SystemHelpers.appEntry(context, pkg),
                onSilence = { SystemHelpers.openAppNotificationSettings(context, pkg) },
                onRemove = { store.removeWatchedApp(pkg) },
            )
        }
        item {
            OutlinedButton(onClick = { showAppPicker = true }) {
                Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.watch_an_app))
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    SectionHeader(stringResource(R.string.recent_notis), stringResource(R.string.recent_notis_sub))
                }
                if (log.isNotEmpty()) TextButton(onClick = NotificationLog::clear) { Text(stringResource(R.string.clear)) }
            }
        }
        if (log.isEmpty()) item {
            Text(
                if (watched.isEmpty()) stringResource(R.string.watch_empty_none)
                else stringResource(R.string.watch_empty),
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
                                entry.soundName == null -> stringResource(R.string.no_rule_matched)
                                entry.viaDefault -> stringResource(R.string.default_sound_x, entry.soundName)
                                else -> rules.firstOrNull { it.id == entry.matchedRuleId }?.label?.let { stringResource(R.string.matched_label_x, it, entry.soundName) } ?: stringResource(R.string.matched_x, entry.soundName)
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

private val COOLDOWNS = listOf(0, 5, 15, 30, 60)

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
        item { SettingsHeader(stringResource(R.string.s_general)) }
        item {
            SwitchRow(stringResource(R.string.play_custom), stringResource(R.string.play_custom_sub), enabled, store::setEnabled)
        }
        item {
            SwitchRow(
                stringResource(R.string.quiet_silent),
                if (respectSilent) stringResource(R.string.quiet_silent_on)
                else stringResource(R.string.quiet_silent_off),
                respectSilent, store::setRespectSilent,
            )
        }
        item {
            SwitchRow(stringResource(R.string.quiet_dnd), null, respectDnd, store::setRespectDnd)
        }
        item {
            SwitchRow(
                stringResource(R.string.show_running),
                stringResource(R.string.show_running_sub),
                showStatus,
            ) { on ->
                if (on && !StatusNotification.canPost(context) && Build.VERSION.SDK_INT >= 33) {
                    askNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else store.setShowStatusNotification(on)
            }
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(stringResource(R.string.cooldown), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.cooldown_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    COOLDOWNS.forEach { sec ->
                        val label = when (sec) { 0 -> stringResource(R.string.off); 60 -> stringResource(R.string.min_1); else -> stringResource(R.string.sec_n, sec) }
                        FilterChip(selected = cooldown == sec, onClick = { store.setCooldownSec(sec) }, label = { Text(label) })
                    }
                }
            }
        }

        item { SettingsHeader(stringResource(R.string.s_appearance)) }
        item {
            val themeMode by store.themeMode.collectAsStateWithLifecycle()
            val options = listOf("system" to stringResource(R.string.theme_system), "light" to stringResource(R.string.theme_light), "dark" to stringResource(R.string.theme_dark))
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(stringResource(R.string.theme), style = MaterialTheme.typography.bodyLarge)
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

        item {
            // Language: follow the phone, or force English / Thai. The screen reloads to apply it.
            val current = remember { Lang.get(context) }
            val options = listOf(Lang.SYSTEM to stringResource(R.string.lang_system), "en" to stringResource(R.string.lang_en), "th" to stringResource(R.string.lang_th))
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(stringResource(R.string.language), style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    options.forEachIndexed { i, (value, label) ->
                        SegmentedButton(
                            selected = current == value,
                            onClick = {
                                if (value != current) {
                                    Lang.set(context, value)
                                    if (value == Lang.SYSTEM) java.util.Locale.setDefault(android.content.res.Resources.getSystem().configuration.locales[0])
                                    context.findActivity().recreate()
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(i, options.size),
                        ) { Text(label) }
                    }
                }
            }
        }

        item { SettingsHeader(stringResource(R.string.s_permissions)) }
        item {
            StatusRow(
                stringResource(R.string.perm_notif),
                if (hasAccess) stringResource(R.string.granted) else stringResource(R.string.not_granted),
                ok = hasAccess,
            ) { if (hasAccess) Perm.NOTIFICATION_ACCESS.openSettings(context) else onGuide(Perm.NOTIFICATION_ACCESS) }
        }
        item {
            StatusRow(
                stringResource(R.string.perm_bg),
                if (batteryOk) stringResource(R.string.allowed) else stringResource(R.string.not_allowed),
                ok = batteryOk,
            ) { if (batteryOk) Perm.BATTERY.openSettings(context) else onGuide(Perm.BATTERY) }
        }

        item { SettingsHeader(stringResource(R.string.s_pro)) }
        item {
            val pro = remember { Pro.get(context) }
            val isPro by pro.isPro.collectAsStateWithLifecycle()
            ListItem(
                modifier = Modifier.clickable(onClick = onUpgrade),
                headlineContent = { Text(if (isPro) stringResource(R.string.pro_thanks) else stringResource(R.string.unlock_pro)) },
                supportingContent = { Text(if (isPro) stringResource(R.string.pro_all) else stringResource(R.string.pro_summary)) },
                trailingContent = { if (!isPro) ProBadge() },
            )
            if (BuildConfig.DEBUG) {
                val debug by pro.debugUnlock.collectAsStateWithLifecycle()
                SwitchRow(stringResource(R.string.pretend_pro), stringResource(R.string.pretend_pro_sub), debug, pro::setDebugUnlock)
            }
        }

        item { SettingsHeader(stringResource(R.string.s_help)) }
        item {
            ListItem(
                modifier = Modifier.clickable { showHelp = true },
                headlineContent = { Text(stringResource(R.string.howto_title)) },
                supportingContent = { Text(stringResource(R.string.howto_sub)) },
                trailingContent = { Icon(Icons.Default.KeyboardArrowRight, null) },
            )
        }

        item { SettingsHeader(stringResource(R.string.s_data)) }
        item {
            ListItem(
                modifier = Modifier.clickable { NotificationLog.clear() },
                headlineContent = { Text(stringResource(R.string.clear_recent)) },
                supportingContent = { Text(stringResource(R.string.clear_recent_sub)) },
            )
        }

        item { SettingsHeader(stringResource(R.string.s_about)) }
        item {
            val version = remember {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
            }
            ListItem(
                headlineContent = { Text("Oh!Noti ${version ?: ""}" + if (BuildConfig.IS_TEST) " · " + stringResource(R.string.test_build) else "") },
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
            if (ok) Icon(Icons.Default.CheckCircle, stringResource(R.string.ok), tint = MaterialTheme.colorScheme.primary)
            else Icon(Icons.Default.Warning, stringResource(R.string.needs_attention), tint = MaterialTheme.colorScheme.error)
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
            IconButton(onClick = {}, modifier = dragHandle) { Icon(Icons.Default.Menu, stringResource(R.string.drag_reorder)) }
        } else Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            val condition = rule.conditions.filter { it.pattern.isNotEmpty() }
                .mapIndexed { i, c ->
                    val f = stringResource(c.field.label)
                    "${if (i == 0) f else f.lowercase()} ${stringResource(c.mode.label).lowercase()} \"${c.pattern}\""
                }
                .joinToString(stringResource(R.string.cond_and)).ifEmpty { stringResource(R.string.any_notification) }
            if (rule.label != null) {
                // Label first, condition underneath, so the list says what each rule is for.
                Text(rule.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(condition, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                Text(condition, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text(
                "♪ ${rule.soundName ?: stringResource(R.string.no_sound_chosen)}" + if (rule.playWhenSilent) stringResource(R.string.rule_even_silent) else "",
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
        TextButton(onClick = onSilence) { Text(stringResource(R.string.mute_its_sound)) }
        IconButton(onClick = onRemove) { Icon(Icons.Default.Close, stringResource(R.string.stop_watching)) }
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
