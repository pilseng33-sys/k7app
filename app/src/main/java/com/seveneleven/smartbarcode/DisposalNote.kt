package com.seveneleven.smartbarcode

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.concurrent.Executors
import com.google.mlkit.vision.text.Text as MlText

// =====================================================================
//  폐기노트
//   - 사진 3장을 차례로 촬영: 1) 제품 사진  2) 바코드(자동 입력)  3) 소비기한(자동 인식)
//   - 사진은 이 휴대폰 앱 전용 저장 공간(filesDir/notes)에 저장된다
//   - 소비기한은 휴대폰 안의 구글 ML Kit 글자 인식 + 날짜 규칙으로 읽고, 사용자가 확인·수정한다
// =====================================================================

internal data class DnNote(
    val id: Long,
    val received: String,   // 입고일자 yyyy-MM-dd
    val name: String,
    val barcode: String,
    val expiry: String,     // 소비기한 yyyy-MM-dd (없으면 "")
    val qty: Int,
    val front: String,      // 정면 사진 파일 이름
    val expPhoto: String,   // 소비기한 사진 파일 이름
    val remind: Int = 0,    // 미리 알림 비트 (DsItem.remind와 같은 방식)
    val calId: Long = 0L    // 폐기달력에 자동 등록된 항목의 id (0이면 없음)
)

private fun dnPrefs(ctx: Context): SharedPreferences = ctx.getSharedPreferences("disposal_notes", Context.MODE_PRIVATE)

// 폐기달력에 자동 등록된 항목(폐기노트에서 온 것)의 id 모음
internal fun dnNoteCalIds(ctx: Context): Set<Long> = dnLoad(ctx).filter { it.calId != 0L }.map { it.calId }.toSet()

// 예전 [폐기제품 등록하기]로 만든 항목(폐기노트와 연결 안 된 것)을 사진 없는 폐기노트로 바꾼다.
// 달력 항목은 그대로 두고 노트와 연결만 한다 (날짜·알림 그대로).
internal fun dnMigrateLegacy(ctx: Context) {
    val have = dnNoteCalIds(ctx)
    val legacy = dsAllItems(ctx).filter { it.id !in have }
    if (legacy.isEmpty()) return
    val list = dnLoad(ctx).toMutableList()
    val used = list.map { it.id }.toMutableSet()
    val today = LocalDate.now().toString()
    for (item in legacy) {
        var nid = item.id
        while (nid in used) nid += 1
        used.add(nid)
        list.add(
            DnNote(
                id = nid,
                received = if (item.date < today) item.date else today,
                name = item.name,
                barcode = item.barcode,
                expiry = item.date,
                qty = item.qty,
                front = "",
                expPhoto = "",
                remind = item.remind,
                calId = item.id
            )
        )
    }
    dnSave(ctx, list)
}

// 폐기달력 항목 id에 연결된 폐기노트(와 사진)를 지운다
internal fun dnDeleteByCalIds(ctx: Context, ids: Set<Long>) {
    if (ids.isEmpty()) return
    val list = dnLoad(ctx)
    for (n in list) if (n.calId in ids) dnDeletePhotos(ctx, n.front, n.expPhoto)
    dnSave(ctx, list.filter { it.calId !in ids })
}

// ---- 백업: 폐기노트(글자 정보 + 사진)를 폐기달력 백업 파일에 함께 담는다 ----
private fun dnPhotoToBase64(ctx: Context, name: String): String {
    if (name.isEmpty()) return ""
    return try {
        val bmp = dnLoadBitmap(dnFile(ctx, name), 900) ?: return ""
        val big = maxOf(bmp.width, bmp.height)
        val b2 = if (big > 900) {
            val f = 900f / big
            Bitmap.createScaledBitmap(bmp, (bmp.width * f).toInt(), (bmp.height * f).toInt(), true)
        } else bmp
        val bos = java.io.ByteArrayOutputStream()
        b2.compress(Bitmap.CompressFormat.JPEG, 75, bos)
        android.util.Base64.encodeToString(bos.toByteArray(), android.util.Base64.NO_WRAP)
    } catch (_: Throwable) {
        ""
    }
}

internal fun dnExportJson(ctx: Context): JSONArray {
    val arr = JSONArray()
    for (n in dnLoad(ctx)) {
        val o = JSONObject()
        o.put("id", n.id)
        o.put("received", n.received)
        o.put("name", n.name)
        o.put("barcode", n.barcode)
        o.put("expiry", n.expiry)
        o.put("qty", n.qty)
        o.put("remind", n.remind)
        o.put("calId", n.calId)
        o.put("front", n.front)
        o.put("expPhoto", n.expPhoto)
        o.put("frontData", dnPhotoToBase64(ctx, n.front))
        o.put("expData", dnPhotoToBase64(ctx, n.expPhoto))
        arr.put(o)
    }
    return arr
}

// 백업의 폐기노트를 합친다 (이미 있는 id는 건너뜀). 새로 들어온 건수를 돌려준다
internal fun dnImportJson(ctx: Context, arr: JSONArray?): Int {
    if (arr == null) return 0
    val cur = dnLoad(ctx)
    val have = cur.map { it.id }.toMutableSet()
    val add = ArrayList<DnNote>()
    for (i in 0 until arr.length()) {
        try {
            val o = arr.getJSONObject(i)
            val id = o.getLong("id")
            if (id in have) continue
            fun savePhoto(fileName: String, data: String): String {
                if (fileName.isEmpty() || data.isEmpty()) return ""
                return try {
                    dnFile(ctx, fileName).writeBytes(android.util.Base64.decode(data, android.util.Base64.DEFAULT))
                    fileName
                } catch (_: Exception) {
                    ""
                }
            }
            add.add(
                DnNote(
                    id = id,
                    received = o.optString("received", ""),
                    name = o.optString("name", ""),
                    barcode = o.optString("barcode", ""),
                    expiry = o.optString("expiry", ""),
                    qty = o.optInt("qty", 1),
                    front = savePhoto(o.optString("front", ""), o.optString("frontData", "")),
                    expPhoto = savePhoto(o.optString("expPhoto", ""), o.optString("expData", "")),
                    remind = o.optInt("remind", 0),
                    calId = o.optLong("calId", 0L)
                )
            )
            have.add(id)
        } catch (_: Exception) {
        }
    }
    if (add.isNotEmpty()) dnSave(ctx, cur + add)
    return add.size
}

private fun dnLoad(ctx: Context): List<DnNote> {
    val raw = dnPrefs(ctx).getString("notes", null) ?: return emptyList()
    return try {
        val arr = JSONArray(raw)
        val out = ArrayList<DnNote>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(
                DnNote(
                    id = o.getLong("id"),
                    received = o.optString("received", ""),
                    name = o.optString("name", ""),
                    barcode = o.optString("barcode", ""),
                    expiry = o.optString("expiry", ""),
                    qty = o.optInt("qty", 1),
                    front = o.optString("front", ""),
                    expPhoto = o.optString("expPhoto", ""),
                    remind = o.optInt("remind", 0),
                    calId = o.optLong("calId", 0L)
                )
            )
        }
        out
    } catch (_: Exception) {
        emptyList()
    }
}

private fun dnSave(ctx: Context, list: List<DnNote>) {
    val arr = JSONArray()
    for (n in list) {
        val o = JSONObject()
        o.put("id", n.id)
        o.put("received", n.received)
        o.put("name", n.name)
        o.put("barcode", n.barcode)
        o.put("expiry", n.expiry)
        o.put("qty", n.qty)
        o.put("front", n.front)
        o.put("expPhoto", n.expPhoto)
        o.put("remind", n.remind)
        o.put("calId", n.calId)
        arr.put(o)
    }
    dnPrefs(ctx).edit().putString("notes", arr.toString()).apply()
}

private fun dnDir(ctx: Context): File {
    val d = File(ctx.filesDir, "notes")
    if (!d.exists()) d.mkdirs()
    return d
}

internal fun dnFile(ctx: Context, name: String): File = File(dnDir(ctx), name)

private fun dnDeletePhotos(ctx: Context, vararg names: String) {
    for (n in names) {
        if (n.isNotEmpty()) {
            try {
                dnFile(ctx, n).delete()
            } catch (_: Exception) {
            }
        }
    }
}

// ---------------------------------------------------------------------
//  사진 도우미: 작게 줄여 저장 / 화면용으로 불러오기
// ---------------------------------------------------------------------
private fun dnShrinkFile(file: File) {
    try {
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, b)
        var ss = 1
        while (maxOf(b.outWidth, b.outHeight) / ss > 3200) ss *= 2
        val o = BitmapFactory.Options().apply { inSampleSize = ss }
        var bmp = BitmapFactory.decodeFile(file.path, o) ?: return
        val deg = when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
        if (deg != 0) {
            val m = Matrix()
            m.postRotate(deg.toFloat())
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        val big = maxOf(bmp.width, bmp.height)
        if (big > 2000) {
            val f = 2000f / big
            bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * f).toInt(), (bmp.height * f).toInt(), true)
        }
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
    } catch (_: Exception) {
    }
}

