package th.`in`.banktp.ohnoti.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import th.`in`.banktp.ohnoti.MainActivity
import th.`in`.banktp.ohnoti.R

/** Optional ongoing notification that shows Oh!Noti is listening (Settings > Show running notification). */
object StatusNotification {
    private const val CHANNEL = "status"
    private const val ID = 1

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun show(context: Context, enabled: Boolean, activeRules: Int) {
        if (!canPost(context)) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Running status", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Shows that Oh!Noti is listening in the background"
                setShowBadge(false)
            }
        )
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = if (enabled) "Listening · $activeRules rule${if (activeRules == 1) "" else "s"} on" else "Paused"
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_ohnoti)
            .setContentTitle("Oh!Noti is running")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(open)
            .build()
        nm.notify(ID, n)
    }

    fun hide(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(ID)
    }
}
