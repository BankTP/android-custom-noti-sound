package th.`in`.banktp.ohnoti

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * In-app language choice: "system" (follow the phone), "en" or "th".
 * The activity and the background pieces wrap their context with [wrap] so strings come out in that language.
 */
object Lang {
    const val SYSTEM = "system"
    private const val PREFS = "chatsound"
    private const val KEY = "language"

    fun get(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, SYSTEM) ?: SYSTEM

    fun set(context: Context, tag: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, tag).apply()
    }

    fun wrap(context: Context): Context {
        val tag = get(context)
        if (tag == SYSTEM) return context
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        return context.createConfigurationContext(config)
    }
}
