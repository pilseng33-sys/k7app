package com.seveneleven.smartbarcode

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.json.JSONArray
import org.json.JSONObject
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Calendar
import java.util.Locale

// ---------------------------------------------------------------------
// 폐기달력 탭 (1단계: 달력 + 폐기제품 등록 + 날짜별 목록 + 완료 체크 + 저장)
// ---------------------------------------------------------------------
internal val DsGreen = Color(0xFF1E8E3E)
internal val DsGreenDark = Color(0xFF14662B)
internal val DsRed = Color(0xFFED1C24)
internal val DsBlue = Color(0xFF1E64C8)
internal val DsSoftGreen = Color(0xFFE3F3EA)
internal val DsSoftRed = Color(0xFFFFECEF)
internal val DsBorder = Color(0xFFCDE3D6)
internal val DsTextDark = Color(0xFF102218)
internal val DsTextSub = Color(0xFF476252)

// 폐기 한 줄: 날짜(yyyy-MM-dd), 시간(HH:mm, 없으면 빈 글자), 상품명, 바코드(선택), 수량, 완료 여부
internal data class DsItem(
    val id: Long,
    val date: String,
    val time: String,
    val name: String,
    val barcode: String,
    val qty: Int,
    val done: Boolean,
    val remind: Int = 0   // 미리 알림 비트: 1=3일 전, 2=5일 전, 4=1주일 전, 8=2주 전
)

private class DsStore(context: Context) {
    private val prefs = context.getSharedPreferences("disposal_store", Context.MODE_PRIVATE)

    fun load(): List<DsItem> {
        val raw = prefs.getString("items", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<DsItem>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(
                    DsItem(
                        id = o.getLong("id"),
                        date = o.getString("date"),
                        time = o.optString("time", ""),
                        name = o.optString("name", ""),
                        barcode = o.optString("barcode", ""),
                        qty = o.optInt("qty", 1),
                        done = o.optBoolean("done", false),
                        remind = o.optInt("remind", 0)
                    )
                )
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun briefingOn(): Boolean = prefs.getBoolean("briefing_on", true)
    fun setBriefing(on: Boolean) { prefs.edit().putBoolean("briefing_on", on).apply() }
    fun lastBriefDate(): String = prefs.getString("briefing_date", "") ?: ""
    fun setLastBriefDate(d: String) { prefs.edit().putString("briefing_date", d).apply() }

    fun save(list: List<DsItem>) {
        val arr = JSONArray()
        for (x in list) {
            val o = JSONObject()
            o.put("id", x.id)
            o.put("date", x.date)
            o.put("time", x.time)
            o.put("name", x.name)
            o.put("barcode", x.barcode)
            o.put("qty", x.qty)
            o.put("done", x.done)
        o.put("remind", x.remind)
            o.put("remind", x.remind)
            arr.put(o)
        }
        prefs.edit().putString("items", arr.toString()).apply()
    }
}

// 미리 알림 도우미
internal val DS_REMIND_DAYS = intArrayOf(3, 5, 7, 14)
internal fun dsRemindSpeech(i: Int): String = when (i) {
    0 -> "3일 전에 알림"
    1 -> "5일 전에 알림"
    2 -> "1주일 전에 알림"
    else -> "2주 전에 알림"
}
internal val DS_REMIND_LABELS = arrayOf("3일 전", "5일 전", "1주일 전", "2주 전")

internal fun dsRemindText(mask: Int): String {
    val out = ArrayList<String>()
    for (i in 0 until 4) if ((mask shr i) and 1 == 1) out.add(DS_REMIND_LABELS[i])
    return out.joinToString(", ")
}

internal fun dsAllItems(context: Context): List<DsItem> = DsStore(context).load()

// 폐기노트에서 폐기달력에 항목 추가
internal fun dsAppendItem(context: Context, item: DsItem) {
    val st = DsStore(context)
    st.save(st.load() + item)
    BriefingNotifier.scheduleNext(context)
}

// 같은 id가 있으면 바꾸고 없으면 추가
internal fun dsUpsertItem(context: Context, item: DsItem) {
    val st = DsStore(context)
    val cur = st.load()
    val next = if (cur.any { it.id == item.id }) cur.map { if (it.id == item.id) item else it } else cur + item
    st.save(next)
    BriefingNotifier.scheduleNext(context)
}

internal fun dsSetDone(context: Context, id: Long, done: Boolean) {
    val st = DsStore(context)
    st.save(st.load().map { if (it.id == id) it.copy(done = done) else it })
    BriefingNotifier.scheduleNext(context)
}

internal fun dsRemoveItem(context: Context, id: Long) {
    val st = DsStore(context)
    st.save(st.load().filter { it.id != id })
    BriefingNotifier.scheduleNext(context)
}

// 앞으로 알려야 할 미리 알림이 하나라도 있는지
internal fun dsHasReminders(context: Context): Boolean {
    return try {
        val today = LocalDate.now()
        val noteIds = dnNoteCalIds(context)
        DsStore(context).load().any { x ->
            // 폐기노트에서 자동 등록된 항목은 그 날짜에 알람을 울린다
            if (!x.done && x.id in noteIds) {
                val nd = try { LocalDate.parse(x.date) } catch (_: Exception) { null }
                if (nd != null && !nd.isBefore(today)) return@any true
            }
            if (x.done || x.remind == 0) return@any false
            val d = try { LocalDate.parse(x.date) } catch (_: Exception) { return@any false }
            (0 until 4).any { i -> (x.remind shr i) and 1 == 1 && !d.minusDays(DS_REMIND_DAYS[i].toLong()).isBefore(today) }
        }
    } catch (_: Exception) {
        false
    }
}

// 백업 파일 만들기 / 읽기
private fun dsToJson(list: List<DsItem>, notes: JSONArray? = null): String {
    val arr = JSONArray()
    for (x in list) {
        val o = JSONObject()
        o.put("id", x.id)
        o.put("date", x.date)
        o.put("time", x.time)
        o.put("name", x.name)
        o.put("barcode", x.barcode)
        o.put("qty", x.qty)
        o.put("done", x.done)
        o.put("remind", x.remind)
        arr.put(o)
    }
    val root = JSONObject()
    root.put("app", "disposal-calendar")
    root.put("version", 1)
    root.put("items", arr)
    if (notes != null) root.put("notes", notes)
    return root.toString(1)
}

private fun dsFromJson(raw: String): List<DsItem>? {
    return try {
        val root = JSONObject(raw)
        if (root.optString("app") != "disposal-calendar") return null
        val arr = root.getJSONArray("items")
        val out = ArrayList<DsItem>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(
                DsItem(
                    id = o.getLong("id"),
                    date = o.getString("date"),
                    time = o.optString("time", ""),
                    name = o.optString("name", ""),
                    barcode = o.optString("barcode", ""),
                    qty = o.optInt("qty", 1),
                    done = o.optBoolean("done", false),
                    remind = o.optInt("remind", 0)
                )
            )
        }
        out
    } catch (_: Exception) {
        null
    }
}

// 아침 브리핑을 켜 두었는지 (홈 화면의 브리핑에서 사용)
internal fun dsBriefingEnabled(context: Context): Boolean = DsStore(context).briefingOn()

// 홈 화면에서 쓰는 요약: 오늘 폐기 (전체 건수, 남은 건수). 오늘 등록된 폐기가 없으면 null
internal fun dsTodaySummary(context: Context): Pair<Int, Int>? {
    val c = Calendar.getInstance()
    val key = String.format(
        Locale.US, "%04d-%02d-%02d",
        c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH)
    )
    val today = DsStore(context).load().filter { it.date == key }
    if (today.isEmpty()) return null
    return Pair(today.size, today.count { !it.done })
}

