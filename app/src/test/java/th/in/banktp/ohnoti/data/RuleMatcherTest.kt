package th.`in`.banktp.ohnoti.data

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

    // ---- resolve(): app groups, "Any app" and default sounds

    private val line = "jp.naver.line.android"

    @Test fun anyAppRulesComeFirst() {
        val urgent = rule("urgent", field = MatchField.ANY, pkg = ANY_APP)
        val family = rule("Family")
        val m = RuleMatcher.resolve(listOf(family, urgent), emptyMap(), info("Family", "urgent!"))
        assertEquals(urgent, m?.rule)
    }

    @Test fun appRuleThenDefault() {
        val family = rule("Family")
        val apps = mapOf(line to AppSettings(defaultSoundUri = "def", defaultSoundName = "Default"))
        assertEquals(family, RuleMatcher.resolve(listOf(family), apps, info("Family"))?.rule)
        val fallback = RuleMatcher.resolve(listOf(family), apps, info("Work"))
        assertEquals("def", fallback?.soundUri)
        assertEquals(true, fallback?.isDefault)
    }

    @Test fun noDefaultMeansQuiet() {
        assertNull(RuleMatcher.resolve(listOf(rule("Family")), emptyMap(), info("Work")))
    }

    @Test fun appSwitchOffSilencesEverything() {
        val urgent = rule("urgent", field = MatchField.ANY, pkg = ANY_APP)
        val apps = mapOf(line to AppSettings(enabled = false, defaultSoundUri = "def"))
        assertNull(RuleMatcher.resolve(listOf(urgent, rule("Family")), apps, info("Family", "urgent")))
    }

    @Test fun anyAppGroupOffIsSkipped() {
        val urgent = rule("urgent", field = MatchField.ANY, pkg = ANY_APP)
        val family = rule("Family")
        val apps = mapOf(ANY_APP to AppSettings(enabled = false))
        assertEquals(family, RuleMatcher.resolve(listOf(urgent, family), apps, info("Family", "urgent"))?.rule)
    }

    @Test fun playWhenSilentCarriesThrough() {
        val r = rule("Family").copy(playWhenSilent = true)
        assertEquals(true, RuleMatcher.resolve(listOf(r), emptyMap(), info("Family"))?.playWhenSilent)
        val apps = mapOf(line to AppSettings(defaultSoundUri = "d", defaultPlayWhenSilent = true))
        assertEquals(true, RuleMatcher.resolve(emptyList(), apps, info("Other"))?.playWhenSilent)
    }

    @Test fun andConditionsMustAllMatch() {
        val r = rule("Team").copy(extra = listOf(Condition(MatchField.TEXT, MatchMode.CONTAINS, "@me")))
        assertEquals(r, RuleMatcher.findMatch(listOf(r), info("Team chat", "@me look")))
        assertNull(RuleMatcher.findMatch(listOf(r), info("Team chat", "lunch?")))
        assertNull(RuleMatcher.findMatch(listOf(r), info("Family", "@me look")))
    }

    @Test fun extraConditionsSurviveJson() {
        val r = rule("Team").copy(extra = listOf(Condition(MatchField.TEXT, MatchMode.EXACT, "@me")))
        assertEquals(r, Rule.fromJson(r.toJson()))
        val old = rule("Team").toJson().apply { remove("extra") }
        assertEquals(emptyList<Condition>(), Rule.fromJson(old).extra)
    }
}
