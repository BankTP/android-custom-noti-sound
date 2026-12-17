package th.`in`.banktp.ohnoti.service

import th.`in`.banktp.ohnoti.Lang
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import th.`in`.banktp.ohnoti.R
import th.`in`.banktp.ohnoti.data.RuleStore
import th.`in`.banktp.ohnoti.ui.SystemHelpers

/** Quick Settings tile: shows whether Oh!Noti is on, and tapping it pauses or resumes. */
class QuickTile : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        update()
    }

    override fun onClick() {
        super.onClick()
        val store = RuleStore.get(this)
        if (!SystemHelpers.hasNotificationAccess(this)) {
            // Can't work without access: open the app so the permission guide shows.
            val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(
                    android.app.PendingIntent.getActivity(this, 0, intent, android.app.PendingIntent.FLAG_IMMUTABLE)
                )
            } else {
                @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
                startActivityAndCollapse(intent)
            }
            return
        }
        store.setEnabled(!store.enabled.value)
        update()
    }

    private fun update() {
        val tile = qsTile ?: return
        val store = RuleStore.get(this)
        val access = SystemHelpers.hasNotificationAccess(this)
        val on = store.enabled.value
        tile.label = "Oh!Noti"
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_ohnoti)
        tile.state = if (access && on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) {
            tile.subtitle = when {
                !access -> Lang.wrap(this).getString(R.string.no_access)
                on -> Lang.wrap(this).getString(R.string.listening)
                else -> Lang.wrap(this).getString(R.string.paused)
            }
        }
        tile.updateTile()
    }

    companion object {
        /** Ask Android to redraw the tile after the on/off state changes elsewhere. */
        fun refresh(context: Context) {
            runCatching { requestListeningState(context, ComponentName(context, QuickTile::class.java)) }
        }
    }
}
