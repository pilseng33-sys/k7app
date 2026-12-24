package com.seveneleven.smartbarcode

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

// ---------------------------------------------------------------------
//  기간행사 공지
//  - 운영자가 promo.json 파일을 Netlify 에 올려 두면, 앱이 켜질 때 그 파일을 읽어 옵니다.
//  - 점주는 "우리 점포에 있는 제품"만 체크합니다.
//  - 체크한 제품만 행사 종료일 당일 밤 11시 30분에 알림이 한 번 울립니다. ([행사태그 제거완료]는 제거했다는 표시)
//  - 폐기달력/폐기노트에는 등록하지 않습니다 (행사만 끝나는 것이므로).
// ---------------------------------------------------------------------
// ★ 기간행사 공지 열기/닫기: false 이면 홈 화면에 "오픈예정"으로만 보이고, 공지 받기·알림 예약이 모두 멈춘다.
//   2027년 1월 행사카드가 입고되어 공지를 올릴 준비가 되면 true 로 바꿔서 업데이트한다.
internal val PROMO_OPEN = true

// 공지 파일 위치: GitHub 저장소의 promo-data 가지에 있는 promo.json (마스터 폰이 올립니다)
internal const val PROMO_GH_OWNER = "pilseng33-sys"
internal const val PROMO_GH_REPO = "k7app"
internal const val PROMO_GH_BRANCH = "promo-data"
internal const val PROMO_GH_FILE = "promo.json"
private const val PROMO_URL = "https://raw.githubusercontent.com/$PROMO_GH_OWNER/$PROMO_GH_REPO/$PROMO_GH_BRANCH/$PROMO_GH_FILE"
private const val PROMO_PREF = "promo_notice"

// 알림은 행사 종료일 당일 밤 11시 30분에 한 번만 울린다 (종료일이 지난 제품은 목록에서도 숨긴다)
private const val PROMO_GRACE_DAYS = 0L
internal const val PROMO_ACTION_FIRE = "com.seveneleven.smartbarcode.PROMO_FIRE"
private const val PROMO_ALARM_HOUR = 23
private const val PROMO_ALARM_MIN = 30
private const val PROMO_NOTI_ID = 7311
private const val PROMO_CHANNEL = "promo_end"

internal data class PromoItem(
    val id: String,
    val name: String,
    val barcode: String,
    val end: String,
    val type: String,
    val note: String
)

internal data class PromoMine(val item: PromoItem, val confirmed: Boolean)

internal data class PromoData(val title: String, val updated: String, val items: List<PromoItem>)

private fun promoPrefs(ctx: Context) = ctx.getSharedPreferences(PROMO_PREF, Context.MODE_PRIVATE)

private fun promoDate(s: String): LocalDate? = try {
    LocalDate.parse(s.trim())
} catch (_: Exception) {
    null
}

private fun promoItemFrom(o: JSONObject): PromoItem? {
    val name = o.optString("name").trim()
    val end = o.optString("end").trim()
    if (name.isEmpty() || promoDate(end) == null) return null
    val barcode = o.optString("barcode").filter { it.isDigit() }
    var id = o.optString("id").trim()
    if (id.isEmpty()) id = barcode + "_" + end
    return PromoItem(id, name, barcode, end, o.optString("type").trim(), o.optString("note").trim())
}

// promo.json 글자를 해석한다 (형식이 틀리면 null)
internal fun promoParse(text: String): PromoData? {
    return try {
        val o = JSONObject(text)
        val arr = o.optJSONArray("items") ?: return null
        val list = ArrayList<PromoItem>()
        for (i in 0 until arr.length()) {
            val one = arr.optJSONObject(i) ?: continue
            val pi = promoItemFrom(one) ?: continue
            list.add(pi)
        }
        PromoData(o.optString("title").trim(), o.optString("updated").trim(), list)
    } catch (_: Exception) {
        null
    }
}

internal fun promoLoadCache(ctx: Context): PromoData? {
    val t = promoPrefs(ctx).getString("cache", null) ?: return null
    return promoParse(t)
}

// 인터넷에서 promo.json 을 받아 저장한다. 성공하면 true (실패하면 이전에 받은 내용을 그대로 쓴다)
internal fun promoFetch(ctx: Context): Boolean {
    var conn: HttpURLConnection? = null
    return try {
        conn = URL(PROMO_URL + "?t=" + System.currentTimeMillis()).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.useCaches = false
        conn.setRequestProperty("Cache-Control", "no-cache")
        if (conn.responseCode != 200) return false
        val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        if (promoParse(text) == null) return false
        promoPrefs(ctx).edit().putString("cache", text).apply()
        true
    } catch (_: Exception) {
        false
    } finally {
        try { conn?.disconnect() } catch (_: Exception) {}
    }
}

