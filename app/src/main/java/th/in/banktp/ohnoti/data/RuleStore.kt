package th.`in`.banktp.ohnoti.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import th.`in`.banktp.ohnoti.service.QuickTile

/**
 * Rules and watched apps, saved as JSON in SharedPreferences.
 * Shared by the UI and the listener service (same process), exposed as StateFlows.
 */
class RuleStore private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("chatsound", Context.MODE_PRIVATE)

    private val _listenerConnected = MutableStateFlow(false)
    /** True while Android has our notification listener connected. */
    val listenerConnected: StateFlow<Boolean> = _listenerConnected

    private val _lastHeardAt = MutableStateFlow(prefs.getLong(KEY_LAST_HEARD, 0L))
    /** When the listener last received any notification (ms since epoch, 0 = never). */
    val lastHeardAt: StateFlow<Long> = _lastHeardAt

    fun setListenerConnected(on: Boolean) {
        _listenerConnected.value = on
        QuickTile.refresh(appContext)
    }

    fun markHeard(now: Long = System.currentTimeMillis()) {
        _lastHeardAt.value = now
        prefs.edit().putLong(KEY_LAST_HEARD, now).apply()
    }

    private val _rules = MutableStateFlow(loadRules())
    val rules: StateFlow<List<Rule>> = _rules

    private val _watchedApps = MutableStateFlow(prefs.getStringSet(KEY_APPS, emptySet())!!.toSet())
    /** Package names whose notifications show up in the "Recent notifications" list. */
    val watchedApps: StateFlow<Set<String>> = _watchedApps

    private val _ruleApps = MutableStateFlow(prefs.getStringSet(KEY_RULE_APPS, null)?.toSet() ?: _rules.value.map { it.packageName }.filter { it != ANY_APP }.toSet())
    /** Apps the user added to the Rules tab. Separate from [watchedApps] (the Watch tab). */
    val ruleApps: StateFlow<Set<String>> = _ruleApps

    private val _themeMode = MutableStateFlow(prefs.getString(KEY_THEME, "system") ?: "system")
    /** "system", "light" or "dark". */
    val themeMode: StateFlow<String> = _themeMode

    fun setThemeMode(mode: String) { _themeMode.value = mode; prefs.edit().putString(KEY_THEME, mode).apply() }

    private val _showStatus = MutableStateFlow(prefs.getBoolean(KEY_SHOW_STATUS, false))
    /** Show an ongoing "Oh!Noti is running" notification. */
    val showStatusNotification: StateFlow<Boolean> = _showStatus

    fun setShowStatusNotification(on: Boolean) { _showStatus.value = on; prefs.edit().putBoolean(KEY_SHOW_STATUS, on).apply() }

    fun addRuleApp(pkg: String) { if (pkg != ANY_APP) saveRuleApps(_ruleApps.value + pkg) }

    private fun saveRuleApps(apps: Set<String>) {
        _ruleApps.value = apps
        prefs.edit().putStringSet(KEY_RULE_APPS, apps).apply()
    }

    private val _appSettings = MutableStateFlow(loadAppSettings())
    /** Per-app group settings (on/off, default sound), keyed by package name or [ANY_APP]. */
    val appSettings: StateFlow<Map<String, AppSettings>> = _appSettings

    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, true))
    /** Master switch. */
    val enabled: StateFlow<Boolean> = _enabled

    private val _respectSilent = MutableStateFlow(prefs.getBoolean(KEY_RESPECT_SILENT, true))
    /** Stay quiet when the phone is on silent or vibrate. */
    val respectSilent: StateFlow<Boolean> = _respectSilent

    private val _respectDnd = MutableStateFlow(prefs.getBoolean(KEY_RESPECT_DND, true))
    /** Stay quiet when Do Not Disturb is on. */
    val respectDnd: StateFlow<Boolean> = _respectDnd

    private val _cooldownSec = MutableStateFlow(prefs.getInt(KEY_COOLDOWN, 0))
    /** Don't replay a sound for the same chat within this many seconds (0 = always play). */
    val cooldownSec: StateFlow<Int> = _cooldownSec

    fun setRespectSilent(on: Boolean) { _respectSilent.value = on; prefs.edit().putBoolean(KEY_RESPECT_SILENT, on).apply() }
    fun setRespectDnd(on: Boolean) { _respectDnd.value = on; prefs.edit().putBoolean(KEY_RESPECT_DND, on).apply() }
    fun setCooldownSec(sec: Int) { _cooldownSec.value = sec; prefs.edit().putInt(KEY_COOLDOWN, sec).apply() }

    fun upsert(rule: Rule) {
        val list = _rules.value.toMutableList()
        val i = list.indexOfFirst { it.id == rule.id }
        if (i >= 0) list[i] = rule else list.add(rule)
        saveRules(list)
        addRuleApp(rule.packageName)
    }

    fun delete(id: String) = saveRules(_rules.value.filterNot { it.id == id })

    /** Moves a rule up (-1) or down (+1) among the rules of the same app group. */
    fun move(id: String, delta: Int) {
        val list = _rules.value.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return
        val pkg = list[i].packageName
        var j = i + delta
        while (j in list.indices && list[j].packageName != pkg) j += delta
        if (j !in list.indices) return
        val tmp = list[i]; list[i] = list[j]; list[j] = tmp
        saveRules(list)
    }

    /** Drag-and-drop: moves the rule at [from] to [to], both counted within the [pkg] group. */
    fun reorder(pkg: String, from: Int, to: Int) {
        val list = _rules.value.toMutableList()
        val slots = list.indices.filter { list[it].packageName == pkg }
        if (from !in slots.indices || to !in slots.indices || from == to) return
        val group = slots.map { list[it] }.toMutableList()
        group.add(to, group.removeAt(from))
        slots.forEachIndexed { k, idx -> list[idx] = group[k] }
        saveRules(list)
    }

    fun settingsFor(pkg: String): AppSettings = _appSettings.value[pkg] ?: AppSettings()

    fun updateApp(pkg: String, change: (AppSettings) -> AppSettings) {
        val map = _appSettings.value.toMutableMap()
        map[pkg] = change(settingsFor(pkg))
        saveAppSettings(map)
    }

    /** Removes an app from the Rules tab with its rules and settings. The Watch tab is not touched. */
    fun removeApp(pkg: String) {
        saveRules(_rules.value.filterNot { it.packageName == pkg })
        saveAppSettings(_appSettings.value - pkg)
        saveRuleApps(_ruleApps.value - pkg)
    }

    private fun saveAppSettings(map: Map<String, AppSettings>) {
        _appSettings.value = map
        val o = JSONObject().apply { map.forEach { (k, v) -> put(k, v.toJson()) } }
        prefs.edit().putString(KEY_APP_SETTINGS, o.toString()).apply()
    }

    private fun loadAppSettings(): Map<String, AppSettings> {
        val raw = prefs.getString(KEY_APP_SETTINGS, null) ?: return emptyMap()
        return runCatching {
            val o = JSONObject(raw)
            o.keys().asSequence().associateWith { AppSettings.fromJson(o.getJSONObject(it)) }
        }.getOrDefault(emptyMap())
    }

    fun setEnabled(on: Boolean) {
        _enabled.value = on
        prefs.edit().putBoolean(KEY_ENABLED, on).apply()
        QuickTile.refresh(appContext)
    }

    fun addWatchedApp(pkg: String) = saveApps(_watchedApps.value + pkg)
    fun removeWatchedApp(pkg: String) {
        saveApps(_watchedApps.value - pkg)
        th.`in`.banktp.ohnoti.service.NotificationLog.removeApp(pkg)
    }

    private fun saveApps(apps: Set<String>) {
        _watchedApps.value = apps
        prefs.edit().putStringSet(KEY_APPS, apps).apply()
    }

    private fun saveRules(list: List<Rule>) {
        _rules.value = list
        val arr = JSONArray().apply { list.forEach { put(it.toJson()) } }
        prefs.edit().putString(KEY_RULES, arr.toString()).apply()
    }

    private fun loadRules(): List<Rule> {
        val raw = prefs.getString(KEY_RULES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { Rule.fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val KEY_RULES = "rules"
        private const val KEY_APPS = "watched_apps"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_APP_SETTINGS = "app_settings"
        private const val KEY_RULE_APPS = "rule_apps"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_LAST_HEARD = "last_heard_at"
        private const val KEY_SHOW_STATUS = "show_status_notification"
        private const val KEY_RESPECT_SILENT = "respect_silent"
        private const val KEY_RESPECT_DND = "respect_dnd"
        private const val KEY_COOLDOWN = "cooldown_sec"

        @Volatile private var instance: RuleStore? = null
        fun get(context: Context): RuleStore =
            instance ?: synchronized(this) { instance ?: RuleStore(context).also { instance = it } }
    }
}