// ---------------------------------------------------------------------
//  공유 (카카오톡, 메일 등): 글 / 바코드 이미지
// ---------------------------------------------------------------------
private fun dsShareTitle(date: String, isToday: Boolean): String =
    (if (isToday) "[오늘의 폐기] " else "[폐기 목록] ") + dsLabel(date)

private fun dsShareText(context: Context, date: String, isToday: Boolean, list: List<DsItem>): String {
    val noteIds = dnNoteCalIds(context)
    val reg = list.filter { it.id !in noteIds }
    val notes = list.filter { it.id in noteIds }
    val sb = StringBuilder()
    sb.append(dsShareTitle(date, isToday)).append("\n")
    fun section(head: String, items: List<DsItem>) {
        if (items.isEmpty()) return
        sb.append("\n").append(head).append(" (${items.size}건)\n")
        items.forEachIndexed { i, it ->
            sb.append("${i + 1}. ${it.name}")
            sb.append(" / 수량 ${it.qty}개")
            if (it.time.isNotEmpty()) sb.append(" / ${it.time}")
            if (it.barcode.isNotEmpty()) sb.append("\n    바코드 ${it.barcode}")
            sb.append("\n")
        }
    }
    section("📋 폐기등록", reg)
    section("📝 폐기노트", notes)
    sb.append("\n총 ${list.size}건")
    return sb.toString()
}

// 8건씩 한 장의 그림으로 만든다 (상품명 + 수량 + 바코드 그림)
private fun dsBuildImages(context: Context, title: String, rawList: List<DsItem>): List<Bitmap> {
    val out = ArrayList<Bitmap>()
    val noteIds = dnNoteCalIds(context)
    // 폐기등록 먼저, 폐기노트는 뒤로
    val list = rawList.filter { it.id !in noteIds } + rawList.filter { it.id in noteIds }
    val chunks = list.chunked(6)
    val W = 1000
    val titleP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF14662B.toInt(); textSize = 50f; typeface = Typeface.DEFAULT_BOLD }
    val nameP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF102218.toInt(); textSize = 46f; typeface = Typeface.DEFAULT_BOLD }
    val subP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF476252.toInt(); textSize = 36f }
    val regP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1E8E3E.toInt(); textSize = 36f; typeface = Typeface.DEFAULT_BOLD }
    val noteP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1E64C8.toInt(); textSize = 36f; typeface = Typeface.DEFAULT_BOLD }
    val linP = Paint().apply { color = 0xFFCDE3D6.toInt(); strokeWidth = 3f }
    chunks.forEachIndexed { ci, chunk ->
        val blocks = chunk.map {
            if (it.barcode.isNotEmpty()) {
                val full = pcBarcodeBitmap(context, it.barcode)
                // 바코드 그림을 60%로 줄인다 (스캐너로 읽을 수 있는 크기는 유지)
                val sm = Bitmap.createScaledBitmap(full, (full.width * 0.6f).toInt(), (full.height * 0.6f).toInt(), true)
                full.recycle()
                sm
            } else null
        }
        var h = 130
        blocks.forEach { h += 150 + (if (it != null) it.height + 20 else 0) }
        val bmp = Bitmap.createBitmap(W, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFFFFFFF.toInt())
        val head = if (chunks.size > 1) "$title (${ci + 1}/${chunks.size})" else title
        c.drawText(head, 40f, 80f, titleP)
        c.drawLine(40f, 105f, (W - 40).toFloat(), 105f, linP)
        var y = 130
        chunk.forEachIndexed { i, it ->
            val no = ci * 6 + i + 1
            var nm = "$no. ${it.name}"
            while (nm.length > 2 && nameP.measureText(nm) > W - 80) nm = nm.dropLast(1)
            c.drawText(nm, 40f, (y + 56).toFloat(), nameP)
            val isNote = it.id in noteIds
            val tag = if (isNote) "[폐기노트]" else "[폐기등록]"
            val tp = if (isNote) noteP else regP
            c.drawText(tag, 40f, (y + 108).toFloat(), tp)
            val sub = "수량 ${it.qty}개" + (if (it.time.isNotEmpty()) "   ${it.time}" else "")
            c.drawText(sub, 40f + tp.measureText(tag) + 24f, (y + 108).toFloat(), subP)
            y += 150
            val b = blocks[i]
            if (b != null) {
                c.drawBitmap(b, ((W - b.width) / 2).toFloat(), y.toFloat(), null)
                y += b.height + 20
                b.recycle()
            }
            c.drawLine(40f, (y - 8).toFloat(), (W - 40).toFloat(), (y - 8).toFloat(), linP)
        }
        out.add(bmp)
    }
    return out
}

