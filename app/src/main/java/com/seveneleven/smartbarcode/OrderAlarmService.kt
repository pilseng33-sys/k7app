package com.seveneleven.smartbarcode

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class OrderAlarmService : Service() {

    private var vibrator: Vibrator? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            manager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_ALARM) {
            stopAlarmAndService()
            return START_NOT_STICKY
        }

        val title = intent?.getStringExtra("title")
            ?: intent?.getStringExtra("alarm_title")
            ?: "행사발주 알람"

        val message = intent?.getStringExtra("message")
            ?: intent?.getStringExtra("content")
            ?: intent?.getStringExtra("event_content")
            ?: intent?.getStringExtra("alarm_message")
            ?: "행사발주 내용을 확인하세요."

        val dateTimeText = intent?.getStringExtra("date_time")
            ?: intent?.getStringExtra("alarm_time")
            ?: intent?.getStringExtra("scheduled_time")
            ?: SimpleDateFormat("yyyy년 M월 d일 (E) HH:mm", Locale.KOREAN).format(Date())

        val notification = buildAlarmNotification(title, message, dateTimeText)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val shouldRing = intent?.getBooleanExtra(EXTRA_RING_ALARM, false) == true ||
                intent?.action == ACTION_TRIGGER_ALARM

        if (shouldRing) {
            startAlarmVibration()
            try {
                startActivity(
                    AlarmPopupActivity.createIntent(
                        context = applicationContext,
                        title = title,
                        message = message,
                        dateTimeText = dateTimeText
                    )
                )
            } catch (_: Exception) {
            }
        } else {
            vibrator?.cancel()
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        vibrator?.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun stopAlarmAndService() {
        vibrator?.cancel()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (_: Exception) {
        }
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "행사발주 알람",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "행사발주 알람 알림"
                enableVibration(false)
                setSound(null, null)
            }

            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildAlarmNotification(
        title: String,
        message: String,
        dateTimeText: String
    ): Notification {
        val openPopupIntent = AlarmPopupActivity.createIntent(
            context = this,
            title = title,
            message = message,
            dateTimeText = dateTimeText
        )

        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openPopupIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText("$dateTimeText · $message")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentIntent(pendingIntent)
            .setFullScreenIntent(pendingIntent, true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .build()
    }

    private fun startAlarmVibration() {
        val pattern = longArrayOf(0, 600, 400, 600, 400)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(pattern, 0)
        }
    }

    companion object {
        const val ACTION_TRIGGER_ALARM = "com.seveneleven.smartbarcode.ACTION_TRIGGER_ALARM"
        const val ACTION_STOP_ALARM = "com.seveneleven.smartbarcode.ACTION_STOP_ALARM"
        const val EXTRA_RING_ALARM = "extra_ring_alarm"
        const val CHANNEL_ID = "order_alarm_channel"
        const val NOTIFICATION_ID = 1001
    }
}