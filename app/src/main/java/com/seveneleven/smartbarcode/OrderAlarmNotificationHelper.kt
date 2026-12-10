package com.seveneleven.smartbarcode

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Date
import java.util.Locale

object OrderAlarmNotificationHelper {

    const val CHANNEL_ID = "seveneleven_order_alarm_channel"
    const val CHANNEL_NAME = "행사발주 알람"
    const val NOTIFICATION_ID = 7011

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "세븐일레븐 행사발주 예약 시간 알림"
                    enableVibration(true)
                    setShowBadge(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun ensureChannel(context: Context) {
        ensureNotificationChannel(context)
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return true
        return alarmManager.canScheduleExactAlarms()
    }

    fun openExactAlarmSettingsIfNeeded(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    // ===== 앱이 종료된 상태에서도 알람 팝업이 뜨기 위해 필요한 권한 점검 =====
    fun canDrawOverlay(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

    fun canUseFullScreen(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return true
        return nm.canUseFullScreenIntent()
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun overlaySettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))

    fun fullScreenSettingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}"))
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        }

    fun batterySettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))

    fun buildPopupIntent(
        context: Context,
        alarmDate: String = "",
        alarmTime: String = "",
        eventContent: String = "",
        title: String = "행사발주 알람"
    ): Intent {
        val combinedDateTime = when {
            alarmDate.isNotBlank() && alarmTime.isNotBlank() -> "$alarmDate $alarmTime"
            alarmDate.isNotBlank() -> alarmDate
            alarmTime.isNotBlank() -> alarmTime
            else -> SimpleDateFormat("yyyy년 M월 d일 (E) HH:mm", Locale.KOREAN).format(Date())
        }

        val cleanEvent = eventContent.trim()

        return AlarmPopupActivity.createIntent(
            context = context,
            title = title,
            message = cleanEvent,
            dateTimeText = combinedDateTime
        ).apply {
            putExtra(OrderAlarmReceiver.EXTRA_TRIGGER_ALARM, true)
            putExtra(OrderAlarmReceiver.EXTRA_ALARM_DATE, alarmDate)
            putExtra(OrderAlarmReceiver.EXTRA_ALARM_TIME, alarmTime)
            putExtra(OrderAlarmReceiver.EXTRA_ALARM_EVENT, cleanEvent)
        }
    }

    fun buildAlarmNotification(
        context: Context,
        alarmDate: String = "",
        alarmTime: String = "",
        eventContent: String = "",
        title: String = "행사발주 알람"
    ): Notification {
        ensureNotificationChannel(context)

        val cleanEvent = eventContent.trim()
        val popupIntent = buildPopupIntent(
            context = context,
            alarmDate = alarmDate,
            alarmTime = alarmTime,
            eventContent = cleanEvent,
            title = title
        )

        val requestCode = ((alarmDate + alarmTime + cleanEvent).hashCode()) and 0x7FFFFFFF
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            popupIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val timePart = listOf(alarmDate, alarmTime).filter { it.isNotBlank() }.joinToString(" ")
        val contentSummary = when {
            timePart.isNotBlank() && cleanEvent.isNotBlank() -> "[$timePart] $cleanEvent"
            timePart.isNotBlank() -> "[$timePart] 발주시간입니다."
            cleanEvent.isNotBlank() -> cleanEvent
            else -> "발주시간입니다."
        }

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(contentSummary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentSummary))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setContentIntent(fullScreenPendingIntent)
            .build()
    }

    fun showAlarmNotification(
        context: Context,
        alarmDate: String = "",
        alarmTime: String = "",
        eventContent: String = "",
        title: String = "행사발주 알람"
    ) {
        val manager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
        val notification = buildAlarmNotification(
            context = context,
            alarmDate = alarmDate,
            alarmTime = alarmTime,
            eventContent = eventContent,
            title = title
        )
        manager.notify(NOTIFICATION_ID, notification)
    }

    fun scheduleAlarm(context: Context, item: OrderAlarmItem) {
        if (!item.enabled) {
            cancelAlarm(context, item.id)
            return
        }

        val parts = item.ringTime.split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull() ?: 9
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val date = try {
            LocalDate.parse(item.date)
        } catch (_: Exception) {
            LocalDate.now()
        }

        val targetDateTime = LocalDateTime.of(date, LocalTime.of(hour, minute))
        var triggerMillis = targetDateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (triggerMillis <= System.currentTimeMillis()) {
            triggerMillis = targetDateTime.plusDays(1).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }

        val receiverIntent = Intent(context, OrderAlarmReceiver::class.java).apply {
            putExtra(OrderAlarmReceiver.EXTRA_TRIGGER_ALARM, true)
            putExtra(OrderAlarmReceiver.EXTRA_ALARM_ID, item.id)
            putExtra(OrderAlarmReceiver.EXTRA_ALARM_DATE, item.date)
            putExtra(OrderAlarmReceiver.EXTRA_ALARM_TIME, item.ringTime)
            putExtra(OrderAlarmReceiver.EXTRA_ALARM_EVENT, item.eventName)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            item.id.hashCode(),
            receiverIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        // 알람시계 방식(setAlarmClock): 절전모드/앱 종료 상태에서도 가장 정확하게 울립니다.
        try {
            val showIntent = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(triggerMillis, showIntent),
                pendingIntent
            )
            return
        } catch (_: Exception) {
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            } else {
                @Suppress("DEPRECATION")
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
        }
    }

    fun cancelAlarm(context: Context, alarmId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val receiverIntent = Intent(context, OrderAlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            alarmId.hashCode(),
            receiverIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.cancel(NOTIFICATION_ID)
    }

    fun rescheduleAllEnabledAlarms(context: Context) {
        val storePrefs = StorePrefs(context)
        storePrefs.loadAlarms()
            .filter { it.enabled }
            .forEach { scheduleAlarm(context, it) }
    }
}