private fun dsShare(context: Context, title: String, text: String, images: List<Bitmap>) {
    try {
        val send: Intent
        if (images.isEmpty()) {
            send = Intent(Intent.ACTION_SEND)
            send.type = "text/plain"
            send.putExtra(Intent.EXTRA_TEXT, text)
        } else {
            val dir = File(context.cacheDir, "shared")
            dir.mkdirs()
            dir.listFiles()?.forEach { it.delete() }
            val uris = ArrayList<android.net.Uri>()
            images.forEachIndexed { i, bmp ->
                val f = File(dir, "disposal_${i + 1}.png")
                FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                uris.add(FileProvider.getUriForFile(context, context.packageName + ".fileprovider", f))
            }
            if (uris.size == 1) {
                send = Intent(Intent.ACTION_SEND)
                send.type = "image/png"
                send.putExtra(Intent.EXTRA_STREAM, uris[0])
            } else {
                send = Intent(Intent.ACTION_SEND_MULTIPLE)
                send.type = "image/png"
                send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            }
            send.putExtra(Intent.EXTRA_TEXT, text)
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "폐기 목록 공유")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    } catch (_: Exception) {
        dsToast(context, "공유에 실패했습니다.")
    }
}

internal val DS_WEEK = listOf("일", "월", "화", "수", "목", "금", "토")

internal fun dsKey(y: Int, m: Int, d: Int): String =
    String.format(Locale.US, "%04d-%02d-%02d", y, m, d)