internal fun dnLoadBitmap(file: File, maxEdge: Int): Bitmap? {
    return try {
        if (!file.exists()) return null
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, b)
        var ss = 1
        while (maxOf(b.outWidth, b.outHeight) / ss > maxEdge * 2) ss *= 2
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = ss })
    } catch (_: Throwable) {
        null
    }
}

// ---------------------------------------------------------------------
//  소비기한 날짜 읽기 (글자 -> 날짜)
// ---------------------------------------------------------------------
internal data class DnDate(
    val date: LocalDate,
    val sure: Boolean,        // 소비기한 같은 글자 옆에서 찾은 날짜
    val ambiguous: Boolean,   // 일/월 순서가 모호한 경우
    val calc: Boolean,        // 제조일 + 기간으로 계산한 경우
    val hasMfg: Boolean = false   // 제조일/캔입일(FILL, PRO 등) 표기가 같이 있는 경우
)

private val DN_MON = mapOf(
    "JAN" to 1, "FEB" to 2, "MAR" to 3, "APR" to 4, "MAY" to 5, "JUN" to 6,
    "JUL" to 7, "AUG" to 8, "SEP" to 9, "OCT" to 10, "NOV" to 11, "DEC" to 12
)
// 캔·병 하단 표기: BB / BBE (Best Before), 賞味期限, FILL(캔입일), PRO(제조), 製造 등도 읽는다
private val DN_KW = Regex("소비기한|유통기한|품질유지기한|賞味期限|賞味|期限|제조년월일|제조일자|제조일|생산일자|생산일|製造|BEST BEFORE|BEST BY|USE BY|EXP|BBE|(?<![A-Z])BB(?![A-Z])|MFD|MFG|PROD|(?<![A-Z])PR[O0](?![A-Z])|FILL|PKD")
private val DN_MFG_WORDS = setOf("제조년월일", "제조일자", "제조일", "생산일자", "생산일", "製造", "MFD", "MFG", "PROD", "PRO", "PR0", "FILL", "PKD")

private class DnCand(val date: LocalDate, val ambiguous: Boolean, val label: Int, val weak: Boolean)

private fun dnValid(y: Int, m: Int, d: Int): LocalDate? {
    if (m !in 1..12 || y < 2000 || y > 2100) return null
    val dim = YearMonth.of(y, m).lengthOfMonth()
    if (d !in 1..dim) return null
    return LocalDate.of(y, m, d)
}

private fun dnPlausible(d: LocalDate): Boolean {
    val today = LocalDate.now()
    return !d.isBefore(today.minusDays(400)) && !d.isAfter(today.plusYears(10))
}

private fun dnMonthEnd(y: Int, m: Int): LocalDate? {
    if (m !in 1..12 || y < 2000 || y > 2100) return null
    return LocalDate.of(y, m, YearMonth.of(y, m).lengthOfMonth())
}

// 한 줄(또는 한 조각)에서 날짜처럼 생긴 것을 모두 찾는다: (날짜, 모호함, 약함)
private fun dnDatesIn(text: String): List<Triple<LocalDate, Boolean, Boolean>> {
    var t = text.uppercase()
    t = t.replace(Regex("(?<=\\d)[O]|[O](?=\\d)"), "0")
    t = t.replace(Regex("(?<=\\d)[IL|]|[IL|](?=\\d)"), "1")
    t = t.replace("년", ".").replace("월", ".").replace("일", " ")
    // 시각(16:48 등)은 날짜가 아니므로 지운다
    t = t.replace(Regex("(?<![\\d:])\\d{1,2}:\\d{2}(?::\\d{2})?(?![\\d:])"), " ")
    val out = ArrayList<Triple<LocalDate, Boolean, Boolean>>()
    val used = ArrayList<IntRange>()

    // 2026.12.14 / 26.12.14 / 26-12-14
    for (m in Regex("(?<!\\d)(\\d{4}|\\d{2})\\s*[.\\-/:,]\\s*(\\d{1,2})(?:\\s*[.\\-:,]\\s*|\\s*/(?=\\d))(\\d{1,2})(?!\\d)").findAll(t)) {
        val a = m.groupValues[1]
        val b = m.groupValues[2].toInt()
        val c = m.groupValues[3].toInt()
        if (a.length == 4) {
            dnValid(a.toInt(), b, c)?.let { out.add(Triple(it, false, false)); used.add(m.range) }
        } else {
            val ymd = dnValid(2000 + a.toInt(), b, c)?.takeIf { dnPlausible(it) }
            val dmy = dnValid(2000 + c, b, a.toInt())?.takeIf { dnPlausible(it) }
            if (ymd != null) {
                out.add(Triple(ymd, dmy != null, false)); used.add(m.range)
            } else if (dmy != null) {
                out.add(Triple(dmy, false, false)); used.add(m.range)
            }
        }
    }
    // 14/12/2026, 12/14/2026 (연도 4자리가 뒤)
    for (m in Regex("(?<!\\d)(\\d{1,2})\\s*[/.\\-:,]\\s*(\\d{1,2})\\s*[/.\\-:,]\\s*(\\d{4})(?!\\d)").findAll(t)) {
        val a = m.groupValues[1].toInt()
        val b = m.groupValues[2].toInt()
        val y = m.groupValues[3].toInt()
        val r = when {
            a > 12 -> dnValid(y, b, a)?.let { Triple(it, false, false) }
            b > 12 -> dnValid(y, a, b)?.let { Triple(it, false, false) }
            else -> dnValid(y, b, a)?.let { Triple(it, a != b, false) }
        }
        if (r != null) { out.add(r); used.add(m.range) }
    }
    // 14 DEC 2026, 14DEC26
    for (m in Regex("(?<!\\d)(\\d{1,2})\\s*([A-Z]{3})[A-Z]*\\.?\\s*,?\\s*(\\d{4}|\\d{2})(?!\\d)").findAll(t)) {
        val mon = DN_MON[m.groupValues[2]] ?: continue
        val yr = m.groupValues[3].toInt().let { if (it < 100) 2000 + it else it }
        dnValid(yr, mon, m.groupValues[1].toInt())?.let { out.add(Triple(it, false, false)); used.add(m.range) }
    }
    // DEC 14 2026, DEC 2026 (일이 없으면 그 달 말일)
    for (m in Regex("([A-Z]{3})[A-Z]*\\.?\\s*(\\d{1,2})?\\s*,?\\s*(\\d{4})(?!\\d)").findAll(t)) {
        if (used.any { it.first <= m.range.last && m.range.first <= it.last }) continue
        val mon = DN_MON[m.groupValues[1]] ?: continue
        val yr = m.groupValues[3].toInt()
        val dayTxt = m.groupValues[2]
        if (dayTxt.isNotEmpty()) {
            dnValid(yr, mon, dayTxt.toInt())?.let { out.add(Triple(it, false, false)); used.add(m.range) }
        } else {
            dnMonthEnd(yr, mon)?.let { out.add(Triple(it, false, true)); used.add(m.range) }
        }
    }
    // 20261214 (붙여 쓴 8자리)
    for (m in Regex("(?<!\\d)(20\\d{2})(\\d{2})(\\d{2})(?!\\d)").findAll(t)) {
        if (used.any { it.first <= m.range.last && m.range.first <= it.last }) continue
        dnValid(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())?.let { out.add(Triple(it, false, true)); used.add(m.range) }
    }
    // 261214 (붙여 쓴 6자리)
    for (m in Regex("(?<!\\d)(\\d{2})(\\d{2})(\\d{2})(?!\\d)").findAll(t)) {
        if (used.any { it.first <= m.range.last && m.range.first <= it.last }) continue
        val g1 = m.groupValues[1].toInt()
        val g2 = m.groupValues[2].toInt()
        val g3 = m.groupValues[3].toInt()
        val ymd6 = dnValid(2000 + g1, g2, g3)?.takeIf { dnPlausible(it) }
        val dmy6 = dnValid(2000 + g3, g2, g1)?.takeIf { dnPlausible(it) }   // 130427 -> 2027-04-13 (일월년)
        if (ymd6 != null) {
            out.add(Triple(ymd6, dmy6 != null, true)); used.add(m.range)
        } else if (dmy6 != null) {
            out.add(Triple(dmy6, false, true)); used.add(m.range)
        }
    }
    // 점이 안 읽혀 공백만 남은 경우: 2026 07 02
    for (m in Regex("(?<!\\d)(20\\d{2})\\s+(\\d{2})\\s+(\\d{2})(?!\\d)").findAll(t)) {
        if (used.any { it.first <= m.range.last && m.range.first <= it.last }) continue
        dnValid(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())?.let { out.add(Triple(it, false, true)); used.add(m.range) }
    }
    // 2026.12 (일 없음 -> 그 달 말일)
    for (m in Regex("(?<!\\d)(20\\d{2})\\s*[.\\-/]\\s*(\\d{1,2})(?!\\d|\\s*[.\\-]\\s*\\d|\\s*/\\d)").findAll(t)) {
        if (used.any { it.first <= m.range.last && m.range.first <= it.last }) continue
        dnMonthEnd(m.groupValues[1].toInt(), m.groupValues[2].toInt())?.let { out.add(Triple(it, false, true)); used.add(m.range) }
    }
    return out
}

