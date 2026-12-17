package th.`in`.banktp.notisound.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log

/** Plays one sound at a time on the notification audio stream. */
object SoundPlayer {
    private const val TAG = "KnowThatNoti"
    private var player: MediaPlayer? = null

    @Synchronized
    fun play(context: Context, uri: Uri, overrideSilent: Boolean = false) {
        stop()
        // On silent/vibrate the notification stream is muted, so when the user chose to play
        // anyway we use the alarm stream instead.
        val usage = if (overrideSilent && !ringerAllowsSound(context)) AudioAttributes.USAGE_ALARM
        else AudioAttributes.USAGE_NOTIFICATION
        val attrs = AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(context.applicationContext, uri)
                setOnCompletionListener { mp -> mp.release(); if (player === mp) player = null }
                setOnErrorListener { mp, what, extra ->
                    Log.w(TAG, "MediaPlayer error $what/$extra for $uri")
                    mp.release(); if (player === mp) player = null; true
                }
                prepare()
                start()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not play $uri", e)
            stop()
        }
    }

    @Synchronized
    fun stop() {
        player?.runCatching { stop() }
        player?.release()
        player = null
    }

    /** False when the phone is on silent or vibrate, so we stay quiet like a normal notification. */
    fun ringerAllowsSound(context: Context): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return am.ringerMode == AudioManager.RINGER_MODE_NORMAL
    }
}