internal fun dsParse(key: String): Triple<Int, Int, Int> {
    return try {
        val p = key.split("-")
        Triple(p[0].toInt(), p[1].toInt(), p[2].toInt())
    } catch (_: Exception) {
        val c = Calendar.getInstance()
        Triple(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }
}

internal fun dsDaysIn(y: Int, m: Int): Int {
    val c = Calendar.getInstance()
    c.clear()
    c.set(y, m - 1, 1)
    return c.getActualMaximum(Calendar.DAY_OF_MONTH)
}

// 0 = 일요일 ... 6 = 토요일
internal fun dsWeekday(y: Int, m: Int, d: Int): Int {
    val c = Calendar.getInstance()
    c.clear()
    c.set(y, m - 1, d)
    return c.get(Calendar.DAY_OF_WEEK) - 1
}

// ---------------------------------------------------------------------
//  공휴일 (양력 고정 + 음력 설날·추석·부처님오신날 + 대체공휴일)
//  임시공휴일·선거일은 아래 DS_EXTRA_HOLIDAYS 에 날짜와 이름을 한 줄씩 추가하면 됩니다.
// ---------------------------------------------------------------------
private val DS_EXTRA_HOLIDAYS = mapOf(
    "2025-01-27" to "임시공휴일",
    "2026-06-03" to "지방선거일",
    "2028-04-12" to "국회의원선거일"
)

private val dsHolidayCache = HashMap<Int, Map<String, String>>()

private fun dsHolidays(year: Int): Map<String, String> {
    dsHolidayCache[year]?.let { return it }
    val map = LinkedHashMap<LocalDate, String>()
    // 대체공휴일 검사용 묶음: (날짜들, 종류)  종류 1 = 토·일과 겹치면 대체, 2 = 일요일과 겹치면 대체(설날·추석)
    val groups = ArrayList<Pair<List<LocalDate>, Int>>()

    fun single(m: Int, d: Int, name: String, sub: Boolean) {
        val dt = LocalDate.of(year, m, d)
        map[dt] = name
        if (sub) groups.add(Pair(listOf(dt), 1))
    }
    single(1, 1, "신정", false)
    single(3, 1, "삼일절", true)
    single(5, 5, "어린이날", true)
    single(6, 6, "현충일", false)
    single(8, 15, "광복절", true)
    single(10, 3, "개천절", true)
    single(10, 9, "한글날", true)
    single(12, 25, "성탄절", true)

    // 음력 공휴일: 하루씩 음력 날짜를 확인한다
    try {
        var day = LocalDate.of(year, 1, 1)
        val end = LocalDate.of(year, 12, 31)
        while (!day.isAfter(end)) {
            val cal = Calendar.getInstance()
            cal.clear()
            cal.set(day.year, day.monthValue - 1, day.dayOfMonth, 12, 0, 0)
            val cc = android.icu.util.ChineseCalendar()
            cc.timeInMillis = cal.timeInMillis
            val lm = cc.get(android.icu.util.Calendar.MONTH) + 1
            val ld = cc.get(android.icu.util.Calendar.DAY_OF_MONTH)
            val leap = cc.get(android.icu.util.Calendar.IS_LEAP_MONTH) == 1
            if (!leap && lm == 1 && ld == 1) {
                val g = listOf(day.minusDays(1), day, day.plusDays(1))
                map[g[0]] = "설날 연휴"; map[g[1]] = "설날"; map[g[2]] = "설날 연휴"
                groups.add(Pair(g, 2))
            } else if (!leap && lm == 8 && ld == 15) {
                val g = listOf(day.minusDays(1), day, day.plusDays(1))
                map[g[0]] = "추석 연휴"; map[g[1]] = "추석"; map[g[2]] = "추석 연휴"
                groups.add(Pair(g, 2))
            } else if (!leap && lm == 4 && ld == 8) {
                map[day] = "부처님오신날"
                groups.add(Pair(listOf(day), 1))
            }
            day = day.plusDays(1)
        }
    } catch (_: Throwable) {
    }

    // 대체공휴일
    for ((dates, kind) in groups.sortedBy { it.first.first() }) {
        val need = if (kind == 2) dates.any { it.dayOfWeek == DayOfWeek.SUNDAY }
        else dates.any { it.dayOfWeek == DayOfWeek.SATURDAY || it.dayOfWeek == DayOfWeek.SUNDAY }
        if (!need) continue
        var nd = dates.last().plusDays(1)
        while (nd.dayOfWeek == DayOfWeek.SATURDAY || nd.dayOfWeek == DayOfWeek.SUNDAY || map.containsKey(nd)) {
            nd = nd.plusDays(1)
        }
        map[nd] = "대체공휴일"
    }

    val out = HashMap<String, String>()
    for ((k, v) in map) {
        if (k.year == year) out[String.format(Locale.US, "%04d-%02d-%02d", k.year, k.monthValue, k.dayOfMonth)] = v
    }
    for ((k, v) in DS_EXTRA_HOLIDAYS) if (k.startsWith("$year-")) out[k] = v
    dsHolidayCache[year] = out
    return out
}

// 그 날이 공휴일이면 이름, 아니면 null
private fun dsHolidayName(key: String): String? {
    val y = key.take(4).toIntOrNull() ?: return null
    return dsHolidays(y)[key]
}

private fun dsLabel(key: String): String {
    val (y, m, d) = dsParse(key)
    return "${m}월 ${d}일 (${DS_WEEK[dsWeekday(y, m, d)]})"
}

internal fun dsToast(context: Context, msg: String) {
    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
}

@Composable
internal fun DsButton(
    text: String,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    color: Color = DsGreen,
    small: Boolean = false,
    onClick: () -> Unit
) {
    val bh = if (small) 34.dp else 42.dp
    val fs = if (small) 11.sp else 13.sp
    if (filled) {
        Button(
            onClick = onClick,
            modifier = modifier.height(bh),
            shape = RoundedCornerShape(11.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White)
        ) {
            Text(text, fontSize = fs, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier.height(bh),
            shape = RoundedCornerShape(11.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            border = BorderStroke(1.2.dp, color)
        ) {
            Text(text, fontSize = fs, fontWeight = FontWeight.ExtraBold, color = color, maxLines = 1)
        }
    }
}

@Composable
internal fun DsSquareButton(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(DsSoftGreen)
            .border(1.dp, DsBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 18.sp, fontWeight = FontWeight.Black, color = DsGreenDark)
    }
}

@Composable
private fun DsStepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.width(44.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = DsTextSub)
        DsSquareButton("−", onMinus)
        Text(
            value,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center,
            fontSize = 16.sp,
            fontWeight = FontWeight.Black,
            color = DsTextDark
        )
        DsSquareButton("+", onPlus)
    }
}

// 누르면 아래로 목록이 펼쳐지는 선택칸
@Composable
internal fun DsDropField(
    text: String,
    options: List<String>,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    selectedLabel: String = text,
    onPick: (Int) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 40.dp else 46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(DsSoftGreen)
                .border(1.dp, DsBorder, RoundedCornerShape(10.dp))
                .clickable { open = true }
                .padding(horizontal = if (compact) 4.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(text, fontSize = if (compact) 12.sp else 15.sp, fontWeight = FontWeight.Black, color = DsTextDark, maxLines = 1)
            Spacer(modifier = Modifier.width(4.dp))
            Text("▼", fontSize = if (compact) 8.sp else 10.sp, color = DsGreenDark)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { i, label ->
                DropdownMenuItem(
                    text = {
                        Text(
                            label,
                            fontSize = 15.sp,
                            fontWeight = if (label == selectedLabel) FontWeight.Black else FontWeight.Medium,
                            color = if (label == selectedLabel) DsGreenDark else DsTextDark
                        )
                    },
                    onClick = {
                        open = false
                        onPick(i)
                    }
                )
            }
        }
    }
}

@Composable
internal fun DsDialogFrame(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(2.dp, DsGreen),
            modifier = Modifier.fillMaxWidth(0.94f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                content()
            }
        }
    }
}