internal fun dnParseExpiry(raw: String): DnDate? {
    val lines = raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.isEmpty()) return null
    val cands = ArrayList<DnCand>()   // label: 0 모름, 1 소비기한, 2 제조일
    var prevLabel = 0
    for (ln in lines) {
        val up = ln.uppercase()
        val kws = DN_KW.findAll(up).toList()
        if (kws.isEmpty()) {
            var label = prevLabel
            if (up.contains("까지") || Regex("(?<![A-Z])BB(?![A-Z])").containsMatchIn(up)) label = 1
            for ((d, amb, weak) in dnDatesIn(ln)) cands.add(DnCand(d, amb, label, weak))
            // 날짜가 있었다면 이전 줄의 글자 영향은 끝
            if (dnDatesIn(ln).isNotEmpty()) prevLabel = 0
        } else {
            // 앞쪽 (글자 앞에 있는 날짜)
            val head = up.substring(0, kws[0].range.first)
            val headLabel = if (head.contains("까지")) 1 else prevLabel
            for ((d, amb, weak) in dnDatesIn(head)) cands.add(DnCand(d, amb, headLabel, weak))
            for ((i, k) in kws.withIndex()) {
                val end = if (i + 1 < kws.size) kws[i + 1].range.first else up.length
                val seg = up.substring(k.range.first, end)
                val label = if (k.value in DN_MFG_WORDS) 2 else 1
                val ds = dnDatesIn(seg)
                for ((d, amb, weak) in ds) cands.add(DnCand(d, amb, label, weak))
                prevLabel = if (ds.isEmpty()) label else 0
            }
        }
    }
    val ok = cands.filter { dnPlausible(it.date) }
    val hasMfgMark = cands.any { it.label == 2 }
    val today0 = LocalDate.now()
    val exp = ok.filter { it.label == 1 }
    if (exp.isNotEmpty()) {
        val c = exp.maxByOrNull { it.date.toEpochDay() }!!
        return DnDate(c.date, true, c.ambiguous, false, hasMfgMark)
    }
    val mfg = cands.filter { it.label == 2 }.maxByOrNull { it.date }
    // 글자 표시 없는 날짜는 오늘 이후일 때만 소비기한 후보로 본다 (지난 날짜는 제조일·캔입일일 가능성이 큼)
    val unk = ok.filter { it.label == 0 && !it.date.isBefore(today0) && (mfg == null || it.date.isAfter(mfg.date)) }
    val strong = unk.filter { !it.weak }
    val pool = if (strong.isNotEmpty()) strong else unk
    if (pool.isNotEmpty()) {
        val c = pool.maxByOrNull { it.date.toEpochDay() }!!
        return DnDate(c.date, false, c.ambiguous, false, hasMfgMark)
    }
    // 소비기한 글자(까지 포함)가 따로 떨어져 읽혔고 제조일 표시가 없으면, 글자 없는 날짜도 소비기한으로 본다 (지난 날짜 포함)
    if (mfg == null && Regex("소비기한|유통기한|賞味|期限|까지|BEST|USE BY|EXP").containsMatchIn(raw.uppercase())) {
        val loose = ok.filter { it.label == 0 }
        if (loose.isNotEmpty()) {
            val c = loose.maxByOrNull { it.date.toEpochDay() }!!
            return DnDate(c.date, true, c.ambiguous, false, false)
        }
    }
    // 제조일 + 기간 ("제조일로부터 12개월")
    if (mfg != null) {
        val all = raw.uppercase()
        val pm = Regex("(\\d{1,3})\\s*(개월|달|MONTHS?|일|DAYS?|년|YEARS?)").find(all)
        if (pm != null) {
            val n = pm.groupValues[1].toLong()
            val u = pm.groupValues[2]
            val d = when {
                u == "개월" || u == "달" || u.startsWith("MONTH") -> mfg.date.plusMonths(n)
                u == "일" || u.startsWith("DAY") -> mfg.date.plusDays(n)
                else -> mfg.date.plusYears(n)
            }
            if (dnPlausible(d)) return DnDate(d, false, false, true, true)
        }
    }
    return null
}

// ---------------------------------------------------------------------
//  카메라 (미리보기 + 사진 촬영 + 글자·바코드 인식)
// ---------------------------------------------------------------------
internal class DnCamController {
    var capture: ImageCapture? = null
}

@OptIn(ExperimentalGetImage::class)
@Composable
internal fun DnCamera(
    controller: DnCamController,
    analyzeText: Boolean,
    analyzeBarcode: Boolean,
    onText: (MlText) -> Unit,
    onBarcode: (String) -> Unit,
    modifier: Modifier = Modifier,
    fastCapture: Boolean = false
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val textFlag = rememberUpdatedState(analyzeText)
    val bcFlag = rememberUpdatedState(analyzeBarcode)
    val textCb = rememberUpdatedState(onText)
    val bcCb = rememberUpdatedState(onBarcode)
    val recognizer = remember { TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build()) }
    val scanner = remember { BarcodeScanning.getClient() }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val last = remember { LongArray(1) }
    val providerRef = remember { arrayOfNulls<ProcessCameraProvider>(1) }

    DisposableEffect(Unit) {
        onDispose {
            try {
                providerRef[0]?.unbindAll()
            } catch (_: Exception) {
            }
            controller.capture = null
            try { recognizer.close() } catch (_: Exception) {}
            try { scanner.close() } catch (_: Exception) {}
            try { executor.shutdown() } catch (_: Exception) {}
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx: Context ->
            val previewView = PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
            val future = ProcessCameraProvider.getInstance(ctx)
            future.addListener(
                Runnable {
                    try {
                        val provider = future.get()
                        val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                        val capture = ImageCapture.Builder()
                            .setCaptureMode(if (fastCapture) ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY else ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                            .build()
                        val analysis = ImageAnalysis.Builder()
                            .setResolutionSelector(
                                ResolutionSelector.Builder()
                                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                                    .setResolutionStrategy(
                                        ResolutionStrategy(
                                            android.util.Size(1600, 1200),
                                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                        )
                                    )
                                    .build()
                            )
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                        analysis.setAnalyzer(executor) { proxy: ImageProxy ->
                            val now = System.currentTimeMillis()
                            val media = proxy.image
                            if (media == null || now - last[0] < 400L || (!textFlag.value && !bcFlag.value)) {
                                proxy.close()
                                return@setAnalyzer
                            }
                            last[0] = now
                            val input = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
                            if (textFlag.value) {
                                recognizer.process(input)
                                    .addOnSuccessListener { vt: MlText -> textCb.value(vt) }
                                    .addOnCompleteListener { proxy.close() }
                            } else {
                                scanner.process(input)
                                    .addOnSuccessListener { list ->
                                        val raw = list.firstOrNull { !it.rawValue.isNullOrEmpty() }?.rawValue.orEmpty().filter { it.isDigit() }
                                        if (raw.isNotEmpty()) bcCb.value(raw)
                                    }
                                    .addOnCompleteListener { proxy.close() }
                            }
                        }
                        provider.unbindAll()
                        provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture, analysis)
                        providerRef[0] = provider
                        controller.capture = capture
                    } catch (_: Exception) {
                    }
                },
                ContextCompat.getMainExecutor(ctx)
            )
            previewView
        }
    )
}

internal fun dnTakePhoto(context: Context, controller: DnCamController, file: File, onDone: (Boolean) -> Unit) {
    val cap = controller.capture
    if (cap == null) {
        onDone(false)
        return
    }
    val opts = ImageCapture.OutputFileOptions.Builder(file).build()
    cap.takePicture(
        opts,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                Thread {
                    dnShrinkFile(file)
                    Handler(Looper.getMainLooper()).post { onDone(true) }
                }.start()
            }

            override fun onError(exception: ImageCaptureException) {
                onDone(false)
            }
        }
    )
}

// ---------------------------------------------------------------------
//  사진 3장 연속 촬영
// ---------------------------------------------------------------------
private class DnFlowState {
    var lastBc = ""
    var bcCount = 0
    var liveDate: DnDate? = null
    var liveMs = 0L
}

