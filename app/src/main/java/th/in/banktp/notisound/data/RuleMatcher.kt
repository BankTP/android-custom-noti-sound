package th.`in`.banktp.notisound.data

object RuleMatcher {

    /** First enabled rule for this app whose pattern matches, or null. */
    fun findMatch(rules: List<Rule>, info: NotiInfo): Rule? =
        rules.firstOrNull { it.enabled && it.packageName == info.packageName && matches(it, info) }

    fun matches(rule: Rule, info: NotiInfo): Boolean {
        val targets = when (rule.field) {
            MatchField.TITLE -> listOf(info.title)
            MatchField.TEXT -> listOf(info.text)
            MatchField.ANY -> listOf(info.title, info.text)
        }
        return targets.any { matchOne(rule, it) }
    }

    private fun matchOne(rule: Rule, value: String): Boolean {
        if (rule.pattern.isEmpty()) return true // empty pattern = any notification from the app
        return when (rule.mode) {
            MatchMode.CONTAINS -> value.contains(rule.pattern, ignoreCase = rule.ignoreCase)
            MatchMode.EXACT -> value.trim().equals(rule.pattern.trim(), ignoreCase = rule.ignoreCase)
            MatchMode.REGEX -> runCatching {
                val opts = if (rule.ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet()
                Regex(rule.pattern, opts).containsMatchIn(value)
            }.getOrDefault(false)
        }
    }
}