// ---------------------------------------------------------------------
// 탭 본체
// ---------------------------------------------------------------------
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DisposalTabContent(soundHelper: SoundAndTtsHelper) {
    val context = LocalContext.current
    val store = remember { DsStore(context) }
    // 예전 폐기제품 등록 항목을 폐기노트로 합친다 (한 번만 실행되어도 되도록 매번 확인)
    remember { dnMigrateLegacy(context); 0 }
    var records by remember { mutableStateOf(store.load()) }

    val today = remember { Calendar.getInstance() }
    val tY = today.get(Calendar.YEAR)
    val tM = today.get(Calendar.MONTH) + 1
    val tD = today.get(Calendar.DAY_OF_MONTH)
    val todayKey = dsKey(tY, tM, tD)

    var viewY by remember { mutableIntStateOf(tY) }
    var viewM by remember { mutableIntStateOf(tM) }
    var selected by remember { mutableStateOf(todayKey) }
    var showPicker by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<DsItem?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showNotes by remember { mutableStateOf(false) }
    var notesFilter by remember { mutableStateOf<Set<Long>?>(null) }
    var notesTitle by remember { mutableStateOf("") }
    var autoEditId by remember { mutableStateOf(0L) }
    val noteIds = remember(records, showNotes) { dnNoteCalIds(context) }
    var confirmAll by remember { mutableStateOf(false) }
    var notiInterval by remember { mutableIntStateOf(BriefingNotifier.interval(context)) }
    var notiPick by remember { mutableIntStateOf(notiInterval) }
    var showNotiPicker by remember { mutableStateOf(false) }
    var confirmDay by remember { mutableStateOf(false) }
    var shareDay by remember { mutableStateOf<String?>(null) }   // 날짜를 꾹 눌러 공유할 날짜
    var briefingOn by remember { mutableStateOf(store.briefingOn()) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            try {
                val noteArr = dnExportJson(context)
                context.contentResolver.openOutputStream(uri)?.use { it.write(dsToJson(records, noteArr).toByteArray(Charsets.UTF_8)) }
                dsToast(context, "백업 ${records.size}건, 폐기노트 ${noteArr.length()}건 저장완료되었습니다.")
                try { soundHelper.speak("백업 ${records.size}건, 폐기노트 ${noteArr.length()}건 저장완료되었습니다.", interrupt = true) } catch (_: Exception) {}
            } catch (_: Exception) {
                dsToast(context, "백업 저장에 실패했습니다.")
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            val raw = try {
                context.contentResolver.openInputStream(uri)?.use { String(it.readBytes(), Charsets.UTF_8) }
            } catch (_: Exception) {
                null
            }
            val list = if (raw == null) null else dsFromJson(raw)
            if (list == null) {
                dsToast(context, "폐기달력 백업 파일이 아닙니다.")
            } else {
                val have = records.map { it.id }.toSet()
                val add = list.filter { it.id !in have }
                if (add.isNotEmpty()) {
                    records = records + add
                    store.save(records)
                }
                val noteAdd = try {
                    dnImportJson(context, JSONObject(raw ?: "{}").optJSONArray("notes"))
                } catch (_: Exception) {
                    0
                }
                dnMigrateLegacy(context)
                BriefingNotifier.scheduleNext(context)
                dsToast(context, "백업 ${add.size}건, 폐기노트 ${noteAdd}건을 불러왔습니다. (이미 있는 ${list.size - add.size}건 제외)")
                try { soundHelper.speak("백업 ${add.size}건, 폐기노트 ${noteAdd}건을 불러왔습니다.", interrupt = true) } catch (_: Exception) {}
            }
        }
    }

    fun commit(next: List<DsItem>) {
        records = next
        store.save(next)
        BriefingNotifier.scheduleNext(context)
    }

    fun speak(msg: String) {
        try {
            soundHelper.speak(msg, interrupt = true)
        } catch (_: Exception) {
        }
    }

    fun goTo(y: Int, m: Int, selectKey: String) {
        viewY = y
        viewM = m
        selected = selectKey
    }

    fun moveMonth(delta: Int) {
        var y = viewY
        var m = viewM + delta
        while (m > 12) {
            m -= 12
            y += 1
        }
        while (m < 1) {
            m += 12
            y -= 1
        }
        if (y < 2000 || y > 2100) return
        goTo(y, m, if (y == tY && m == tM) todayKey else dsKey(y, m, 1))
    }

    // 날짜별 (전체 건수, 남은 건수)
    val stat = remember(records) {
        records.groupBy { it.date }.mapValues { entry ->
            Pair(entry.value.size, entry.value.count { !it.done })
        }
    }
    val dayItems = remember(records, selected) {
        records.filter { it.date == selected }
            .sortedWith(compareBy<DsItem> { if (it.time.isEmpty()) "99:99" else it.time }.thenBy { it.id })
    }
    val todayStat = stat[todayKey]

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // 오늘 요약
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if ((todayStat?.second ?: 0) > 0) DsSoftRed else DsSoftGreen,
            border = BorderStroke(1.dp, if ((todayStat?.second ?: 0) > 0) DsRed else DsBorder),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { goTo(tY, tM, todayKey) }
        ) {
            Text(
                text = when {
                    todayStat == null -> "오늘(${dsLabel(todayKey)}) 등록된 폐기가 없습니다."
                    todayStat.second > 0 -> "오늘(${dsLabel(todayKey)}) 확인해야 할 폐기 ${todayStat.second}건 있습니다. (전체 ${todayStat.first}건)"
                    else -> "오늘(${dsLabel(todayKey)}) 폐기 ${todayStat.first}건을 모두 완료했습니다."
                },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if ((todayStat?.second ?: 0) > 0) DsRed else DsGreenDark
            )
        }

        // 월 이동
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DsSquareButton("◀") { moveMonth(-1) }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, DsBorder, RoundedCornerShape(10.dp))
                    .clickable { showPicker = true },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "${viewY}년 ${viewM}월  ▾",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                    color = DsTextDark
                )
            }
            DsSquareButton("▶") { moveMonth(1) }
            DsButton("오늘", Modifier.width(60.dp), filled = false) { goTo(tY, tM, todayKey) }
            DsSquareButton("⚙") { showSettings = true }
        }

        // 요일 줄
        Row(modifier = Modifier.fillMaxWidth()) {
            DS_WEEK.forEachIndexed { i, w ->
                Text(
                    w,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (i == 0) DsRed else if (i == 6) DsBlue else DsTextSub
                )
            }
        }

        // 달력 칸
        val first = dsWeekday(viewY, viewM, 1)
        val days = dsDaysIn(viewY, viewM)
        val rows = (first + days + 6) / 7
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (r in 0 until rows) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (c in 0 until 7) {
                        val day = r * 7 + c - first + 1
                        if (day < 1 || day > days) {
                            Spacer(modifier = Modifier.weight(1f).height(44.dp))
                        } else {
                            val key = dsKey(viewY, viewM, day)
                            val st = stat[key]
                            val isSel = key == selected
                            val isToday = key == todayKey
                            val holiday = dsHolidayName(key)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSel) DsSoftGreen else Color.White)
                                    .border(
                                        if (isToday) 2.dp else 1.dp,
                                        if (isToday) DsGreen else DsBorder,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .combinedClickable(
                                        onClick = {
                                            selected = key
                                            val (_, dm, dd) = dsParse(key)
                                            notesFilter = records.filter { r -> r.date == key }.map { r -> r.id }.toSet()
                                            notesTitle = "${dm}월 ${dd}일 폐기노트"
                                            autoEditId = 0L
                                            showNotes = true
                                        },
                                        onLongClick = {
                                            selected = key
                                            val n = records.count { r -> r.date == key && !r.done }
                                            if (n == 0) dsToast(context, "공유할 폐기가 없습니다.") else shareDay = key
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        "$day",
                                        fontSize = 13.sp,
                                        lineHeight = 15.sp,
                                        fontWeight = if (isSel || isToday) FontWeight.Black else FontWeight.SemiBold,
                                        color = if (c == 0 || holiday != null) DsRed else if (c == 6) DsBlue else DsTextDark
                                    )
                                    if (holiday != null) {
                                        Text(
                                            holiday,
                                            fontSize = 7.sp,
                                            lineHeight = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = DsRed,
                                            maxLines = 1,
                                            overflow = TextOverflow.Clip
                                        )
                                    }
                                    if (st != null) {
                                        val remain = st.second
                                        Text(
                                            if (remain > 0) "●$remain" else "✓",
                                            fontSize = 9.sp,
                                            lineHeight = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (remain > 0) DsRed else DsGreen
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 선택한 날짜 제목
        val doneCount = dayItems.count { it.done }
        Text(
            text = buildString {
                append(dsLabel(selected))
                if (selected == todayKey) append("  · 오늘")
                dsHolidayName(selected)?.let { append("  · $it") }
                append("  ·  폐기 ${dayItems.size}건")
                if (dayItems.isNotEmpty()) append(" (완료 $doneCount)")
            },
            fontSize = 13.sp,
            fontWeight = FontWeight.Black,
            color = DsGreenDark
        )

        // 공유(처리하지 않은 폐기만) + 이 날짜 목록 전체삭제
        if (dayItems.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val hasRemain = dayItems.any { !it.done }
                if (hasRemain) {
                    DsButton("💬 텍스트 전송", Modifier.weight(1f), filled = false, small = true) {
                        val list = dayItems.filter { !it.done }
                        dsShare(context, dsShareTitle(selected, selected == todayKey), dsShareText(context, selected, selected == todayKey, list), emptyList())
                    }
                    DsButton("🖼 이미지 전송", Modifier.weight(1f), filled = false, small = true) {
                        val list = dayItems.filter { !it.done }
                        val title = dsShareTitle(selected, selected == todayKey)
                        dsShare(context, title, dsShareText(context, selected, selected == todayKey, list), dsBuildImages(context, title, list))
                    }
                } else {
                    Spacer(modifier = Modifier.weight(2f))
                }
                DsButton("🗑 전체삭제", Modifier.weight(1f), filled = false, color = DsRed, small = true) {
                    confirmDay = true
                }
            }
        }

        // 선택한 날짜의 폐기 목록
        if (dayItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "이 날짜에 등록된 폐기가 없습니다.\n아래 [폐기노트]로 추가해 보세요.",
                    fontSize = 12.sp,
                    color = DsTextSub,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(dayItems, key = { it.id }) { item ->
                    DsRow(
                        item = item,
                        fromNote = item.id in noteIds,
                        onToggle = {
                            commit(records.map { x -> if (x.id == item.id) x.copy(done = !x.done) else x })
                        },
                        onEdit = {
                            notesFilter = setOf(item.id)
                            notesTitle = ""
                            autoEditId = item.id
                            showNotes = true
                        },
                        onDelete = { deleteTarget = item }
                    )
                }
            }
        }

        DsButton("📝 폐기노트 (등록·확인)", Modifier.fillMaxWidth()) {
            notesFilter = null
            notesTitle = ""
            autoEditId = 0L
            showNotes = true
        }
    }

    // 폐기노트 (사진 3장 촬영 + 소비기한 자동 인식)
    if (showNotes) {
        DnNotesScreen(
            soundHelper = soundHelper,
            filterIds = notesFilter,
            title = notesTitle,
            autoEditCalId = autoEditId,
            onClose = {
                showNotes = false
                autoEditId = 0L
                records = store.load()
            }
        )
    }

    // 년·월 고르기
    if (showPicker) {
        DsYearMonthPicker(
            year = viewY,
            month = viewM,
            onPick = { y, m ->
                showPicker = false
                goTo(y, m, if (y == tY && m == tM) todayKey else dsKey(y, m, 1))
            },
            onDismiss = { showPicker = false }
        )
    }

    // 알람설정시간 고르기: 동그란 체크 + 확인
    if (showNotiPicker) {
        DsDialogFrame(onDismiss = { showNotiPicker = false }) {
            Text("알람설정시간", fontSize = 17.sp, fontWeight = FontWeight.Black, color = DsTextDark)
            Text("선택한 간격으로 오전 8시부터 밤 10시까지 알려 줍니다.", fontSize = 11.sp, color = DsTextSub)
            val options = listOf(1 to "1시간에 한 번", 2 to "2시간에 한 번", 3 to "3시간에 한 번", 5 to "5시간에 한 번", 0 to "사용 안 함")
            for ((v, label) in options) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { notiPick = v }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .border(2.dp, DsGreen, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (notiPick == v) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(DsGreen)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = DsTextDark)
                }
            }
            DsButton("확인", Modifier.fillMaxWidth()) {
                notiInterval = notiPick
                BriefingNotifier.saveInterval(context, notiPick)
                showNotiPicker = false
                dsToast(context, if (notiPick == 0) "알림을 사용하지 않습니다." else "${notiPick}시간에 한 번 알려 드립니다.")
            }
        }
    }

    // 설정: 아침 브리핑 / 백업
    if (showSettings) {
        DsDialogFrame(onDismiss = { showSettings = false }) {
            Text("폐기달력 설정", fontSize = 17.sp, fontWeight = FontWeight.Black, color = DsTextDark)
            Text("🔊 아침 브리핑", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = DsGreenDark)
            Text(
                "앱을 실행할 때 오늘 확인해야 할 폐기·발주 알람 건수를, 없으면 오늘의 날씨를 음성으로 알려줍니다.",
                fontSize = 11.sp, color = DsTextSub
            )
            DsButton(if (briefingOn) "브리핑 켜짐 (누르면 끄기)" else "브리핑 꺼짐 (누르면 켜기)", Modifier.fillMaxWidth(), filled = briefingOn) {
                briefingOn = !briefingOn
                store.setBriefing(briefingOn)
                val msg = if (briefingOn) "브리핑 기능이 켜졌습니다." else "브리핑 기능이 꺼졌습니다."
                dsToast(context, msg)
                try { soundHelper.speak(msg, interrupt = true) } catch (_: Exception) {}
            }
            Text("🔔 오늘 할 일 알림", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = DsGreenDark)
            Text(
                "앱을 켜지 않아도 화면 위쪽 알림으로 오늘 확인할 폐기·발주 알람을 알려 줍니다. (오전 8시~밤 10시)",
                fontSize = 11.sp, color = DsTextSub
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("알람설정시간", fontSize = 13.sp, fontWeight = FontWeight.Black, color = DsTextDark)
                    Text(
                        if (notiInterval == 0) "사용 안 함" else "${notiInterval}시간에 한 번",
                        fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        color = if (notiInterval == 0) DsTextSub else DsGreenDark
                    )
                }
                DsButton("시간설정", Modifier.width(100.dp)) {
                    notiPick = notiInterval
                    showNotiPicker = true
                }
            }
            DsButton("지금 알림 시험하기", Modifier.fillMaxWidth(), filled = false) {
                BriefingNotifier.show(context, true)
            }
            Text("💾 백업", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = DsGreenDark)
            Text(
                "폐기 기록 전체(${records.size}건)를 파일로 저장하거나, 저장한 파일에서 불러옵니다. 휴대폰을 바꾸거나 앱을 지우기 전에 저장해 두세요. 불러오기는 현재 기록에 더하는 방식이라 기존 기록은 지워지지 않습니다.",
                fontSize = 11.sp, color = DsTextSub
            )
            DsButton("백업 파일로 저장", Modifier.fillMaxWidth()) {
                val nm = "경영주도우미_폐기달력.json"
                exportLauncher.launch(nm)
            }
            DsButton("백업 파일 불러오기", Modifier.fillMaxWidth(), filled = false) {
                importLauncher.launch(arrayOf("*/*"))
            }
            Text("🗑 모든 날짜 삭제", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = DsRed)
            DsButton("모든 날짜의 폐기목록 삭제", Modifier.fillMaxWidth(), filled = false, color = DsRed) {
                if (records.isEmpty()) dsToast(context, "삭제할 폐기 기록이 없습니다.") else confirmAll = true
            }
            DsButton("닫기", Modifier.fillMaxWidth(), filled = false) { showSettings = false }
        }
    }

    val sd = shareDay
    if (sd != null) {
        val list = records.filter { r -> r.date == sd && !r.done }
        val isT = sd == todayKey
        val ttl = dsShareTitle(sd, isT)
        DsDialogFrame(onDismiss = { shareDay = null }) {
            Text("폐기 목록 공유", fontSize = 17.sp, fontWeight = FontWeight.Black, color = DsTextDark)
            Text("${dsLabel(sd)}  ·  확인할 폐기 ${list.size}건", fontSize = 13.sp, color = DsTextSub)
            DsButton("💬 텍스트로 전송", Modifier.fillMaxWidth()) {
                shareDay = null
                dsShare(context, ttl, dsShareText(context, sd, isT, list), emptyList())
            }
            DsButton("🖼 바코드 이미지로 전송", Modifier.fillMaxWidth()) {
                shareDay = null
                dsShare(context, ttl, dsShareText(context, sd, isT, list), dsBuildImages(context, ttl, list))
            }
            DsButton("취소", Modifier.fillMaxWidth(), filled = false) { shareDay = null }
        }
    }

    if (confirmDay) {
        DsDialogFrame(onDismiss = { confirmDay = false }) {
            Text("이 날짜의 폐기목록을 전부 삭제할까요?", fontSize = 16.sp, fontWeight = FontWeight.Black, color = DsRed)
            Text(
                "${dsLabel(selected)} 폐기 ${dayItems.size}건이 지워지며 되돌릴 수 없습니다. (다른 날짜는 그대로 남습니다)",
                fontSize = 12.sp, color = DsTextSub
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DsButton("취소", Modifier.weight(1f), filled = false) { confirmDay = false }
                DsButton("전체 삭제", Modifier.weight(1f), color = DsRed) {
                    val n = dayItems.size
                    dnDeleteByCalIds(context, dayItems.map { it.id }.toSet())
                    commit(records.filter { it.date != selected })
                    confirmDay = false
                    dsToast(context, "폐기 ${n}건을 삭제했습니다.")
                    try { soundHelper.speak("폐기 ${n}건을 삭제했습니다.", interrupt = true) } catch (_: Exception) {}
                }
            }
        }
    }

    if (confirmAll) {
        DsDialogFrame(onDismiss = { confirmAll = false }) {
            Text("폐기목록을 전부 삭제할까요?", fontSize = 16.sp, fontWeight = FontWeight.Black, color = DsRed)
            Text(
                "모든 날짜의 폐기 기록 ${records.size}건이 지워지며 되돌릴 수 없습니다. 필요하면 먼저 백업 파일로 저장해 두세요.",
                fontSize = 12.sp, color = DsTextSub
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DsButton("취소", Modifier.weight(1f), filled = false) { confirmAll = false }
                DsButton("전체 삭제", Modifier.weight(1f), color = DsRed) {
                    val n = records.size
                    dnDeleteByCalIds(context, records.map { it.id }.toSet())
                    commit(emptyList())
                    confirmAll = false
                    showSettings = false
                    dsToast(context, "폐기 ${n}건을 모두 삭제했습니다.")
                    try { soundHelper.speak("폐기 ${n}건을 모두 삭제했습니다.", interrupt = true) } catch (_: Exception) {}
                }
            }
        }
    }

    // 목록에서 바로 삭제
    val delItem = deleteTarget
    if (delItem != null) {
        DsDialogFrame(onDismiss = { deleteTarget = null }) {
            Text("이 폐기를 삭제할까요?", fontSize = 16.sp, fontWeight = FontWeight.Black, color = DsTextDark)
            Text("${delItem.name}  ·  ${delItem.qty}개", fontSize = 13.sp, color = DsTextSub)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DsButton("취소", Modifier.weight(1f), filled = false) { deleteTarget = null }
                DsButton("삭제", Modifier.weight(1f), color = DsRed) {
                    dnDeleteByCalIds(context, setOf(delItem.id))
                    commit(records.filter { x -> x.id != delItem.id })
                    deleteTarget = null
                    dsToast(context, "삭제되었습니다.")
                }
            }
        }
    }

}

