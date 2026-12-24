package com.seveneleven.smartbarcode

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Calendar

// ---------------------------------------------------------------------
// 오늘 할 일 알림: 앱을 켜지 않아도 정한 시각(요일)에 화면 위쪽에 알림으로 알려 준다
//  - 오늘 확인해야 할 폐기등록 / 발주 알람 건수
//  - 알릴 것이 없으면 (저장된 날씨가 3시간 이내일 때) 오늘의 날씨
// ---------------------------------------------------------------------
internal object BriefingNotifier {
    private const val PREF = "briefing_notify"
    private const val CHANNEL = "daily_briefing"
    private const val NOTI_ID = 7301
    const val ACTION_FIRE = "com.seveneleven.smartbarcode.BRIEFING_FIRE"

    // 몇 시간마다 알릴지 (0 = 사용 안 함). 오전 8시부터 밤 10시까지 이 간격으로 알린다
    fun interval(ctx: Context): Int = prefs(ctx).getInt("interval", 0)
    const val START_HOUR = 8
    const val END_HOUR = 22

    fun saveInterval(ctx: Context, hours: Int) {
        prefs(ctx).edit().putInt("interval", hours).apply()
        scheduleNext(ctx)
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    private fun pending(ctx: Context): PendingIntent {
        val i = Intent(ctx, BriefingReceiver::class.java).setAction(ACTION_FIRE)
        return PendingIntent.getBroadcast(
            ctx, 7301, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    // 다음 알림 시각을 예약한다 (켜져 있고 선택한 요일이 하나라도 있을 때)
    fun scheduleNext(ctx: Context) {
        // 기간행사 종료 알림(종료일 밤 11시 30분)도 함께 다시 예약한다
        try { promoScheduleNext(ctx) } catch (_: Exception) {}
        try {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = pending(ctx)
            am.cancel(pi)
            // 정해 둔 간격이 없어도 미리 알림이 남아 있으면 하루 한 번(오전 8시) 확인한다
            val step = if (interval(ctx) > 0) interval(ctx) else if (dsHasReminders(ctx)) 24 else 0
            if (step <= 0) return
            val now = LocalDateTime.now()
            var target: LocalDateTime? = null
            for (off in 0..1) {
                val d = LocalDate.now().plusDays(off.toLong())
                var h = START_HOUR
                while (h <= END_HOUR) {
                    val c = LocalDateTime.of(d, LocalTime.of(h, 0))
                    if (c.isAfter(now)) {
                        target = c
                        break
                    }
                    h += step
                }
                if (target != null) break
            }
            val at = target ?: return
            val cal = Calendar.getInstance()
            cal.clear()
            cal.set(at.year, at.monthValue - 1, at.dayOfMonth, at.hour, at.minute, 0)
            val ms = cal.timeInMillis
            val exactOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
            if (exactOk) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        } catch (_: Exception) {
        }
    }

    // 지금 알림을 띄운다. test = true 이면 알릴 것이 없어도 시험 알림을 띄운다
    fun show(ctx: Context, test: Boolean, remindersOnly: Boolean = false) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return

            // 폐기 미리 알림: 폐기 날짜의 며칠 전이 오늘인 항목
            val remindLines = ArrayList<String>()
            try {
                val today = LocalDate.now()
                for (i in 0 until 4) {
                    val hit = dsAllItems(ctx).filter { x ->
                        !x.done && (x.remind shr i) and 1 == 1 &&
                            try { LocalDate.parse(x.date).minusDays(DS_REMIND_DAYS[i].toLong()) == today } catch (_: Exception) { false }
                    }
                    if (hit.isNotEmpty()) {
                        val first = hit[0].name
                        remindLines.add("폐기 ${DS_REMIND_LABELS[i]}: $first" + (if (hit.size > 1) " 외 ${hit.size - 1}건" else "") + " (${hit.size}건)")
                    }
                }
                // 폐기노트로 등록한 항목: 정해 둔 폐기알림 날짜가 오늘이면 알린다
                val noteIds = dnNoteCalIds(ctx)
                val todayKey = today.toString()
                val hitN = dsAllItems(ctx).filter { x -> !x.done && x.id in noteIds && x.date == todayKey }
                if (remindersOnly && hitN.isNotEmpty()) {
                    remindLines.add("폐기노트: ${hitN[0].name}" + (if (hitN.size > 1) " 외 ${hitN.size - 1}건" else "") + " 오늘 확인 (${hitN.size}건)")
                }
            } catch (_: Exception) {
            }
            if (remindersOnly && remindLines.isEmpty()) return

            val disposal = if (remindersOnly) 0 else (dsTodaySummary(ctx)?.second ?: 0)
            var alarmCount = 0
            try {
                val now = LocalDateTime.now()
                if (!remindersOnly) for (a in StorePrefs(ctx).loadAlarms()) {
                    if (!a.enabled) continue
                    try {
                        val at = LocalDateTime.of(LocalDate.parse(a.date), LocalTime.parse(a.ringTime))
                        if (at.toLocalDate() == now.toLocalDate() && !at.isBefore(now)) alarmCount++
                    } catch (_: Exception) {
                    }
                }
            } catch (_: Exception) {
            }

            val parts = ArrayList<String>()
            if (disposal > 0) parts.add("폐기노트 ${disposal}건")
            if (alarmCount > 0) parts.add("발주 알람 ${alarmCount}건")
            val title: String
            val text: String
            if (parts.isNotEmpty()) {
                title = "오늘 확인해야 할 일"
                text = "오늘 확인해야 할 ${parts.joinToString(", ")} 있습니다." +
                    (if (remindLines.isNotEmpty()) "\n" + remindLines.joinToString("\n") else "")
            } else if (remindLines.isNotEmpty()) {
                title = "미리 알림"
                text = remindLines.joinToString("\n")
            } else {
                val wx = WxHelper.loadCache(ctx)
                if (wx != null && System.currentTimeMillis() - wx.atMillis <= 3 * 60 * 60 * 1000L) {
                    title = "오늘의 날씨"
                    text = WxHelper.speech(wx)
                } else if (test) {
                    title = "경영주 도우미"
                    text = "시험 알림입니다. 오늘 확인할 폐기·발주 알람이 없습니다."
                } else {
                    return
                }
            }

            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ch = NotificationChannel(CHANNEL, "오늘 할 일 알림", NotificationManager.IMPORTANCE_HIGH)
                ch.description = "정한 시각에 오늘 확인할 폐기·발주 알람을 알려 줍니다"
                nm.createNotificationChannel(ch)
            }
            val open = PendingIntent.getActivity(
                ctx, 7302,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(open)
                .build()
            nm.notify(NOTI_ID, n)
        } catch (_: Exception) {
        }
    }
}

class BriefingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            BriefingNotifier.ACTION_FIRE -> {
                if (BriefingNotifier.interval(context) > 0) {
                    BriefingNotifier.show(context, false)
                } else {
                    BriefingNotifier.show(context, false, true)
                }
                BriefingNotifier.scheduleNext(context)
            }
            PROMO_ACTION_FIRE -> promoFire(context)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> BriefingNotifier.scheduleNext(context)
            else -> {}
        }
    }
}
