package com.example.data.network

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.telephony.SubscriptionManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class SignalAlertNotifier(private val context: Context) {

    companion object {
        private const val CHANNEL_ID_SOUND_VIBRATE = "signal_critical_alerts_sv"
        private const val CHANNEL_ID_SOUND_ONLY = "signal_critical_alerts_s"
        private const val CHANNEL_ID_VIBRATE_ONLY = "signal_critical_alerts_v"
        private const val CHANNEL_ID_SILENT = "signal_critical_alerts_silent"

        private const val NOTIFICATION_ID = 4091
        private const val AIRPLANE_NOTIFICATION_ID = 4092
        private const val DEDUP_COOLDOWN_MS = 15_000L

        // Triple-pulse vibration pattern designed to be easily felt in a pocket
        private val ALERT_VIBRATION_PATTERN = longArrayOf(0L, 280L, 140L, 380L, 140L, 480L)

        @Volatile
        private var lastCriticalAlertSentMillis: Long = 0L
        private val alertLock = Any()
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun postCriticalSignalNotification(
        signalDbm: Int,
        elapsedSeconds: Int,
        recommendedTarget: PreferredNetworkTarget,
        recommendationReason: String,
        soundEnabled: Boolean = true,
        vibrationEnabled: Boolean = true
    ) {
        val nowMs = System.currentTimeMillis()
        synchronized(alertLock) {
            if (nowMs - lastCriticalAlertSentMillis < DEDUP_COOLDOWN_MS) {
                return
            }
            lastCriticalAlertSentMillis = nowMs
        }

        if (!hasNotificationPermission()) {
            // Even before notification permission is granted on Android 13+, deliver pocket haptic/sound cue if enabled
            if (soundEnabled || vibrationEnabled) {
                playDirectPocketCue(soundEnabled = soundEnabled, vibrationEnabled = vibrationEnabled)
            }
            return
        }

        val channelId = channelIdFor(soundEnabled, vibrationEnabled)
        ensureChannel(channelId, soundEnabled, vibrationEnabled)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            101,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val switchIntent = Intent(Settings.ACTION_DATA_ROAMING_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val subId = try {
                    SubscriptionManager.getDefaultDataSubscriptionId()
                } catch (_: Exception) {
                    SubscriptionManager.INVALID_SUBSCRIPTION_ID
                }
                if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                    putExtra(Settings.EXTRA_SUB_ID, subId)
                }
            }
        }
        val switchPendingIntent = PendingIntent.getActivity(
            context,
            102,
            switchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = "انخفاض حرج في الإشارة ($signalDbm dBm)"
        val body = "استمر الضعف $elapsedSeconds ثانية — $recommendationReason"

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setOnlyAlertOnce(false)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(
                0,
                "تبديل إلى ${recommendedTarget.shortLabel}",
                switchPendingIntent
            )

        if (soundEnabled) {
            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            builder.setSound(soundUri)
        } else {
            builder.setSound(null)
        }

        if (vibrationEnabled) {
            builder.setVibrate(ALERT_VIBRATION_PATTERN)
        } else {
            builder.setVibrate(longArrayOf(0L))
        }

        if (!soundEnabled && !vibrationEnabled) {
            builder.setSilent(true)
        }

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun playPocketAlertTest(
        soundEnabled: Boolean,
        vibrationEnabled: Boolean
    ) {
        playDirectPocketCue(soundEnabled = soundEnabled, vibrationEnabled = vibrationEnabled)
    }

    fun postAirplaneModeTurnOffReminder() {
        if (!hasNotificationPermission()) return
        val channelId = CHANNEL_ID_SOUND_VIBRATE
        ensureChannel(channelId, soundEnabled = true, vibrationEnabled = true)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            201,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val airplaneSettingsIntent = Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val airplanePendingIntent = PendingIntent.getActivity(
            context,
            202,
            airplaneSettingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("انتهى انتظار إعادة تعيين الشبكة")
            .setContentText("أوقف وضع الطيران الآن لإجبار الهاتف على الاتصال بأقوى برج متاح.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "إيقاف وضع الطيران", airplanePendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(AIRPLANE_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    fun dismissNotification() {
        try {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        } catch (_: Exception) {
        }
    }

    fun dismissAirplaneReminder() {
        try {
            NotificationManagerCompat.from(context).cancel(AIRPLANE_NOTIFICATION_ID)
        } catch (_: Exception) {
        }
    }

    private fun playDirectPocketCue(
        soundEnabled: Boolean,
        vibrationEnabled: Boolean
    ) {
        if (vibrationEnabled) {
            triggerPocketVibration()
        }
        if (soundEnabled) {
            playAlertChime()
        }
    }

    private fun triggerPocketVibration() {
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val effect = VibrationEffect.createWaveform(ALERT_VIBRATION_PATTERN, -1)
                    vibrator.vibrate(effect)
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(ALERT_VIBRATION_PATTERN, -1)
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun playAlertChime() {
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            val ringtone = if (uri != null) RingtoneManager.getRingtone(context, uri) else null
            if (ringtone != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    ringtone.audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                }
                ringtone.play()
                return
            }
        } catch (_: Exception) {
        }
        try {
            val toneGen = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
            toneGen.startTone(ToneGenerator.TONE_PROP_BEEP2, 350)
        } catch (_: Exception) {
        }
    }

    private fun channelIdFor(soundEnabled: Boolean, vibrationEnabled: Boolean): String {
        return when {
            soundEnabled && vibrationEnabled -> CHANNEL_ID_SOUND_VIBRATE
            soundEnabled -> CHANNEL_ID_SOUND_ONLY
            vibrationEnabled -> CHANNEL_ID_VIBRATE_ONLY
            else -> CHANNEL_ID_SILENT
        }
    }

    private fun ensureChannel(
        channelId: String,
        soundEnabled: Boolean,
        vibrationEnabled: Boolean
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val existing = manager.getNotificationChannel(channelId)
            if (existing == null) {
                val channelName = when {
                    soundEnabled && vibrationEnabled -> "تنبيهات الإشارة الحرجة (صوت واهتزاز)"
                    soundEnabled -> "تنبيهات الإشارة الحرجة (صوت فقط)"
                    vibrationEnabled -> "تنبيهات الإشارة الحرجة (اهتزاز فقط)"
                    else -> "تنبيهات الإشارة الحرجة (صامت)"
                }
                val importance = if (!soundEnabled && !vibrationEnabled) {
                    NotificationManager.IMPORTANCE_DEFAULT
                } else {
                    NotificationManager.IMPORTANCE_HIGH
                }
                val channel = NotificationChannel(channelId, channelName, importance).apply {
                    description = "إشعارات وتنبيهات الجيب عند هبوط الإشارة دون المستوى الحرج"
                    enableLights(true)
                    if (soundEnabled) {
                        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                        val attrs = AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                        setSound(soundUri, attrs)
                    } else {
                        setSound(null, null)
                    }
                    if (vibrationEnabled) {
                        enableVibration(true)
                        vibrationPattern = ALERT_VIBRATION_PATTERN
                    } else {
                        enableVibration(false)
                    }
                }
                manager.createNotificationChannel(channel)
            }
        }
    }
}
