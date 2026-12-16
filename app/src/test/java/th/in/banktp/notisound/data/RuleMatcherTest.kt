package th.`in`.banktp.notisound.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RuleMatcherTest {
    private fun info(title: String, text: String = "hi", pkg: String = "jp.naver.line.android") =
        NotiInfo(pkg, "LINE", title, text, 0L)

    private fun rule(pattern: String, field: MatchField = MatchField.TITLE, mode: MatchMode = MatchMode.CONTAINS, pkg: String = "jp.naver.line.android") =
        Rule(packageName = pkg, appLabel = "LINE", field = field, mode = mode, pattern = pattern, soundUri = "x", soundName = "x")

    @Test fun containsIgnoresCase() {
        val r = rule("family")
        assertEquals(r, RuleMatcher.findMatch(listOf(r), info("Family Group")))
    }

    @Test fun otherAppDoesNotMatch() {
        assertNull(RuleMatcher.findMatch(listOf(rule("Family")), info("Family", pkg = "com.whatsapp")))
    }

    @Test fun firstMatchWins() {
        val work = rule("Work")
        val any = rule("")
        assertEquals(work, RuleMatcher.findMatch(listOf(work, any), info("Work chat")))
        assertEquals(any, RuleMatcher.findMatch(listOf(work, any), info("Friends")))
    }

    @Test fun exactAndRegexAndText() {
        assertNull(RuleMatcher.findMatch(listOf(rule("Fam", mode = MatchMode.EXACT)), info("Family")))
        val re = rule("^(Mom|Dad)$", mode = MatchMode.REGEX)
        assertEquals(re, RuleMatcher.findMatch(listOf(re), info("dad")))
        val urgent = rule("urgent", field = MatchField.TEXT)
        assertEquals(urgent, RuleMatcher.findMatch(listOf(urgent), info("Boss", "URGENT: call me")))
        assertNull(RuleMatcher.findMatch(listOf(rule("[bad", mode = MatchMode.REGEX)), info("[bad")))
    }

    @Test fun disabledRuleSkipped() {
        assertNull(RuleMatcher.findMatch(listOf(rule("Family").copy(enabled = false)), info("Family")))
    }
}