@Composable
private fun DnFlowDialog(
    soundHelper: SoundAndTtsHelper,
    onFinished: (DnNote, String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val noteId = remember { System.currentTimeMillis() }
    val frontName = "${noteId}_front.jpg"
    val expName = "${noteId}_exp.jpg"
    val controller = remember { DnCamController() }
    val fs = remember { DnFlowState() }
    var step by remember { mutableIntStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    var barcode by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var liveText by remember { mutableStateOf("") }
    var review by remember { mutableStateOf(false) }
    var revDate by remember { mutableStateOf<DnDate?>(null) }
    var hasCam by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> hasCam = ok }
    val prompts = listOf("첫 번째, 제품 사진을 촬영하세요.", "두 번째, 제품의 바코드를 촬영하세요.", "세 번째, 소비기한을 촬영하세요.")

    fun speak(msg: String) {
        try {
            soundHelper.speak(msg, interrupt = true)
        } catch (_: Exception) {
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCam) launcher.launch(Manifest.permission.CAMERA)
    }
    LaunchedEffect(step) {
        speak(prompts[step - 1])
        status = when (step) {
            1 -> "제품 이름이 보이게 맞추고 촬영 버튼을 누르세요."
            2 -> "바코드를 화면에 맞추면 자동으로 입력됩니다."
            else -> "소비기한이 보이게 맞추고 촬영 버튼을 누르세요."
        }
    }

    fun cleanup() {
        dnDeletePhotos(context, frontName, expName)
    }

    fun finishWith(d: DnDate?) {
        val hint = when {
            d == null -> "소비기한을 인식하지 못했습니다. 캔 제품은 하단 날짜가 캔입일(제조일)일 수 있으니 직접 확인해 입력해 주세요."
            d.ambiguous -> "자동 인식 – 일/월 순서를 확인해 주세요."
            d.calc -> "제조일 + 기간으로 계산했습니다. 확인해 주세요."
            !d.sure -> "소비기한 글자 없이 읽은 날짜입니다. 직접 확인해 주세요."
            d.hasMfg -> "자동 인식 – 캔입일·제조일 표기가 함께 있습니다. 소비기한이 맞는지 확인해 주세요."
            else -> "자동 인식 – 확인해 주세요."
        }
        val note = DnNote(
            id = noteId,
            received = LocalDate.now().toString(),
            name = name,
            barcode = barcode,
            expiry = d?.date?.toString() ?: "",
            qty = 1,
            front = if (dnFile(context, frontName).exists()) frontName else "",
            expPhoto = if (dnFile(context, expName).exists()) expName else ""
        )
        onFinished(note, hint)
    }

    fun showReview(d: DnDate?) {
        busy = false
        revDate = d
        review = true
        liveText = ""
        val today = LocalDate.now()
        when {
            d == null -> speak("소비기한을 인식하지 못했습니다. 확인 후 다시 촬영하거나 등록해 주세요.")
            d.date.isBefore(today) -> speak("소비기한 초과상품입니다. 확인 후 진열대에서 철수해주세요.")
            else -> speak("소비기한 ${d.date.monthValue}월 ${d.date.dayOfMonth}일로 인식했습니다. 확인 후 등록하세요.")
        }
    }

    fun shootExpiry() {
        if (busy) return
        busy = true
        status = "촬영 중..."
        dnTakePhoto(context, controller, dnFile(context, expName)) { ok ->
            if (!ok) {
                busy = false
                status = "촬영에 실패했습니다. 다시 눌러 주세요."
                return@dnTakePhoto
            }
            status = "소비기한을 읽는 중..."
            val live = fs.liveDate?.takeIf { System.currentTimeMillis() - fs.liveMs < 4000L }
            val bmp = dnLoadBitmap(dnFile(context, expName), 1800)
            if (bmp == null) {
                showReview(live)
                return@dnTakePhoto
            }
            val rec = TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
            fun closeRec() { try { rec.close() } catch (_: Exception) {} }
            fun readOnce(b: Bitmap, done: (DnDate?) -> Unit) {
                rec.process(InputImage.fromBitmap(b, 0))
                    .addOnSuccessListener { vt: MlText -> done(dnParseExpiry(vt.text)) }
                    .addOnFailureListener { done(null) }
            }
            // 1차: 원본. 점으로 찍힌 글자(도트)는 못 읽을 수 있어 2차로 줄여서(점이 뭉쳐져 글자처럼 보임) 한 번 더 읽는다
            readOnce(bmp) { d1 ->
                if (d1 != null && d1.sure) {
                    closeRec()
                    showReview(d1)
                } else {
                    val small = try {
                        Bitmap.createScaledBitmap(bmp, maxOf(1, bmp.width * 45 / 100), maxOf(1, bmp.height * 45 / 100), true)
                    } catch (_: Exception) {
                        null
                    }
                    if (small == null) {
                        closeRec()
                        showReview(d1 ?: live)
                    } else {
                        readOnce(small) { d2 ->
                            closeRec()
                            val all = listOfNotNull(d1, d2, live)
                            showReview(all.firstOrNull { it.sure } ?: all.firstOrNull())
                        }
                    }
                }
            }
        }
    }

    Dialog(
        onDismissRequest = {
            cleanup()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(2.dp, DsGreen),
            modifier = Modifier.fillMaxWidth(0.95f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("폐기노트 촬영 ($step/3)", fontSize = 17.sp, fontWeight = FontWeight.Black, color = DsTextDark)
                Text(
                    when (step) {
                        1 -> "① 제품 사진"
                        2 -> "② 제품 바코드 (자동 입력)"
                        else -> "③ 소비기한 사진 (자동 인식)"
                    },
                    fontSize = 14.sp, fontWeight = FontWeight.Bold, color = DsGreenDark
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(DsTextDark)
                        .border(3.dp, DsGreen, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (hasCam) {
                        DnCamera(
                            controller = controller,
                            analyzeText = step == 3 && !busy && !review,
                            analyzeBarcode = step == 2,
                            onText = { vt ->
                                val d = dnParseExpiry(vt.text)
                                if (d != null) {
                                    fs.liveDate = d
                                    fs.liveMs = System.currentTimeMillis()
                                    liveText = "인식된 소비기한: ${d.date}" + (if (d.ambiguous) " (일/월 확인)" else "")
                                } else if (System.currentTimeMillis() - fs.liveMs > 2500L) {
                                    liveText = ""
                                }
                            },
                            onBarcode = { code ->
                                if (step == 2 && !busy) {
                                    val ok = (code.length == 13 && isValidEan13(code)) ||
                                        (code.length == 12 && isValidUpcA(code)) ||
                                        code.length == 8
                                    if (ok) {
                                        if (code == fs.lastBc) fs.bcCount += 1 else {
                                            fs.lastBc = code
                                            fs.bcCount = 1
                                        }
                                        if (fs.bcCount >= 2) {
                                            barcode = code
                                            name = pcLookupName(context, code)
                                            try { PleasantTonePlayer.playScanChime() } catch (_: Exception) {}
                                            fs.bcCount = 0
                                            step = 3
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text("카메라 권한이 필요합니다.", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    if (step == 3 && !review) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xCC000000))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text("소비기한 인식불가시 수기로 작성해주세요.", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                        }
                    }
                    if (step == 3 && !review && liveText.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xCC000000))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(liveText, color = Color(0xFF4ADE80), fontSize = 13.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
                if (step == 2 && barcode.isEmpty()) {
                    Text("바코드를 인식하지 못하면 건너뛰고 나중에 직접 입력할 수 있습니다.", fontSize = 11.sp, color = DsTextSub)
                }
                Text(status, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = DsGreenDark)
                if (step == 3) DnCanNotice(true)
                if (step == 1) {
                    DsButton(if (busy) "촬영 중..." else "📸 촬영", Modifier.fillMaxWidth()) {
                        if (!busy) {
                            busy = true
                            dnTakePhoto(context, controller, dnFile(context, frontName)) { ok ->
                                busy = false
                                if (ok) step = 2 else status = "촬영에 실패했습니다. 다시 눌러 주세요."
                            }
                        }
                    }
                    DsButton("건너뛰기 (사진 없이)", Modifier.fillMaxWidth(), filled = false) { step = 2 }
                } else if (step == 2) {
                    DsButton("건너뛰기 (바코드 직접 입력)", Modifier.fillMaxWidth(), filled = false) { step = 3 }
                } else if (!review) {
                    DsButton(if (busy) "처리 중..." else "📸 촬영", Modifier.fillMaxWidth()) { shootExpiry() }
                    DsButton("건너뛰기 (소비기한 직접 입력)", Modifier.fillMaxWidth(), filled = false) { if (!busy) finishWith(null) }
                } else {
                    val rd = revDate
                    val expired = rd != null && rd.date.isBefore(LocalDate.now())
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (expired || rd == null) DsSoftRed else DsSoftGreen)
                            .border(2.dp, if (expired || rd == null) DsRed else DsGreen, RoundedCornerShape(10.dp))
                            .padding(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (rd == null) {
                                Text("소비기한을 인식하지 못했습니다", fontSize = 15.sp, fontWeight = FontWeight.Black, color = DsRed)
                                Text("다시 촬영하거나, 그대로 등록한 뒤 직접 입력하세요.", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = DsTextDark)
                            } else {
                                Text(
                                    "인식된 소비기한: ${rd.date}" + (if (rd.ambiguous) " (일/월 순서 확인)" else ""),
                                    fontSize = 16.sp, fontWeight = FontWeight.Black, color = DsTextDark
                                )
                                if (expired) {
                                    Text("⛔ 소비기한 초과상품입니다. 확인 후 진열대에서 철수해주세요.", fontSize = 13.sp, fontWeight = FontWeight.Black, color = DsRed)
                                } else {
                                    Text("오늘부터 D-${ChronoUnit.DAYS.between(LocalDate.now(), rd.date)}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = DsGreenDark)
                                }
                                if (!rd.sure) Text("소비기한 글자 없이 읽은 날짜입니다. 맞는지 확인하세요.", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DsRed)
                            }
                            Text("잘못 인식됐을 수 있으니 실물과 비교해 확인하세요.", fontSize = 11.sp, color = DsTextSub)
                        }
                    }
                    DsButton("✅ 등록하기", Modifier.fillMaxWidth()) { finishWith(revDate) }
                    DsButton("🔄 다시 촬영", Modifier.fillMaxWidth(), filled = false) {
                        review = false
                        revDate = null
                        fs.liveDate = null
                        liveText = ""
                        status = "소비기한이 보이게 맞추고 촬영 버튼을 누르세요."
                        speak(prompts[2])
                    }
                }
                DsButton("취소", Modifier.fillMaxWidth(), filled = false) {
                    cleanup()
                    onDismiss()
                }
            }
        }
    }
}

@Composable
private fun DnCanNotice(withTip: Boolean, short: Boolean = false) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFFFFF4E0))
            .border(1.dp, Color(0xFFF58025), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            (if (short) "⚠ 캔 하단 날짜는 캔입일(제조일)일 수 있습니다. 주류는 소비기한을 직접 확인해 입력하세요."
            else "⚠ 캔 제품 하단의 날짜는 캔입일(제조일) 기준인 경우가 있습니다. 주류(맥주·소주·와인 등)는 소비기한을 직접 확인한 뒤 입력하세요.") +
                (if (withTip) "\n날짜 글자가 가로로 보이게 맞추면 더 잘 읽힙니다." else ""),
            fontSize = if (short) 10.sp else 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF9A4A00)
        )
    }
}

// ---------------------------------------------------------------------
//  노트 보기·수정 (왼쪽: 사진 두 칸 / 오른쪽: 노트)
// ---------------------------------------------------------------------
@Composable
private fun DnPhotoBox(context: Context, fileName: String, label: String, h: Int = 118, onClick: () -> Unit) {
    val bmp = remember(fileName) { if (fileName.isEmpty()) null else dnLoadBitmap(dnFile(context, fileName), 400) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(h.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(DsSoftGreen)
            .border(1.dp, DsBorder, RoundedCornerShape(10.dp))
            .clickable(enabled = bmp != null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text("사진 없음", fontSize = 11.sp, color = DsTextSub)
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(4.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xAA000000))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

// 높이를 작게 줄인 입력칸
@Composable
internal fun DnField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    numeric: Boolean = false,
    placeholder: String = ""
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White)
            .border(1.dp, DsBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty() && placeholder.isNotEmpty()) {
            Text(placeholder, fontSize = 13.sp, color = DsTextSub)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = maxLines == 1,
            maxLines = maxLines,
            textStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = DsTextDark),
            keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun DnDateRow(date: LocalDate, onChange: (LocalDate) -> Unit) {
    val thisYear = LocalDate.now().year
    val yearList = ((minOf(thisYear - 1, date.year))..(maxOf(thisYear + 6, date.year))).toList()
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        DsDropField(
            text = "${date.year}",
            options = yearList.map { "${it}년" },
            modifier = Modifier.weight(1.35f),
            compact = true,
            selectedLabel = "${date.year}년"
        ) { i ->
            val y = yearList[i]
            onChange(LocalDate.of(y, date.monthValue, minOf(date.dayOfMonth, YearMonth.of(y, date.monthValue).lengthOfMonth())))
        }
        DsDropField(
            text = "${date.monthValue}월",
            options = (1..12).map { "${it}월" },
            modifier = Modifier.weight(1f),
            compact = true
        ) { i ->
            val m = i + 1
            onChange(LocalDate.of(date.year, m, minOf(date.dayOfMonth, YearMonth.of(date.year, m).lengthOfMonth())))
        }
        DsDropField(
            text = "${date.dayOfMonth}일",
            options = (1..date.lengthOfMonth()).map { "${it}일" },
            modifier = Modifier.weight(1f),
            compact = true
        ) { i -> onChange(date.withDayOfMonth(i + 1)) }
    }
}

private fun dnParseDate(s: String, fallback: LocalDate): LocalDate =
    try {
        LocalDate.parse(s)
    } catch (_: Exception) {
        fallback
    }

@Composable
private fun DnEditDialog(
    soundHelper: SoundAndTtsHelper,
    initial: DnNote,
    isNew: Boolean,
    hint: String,
    onSave: (DnNote) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var received by remember { mutableStateOf(dnParseDate(initial.received, LocalDate.now())) }
    var expiry by remember { mutableStateOf(dnParseDate(initial.expiry, LocalDate.now())) }
    var name by remember { mutableStateOf(initial.name) }
    var barcode by remember { mutableStateOf(initial.barcode) }
    var qtyText by remember { mutableStateOf(initial.qty.toString()) }
    var remind by remember { mutableIntStateOf(initial.remind) }
    var viewing by remember { mutableStateOf("") }
    var scanMode by remember { mutableIntStateOf(-1) }
    var confirmDelete by remember { mutableStateOf(false) }

    fun build(): DnNote? {
        if (name.trim().isEmpty()) {
            dsToast(context, "제품명을 입력해주세요.")
            return null
        }
        return initial.copy(
            received = received.toString(),
            name = name.trim(),
            barcode = barcode.filter { it.isDigit() },
            expiry = expiry.toString(),
            qty = (qtyText.toIntOrNull() ?: 1).coerceIn(1, 9999),
            remind = remind
        )
    }

    // 스크롤 없이 한 화면에 모두 보이도록 간격과 크기를 줄인 전체 구성
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            border = BorderStroke(2.dp, DsGreen),
            modifier = Modifier.fillMaxWidth(0.97f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isNew) "폐기노트 저장" else "폐기노트", modifier = Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Black, color = DsTextDark)
                    Text(dnCreatedText(initial.id), fontSize = 10.sp, color = DsTextSub)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(0.38f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        DnPhotoBox(context, initial.front, "제품", 86) { viewing = initial.front }
                        DnPhotoBox(context, initial.expPhoto, "소비기한", 86) { viewing = initial.expPhoto }
                        DsButton("🔍 제품정보수정", Modifier.fillMaxWidth(), filled = false, small = true) {
                            scanMode = if (barcode.filter { it.isDigit() }.length >= 8) 1 else 0
                            try { soundHelper.speak("상품조회화면을 비춰주세요.", interrupt = true) } catch (_: Exception) {}
                        }
                    }
                    Column(modifier = Modifier.weight(0.62f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("입고일자", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = DsTextSub)
                        DnDateRow(received) { received = it }
                        Text("제품명", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = DsTextSub)
                        DnField(name, { name = it }, Modifier.fillMaxWidth().height(46.dp), maxLines = 2)
                        Text("소비기한", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = DsRed)
                        DnDateRow(expiry) { expiry = it }
                        Text("수량", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = DsTextSub)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            DsSquareButton("−") { qtyText = ((qtyText.toIntOrNull() ?: 1) - 1).coerceAtLeast(1).toString() }
                            DnField(
                                qtyText, { qtyText = it.filter { c -> c.isDigit() }.take(4) },
                                Modifier.weight(1f).height(38.dp), numeric = true
                            )
                            DsSquareButton("+") { qtyText = ((qtyText.toIntOrNull() ?: 1) + 1).coerceAtMost(9999).toString() }
                        }
                    }
                }
                // 남은 소비기한 확인란 (오늘 기준으로 자동 계산)
                run {
                    val today = LocalDate.now()
                    val left = ChronoUnit.DAYS.between(today, expiry)
                    val total = ChronoUnit.DAYS.between(received, expiry).coerceAtLeast(1L)
                    val frac = (left.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    val col = when {
                        left <= 3L -> DsRed
                        left <= 7L -> Color(0xFFE67E00)
                        else -> DsGreenDark
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(DsSoftGreen)
                            .border(1.dp, DsBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("⏳ ", fontSize = 13.sp)
                            Text(
                                when {
                                    left < 0L -> "소비기한이 ${-left}일 지났습니다"
                                    left == 0L -> "오늘까지입니다 (D-DAY)"
                                    else -> "${left}일 남음 (D-$left)"
                                },
                                modifier = Modifier.weight(1f),
                                fontSize = 15.sp, fontWeight = FontWeight.Black, color = col
                            )
                            Text("총 ${total}일", fontSize = 10.sp, color = DsTextSub)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color(0xFFD7E8DD))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(frac)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(col)
                            )
                        }
                    }
                }
                DnCanNotice(false, true)
                if (hint.isNotEmpty()) {
                    Text(hint, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (hint.startsWith("소비기한을 인식하지") || hint.startsWith("소비기한 글자 없이")) DsRed else DsGreenDark)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DnField(
                        barcode, { barcode = it.filter { c -> c.isDigit() }.take(20) },
                        Modifier.weight(1f).height(40.dp), numeric = true, placeholder = "바코드 숫자 (선택)"
                    )
                    DsButton("📷 스캔", Modifier.width(84.dp), filled = false, small = true) { scanMode = 0 }
                }
                Text("🔔 폐기 미리 알림 (선택) · 저장하면 폐기달력에 자동 등록됩니다", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = DsTextSub)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DS_REMIND_LABELS.forEachIndexed { i, lb ->
                        val on = (remind shr i) and 1 == 1
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (on) DsGreen else DsSoftGreen)
                                .border(1.dp, DsBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    remind = if (on) 0 else (1 shl i)
                                    if (!on) {
                                        try { soundHelper.speak(dsRemindSpeech(i), interrupt = true) } catch (_: Exception) {}
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(lb, fontSize = 12.sp, fontWeight = FontWeight.Black, color = if (on) Color.White else DsGreenDark)
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DsButton("취소", Modifier.weight(1f), filled = false) { onDismiss() }
                    DsButton("저장", Modifier.weight(1f)) {
                        val n = build()
                        if (n != null) onSave(n)
                    }
                }
                if (onDelete != null) {
                    DsButton("이 노트 삭제", Modifier.fillMaxWidth(), filled = false, color = DsRed, small = true) { confirmDelete = true }
                }
            }
        }
    }

    if (viewing.isNotEmpty()) {
        val big = remember(viewing) { dnLoadBitmap(dnFile(context, viewing), 1600) }
        Dialog(onDismissRequest = { viewing = "" }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(color = Color.Black, modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxSize().clickable { viewing = "" }, contentAlignment = Alignment.Center) {
                    if (big != null) {
                        Image(bitmap = big.asImageBitmap(), contentDescription = "사진", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    }
                    Text(
                        "화면을 누르면 닫힙니다",
                        modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                        color = Color.White, fontSize = 12.sp
                    )
                }
            }
        }
    }

    if (scanMode >= 0) {
        PcQuickScanDialog(
            mode = scanMode,
            expectedCode = if (scanMode == 1) barcode.filter { it.isDigit() } else "",
            soundHelper = soundHelper,
            onResult = { code, nm, vol ->
                val full = (nm + vol).trim()
                val matched = scanMode == 1
                if (code.isNotEmpty()) barcode = code
                if (full.isNotEmpty()) name = full
                scanMode = -1
                dsToast(context, if (full.isNotEmpty()) (if (matched) "제품명이 수정되었습니다: " else "입력되었습니다: ") + full else "바코드만 입력되었습니다. 제품명을 입력해주세요.")
                if (full.isNotEmpty() && matched) {
                    try {
                        if (matched) {
                            soundHelper.speak("바코드가 일치합니다.", interrupt = true)
                            soundHelper.speak("수정되었습니다.", interrupt = false)
                        }
                    } catch (_: Exception) {}
                }
            },
            onDismiss = { scanMode = -1 }
        )
    }

    if (confirmDelete && onDelete != null) {
        DsDialogFrame(onDismiss = { confirmDelete = false }) {
            Text("이 폐기노트를 삭제할까요?", fontSize = 16.sp, fontWeight = FontWeight.Black, color = DsRed)
            Text("사진과 폐기달력에 자동 등록된 항목도 함께 지워지며 되돌릴 수 없습니다.", fontSize = 12.sp, color = DsTextSub)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DsButton("취소", Modifier.weight(1f), filled = false) { confirmDelete = false }
                DsButton("삭제", Modifier.weight(1f), color = DsRed) {
                    confirmDelete = false
                    onDelete()
                }
            }
        }
    }
}

