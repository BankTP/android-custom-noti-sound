package th.`in`.banktp.ohnoti.service

import th.`in`.banktp.ohnoti.data.NotiInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * In-memory list of recent notifications from watched apps, so the user can see the exact
 * title a chat room uses and turn it into a rule. Never written to disk.
 */
object NotificationLog {
    /** [soundName] is what played (or would play): null = no rule or default sound matched. */
    data class Entry(val info: NotiInfo, val matchedRuleId: String?, val soundName: String?, val viaDefault: Boolean)

    private const val MAX = 30
    private val _entries = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = _entries

    fun add(entry: Entry) {
        _entries.value = (listOf(entry) + _entries.value).take(MAX)
    }

    fun removeApp(pkg: String) {
        _entries.value = _entries.value.filter { it.info.packageName != pkg }
    }

    fun clear() { _entries.value = emptyList() }
}