@Composable
private fun DsRow(item: DsItem, fromNote: Boolean, onToggle: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (item.done) Color(0xFFF4F4F4) else Color.White,
        border = BorderStroke(1.dp, if (item.done) Color(0xFFDDDDDD) else DsBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (item.done) DsGreen else Color.White)
                    .border(2.dp, DsGreen, CircleShape)
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center
            ) {
                if (item.done) {
                    Text("✓", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (fromNote) "📝" else "📋", fontSize = 14.sp)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        item.name,
                        modifier = Modifier.weight(1f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (item.done) Color(0xFF8A8A8A) else DsTextDark,
                        textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    buildString {
                        append(if (item.time.isEmpty()) "시간 없음" else item.time)
                        if (item.barcode.isNotEmpty()) append("  ·  ${item.barcode}")
                    },
                    fontSize = 11.sp,
                    color = DsTextSub,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                "${item.qty}개",
                fontSize = 15.sp,
                fontWeight = FontWeight.Black,
                color = if (item.done) Color(0xFF8A8A8A) else DsGreenDark
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFFDECEC))
                    .border(1.dp, DsRed, RoundedCornerShape(8.dp))
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center
            ) {
                Text("🗑", fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun DsYearMonthPicker(
    year: Int,
    month: Int,
    onPick: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var y by remember { mutableIntStateOf(year) }
    DsDialogFrame(onDismiss = onDismiss) {
        Text("년도와 월 선택", fontSize = 16.sp, fontWeight = FontWeight.Black, color = DsTextDark)
        DsStepper(
            label = "년도",
            value = "${y}년",
            onMinus = { if (y > 2000) y -= 1 },
            onPlus = { if (y < 2100) y += 1 }
        )
        for (r in 0 until 3) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (c in 0 until 4) {
                    val m = r * 4 + c + 1
                    val isCur = (y == year && m == month)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isCur) DsGreen else DsSoftGreen)
                            .border(1.dp, DsBorder, RoundedCornerShape(10.dp))
                            .clickable { onPick(y, m) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "${m}월",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            color = if (isCur) Color.White else DsGreenDark
                        )
                    }
                }
            }
        }
        DsButton("닫기", Modifier.fillMaxWidth(), filled = false) { onDismiss() }
    }
}