// 소비기한 기준으로 폐기달력에 등록: 미리 알림을 고르면 그만큼 앞선 날짜에 등록한다
private fun dnRegisterDisposal(context: Context, n: DnNote): DnNote {
    val exp = dnParseDate(n.expiry, LocalDate.now())
    var days = 0
    for (i in 0 until 4) if ((n.remind shr i) and 1 == 1) days = DS_REMIND_DAYS[i]
    val date = exp.minusDays(days.toLong())
    val nm = if (days > 0) "${n.name} (소비기한 ${exp.monthValue}/${exp.dayOfMonth})" else n.name
    val id = if (n.calId != 0L) n.calId else System.currentTimeMillis()
    val old = dsAllItems(context).firstOrNull { it.id == id }
    dsUpsertItem(context, DsItem(id, date.toString(), old?.time ?: "", nm, n.barcode, n.qty, old?.done ?: false, 0))
    dsToast(context, "폐기달력 ${date.monthValue}월 ${date.dayOfMonth}일에 등록했습니다.")
    return n.copy(calId = id)
}

// ---------------------------------------------------------------------
//  공유: 텍스트 / PDF 전송 / PDF 저장
// ---------------------------------------------------------------------
// 작성일자: 노트를 만든 순간(id)에서 계산하므로 수정할 수 없다
private fun dnCreatedText(id: Long): String {
    if (id < 1_000_000_000_000L) return "작성일자 -"
    val d = java.time.Instant.ofEpochMilli(id).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    return "작성일자 ${d.year}. ${d.monthValue}. ${d.dayOfMonth}."
}

