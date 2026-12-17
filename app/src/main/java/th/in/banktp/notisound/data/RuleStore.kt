package th.`in`.banktp.notisound.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray

/**
 * Rules and watched apps, saved as JSON in SharedPreferences.
 * Shared by the UI and the listener service (same process), exposed as StateFlows.
 */
class RuleStore private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("chatsound", Context.MODE_PRIVATE)

    private val _rules = MutableStateFlow(loadRules())
    val rules: StateFlow<List<Rule>> = _rules

    private val _watchedApps = MutableStateFlow(prefs.getStringSet(KEY_APPS, emptySet())!!.toSet())
    /** Package names whose notifications show up in the "Recent notifications" list. */
    val watchedApps: StateFlow<Set<String>> = _watchedApps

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
        addWatchedApp(rule.packageName)
    }

    fun delete(id: String) = saveRules(_rules.value.filterNot { it.id == id })

    fun move(id: String, delta: Int) {
        val list = _rules.value.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in list.indices) return
        list.add(j, list.removeAt(i))
        saveRules(list)
    }

    fun setEnabled(on: Boolean) {
        _enabled.value = on
        prefs.edit().putBoolean(KEY_ENABLED, on).apply()
    }

    fun addWatchedApp(pkg: String) = saveApps(_watchedApps.value + pkg)
    fun removeWatchedApp(pkg: String) = saveApps(_watchedApps.value - pkg)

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
        private const val KEY_RESPECT_SILENT = "respect_silent"
        private const val KEY_RESPECT_DND = "respect_dnd"
        private const val KEY_COOLDOWN = "cooldown_sec"

        @Volatile private var instance: RuleStore? = null
        fun get(context: Context): RuleStore =
            instance ?: synchronized(this) { instance ?: RuleStore(context).also { instance = it } }
    }
}
