package th.`in`.banktp.ohnoti.data

/** Why a sound plays: a specific rule, or the app's default sound. */
data class SoundMatch(val rule: Rule?, val soundUri: String, val soundName: String?, val playWhenSilent: Boolean = false) {
    val isDefault get() = rule == null
}

object RuleMatcher {

    /** First enabled rule for this app whose pattern matches, or null. */
    fun findMatch(rules: List<Rule>, info: NotiInfo): Rule? =
        rules.firstOrNull { it.enabled && it.packageName == info.packageName && matches(it, info) }

    /**
     * Decides which sound to play for a notification, or null for none.
     * Order: the app's switch must be on; then "Any app" rules (if that group is on);
     * then the app's own rules, top to bottom; then the app's default sound.
     */
    fun resolve(rules: List<Rule>, apps: Map<String, AppSettings>, info: NotiInfo): SoundMatch? {
        val app = apps[info.packageName] ?: AppSettings()
        if (!app.enabled) return null
        if (apps[ANY_APP]?.enabled != false) {
            rules.firstOrNull { it.enabled && it.packageName == ANY_APP && it.soundUri != null && matches(it, info) }
                ?.let { return SoundMatch(it, it.soundUri!!, it.soundName, it.playWhenSilent) }
        }
        rules.firstOrNull { it.enabled && it.packageName == info.packageName && it.soundUri != null && matches(it, info) }
            ?.let { return SoundMatch(it, it.soundUri!!, it.soundName, it.playWhenSilent) }
        return app.defaultSoundUri?.let { SoundMatch(null, it, app.defaultSoundName, app.defaultPlayWhenSilent) }
    }

    /** True when every condition of the rule matches (AND). */
    fun matches(rule: Rule, info: NotiInfo): Boolean =
        rule.conditions.all { matches(it, rule.ignoreCase, info) }

    fun matches(c: Condition, ignoreCase: Boolean, info: NotiInfo): Boolean {
        val targets = when (c.field) {
            MatchField.TITLE -> listOf(info.title)
            MatchField.TEXT -> listOf(info.text)
            MatchField.ANY -> listOf(info.title, info.text)
        }
        return targets.any { matchOne(c, ignoreCase, it) }
    }

    private fun matchOne(c: Condition, ignoreCase: Boolean, value: String): Boolean {
        if (c.pattern.isEmpty()) return true // empty pattern = no check
        return when (c.mode) {
            MatchMode.CONTAINS -> value.contains(c.pattern, ignoreCase = ignoreCase)
            MatchMode.EXACT -> value.trim().equals(c.pattern.trim(), ignoreCase = ignoreCase)
            MatchMode.REGEX -> runCatching {
                val opts = if (ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet()
                Regex(c.pattern, opts).containsMatchIn(value)
            }.getOrDefault(false)
        }
    }
}
