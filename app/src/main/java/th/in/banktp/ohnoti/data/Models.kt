package th.`in`.banktp.ohnoti.data

import th.`in`.banktp.ohnoti.R
import androidx.annotation.StringRes
import org.json.JSONObject
import java.util.UUID

/** Which part of the notification a rule looks at. */
enum class MatchField(@StringRes val label: Int) {
    TITLE(R.string.field_title),
    TEXT(R.string.field_text),
    ANY(R.string.field_any),
}

/** How the rule's pattern is compared. */
enum class MatchMode(@StringRes val label: Int) {
    CONTAINS(R.string.mode_contains),
    EXACT(R.string.mode_exact),
    REGEX(R.string.mode_regex),
}

/** One check on a notification. A rule's conditions must all match (AND). */
data class Condition(
    val field: MatchField = MatchField.TITLE,
    val mode: MatchMode = MatchMode.CONTAINS,
    val pattern: String = "",
) {
    fun toJson(): JSONObject = JSONObject().put("field", field.name).put("mode", mode.name).put("pattern", pattern)

    companion object {
        fun fromJson(o: JSONObject) = Condition(
            field = runCatching { MatchField.valueOf(o.getString("field")) }.getOrDefault(MatchField.TITLE),
            mode = runCatching { MatchMode.valueOf(o.getString("mode")) }.getOrDefault(MatchMode.CONTAINS),
            pattern = o.optString("pattern"),
        )
    }
}

/**
 * "When [packageName] posts a notification whose [field] [mode] [pattern], play [soundUri]."
 * Rules are checked top to bottom; the first enabled match wins.
 */
data class Rule(
    val id: String = UUID.randomUUID().toString(),
    val packageName: String,
    val appLabel: String,
    val field: MatchField = MatchField.TITLE,
    val mode: MatchMode = MatchMode.CONTAINS,
    val pattern: String,
    val ignoreCase: Boolean = true,
    val soundUri: String?,
    val soundName: String?,
    val enabled: Boolean = true,
    /** Optional name shown in the list, e.g. "Family group". */
    val label: String? = null,
    /** Play even when the phone is on silent, vibrate or Do Not Disturb. */
    val playWhenSilent: Boolean = false,
    /** More conditions joined with AND to the first one ([field] [mode] [pattern]). */
    val extra: List<Condition> = emptyList(),
) {
    /** All conditions, first one included. Every one must match. */
    val conditions: List<Condition> get() = listOf(Condition(this.field, mode, pattern)) + extra

    /** Replaces all conditions; the first becomes [field]/[mode]/[pattern]. */
    fun withConditions(list: List<Condition>): Rule {
        val first = list.firstOrNull() ?: Condition()
        return copy(field = first.field, mode = first.mode, pattern = first.pattern, extra = list.drop(1))
    }

    fun toJson(): JSONObject = JSONObject()
        .put("extra", org.json.JSONArray().apply { extra.forEach { put(it.toJson()) } })
        .put("id", id)
        .put("label", label)
        .put("playWhenSilent", playWhenSilent)
        .put("packageName", packageName)
        .put("appLabel", appLabel)
        .put("field", field.name)
        .put("mode", mode.name)
        .put("pattern", pattern)
        .put("ignoreCase", ignoreCase)
        .put("soundUri", soundUri)
        .put("soundName", soundName)
        .put("enabled", enabled)

    companion object {
        fun fromJson(o: JSONObject) = Rule(
            id = o.getString("id"),
            packageName = o.getString("packageName"),
            appLabel = o.optString("appLabel", o.getString("packageName")),
            field = runCatching { MatchField.valueOf(o.getString("field")) }.getOrDefault(MatchField.TITLE),
            mode = runCatching { MatchMode.valueOf(o.getString("mode")) }.getOrDefault(MatchMode.CONTAINS),
            pattern = o.getString("pattern"),
            ignoreCase = o.optBoolean("ignoreCase", true),
            soundUri = o.optString("soundUri").takeIf { it.isNotEmpty() && it != "null" },
            soundName = o.optString("soundName").takeIf { it.isNotEmpty() && it != "null" },
            enabled = o.optBoolean("enabled", true),
            label = o.optString("label").takeIf { it.isNotBlank() && it != "null" },
            playWhenSilent = o.optBoolean("playWhenSilent", false),
            extra = o.optJSONArray("extra")?.let { a -> (0 until a.length()).map { Condition.fromJson(a.getJSONObject(it)) } } ?: emptyList(),
        )
    }
}

/** Package name used by rules in the "Any app" group. */
const val ANY_APP = "*"

/** Per-app group settings. The "Any app" group has no default sound. */
data class AppSettings(
    val enabled: Boolean = true,
    /** Played when none of the app's rules match. Null = stay quiet. */
    val defaultSoundUri: String? = null,
    val defaultSoundName: String? = null,
    /** Default sound plays even when the phone is on silent, vibrate or Do Not Disturb. */
    val defaultPlayWhenSilent: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("enabled", enabled)
        .put("defaultSoundUri", defaultSoundUri)
        .put("defaultSoundName", defaultSoundName)
        .put("defaultPlayWhenSilent", defaultPlayWhenSilent)

    companion object {
        fun fromJson(o: JSONObject) = AppSettings(
            enabled = o.optBoolean("enabled", true),
            defaultSoundUri = o.optString("defaultSoundUri").takeIf { it.isNotEmpty() && it != "null" },
            defaultSoundName = o.optString("defaultSoundName").takeIf { it.isNotEmpty() && it != "null" },
            defaultPlayWhenSilent = o.optBoolean("defaultPlayWhenSilent", false),
        )
    }
}

/** What we pulled out of one notification. */
data class NotiInfo(
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val postTime: Long,
)
