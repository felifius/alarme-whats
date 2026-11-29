package com.pessoal.alarmewhats

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Toca o alarme pelo canal de alarme (soa mesmo no silencioso) e mostra a tela para parar. */
object AlarmPlayer {
    private const val CHANNEL_ID = "alarme"
    private const val NOTIF_ID = 1001
    private const val AUTO_STOP_MS = 3 * 60_000L

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var savedVolume = -1
    private var appCtx: Context? = null
    private val handler = Handler(Looper.getMainLooper())
    private val autoStop = Runnable { appCtx?.let { stop(it) } }

    var currentSender: String? = null
        private set
    var onStopped: (() -> Unit)? = null

    val isRinging: Boolean get() = currentSender != null

    private val alarmAttrs: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    fun start(ctx: Context, sender: String) {
        if (isRinging) return
        val app = ctx.applicationContext
        appCtx = app
        currentSender = sender

        val am = app.getSystemService(AudioManager::class.java)
        try {
            savedVolume = am.getStreamVolume(AudioManager.STREAM_ALARM)
            am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        } catch (_: Exception) {
            savedVolume = -1
        }

        val uri = RingtoneManager.getActualDefaultRingtoneUri(app, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

        try {
            player = MediaPlayer().apply {
                setAudioAttributes(alarmAttrs)
                setDataSource(app, uri)
                isLooping = true
                setWakeMode(app, PowerManager.PARTIAL_WAKE_LOCK)
                prepare()
                start()
            }
        } catch (_: Exception) {
            player?.release()
            player = null
        }

        vibrator = if (Build.VERSION.SDK_INT >= 31) {
            app.getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            app.getSystemService(Vibrator::class.java)
        }
        vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 600), 0), alarmAttrs)

        showNotification(app, sender)
        handler.removeCallbacks(autoStop)
        handler.postDelayed(autoStop, AUTO_STOP_MS)
    }

    fun stop(ctx: Context) {
        val app = ctx.applicationContext
        handler.removeCallbacks(autoStop)
        player?.let {
            try { it.stop() } catch (_: Exception) {}
            it.release()
        }
        player = null
        vibrator?.cancel()
        vibrator = null
        if (savedVolume >= 0) {
            try {
                app.getSystemService(AudioManager::class.java)
                    .setStreamVolume(AudioManager.STREAM_ALARM, savedVolume, 0)
            } catch (_: Exception) {}
        }
        savedVolume = -1
        app.getSystemService(NotificationManager::class.java).cancel(NOTIF_ID)
        currentSender = null
        onStopped?.invoke()
    }

    private fun showNotification(app: Context, sender: String) {
        val nm = app.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(CHANNEL_ID, "Alarme", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Alarme quando chega mensagem de um contato da lista"
            setSound(null, null) // o som vem do MediaPlayer
            enableVibration(false)
        }
        nm.createNotificationChannel(channel)

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val openIntent = Intent(app, AlarmActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
        val openPi = PendingIntent.getActivity(app, 0, openIntent, flags)
        val stopPi = PendingIntent.getBroadcast(app, 1, Intent(app, StopReceiver::class.java), flags)

        val notif = Notification.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setContentTitle("Mensagem de $sender")
            .setContentText("Toque em Parar para silenciar")
            .setCategory(Notification.CATEGORY_ALARM)
            .setOngoing(true)
            .setContentIntent(openPi)
            .setFullScreenIntent(openPi, true)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(app, R.drawable.ic_stat_alarm), "Parar", stopPi
                ).build()
            )
            .build()

        try {
            nm.notify(NOTIF_ID, notif)
        } catch (_: SecurityException) {
            // Sem permissão de notificação: o som toca mesmo assim.
        }
    }
}