// ----- 점주가 체크한 제품 (폰에만 저장) -----
internal fun promoMine(ctx: Context): List<PromoMine> {
    val out = ArrayList<PromoMine>()
    try {
        val arr = JSONArray(promoPrefs(ctx).getString("mine", "[]"))
        val limit = LocalDate.now().minusDays(30)
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val pi = promoItemFrom(o) ?: continue
            val d = promoDate(pi.end) ?: continue
            if (d.isBefore(limit)) continue          // 한 달 넘게 지난 기록은 정리
            out.add(PromoMine(pi, o.optBoolean("confirmed", false)))
        }
    } catch (_: Exception) {
    }
    return out
}

private fun promoSaveMine(ctx: Context, list: List<PromoMine>) {
    val arr = JSONArray()
    list.forEach { m ->
        val o = JSONObject()
        o.put("id", m.item.id)
        o.put("name", m.item.name)
        o.put("barcode", m.item.barcode)
        o.put("end", m.item.end)
        o.put("type", m.item.type)
        o.put("note", m.item.note)
        o.put("confirmed", m.confirmed)
        arr.put(o)
    }
    promoPrefs(ctx).edit().putString("mine", arr.toString()).apply()
    // 알림 예약을 새로 맞춘다
    try { promoScheduleNext(ctx) } catch (_: Exception) {}
}