private fun dnLeftText(n: DnNote): String {
    val exp = try { LocalDate.parse(n.expiry) } catch (_: Exception) { return "소비기한 -" }
    val dd = ChronoUnit.DAYS.between(LocalDate.now(), exp)
    val w = DS_WEEK[dsWeekday(exp.year, exp.monthValue, exp.dayOfMonth)]
    val left = when {
        dd < 0L -> "${-dd}일 지남"
        dd == 0L -> "오늘까지"
        else -> "D-$dd"
    }
    return "소비기한 ${n.expiry}($w) · $left"
}

private fun dnShareText(list: List<DnNote>, title: String): String {
    val sb = StringBuilder()
    sb.append(title).append("\n")
    list.forEachIndexed { i, n ->
        sb.append("\n${i + 1}. ${n.name}\n")
        sb.append("    ${dnLeftText(n)} · 수량 ${n.qty}개\n")
        sb.append("    입고일자 ${n.received}\n")
        if (n.barcode.isNotEmpty()) sb.append("    바코드 ${n.barcode}\n")
    }
    sb.append("\n총 ${list.size}건")
    return sb.toString()
}

// 폐기노트 목록을 PDF 파일로 만든다 (사진은 넣지 않고, 제품명·소비기한·수량·바코드 그림을 넣는다)
private fun dnBuildPdf(context: Context, list: List<DnNote>, title: String, file: File): Boolean {
    val doc = PdfDocument()
    try {
        val pw = 595
        val ph = 842
        val mg = 36f
        val titleP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF14662B.toInt(); textSize = 18f; typeface = Typeface.DEFAULT_BOLD }
        val nameP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF102218.toInt(); textSize = 14f; typeface = Typeface.DEFAULT_BOLD }
        val subP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF476252.toInt(); textSize = 11f }
        val redP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD32F2F.toInt(); textSize = 11f; typeface = Typeface.DEFAULT_BOLD }
        val linP = Paint().apply { color = 0xFFCDE3D6.toInt(); strokeWidth = 1f }
        var pageNo = 0
        var started = false
        lateinit var page: PdfDocument.Page
        lateinit var cv: Canvas
        var y = 0f
        fun newPage() {
            if (started) doc.finishPage(page)
            pageNo += 1
            page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, pageNo).create())
            started = true
            cv = page.canvas
            cv.drawColor(0xFFFFFFFF.toInt())
            cv.drawText(if (pageNo == 1) title else "$title (계속)", mg, mg + 14f, titleP)
            cv.drawLine(mg, mg + 24f, pw - mg, mg + 24f, linP)
            y = mg + 40f
        }
        newPage()
        list.forEachIndexed { i, n ->
            val bc: Bitmap? = if (n.barcode.isNotEmpty()) {
                try { pcBarcodeBitmap(context, n.barcode) } catch (_: Exception) { null }
            } else null
            val bw = 190f
            val bh = if (bc != null) minOf(54f, bc.height * bw / bc.width.coerceAtLeast(1)) else 0f
            val need = 20f + 16f + 16f + (if (bc != null) bh + 8f else 0f) + 12f
            if (y + need > ph - mg) newPage()
            var nm = "${i + 1}. ${n.name}"
            while (nm.length > 2 && nameP.measureText(nm) > pw - 2 * mg) nm = nm.dropLast(1)
            cv.drawText(nm, mg, y + 14f, nameP)
            y += 20f
            val exp = try { LocalDate.parse(n.expiry) } catch (_: Exception) { null }
            val urgent = exp != null && ChronoUnit.DAYS.between(LocalDate.now(), exp) <= 3L
            cv.drawText("${dnLeftText(n)}   수량 ${n.qty}개", mg + 14f, y + 11f, if (urgent) redP else subP)
            y += 16f
            cv.drawText("입고일자 ${n.received}" + (if (n.barcode.isNotEmpty()) "   바코드 ${n.barcode}" else ""), mg + 14f, y + 11f, subP)
            y += 16f
            if (bc != null) {
                cv.drawBitmap(bc, null, RectF(mg + 14f, y + 2f, mg + 14f + bw, y + 2f + bh), null)
                bc.recycle()
                y += bh + 8f
            }
            cv.drawLine(mg, y + 4f, pw - mg, y + 4f, linP)
            y += 12f
        }
        if (started) doc.finishPage(page)
        FileOutputStream(file).use { doc.writeTo(it) }
        return true
    } catch (_: Exception) {
        return false
    } finally {
        try { doc.close() } catch (_: Exception) {}
    }
}

