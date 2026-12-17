package th.`in`.banktp.ohnoti.service

import android.app.Notification
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import th.`in`.banktp.ohnoti.data.ANY_APP
import th.`in`.banktp.ohnoti.data.NotiInfo
import th.`in`.banktp.ohnoti.data.RuleMatcher
import th.`in`.banktp.ohnoti.data.RuleStore

/**
 * The core of the app. Android binds this service once the user grants notification access
 * and keeps it running in the background; no foreground service is needed.
 */
class SoundListenerService : NotificationListenerService() {

    private lateinit var store: RuleStore

    /** notification key -> fingerprint of the last content we reacted to, to skip silent updates. */
    private val lastSeen = LinkedHashMap<String, String>()

    /** chat (app + title) -> when we last played a sound for it, for the cooldown setting. */
    private val lastPlayed = HashMap<String, Long>()

    override fun onCreate() {
        super.onCreate()
        store = RuleStore.get(this)
    }

    private var scope: CoroutineScope? = null

    override fun onListenerConnected() {
        Log.i(TAG, "Listener connected")
        store.setListenerConnected(true)
        scope?.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { sc ->
            // Keep the optional "running" notification in step with the settings.
            sc.launch {
                combine(store.showStatusNotification, store.enabled, store.rules) { show, on, rules ->
                    Triple(show, on, rules.count { it.enabled })
                }.collect { (show, on, count) ->
                    if (show) StatusNotification.show(this@SoundListenerService, on, count)
                    else StatusNotification.hide(this@SoundListenerService)
                }
            }
        }
    }

    override fun onListenerDisconnected() {
        store.setListenerConnected(false)
        scope?.cancel(); scope = null
        StatusNotification.hide(this)
    }

    override fun onDestroy() {
        store.setListenerConnected(false)
        scope?.cancel(); scope = null
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        store.markHeard() // proof of life for the status line, whatever app it came from
        val watched = store.watchedApps.value
        val rules = store.rules.value
        val hasAnyAppRules = rules.any { it.packageName == ANY_APP && it.enabled }
        val inRules = sbn.packageName in store.ruleApps.value || rules.any { it.packageName == sbn.packageName }
        if (sbn.packageName !in watched && !hasAnyAppRules && !inRules) return

        val n = sbn.notification
        // Chat apps post a "summary" notification for bundled chats; it repeats the real ones.
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return

        val info = extract(sbn) ?: return

        // Apps often re-post the same notification (e.g. read receipts). Only react to new content.
        val fingerprint = "${info.title}\u0000${info.text}"
        if (lastSeen[sbn.key] == fingerprint) return
        lastSeen[sbn.key] = fingerprint
        if (lastSeen.size > 200) lastSeen.remove(lastSeen.keys.first())

        val match = RuleMatcher.resolve(rules, store.appSettings.value, info)
        // Only list watched apps; "Any app" matches elsewhere still play but stay out of the list.
        if (sbn.packageName in watched) {
            NotificationLog.add(NotificationLog.Entry(info, match?.rule?.id, match?.soundName ?: match?.let { "sound" }, match?.isDefault == true))
        }

        if (match == null || !store.enabled.value) return
        val sound = match.soundUri
        // "Play even on silent" rules skip both quiet checks.
        val always = match.playWhenSilent
        if (!always && store.respectSilent.value && !SoundPlayer.ringerAllowsSound(this)) return
        // Do Not Disturb is on
        if (!always && store.respectDnd.value && currentInterruptionFilter > INTERRUPTION_FILTER_ALL) return

        // Busy group chats: optionally play at most once per chat per cooldown window.
        val chatKey = "${info.packageName}\u0000${info.title}"
        val cooldownMs = store.cooldownSec.value * 1000L
        val now = System.currentTimeMillis()
        if (cooldownMs > 0 && now - (lastPlayed[chatKey] ?: 0L) < cooldownMs) return
        lastPlayed[chatKey] = now

        Log.d(TAG, "Playing ${match.soundName} for ${info.appLabel}/${info.title} (rule=${match.rule?.id})")
        SoundPlayer.play(this, Uri.parse(sound), overrideSilent = always || !store.respectSilent.value)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        lastSeen.remove(sbn.key)
    }

    private fun extract(sbn: StatusBarNotification): NotiInfo? {
        val extras = sbn.notification.extras ?: return null
        // Group chats: conversation title is the room name; EXTRA_TITLE may be "Room: Sender".
        val conversation = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
        val title = conversation
            ?: extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()
            ?: ""
        val text = lastMessageText(extras)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: ""
        if (title.isEmpty() && text.isEmpty()) return null
        return NotiInfo(sbn.packageName, appLabel(sbn.packageName), title, text, sbn.postTime)
    }

    /** For MessagingStyle notifications, "Sender: message" of the newest message. */
    private fun lastMessageText(extras: android.os.Bundle): String? {
        val msgs = if (Build.VERSION.SDK_INT >= 33) {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES, android.os.Parcelable::class.java)
        } else {
            @Suppress("DEPRECATION") extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        } ?: return null
        val last = msgs.lastOrNull() as? android.os.Bundle ?: return null
        val body = last.getCharSequence("text")?.toString() ?: return null
        val sender = last.getCharSequence("sender")?.toString()
        return if (sender.isNullOrEmpty()) body else "$sender: $body"
    }

    private val labelCache = HashMap<String, String>()
    private fun appLabel(pkg: String): String = labelCache.getOrPut(pkg) {
        try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (e: PackageManager.NameNotFoundException) { pkg }
    }

    companion object { private const val TAG = "Oh!Noti" }
}