// ----- 종료일 밤 11시 30분 알림 -----
private fun promoPending(ctx: Context): PendingIntent {
    val i = Intent(ctx, BriefingReceiver::class.java).setAction(PROMO_ACTION_FIRE)
    return PendingIntent.getBroadcast(ctx, 7311, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

// 체크했고 [행사태그 제거완료]를 안 누른 제품 중, 앞으로 올 가장 가까운 종료일 밤 11시 30분에 알림을 예약한다
internal fun promoScheduleNext(ctx: Context) {
    try {
        if (!PROMO_OPEN) {
            // 닫혀 있는 동안에는 예약된 알림이 있으면 지운다
            (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(promoPending(ctx))
            return
        }
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = promoPending(ctx)
        am.cancel(pi)
        val now = LocalDateTime.now()
        var best: LocalDateTime? = null
        for (m in promoMine(ctx)) {
            if (m.confirmed) continue
            val d = promoDate(m.item.end) ?: continue
            val at = LocalDateTime.of(d, LocalTime.of(PROMO_ALARM_HOUR, PROMO_ALARM_MIN))
            if (at.isAfter(now) && (best == null || at.isBefore(best))) best = at
        }
        val at = best ?: return
        val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val exactOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (exactOk) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
    } catch (_: Exception) {
    }
}

// 알림 시각이 되었을 때: 오늘이 종료일인 제품을 알리고, 다음 알림을 예약한다 (같은 날 다시 울리지 않는다)
internal fun promoFire(ctx: Context) {
    if (!PROMO_OPEN) return
    try {
        val due = promoDueList(ctx)
        if (due.isNotEmpty() && (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
        ) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ch = NotificationChannel(PROMO_CHANNEL, "기간행사 종료 알림", NotificationManager.IMPORTANCE_HIGH)
                ch.description = "기간행사 종료일 밤 11시 30분에 알려 줍니다"
                nm.createNotificationChannel(ch)
            }
            val open = PendingIntent.getActivity(
                ctx, 7312,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val first = due[0].name
            val line1 = "오늘까지 기간행사 제품이 있습니다: $first" + (if (due.size > 1) " 외 ${due.size - 1}건" else "")
            val n = NotificationCompat.Builder(ctx, PROMO_CHANNEL)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("오늘까지 기간행사 제품")
                .setContentText(line1)
                .setStyle(NotificationCompat.BigTextStyle().bigText(line1 + "\n행사태그를 제거해 주세요."))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true)
                .setContentIntent(open)
                .build()
            nm.notify(PROMO_NOTI_ID, n)
        }
    } catch (_: Exception) {
    }
    promoScheduleNext(ctx)
}

internal fun promoCheck(ctx: Context, item: PromoItem) {
    val list = promoMine(ctx).filter { it.item.id != item.id }.toMutableList()
    list.add(PromoMine(item, false))
    promoSaveMine(ctx, list)
}

internal fun promoUncheck(ctx: Context, id: String) {
    promoSaveMine(ctx, promoMine(ctx).filter { it.item.id != id })
}

internal fun promoSetConfirmed(ctx: Context, id: String, confirmed: Boolean) {
    promoSaveMine(ctx, promoMine(ctx).map { if (it.item.id == id) PromoMine(it.item, confirmed) else it })
}

// ----- 이미 본 제품 (신규 표시용) -----
private fun promoSeen(ctx: Context): Set<String> {
    val s = HashSet<String>()
    try {
        val arr = JSONArray(promoPrefs(ctx).getString("seen", "[]"))
        for (i in 0 until arr.length()) s.add(arr.optString(i))
    } catch (_: Exception) {
    }
    return s
}

private fun promoMarkSeen(ctx: Context, ids: List<String>) {
    val all = promoSeen(ctx).toMutableSet()
    if (all.containsAll(ids)) return
    all.addAll(ids)
    val arr = JSONArray()
    all.forEach { arr.put(it) }
    promoPrefs(ctx).edit().putString("seen", arr.toString()).apply()
}

// ----- 알림 / 홈 화면에서 쓰는 계산 -----

// 오늘 확인해야 하는 제품: 체크했고 확인 완료 전이며 종료일이 오늘이거나 지난 것
internal fun promoDueList(ctx: Context): List<PromoItem> {
    val today = LocalDate.now()
    return promoMine(ctx).filter { m ->
        val d = promoDate(m.item.end)
        !m.confirmed && d != null && !d.isAfter(today) && !d.plusDays(PROMO_GRACE_DAYS).isBefore(today)
    }.map { it.item }
}

// 아직 못 본 새 행사 제품 수 (홈 화면 표시용)
internal fun promoNewCount(ctx: Context): Int {
    val data = promoLoadCache(ctx) ?: return 0
    val seen = promoSeen(ctx)
    val today = LocalDate.now()
    return data.items.count { p ->
        val d = promoDate(p.end)
        d != null && !d.isBefore(today) && p.id !in seen
    }
}

// 화면에 보여 줄 목록: 받아 온 제품 + (공지에서 빠졌어도) 내가 체크해 둔 제품
private fun promoVisible(data: PromoData?, mine: List<PromoMine>): List<PromoItem> {
    val today = LocalDate.now()
    val limit = today.minusDays(PROMO_GRACE_DAYS)
    val map = LinkedHashMap<String, PromoItem>()
    data?.items?.forEach { p ->
        val d = promoDate(p.end)
        if (d != null && !d.isBefore(limit)) map[p.id] = p
    }
    mine.forEach { m ->
        val d = promoDate(m.item.end)
        if (d != null && !d.isBefore(limit) && !map.containsKey(m.item.id)) map[m.item.id] = m.item
    }
    return map.values.sortedWith(compareBy({ it.end }, { it.name }))
}

private fun promoDayText(end: LocalDate): String =
    "${end.monthValue}/${end.dayOfMonth}(${DS_WEEK[end.dayOfWeek.value % 7]})"

// ---------------------------------------------------------------------
//  화면
// ---------------------------------------------------------------------
@Composable
fun PromoNoticeTabContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf(promoLoadCache(context)) }
    var mine by remember { mutableStateOf(promoMine(context)) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val seenAtOpen = remember { promoSeen(context) }
    val today = LocalDate.now()

    fun refresh() {
        scope.launch {
            loading = true
            val ok = withContext(Dispatchers.IO) { promoFetch(context) }
            failed = !ok
            if (ok) data = promoLoadCache(context)
            loading = false
        }
    }

    // 화면을 열 때 최신 공지를 한 번 받아 온다 (인터넷이 안 되면 마지막으로 받은 내용을 보여 줌)
    LaunchedEffect(Unit) { refresh() }
    // 화면에 보인 제품은 "본 것"으로 기록 (다음에 열면 신규 표시가 없어짐)
    LaunchedEffect(data) {
        val d = data
        if (d != null) promoMarkSeen(context, d.items.map { it.id })
    }

    val rows = remember(data, mine) { promoVisible(data, mine) }

    Column(modifier = Modifier.fillMaxSize()) {
        // 머리말
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = DsSoftGreen,
            border = BorderStroke(1.dp, DsBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                val t = data?.title.orEmpty()
                Text(
                    "📢 " + (if (t.isNotEmpty()) t else "이번 달 기간행사 제품"),
                    fontSize = 15.sp, fontWeight = FontWeight.Black, color = DsGreenDark
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "우리 점포에 있는 제품만 체크하세요. 체크한 제품은 행사 종료일 당일 밤 11시 30분에 \"오늘까지 기간행사 제품이 있습니다\"라고 한 번 알려 드립니다. 행사태그를 제거하면 [행사태그 제거완료]를 눌러 주세요.",
                    fontSize = 12.sp, lineHeight = 17.sp, color = DsTextSub
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val upd = data?.updated.orEmpty()
                    Text(
                        when {
                            loading -> "공지를 불러오는 중…"
                            failed && data == null -> "공지를 불러오지 못했습니다. 인터넷을 확인해 주세요."
                            failed -> "인터넷이 안 되어 마지막으로 받은 공지를 보여 드립니다." + (if (upd.isNotEmpty()) " ($upd)" else "")
                            upd.isNotEmpty() -> "공지 날짜: $upd"
                            else -> ""
                        },
                        modifier = Modifier.weight(1f),
                        fontSize = 11.sp, color = if (failed) DsRed else DsTextSub
                    )
                    DsButton("🔄 새로고침", Modifier.width(104.dp), filled = false, small = true) { if (!loading) refresh() }
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        if (rows.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.TopCenter) {
                Text(
                    if (loading) "불러오는 중…" else "지금 올라온 기간행사 제품이 없습니다.",
                    fontSize = 13.sp, color = DsTextSub
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(rows, key = { it.id }) { p ->
                    val mm = mine.firstOrNull { it.item.id == p.id }
                    val checked = mm != null
                    val confirmed = mm?.confirmed == true
                    val end = promoDate(p.end) ?: today
                    val days = ChronoUnit.DAYS.between(today, end).toInt()
                    val dText = when {
                        days > 0 -> "D-$days"
                        days == 0 -> "오늘 종료"
                        else -> "종료 ${-days}일 지남"
                    }
                    val due = checked && !confirmed && days <= 0
                    val isNew = p.id !in seenAtOpen

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = when {
                            due -> DsSoftRed
                            confirmed -> Color(0xFFF1F3F2)
                            checked -> DsSoftGreen
                            else -> Color.White
                        },
                        border = BorderStroke(if (due) 2.dp else 1.dp, if (due) DsRed else DsBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.Top) {
                                // 체크 상자
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (checked) DsGreen else Color.White)
                                        .border(2.dp, DsGreen, RoundedCornerShape(9.dp))
                                        .clickable {
                                            if (checked) {
                                                promoUncheck(context, p.id)
                                                dsToast(context, "체크를 해제했습니다. 알림이 울리지 않습니다.")
                                            } else {
                                                promoCheck(context, p)
                                                dsToast(context, "체크했습니다. ${promoDayText(end)} 밤 11시 30분에 알려 드립니다.")
                                            }
                                            mine = promoMine(context)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (checked) Text("✓", fontSize = 20.sp, fontWeight = FontWeight.Black, color = Color.White)
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (isNew) {
                                            Text(
                                                "NEW",
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(DsRed)
                                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                                                fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color.White
                                            )
                                            Spacer(Modifier.width(5.dp))
                                        }
                                        Text(
                                            p.name,
                                            modifier = Modifier.weight(1f),
                                            fontSize = 14.sp, fontWeight = FontWeight.Black, color = DsTextDark
                                        )
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        (if (p.type.isNotEmpty()) "[${p.type}] " else "") + "~ ${promoDayText(end)}  ·  $dText",
                                        fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                        color = if (days <= 0) DsRed else DsBlue
                                    )
                                    if (p.barcode.isNotEmpty()) {
                                        Text("바코드 ${p.barcode}", fontSize = 11.sp, color = DsTextSub)
                                    }
                                    if (p.note.isNotEmpty()) {
                                        Text(p.note, fontSize = 11.sp, color = DsTextSub)
                                    }
                                }
                            }
                            if (checked) {
                                Spacer(Modifier.height(6.dp))
                                when {
                                    confirmed -> Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            "✅ 행사태그 제거완료",
                                            modifier = Modifier.weight(1f),
                                            fontSize = 12.sp, fontWeight = FontWeight.Bold, color = DsGreenDark
                                        )
                                        DsButton("되돌리기", Modifier.width(84.dp), filled = false, small = true) {
                                            promoSetConfirmed(context, p.id, false)
                                            mine = promoMine(context)
                                        }
                                    }
                                    due -> Column {
                                        Text(
                                            "오늘까지 기간행사 제품입니다. 행사태그를 제거한 뒤 아래 버튼을 눌러 주세요.",
                                            fontSize = 12.sp, fontWeight = FontWeight.Bold, color = DsRed
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        DsButton("✅ 행사태그 제거완료", Modifier.fillMaxWidth(), color = DsRed) {
                                            promoSetConfirmed(context, p.id, true)
                                            mine = promoMine(context)
                                            dsToast(context, "행사태그 제거를 완료했습니다.")
                                        }
                                    }
                                    else -> Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            "🔔 ${promoDayText(end)} 밤 11:30 알림",
                                            modifier = Modifier.weight(1f),
                                            fontSize = 12.sp, fontWeight = FontWeight.Bold, color = DsGreenDark
                                        )
                                        DsButton("제거완료", Modifier.width(84.dp), filled = false, small = true) {
                                            promoSetConfirmed(context, p.id, true)
                                            mine = promoMine(context)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }
}
