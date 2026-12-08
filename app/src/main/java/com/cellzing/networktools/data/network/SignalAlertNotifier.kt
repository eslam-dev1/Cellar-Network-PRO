package com.cellzing.networktools.data.network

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
import com.cellzing.networktools.MainActivity
import com.cellzing.networktools.R
import com.cellzing.networktools.ui.i18n.AppStrings
import java.util.Locale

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
        vibrationEnabled: Boolean = true,
        languageCode: String = Locale.getDefault().language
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

        val lang = AppStrings.resolveLanguage(languageCode)
        val channelId = channelIdFor(soundEnabled, vibrationEnabled)
        ensureChannel(channelId, soundEnabled, vibrationEnabled, lang)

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

        val title = when (lang) {
            "en" -> "Critical Signal Drop ($signalDbm dBm)"
            "zh" -> "信号严重下降 ($signalDbm dBm)"
            "ru" -> "Критическое падение сигнала ($signalDbm dBm)"
            "hi" -> "गंभीर सिग्नल गिरावट ($signalDbm dBm)"
            "es" -> "Caída crítica de señal ($signalDbm dBm)"
            "tr" -> "Kritik Sinyal Düşüşü ($signalDbm dBm)"
            "fr" -> "Chute critique du signal ($signalDbm dBm)"
            else -> "انخفاض حرج في الإشارة ($signalDbm dBm)"
        }
        val body = when (lang) {
            "en" -> "Weak signal lasted ${elapsedSeconds}s — $recommendationReason"
            "zh" -> "弱信号已持续 ${elapsedSeconds} 秒 — $recommendationReason"
            "ru" -> "Слабый сигнал уже ${elapsedSeconds} с — $recommendationReason"
            "hi" -> "कमज़ोर सिग्नल ${elapsedSeconds}से से जारी — $recommendationReason"
            "es" -> "Señal débil durante ${elapsedSeconds}s — $recommendationReason"
            "tr" -> "Zayıf sinyal ${elapsedSeconds}sn sürdü — $recommendationReason"
            "fr" -> "Signal faible depuis ${elapsedSeconds}s — $recommendationReason"
            else -> "استمر الضعف $elapsedSeconds ثانية — $recommendationReason"
        }
        val switchActionLabel = when (lang) {
            "en" -> "Switch to ${recommendedTarget.shortLabel}"
            "zh" -> "切换到 ${recommendedTarget.shortLabel}"
            "ru" -> "Переключить на ${recommendedTarget.shortLabel}"
            "hi" -> "${recommendedTarget.shortLabel} पर स्विच करें"
            "es" -> "Cambiar a ${recommendedTarget.shortLabel}"
            "tr" -> "${recommendedTarget.shortLabel} moduna geç"
            "fr" -> "Passer à ${recommendedTarget.shortLabel}"
            else -> "تبديل إلى ${recommendedTarget.shortLabel}"
        }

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
                switchActionLabel,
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

    fun postAirplaneModeTurnOffReminder(
        languageCode: String = Locale.getDefault().language
    ) {
        if (!hasNotificationPermission()) return
        val lang = AppStrings.resolveLanguage(languageCode)
        val channelId = CHANNEL_ID_SOUND_VIBRATE
        ensureChannel(channelId, soundEnabled = true, vibrationEnabled = true, languageCode = lang)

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

        val reminderTitle = when (lang) {
            "en" -> "Network Reset Wait Complete"
            "zh" -> "网络重置等待已结束"
            "ru" -> "Ожидание сброса сети завершено"
            "hi" -> "नेटवर्क रीसेट प्रतीक्षा पूर्ण"
            "es" -> "Espera de reinicio de red completada"
            "tr" -> "Ağ Sıfırlama Beklemesi Tamamlandı"
            "fr" -> "Attente de réinitialisation terminée"
            else -> "انتهى انتظار إعادة تعيين الشبكة"
        }
        val reminderBody = when (lang) {
            "en" -> "Turn off Airplane Mode now to force the phone to lock onto the strongest tower."
            "zh" -> "请立即关闭飞行模式，让手机重新连接到最强信号基站。"
            "ru" -> "Выключите авиарежим сейчас, чтобы подключиться к самой сильной вышке."
            "hi" -> "सबसे मज़बूत टावर से जुड़ने के लिए अभी फ़्लाइट मोड बंद करें।"
            "es" -> "Desactiva el Modo avión ahora para forzar la conexión a la torre más fuerte."
            "tr" -> "En güçlü baz istasyonuna bağlanmak için şimdi Uçak modunu kapatın."
            "fr" -> "Désactivez le mode avion maintenant pour accrocher la meilleure antenne."
            else -> "أوقف وضع الطيران الآن لإجبار الهاتف على الاتصال بأقوى برج متاح."
        }
        val actionLabel = when (lang) {
            "en" -> "Turn off Airplane Mode"
            "zh" -> "关闭飞行模式"
            "ru" -> "Выкл. авиарежим"
            "hi" -> "फ़्लाइट मोड बंद करें"
            "es" -> "Desactivar Modo avión"
            "tr" -> "Uçak Modunu Kapat"
            "fr" -> "Désactiver Mode avion"
            else -> "إيقاف وضع الطيران"
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(reminderTitle)
            .setContentText(reminderBody)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(0, actionLabel, airplanePendingIntent)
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
        vibrationEnabled: Boolean,
        languageCode: String = "ar"
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val existing = manager.getNotificationChannel(channelId)
            if (existing == null) {
                val lang = AppStrings.resolveLanguage(languageCode)
                val channelName = when {
                    soundEnabled && vibrationEnabled -> when (lang) {
                        "en" -> "Critical Signal Alerts (Sound & Vibrate)"
                        "zh" -> "严重信号警报 (声音与震动)"
                        "ru" -> "Критические оповещения сигнала (Звук и вибрация)"
                        "hi" -> "गंभीर सिग्नल अलर्ट (ध्वनि और कंपन)"
                        "es" -> "Alertas críticas de señal (Sonido y vibración)"
                        "tr" -> "Kritik Sinyal Uyarıları (Ses ve Titreşim)"
                        "fr" -> "Alertes signal critique (Son et vibration)"
                        else -> "تنبيهات الإشارة الحرجة (صوت واهتزاز)"
                    }
                    soundEnabled -> when (lang) {
                        "en" -> "Critical Signal Alerts (Sound only)"
                        "zh" -> "严重信号警报 (仅声音)"
                        "ru" -> "Критические оповещения сигнала (Только звук)"
                        "hi" -> "गंभीर सिग्नल अलर्ट (केवल ध्वनि)"
                        "es" -> "Alertas críticas de señal (Solo sonido)"
                        "tr" -> "Kritik Sinyal Uyarıları (Yalnızca ses)"
                        "fr" -> "Alertes signal critique (Son uniquement)"
                        else -> "تنبيهات الإشارة الحرجة (صوت فقط)"
                    }
                    vibrationEnabled -> when (lang) {
                        "en" -> "Critical Signal Alerts (Vibrate only)"
                        "zh" -> "严重信号警报 (仅震动)"
                        "ru" -> "Критические оповещения сигнала (Только вибрация)"
                        "hi" -> "गंभीर सिग्नल अलर्ट (केवल कंपन)"
                        "es" -> "Alertas críticas de señal (Solo vibración)"
                        "tr" -> "Kritik Sinyal Uyarıları (Yalnızca titreşim)"
                        "fr" -> "Alertes signal critique (Vibration uniquement)"
                        else -> "تنبيهات الإشارة الحرجة (اهتزاز فقط)"
                    }
                    else -> when (lang) {
                        "en" -> "Critical Signal Alerts (Silent)"
                        "zh" -> "严重信号警报 (静音)"
                        "ru" -> "Критические оповещения сигнала (Без звука)"
                        "hi" -> "गंभीर सिग्नल अलर्ट (मौन)"
                        "es" -> "Alertas críticas de señal (Silencio)"
                        "tr" -> "Kritik Sinyal Uyarıları (Sessiz)"
                        "fr" -> "Alertes signal critique (Silencieux)"
                        else -> "تنبيهات الإشارة الحرجة (صامت)"
                    }
                }
                val channelDesc = when (lang) {
                    "en" -> "Pocket alerts when cellular signal drops below the critical threshold"
                    "zh" -> "当蜂窝信号降至严重阈值以下时发送警报"
                    "ru" -> "Оповещения при падении сотового сигнала ниже критического порога"
                    "hi" -> "जब सेलुलर सिग्नल गंभीर सीमा से नीचे जाए तो पॉकेट अलर्ट"
                    "es" -> "Alertas cuando la señal móvil cae por debajo del umbral crítico"
                    "tr" -> "Hücresel sinyal kritik eşiğin altına düştüğünde cep uyarıları"
                    "fr" -> "Alertes lorsque le signal cellulaire passe sous le seuil critique"
                    else -> "إشعارات وتنبيهات الجيب عند هبوط الإشارة دون المستوى الحرج"
                }
                val importance = if (!soundEnabled && !vibrationEnabled) {
                    NotificationManager.IMPORTANCE_DEFAULT
                } else {
                    NotificationManager.IMPORTANCE_HIGH
                }
                val channel = NotificationChannel(channelId, channelName, importance).apply {
                    description = channelDesc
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