private fun dnSendText(context: Context, title: String, text: String) {
    try {
        val send = Intent(Intent.ACTION_SEND)
        send.type = "text/plain"
        send.putExtra(Intent.EXTRA_TEXT, text)
        val chooser = Intent.createChooser(send, "폐기노트 공유")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    } catch (_: Exception) {
        dsToast(context, "공유에 실패했습니다.")
    }
}

private fun dnSendPdf(context: Context, list: List<DnNote>, title: String) {
    try {
        val dir = File(context.cacheDir, "shared")
        dir.mkdirs()
        dir.listFiles()?.forEach { it.delete() }
        val f = File(dir, "폐기노트_${LocalDate.now()}.pdf")
        if (!dnBuildPdf(context, list, title, f)) {
            dsToast(context, "PDF를 만들지 못했습니다.")
            return
        }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", f)
        val send = Intent(Intent.ACTION_SEND)
        send.type = "application/pdf"
        send.putExtra(Intent.EXTRA_STREAM, uri)
        send.putExtra(Intent.EXTRA_SUBJECT, title)
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val chooser = Intent.createChooser(send, "폐기노트 PDF 공유")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    } catch (_: Exception) {
        dsToast(context, "공유에 실패했습니다.")
    }
}

// ---------------------------------------------------------------------
//  폐기노트 목록
// ---------------------------------------------------------------------
@Composable
internal fun DnNotesScreen(
    soundHelper: SoundAndTtsHelper,
    filterIds: Set<Long>? = null,
    title: String = "",
    autoEditCalId: Long = 0L,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var notes by remember { mutableStateOf(dnLoad(context)) }
    var lastAddedId by remember { mutableStateOf(0L) }
    var doneIds by remember { mutableStateOf(dsAllItems(context).filter { it.done }.map { it.id }.toSet()) }
    var showQuick by remember { mutableStateOf(false) }
    var quickContinuous by remember { mutableStateOf(false) }
    var askMore by remember { mutableStateOf(false) }
    var showShare by remember { mutableStateOf(false) }
    var pdfList by remember { mutableStateOf<List<DnNote>>(emptyList()) }
    var pdfTitle by remember { mutableStateOf("") }
    val pdfSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri: android.net.Uri? ->
        if (uri != null) {
            try {
                val tmp = File(context.cacheDir, "dn_tmp.pdf")
                if (dnBuildPdf(context, pdfList, pdfTitle, tmp)) {
                    context.contentResolver.openOutputStream(uri)?.use { out -> out.write(tmp.readBytes()) }
                    tmp.delete()
                    dsToast(context, "PDF로 저장했습니다.")
                    try { soundHelper.speak("PDF로 저장했습니다.", interrupt = true) } catch (_: Exception) {}
                } else {
                    dsToast(context, "PDF를 만들지 못했습니다.")
                }
            } catch (_: Exception) {
                dsToast(context, "PDF 저장에 실패했습니다.")
            }
        }
    }
    // 같은 상품(바코드, 없으면 제품명)이 여러 번 등록되면 등록한 순서대로 순번을 매긴다
    val seqInfo = remember(notes) {
        val m = HashMap<Long, Pair<Int, Int>>()
        val groups = notes.groupBy { if (it.barcode.isNotEmpty()) "b" + it.barcode else "n" + it.name.trim() }
        for ((_, g) in groups) {
            if (g.size < 2) continue
            g.sortedBy { it.id }.forEachIndexed { i, x -> m[x.id] = Pair(i + 1, g.size) }
        }
        m
    }
    val shownNotes = if (filterIds == null) notes else notes.filter { it.calId in filterIds || it.id == lastAddedId }
    var showFlow by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf<DnNote?>(null) }
    var draftHint by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<DnNote?>(if (autoEditCalId != 0L) notes.firstOrNull { it.calId == autoEditCalId } else null) }
    var delTarget by remember { mutableStateOf<DnNote?>(null) }
    var confirmAll by remember { mutableStateOf(false) }

    fun saveAll(list: List<DnNote>) {
        notes = list
        dnSave(context, list)
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = Color(0xFFF4FAF6), modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (title.isEmpty()) "📝 폐기노트" else "📝 $title", modifier = Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Black, color = DsTextDark)
                    DsButton("닫기", Modifier.width(80.dp), filled = false, small = true) { onClose() }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DsButton("＋ 새 폐기노트 (사진 3장 촬영)", Modifier.weight(1f)) { showFlow = true }
                    if (shownNotes.isNotEmpty()) {
                        DsButton("🗑 전체삭제", Modifier.width(96.dp), filled = false, color = DsRed) { confirmAll = true }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DsButton("📷 스캔으로 등록 (사진 없이)", Modifier.weight(1f), filled = false, small = true) {
                        quickContinuous = false
                        showQuick = true
                    }
                    DsButton("✍ 직접 입력", Modifier.weight(0.6f), filled = false, small = true) {
                        val today = LocalDate.now().toString()
                        draft = DnNote(System.currentTimeMillis(), today, "", "", today, 1, "", "")
                        draftHint = ""
                    }
                    if (shownNotes.isNotEmpty()) {
                        DsButton("📤 공유", Modifier.weight(0.6f), small = true) { showShare = true }
                    }
                }
                if (shownNotes.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            "폐기노트가 없습니다.\n위 버튼으로 제품 사진, 바코드, 소비기한을 차례로 촬영하거나,\n사진 없이 스캔·직접 입력으로 등록할 수 있습니다.",
                            fontSize = 13.sp, color = DsTextSub, textAlign = TextAlign.Center
                        )
                    }
                } else {
                    val sorted = shownNotes.sortedWith(compareBy({ it.expiry.ifEmpty { "9999-99-99" } }, { it.id }))
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(sorted, key = { it.id }) { n ->
                            val exp = try { LocalDate.parse(n.expiry) } catch (_: Exception) { null }
                            val dd = if (exp == null) null else ChronoUnit.DAYS.between(LocalDate.now(), exp)
                            val sq = seqInfo[n.id]
                            // 세븐일레븐 3색: 주황 → 초록 → 빨강 순서로 돌려 쓴다
                            val sevenMain = listOf(Color(0xFFF58025), Color(0xFF00704A), Color(0xFFEE2C3C))
                            val sevenSoft = listOf(Color(0xFFFFF1E4), Color(0xFFE6F4EC), Color(0xFFFDE8EA))
                            val ci = if (sq == null) -1 else (sq.first - 1) % 3
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (ci >= 0) sevenSoft[ci] else Color.White,
                                border = if (ci >= 0) BorderStroke(2.5.dp, sevenMain[ci]) else BorderStroke(1.dp, DsBorder),
                                modifier = Modifier.fillMaxWidth().clickable { editing = n }
                            ) {
                              Column {
                                if (sq != null) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(sevenMain[ci])
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            "${sq.first}번째 입고  ·  같은 상품 총 ${sq.second}건 중",
                                            color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black
                                        )
                                    }
                                }
                                Row(modifier = Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Column(modifier = Modifier.width(84.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        DnThumb(context, n.front)
                                        DnThumb(context, n.expPhoto)
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text((if (sq != null) "${sq.first}번  " else "") + n.name, fontSize = 15.sp, fontWeight = FontWeight.Black, color = if (ci >= 0) sevenMain[ci] else DsTextDark, maxLines = 2)
                                        Text("입고일자  ${n.received}", fontSize = 12.sp, color = DsTextSub)
                                        Text(
                                            "소비기한  ${n.expiry.ifEmpty { "-" }}" + (if (exp != null) " (${DS_WEEK[dsWeekday(exp.year, exp.monthValue, exp.dayOfMonth)]})" else ""),
                                            fontSize = 13.sp, fontWeight = FontWeight.Bold, color = DsRed
                                        )
                                        Text("수량  ${n.qty}개", fontSize = 12.sp, color = DsTextDark)
                                        if (dd != null) {
                                            Text(
                                                when {
                                                    dd < 0L -> "소비기한이 ${-dd}일 지났습니다"
                                                    dd == 0L -> "오늘까지입니다"
                                                    else -> "${dd}일 남음"
                                                },
                                                fontSize = 12.sp, fontWeight = FontWeight.Black,
                                                color = if (dd <= 3L) DsRed else DsGreenDark
                                            )
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        val isDone = n.calId != 0L && n.calId in doneIds
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(if (isDone) DsGreen else Color.White)
                                                .border(2.dp, DsGreen, CircleShape)
                                                .clickable(enabled = n.calId != 0L) {
                                                    dsSetDone(context, n.calId, !isDone)
                                                    doneIds = if (isDone) doneIds - n.calId else doneIds + n.calId
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isDone) Text("✓", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Black)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(DsSoftRed)
                                                .clickable { delTarget = n },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("🗑", fontSize = 16.sp)
                                        }
                                    }
                                }
                                Text(
                                    dnCreatedText(n.id),
                                    modifier = Modifier.fillMaxWidth().padding(end = 10.dp, bottom = 6.dp),
                                    textAlign = TextAlign.End,
                                    fontSize = 10.sp, color = DsTextSub
                                )
                              }
                            }
                        }
                    }
                }
            }
        }
    }

    // 폐기노트 한 건 삭제 확인
    val dt = delTarget
    if (dt != null) {
        DsDialogFrame(onDismiss = { delTarget = null }) {
            Text("이 폐기노트를 삭제할까요?", fontSize = 16.sp, fontWeight = FontWeight.Black, color = DsRed)
            Text(dt.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = DsTextDark)
            Text("사진과 폐기달력에 자동 등록된 항목도 함께 지워지며 되돌릴 수 없습니다.", fontSize = 12.sp, color = DsTextSub)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DsButton("취소", Modifier.weight(1f), filled = false) { delTarget = null }
                DsButton("삭제", Modifier.weight(1f), color = DsRed) {
                    dnDeletePhotos(context, dt.front, dt.expPhoto)
                    if (dt.calId != 0L) dsRemoveItem(context, dt.calId)
                    saveAll(notes.filter { it.id != dt.id })
                    delTarget = null
                    dsToast(context, "삭제했습니다.")
                }
            }
        }
    }

    // 폐기노트 전체 삭제 확인 (날짜별로 열었으면 그 날짜의 노트만)
    if (confirmAll) {
        val targets = shownNotes
        DsDialogFrame(onDismiss = { confirmAll = false }) {
            Text(if (filterIds == null) "폐기노트를 모두 삭제할까요?" else "이 날짜의 폐기노트를 모두 삭제할까요?", fontSize = 16.sp, fontWeight = FontWeight.Black, color = DsRed)
            Text("${targets.size}건이 삭제됩니다. 사진과 폐기달력에 자동 등록된 항목도 함께 지워지며 되돌릴 수 없습니다.", fontSize = 12.sp, color = DsTextSub)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DsButton("취소", Modifier.weight(1f), filled = false) { confirmAll = false }
                DsButton("전체삭제", Modifier.weight(1f), color = DsRed) {
                    val ids = targets.map { it.id }.toSet()
                    for (t in targets) {
                        dnDeletePhotos(context, t.front, t.expPhoto)
                        if (t.calId != 0L) dsRemoveItem(context, t.calId)
                    }
                    saveAll(notes.filter { it.id !in ids })
                    confirmAll = false
                    dsToast(context, "${targets.size}건을 삭제했습니다.")
                }
            }
        }
    }

    if (showFlow) {
        DnFlowDialog(
            soundHelper = soundHelper,
            onFinished = { note, hint ->
                showFlow = false
                draft = note
                draftHint = hint
            },
            onDismiss = { showFlow = false }
        )
    }

    val d = draft
    if (d != null) {
        DnEditDialog(
            soundHelper = soundHelper,
            initial = d,
            isNew = true,
            hint = draftHint,
            onSave = { n ->
                saveAll(notes + dnRegisterDisposal(context, n))
                lastAddedId = n.id
                draft = null
                dsToast(context, "폐기노트를 저장했습니다.")
                if (quickContinuous) {
                    try { soundHelper.speak("폐기노트가 저장되었습니다.", interrupt = true) } catch (_: Exception) {}
                    showQuick = true
                } else {
                    askMore = true
                    try { soundHelper.speak("폐기노트가 저장되었습니다. 추가로 등록하시겠습니까?", interrupt = true) } catch (_: Exception) {}
                }
            },
            onDelete = null,
            onDismiss = {
                dnDeletePhotos(context, d.front, d.expPhoto)
                draft = null
                quickContinuous = false
            }
        )
    }

    // 공유: 완료하지 않은 폐기노트만 (소비기한 빠른 순)
    if (showShare) {
        val doneNow = dsAllItems(context).filter { it.done }.map { it.id }.toSet()
        val list = shownNotes
            .filter { it.calId == 0L || it.calId !in doneNow }
            .sortedWith(compareBy({ it.expiry.ifEmpty { "9999-99-99" } }, { it.id }))
        val today = LocalDate.now()
        val ttl = "[폐기노트] " + (if (title.isEmpty()) "${today.monthValue}월 ${today.dayOfMonth}일 기준" else title)
        DsDialogFrame(onDismiss = { showShare = false }) {
            Text("폐기노트 공유", fontSize = 17.sp, fontWeight = FontWeight.Black, color = DsTextDark)
            Text("확인할 폐기노트 ${list.size}건 (완료한 것은 제외)", fontSize = 13.sp, color = DsTextSub)
            if (list.isEmpty()) {
                Text("공유할 폐기노트가 없습니다.", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = DsRed)
            } else {
                DsButton("💬 텍스트로 전송", Modifier.fillMaxWidth()) {
                    showShare = false
                    dnSendText(context, ttl, dnShareText(list, ttl))
                }
                DsButton("📄 PDF로 전송", Modifier.fillMaxWidth()) {
                    showShare = false
                    dnSendPdf(context, list, ttl)
                }
                DsButton("💾 PDF로 저장", Modifier.fillMaxWidth(), filled = false) {
                    showShare = false
                    pdfList = list
                    pdfTitle = ttl
                    pdfSaver.launch("폐기노트_${today}.pdf")
                }
            }
            DsButton("취소", Modifier.fillMaxWidth(), filled = false) { showShare = false }
        }
    }

    // 사진 없이 스캔으로 등록: 바코드·상품명이 입력된 노트 입력창으로 이어진다
    if (showQuick) {
        PcQuickScanDialog(
            mode = 0,
            expectedCode = "",
            soundHelper = soundHelper,
            onResult = { code, nm, vol ->
                showQuick = false
                val today = LocalDate.now().toString()
                draft = DnNote(System.currentTimeMillis(), today, (nm + vol).trim(), code, today, 1, "", "")
                draftHint = "소비기한을 선택해 주세요."
            },
            onDismiss = {
                showQuick = false
                quickContinuous = false
            }
        )
    }

    // 저장 후: 추가등록 / 연속등록 / 그만하기
    if (askMore) {
        DsDialogFrame(onDismiss = { askMore = false }) {
            Text("폐기노트가 저장되었습니다.", fontSize = 17.sp, fontWeight = FontWeight.Black, color = DsTextDark)
            Text("추가로 등록하시겠습니까?", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = DsGreenDark)
            DsButton("추가등록 (사진 3장 촬영)", Modifier.fillMaxWidth()) {
                askMore = false
                showFlow = true
            }
            DsButton("연속등록 (스캔으로 계속)", Modifier.fillMaxWidth()) {
                askMore = false
                quickContinuous = true
                showQuick = true
            }
            DsButton("그만하기", Modifier.fillMaxWidth(), filled = false) { askMore = false }
        }
    }

    val e = editing
    if (e != null) {
        DnEditDialog(
            soundHelper = soundHelper,
            initial = e,
            isNew = false,
            hint = "",
            onSave = { n ->
                val saved = dnRegisterDisposal(context, n)
                saveAll(notes.map { if (it.id == n.id) saved else it })
                editing = null
                dsToast(context, "저장했습니다.")
            },
            onDelete = {
                dnDeletePhotos(context, e.front, e.expPhoto)
                if (e.calId != 0L) dsRemoveItem(context, e.calId)
                saveAll(notes.filter { it.id != e.id })
                editing = null
                dsToast(context, "삭제했습니다.")
            },
            onDismiss = { editing = null }
        )
    }
}

@Composable
private fun DnThumb(context: Context, fileName: String) {
    val bmp = remember(fileName) { if (fileName.isEmpty()) null else dnLoadBitmap(dnFile(context, fileName), 240) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(84.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(DsSoftGreen)
            .border(1.dp, DsBorder, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(bitmap = bmp.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text("-", fontSize = 12.sp, color = DsTextSub)
        }
    }
}
