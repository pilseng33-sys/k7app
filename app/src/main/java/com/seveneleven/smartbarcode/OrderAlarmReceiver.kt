package com.seveneleven.smartbarcode

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class OrderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val safeIntent = intent ?: return

        // 앱이 종료된 상태에서도 팝업이 뜰 수 있도록 잠깐 CPU/화면을 깨워 둡니다.
        try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            @Suppress("DEPRECATION")
            val wl = pm?.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                        PowerManager.ACQUIRE_CAUSES_WAKEUP or
                        PowerManager.ON_AFTER_RELEASE,
                "smartbarcode:orderAlarm"
            )
            wl?.acquire(20_000L)
        } catch (_: Exception) {
        }

        val title = safeIntent.getStringExtra(EXTRA_TITLE)
            ?: safeIntent.getStringExtra("title")
            ?: safeIntent.getStringExtra("alarm_title")
            ?: "세븐일레븐 행사발주 알람"

        val alarmDate = safeIntent.getStringExtra(EXTRA_ALARM_DATE)
            ?: safeIntent.getStringExtra(EXTRA_DATE)
            ?: ""

        val alarmTime = safeIntent.getStringExtra(EXTRA_ALARM_TIME)
            ?: ""

        val eventMessage = safeIntent.getStringExtra(EXTRA_ALARM_EVENT)
            ?: safeIntent.getStringExtra(EXTRA_EVENT_NAME)
            ?: safeIntent.getStringExtra(EXTRA_MESSAGE)
            ?: safeIntent.getStringExtra("message")
            ?: safeIntent.getStringExtra("content")
            ?: safeIntent.getStringExtra("event_content")
            ?: safeIntent.getStringExtra("alarm_message")
            ?: "등록된 행사발주 내용이 없습니다."

        val triggerMillis = safeIntent.getLongExtra(EXTRA_TRIGGER_TIME_MILLIS, 0L)
        val rawDateTime = safeIntent.getStringExtra(EXTRA_DATE_TIME)
            ?: safeIntent.getStringExtra("date_time")
            ?: safeIntent.getStringExtra("alarm_time")
            ?: safeIntent.getStringExtra("scheduled_time")

        val dateTimeText = when {
            !rawDateTime.isNullOrBlank() -> rawDateTime
            alarmDate.isNotBlank() && alarmTime.isNotBlank() -> "$alarmDate $alarmTime"
            alarmTime.isNotBlank() -> alarmTime
            triggerMillis > 0L -> SimpleDateFormat("yyyy년 M월 d일 (E) HH:mm", Locale.KOREAN)
                .format(Date(triggerMillis))
            else -> SimpleDateFormat("yyyy년 M월 d일 (E) HH:mm", Locale.KOREAN)
                .format(Date())
        }

        try {
            OrderAlarmNotificationHelper.showAlarmNotification(
                context = context,
                alarmDate = alarmDate,
                alarmTime = alarmTime,
                eventContent = eventMessage,
                title = title
            )
        } catch (_: Exception) {
        }

        val popupIntent = AlarmPopupActivity.createIntent(
            context = context,
            title = title,
            message = eventMessage,
            dateTimeText = dateTimeText
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_TRIGGER_ALARM, true)
            putExtra(EXTRA_ALARM_DATE, alarmDate)
            putExtra(EXTRA_ALARM_TIME, alarmTime)
            putExtra(EXTRA_ALARM_EVENT, eventMessage)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_MESSAGE, eventMessage)
            putExtra(EXTRA_DATE_TIME, dateTimeText)
        }

        try {
            context.startActivity(popupIntent)
        } catch (_: Exception) {
        }
    }

    companion object {
        const val EXTRA_TRIGGER_ALARM = "extra_trigger_alarm"
        const val EXTRA_ALARM_ID = "extra_alarm_id"
        const val EXTRA_ALARM_DATE = "extra_alarm_date"
        const val EXTRA_ALARM_TIME = "extra_alarm_time"
        const val EXTRA_ALARM_EVENT = "extra_alarm_event"
        const val EXTRA_RINGING_ALARM_ID = "extra_ringing_alarm_id"
        const val EXTRA_DATE = "extra_date"
        const val EXTRA_EVENT_NAME = "extra_event_name"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_MESSAGE = "extra_message"
        const val EXTRA_DATE_TIME = "extra_date_time"
        const val EXTRA_TRIGGER_TIME_MILLIS = "extra_trigger_time_millis"

        fun scheduleExactAlarm(
            context: Context,
            alarmId: Int,
            triggerAtMillis: Long,
            title: String,
            eventMessage: String,
            formattedDateTime: String? = null
        ) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                ?: return

            val dateTimeText = formattedDateTime
                ?: SimpleDateFormat("yyyy년 M월 d일 (E) HH:mm", Locale.KOREAN)
                    .format(Date(triggerAtMillis))

            val receiverIntent = Intent(context, OrderAlarmReceiver::class.java).apply {
                putExtra(EXTRA_TRIGGER_ALARM, true)
                putExtra(EXTRA_RINGING_ALARM_ID, alarmId.toString())
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_MESSAGE, eventMessage)
                putExtra(EXTRA_ALARM_EVENT, eventMessage)
                putExtra(EXTRA_DATE_TIME, dateTimeText)
                putExtra(EXTRA_TRIGGER_TIME_MILLIS, triggerAtMillis)
            }

            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                alarmId,
                receiverIntent,
                flags
            )

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (alarmManager.canScheduleExactAlarms()) {
                        alarmManager.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            triggerAtMillis,
                            pendingIntent
                        )
                    } else {
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            triggerAtMillis,
                            pendingIntent
                        )
                    }
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                    )
                } else {
                    @Suppress("DEPRECATION")
                    alarmManager.setExact(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                    )
                }
            } catch (_: SecurityException) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        }

        fun cancelAlarm(context: Context, alarmId: Int) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                ?: return
            val intent = Intent(context, OrderAlarmReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                alarmId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pendingIntent)
        }
    }
}