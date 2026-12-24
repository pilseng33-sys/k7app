package com.seveneleven.smartbarcode

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import kotlinx.coroutines.delay
import androidx.compose.foundation.gestures.scrollBy
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import android.graphics.Color as AColor
import com.google.mlkit.vision.text.Text as MlText

// =====================================================================
//  프라이스카드 인쇄 탭
//  - 상품조회 화면을 비추면 가격표 목록에 자동으로 담음
//  - A4 용지(4열 x 8줄 = 32칸)에 맞춰 PDF 생성, 미리보기, 저장, 공유
//  - 위치/크기 값은 삼성 SL-M2035W 시험 인쇄(test23)로 확정한 값
// =====================================================================

private val PcGreen = Color(0xFF1E8E3E)
private val PcGreenDark = Color(0xFF14662B)
private val PcOrange = Color(0xFFF58220)
private val PcRed = Color(0xFFED1C24)
private val PcSoftGreen = Color(0xFFE3F3EA)
private val PcSoftOrange = Color(0xFFFFF2E8)
private val PcBorderMint = Color(0xFFCDE3D6)
private val PcTextDark = Color(0xFF102218)
private val PcTextSub = Color(0xFF476252)

internal data class PriceCardItem(
    val barcode: String,
    val name: String,
    val volume: String,
    val priceWon: Int,
    val status: Int = 0   // 0 없음, 1 오입력 의심(임시 입력), 2 수기입력, 3 수정완료(상품조회 화면으로 확인·수정)
)

// 오입력이 의심되는 글자인지 검사 (한글 깨짐, ml → m1 같은 숫자·영문 혼동 등)
private fun pcTextSuspect(name: String, volume: String): Boolean {
    val t = (name + volume).replace(" ", "")
    if (t.isEmpty()) return false
    if (Regex("\\d[mM][1lI|]").containsMatchIn(t) && !Regex("\\d[mM][lL]").containsMatchIn(t)) return true
    if (Regex("[가-힣][lI|]|[lI|][가-힣]").containsMatchIn(t)) return true
    if (Regex("[ㄱ-ㅎㅏ-ㅣ]").containsMatchIn(t)) return true
    if (Regex("[가-힣][\\]\\[]|[\\]\\[]$").containsMatchIn(t)) return true
    if (Regex("[가-힣][A-Za-z]{1,3}(?:\\d|$)").containsMatchIn(t) && !Regex("[가-힣](?:ml|mL|kg|g|G|L|P|ea|EA|cm|mm)(?:\\d|$)").containsMatchIn(t)) return true
    if (Regex("[^가-힣0-9A-Za-z()\\[\\].,+&%·\\-/~]").containsMatchIn(t)) return true
    if (name.isNotBlank() && name.replace(" ", "").length < 3) return true
    if (volume.isNotBlank() && !Regex("^\\d+(?:\\.\\d+)?(?:ml|mL|ML|L|l|kg|g|G)(?:[가-힣]*)?$").matches(volume.replace(" ", ""))) return true
    return false
}

// 상품명이 숫자로 끝나면 용량과 헷갈리므로 두 칸 띄어 표시 (예: "모찌롤우유110  110g")
internal fun pcJoin(name: String, volume: String): String =
    if (volume.isNotEmpty() && name.lastOrNull()?.isDigit() == true) "$name  $volume" else name + volume

// 카드 표시 종류: 0 없음, 1 오입력 의심, 2 수기입력, 3 수정완료
internal fun pcMark(item: PriceCardItem): Int {
    if (item.name.isBlank()) return 0
    if (item.status == 3) return 3
    if (item.status == 2) return 2
    if (item.status == 1 || pcTextSuspect(item.name, item.volume)) return 1
    return 0
}

internal data class PcPlacement(
    val page: Int,
    val cell: Int,
    val item: PriceCardItem?,
    val blocked: Boolean
)

private data class PcPartial(
    val barcode: String,
    val name: String,
    val volume: String,
    val price: String
)

private data class PcEditRequest(
    val index: Int,          // -1 이면 새로 추가
    val barcode: String,
    val name: String,
    val volume: String,
    val price: String,
    val note: String = ""
)

private data class PcFit(val ok: Boolean, val fs: Float, val cond: Float)

private const val PC_CELLS_PER_PAGE = 32

// 카메라 초록 틀 (인식 영역)
private const val PC_GUIDE_LEFT = 0.08f
private const val PC_GUIDE_TOP = 0.10f
private const val PC_GUIDE_RIGHT = 0.92f
private const val PC_GUIDE_BOTTOM = 0.90f

// 초록 틀 안쪽만 잘라냄 (틀 밖은 인식에서 제외)
private fun pcCropToGuideFrame(imageProxy: ImageProxy, viewW: Int, viewH: Int): Bitmap? {
    if (viewW <= 0 || viewH <= 0) return null
    val raw = imageProxy.toBitmap()
    val rot = imageProxy.imageInfo.rotationDegrees
    val upright = if (rot != 0) {
        val m = android.graphics.Matrix()
        m.postRotate(rot.toFloat())
        Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
    } else raw
    val w = upright.width
    val h = upright.height
    val scale = Math.max(viewW.toFloat() / w, viewH.toFloat() / h)
    val offX = (viewW - w * scale) / 2f
    val offY = (viewH - h * scale) / 2f
    fun imgX(viewX: Float) = ((viewX - offX) / scale).toInt().coerceIn(0, w - 1)
    fun imgY(viewY: Float) = ((viewY - offY) / scale).toInt().coerceIn(0, h - 1)
    val left = imgX(viewW * PC_GUIDE_LEFT)
    val top = imgY(viewH * PC_GUIDE_TOP)
    val right = imgX(viewW * PC_GUIDE_RIGHT)
    val bottom = imgY(viewH * PC_GUIDE_BOTTOM)
    val cw = right - left
    val ch = bottom - top
    if (cw < 20 || ch < 20) return null
    return Bitmap.createBitmap(upright, left, top, cw, ch)
}

// ---------------------------------------------------------------------
//  저장소 (앱을 껐다 켜도 목록 유지)
// ---------------------------------------------------------------------
// 홈 화면에서 쓰는 요약: 담아 둔 가격표 개수
internal fun pcSavedCount(context: Context): Int =
    try { PcStore(context).loadItems().size } catch (_: Exception) { 0 }

private class PcStore(context: Context) {
    private val prefs = context.getSharedPreferences("price_card_store", Context.MODE_PRIVATE)

    fun loadItems(): List<PriceCardItem> {
        val out = ArrayList<PriceCardItem>()
        try {
            val arr = JSONArray(prefs.getString("items", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(PriceCardItem(o.optString("b"), o.optString("n"), o.optString("v"), o.optInt("p"), if (o.has("m")) o.optInt("m") else if (o.optBoolean("f", false)) 1 else 0))
            }
        } catch (_: Exception) {
        }
        return out
    }

    fun saveItems(list: List<PriceCardItem>) {
        val arr = JSONArray()
        for (item in list) {
            val o = JSONObject()
            o.put("b", item.barcode)
            o.put("n", item.name)
            o.put("v", item.volume)
            o.put("p", item.priceWon)
            o.put("m", item.status)
            arr.put(o)
        }
        prefs.edit().putString("items", arr.toString()).apply()
    }

    fun loadSkipped(): Set<Int> {
        val raw = prefs.getString("skip", "") ?: ""
        return raw.split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 0 until PC_CELLS_PER_PAGE }.toSet()
    }

    fun saveSkipped(set: Set<Int>) {
        prefs.edit().putString("skip", set.sorted().joinToString(",")).apply()
    }

    // 반쪽 용지: 0 = 전체(32칸), 1 = 상단 반쪽(1~4줄), 2 = 하단 반쪽(5~8줄)
    fun loadHalf(): Int = if (PC_HALF_ENABLED) prefs.getInt("half", 0).coerceIn(0, 2) else 0

    fun saveHalf(h: Int) {
        prefs.edit().putInt("half", h).apply()
    }

    fun loadPages(): Int = prefs.getInt("pages", 1).coerceAtLeast(1)

    fun savePages(n: Int) {
        prefs.edit().putInt("pages", n).apply()
    }

    fun loadDx(): Float = prefs.getFloat("dx", 0f)
    fun loadDy(): Float = prefs.getFloat("dy", 0f)

    // 세로 8칸(행)·가로 4칸(열) 개별 보정값: [0..7]=행 좌우, [8..15]=행 상하, [16..19]=열 좌우, [20..23]=열 상하 (mm)
    fun loadAdj(): List<Float> {
        val out = MutableList(24) { 0f }
        try {
            val parts = (prefs.getString("adj", "") ?: "").split(",")
            if (parts.size == 24) for (i in 0 until 24) out[i] = parts[i].toFloatOrNull() ?: 0f
        } catch (_: Exception) {
        }
        return out
    }

    fun saveAdj(a: List<Float>) {
        prefs.edit().putString("adj", a.joinToString(",")).apply()
    }

    fun saveCalib(dx: Float, dy: Float) {
        prefs.edit().putFloat("dx", dx).putFloat("dy", dy).apply()
    }

    // 사용자가 직접 고친 상품명/용량을 바코드별로 기억
    fun loadMemory(): Map<String, Pair<String, String>> {
        val out = HashMap<String, Pair<String, String>>()
        try {
            val o = JSONObject(prefs.getString("memory", "{}") ?: "{}")
            val keys = o.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = o.getJSONObject(k)
                out[k] = Pair(v.optString("n"), v.optString("v"))
            }
        } catch (_: Exception) {
        }
        return out
    }

    fun remember(barcode: String, name: String, volume: String) {
        try {
            val o = JSONObject(prefs.getString("memory", "{}") ?: "{}")
            val v = JSONObject()
            v.put("n", name)
            v.put("v", volume)
            o.put(barcode, v)
            prefs.edit().putString("memory", o.toString()).apply()
        } catch (_: Exception) {
        }
    }
}

// ---------------------------------------------------------------------
//  칸 배치 / 바코드 계산
// ---------------------------------------------------------------------
// 반쪽 인쇄는 테스트 중이라 일단 막아 둔다. 다시 열려면 true 로 바꾼다.
private const val PC_HALF_ENABLED = false

// 반쪽 용지일 때 쓰지 않는 반대쪽 16칸
private fun pcHalfBlocked(half: Int): Set<Int> = when (half) {
    1 -> (16 until PC_CELLS_PER_PAGE).toSet()
    2 -> (0 until 16).toSet()
    else -> emptySet()
}

private fun pcCapacity(pages: Int, skipped: Set<Int>): Int = pages * PC_CELLS_PER_PAGE - skipped.size

private fun pcPlace(items: List<PriceCardItem>, skipped: Set<Int>, pages: Int): List<PcPlacement> {
    val out = ArrayList<PcPlacement>()
    var idx = 0
    for (p in 0 until pages) {
        for (cell in 0 until PC_CELLS_PER_PAGE) {
            val blocked = p == 0 && skipped.contains(cell)
            if (blocked) {
                out.add(PcPlacement(p, cell, null, true))
            } else if (idx < items.size) {
                out.add(PcPlacement(p, cell, items[idx], false))
                idx++
            } else {
                out.add(PcPlacement(p, cell, null, false))
            }
        }
    }
    return out
}

private fun pcCheckDigit(d12: String): Int {
    var sum = 0
    for (i in 0 until 12) {
        val n = d12[i].digitToInt()
        sum += if (i % 2 == 0) n else n * 3
    }
    return (10 - sum % 10) % 10
}

private fun pcValidEan8(d: String): Boolean {
    if (d.length != 8 || !d.all { it.isDigit() }) return false
    var sum = 0
    for (i in 0 until 7) {
        val n = d[i].digitToInt()
        sum += if (i % 2 == 0) n * 3 else n
    }
    return (10 - sum % 10) % 10 == d[7].digitToInt()
}

// 입력된 숫자를 인쇄 가능한 13자리 EAN으로 정리. 실패하면 null
//  - 8자리(EAN-8, 예: 80050094) → 앞에 0 다섯 개를 붙여 13자리로 (상품조회 바코드인쇄 방식)
//  - 12자리 → 검산 숫자를 붙임
//  - 13자리(0으로 시작해도 가능) → 검산 확인
private fun pcNormalizeBarcode(raw: String): String? {
    val d = raw.filter { it.isDigit() }
    // 입력한 숫자를 그대로 사용 (자릿수·검산 상관없음)
    return if (d.length in 4..20) d else null
}

private fun pcIsComplete(item: PriceCardItem): Boolean = item.name.isNotBlank() && item.priceWon > 0

private class PcLabelInfo(val name: String, val volume: String, val priceWon: Int)

// 같은 글자가 최근 프레임에서 2번 이상 나오면 확정 (글자 인식이 프레임마다 조금씩 달라서 연속 일치 대신 다수결)
private class PcTally {
    private val recent = ArrayList<String>()
    private fun key(v: String) = v.filter { it.isLetterOrDigit() }
    fun add(v: String?) {
        if (v.isNullOrBlank()) return
        recent.add(v)
        while (recent.size > 16) recent.removeAt(0)
    }
    private fun lev(a: String, b: String): Int {
        if (a == b) return 0
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val c = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + c)
            }
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }
    private fun sim(a: String, b: String): Float {
        val m = Math.max(a.length, b.length)
        if (m == 0) return 1f
        return 1f - lev(a, b).toFloat() / m
    }
    // 점선 같은 점도 닮은 글자는 같은 후보로 묶어서(fuzzy) 투표 → 글꼴이 가늘어 한두 글자씩 달라져도 빨리 확정
    // fuzzy=false 는 숫자(가격·용량)처럼 한 글자도 달라지면 안 되는 값에 사용
    fun best(minCount: Int = 2, minShare: Float = 0f, fuzzy: Boolean = false): String {
        if (recent.isEmpty()) return ""
        val keys = recent.map { key(it) }
        var bestI = -1
        var bestSupport = minCount - 1
        for (i in keys.indices) {
            if (keys[i].isEmpty()) continue
            var sup = 0
            for (j in keys.indices) {
                val same = if (fuzzy) sim(keys[i], keys[j]) >= 0.72f else keys[i] == keys[j]
                if (same) sup++
            }
            if (sup >= bestSupport && sup.toFloat() / recent.size >= minShare && sup >= minCount) {
                if (sup > bestSupport || bestI < 0 || i > bestI) {
                    bestSupport = sup
                    bestI = i
                }
            }
        }
        if (bestI < 0) return ""
        if (!fuzzy) return recent[bestI]
        // 같은 무리 중 다른 값들과 가장 닮은 값(가운데값)을 고른다
        val group = keys.indices.filter { sim(keys[bestI], keys[it]) >= 0.72f }
        var pick = group.last()
        var pickScore = -1f
        for (i in group) {
            var sc = 0f
            for (j in group) sc += sim(keys[i], keys[j])
            if (sc >= pickScore) { pickScore = sc; pick = i }
        }
        return recent[pick]
    }
    fun latest(): String = recent.lastOrNull() ?: ""
    fun clear() = recent.clear()
}

// 상품조회에서 뽑은 "바코드 인쇄 용지" 읽기
//  - 맨 위 큰 글자 = 상품명, 괄호 밖 왼쪽 용량(예: 95g), 바코드 바로 위 ₩ 가격
//  - 괄호 안(10g 당 263원)은 쓰지 않는다
// 이 글꼴은 ml의 l이 1처럼 보여 "500m1" 로 읽히므로 바로잡는다
private fun pcFixUnits(t: String): String =
    t.replace(Regex("(?<=\\d)m[1lI|]"), "ml")
        .replace(Regex("(?<=\\d)[mM][lL]"), "ml")

private fun pcParseLabel(vt: MlText, code: String): PcLabelInfo? {
    val lines = vt.textBlocks.flatMap { it.lines }.filter { it.boundingBox != null }
    if (lines.isEmpty()) return null
    fun nsp(t: String) = pcFixUnits(t.replace(" ", "").replace("\u00A0", ""))

    // 1) 기준: 바코드 숫자 줄 (인식한 바코드가 들어 있는 줄, 없으면 가장 아래쪽 긴 숫자 줄)
    var codeLine: com.google.mlkit.vision.text.Text.Line? = null
    for (ln in lines) {
        if (nsp(ln.text).contains(code)) {
            codeLine = ln
            break
        }
    }
    if (codeLine == null) {
        for (ln in lines) {
            if (!Regex("\\d{10,13}").containsMatchIn(nsp(ln.text))) continue
            val cur = codeLine
            if (cur == null || ln.boundingBox!!.centerY() > cur.boundingBox!!.centerY()) codeLine = ln
        }
    }
    val cl = codeLine ?: return null
    val cb = cl.boundingBox!!

    fun near(ln: com.google.mlkit.vision.text.Text.Line, maxUp: Float): Boolean {
        val b = ln.boundingBox!!
        if (b.centerY() >= cb.centerY()) return false
        if (cb.centerY() - b.centerY() > cb.height() * maxUp) return false
        return Math.abs(b.centerX() - cb.centerX()) <= cb.width() * 1.2
    }

    // 2) ₩ 가격 줄: 바코드 위쪽, 한글이 없고 숫자(콤마) 모양, 10원 단위
    val priceRe = Regex("^[^\\d]{0,2}(\\d{1,3}(?:[,.]\\d{3})+|\\d{3,6})$")
    var priceLine: com.google.mlkit.vision.text.Text.Line? = null
    var won = 0
    for (ln in lines) {
        if (ln === cl || !near(ln, 10f)) continue
        val t = nsp(ln.text)
        if (t.length > 11 || t.any { it in '가'..'힣' }) continue
        val pm = priceRe.find(t) ?: continue
        val v = pm.groupValues[1].filter { it.isDigit() }.toIntOrNull() ?: continue
        if (v < 100 || v % 10 != 0) continue
        val cur = priceLine
        if (cur == null || ln.boundingBox!!.height() > cur.boundingBox!!.height()) {
            priceLine = ln
            won = v
        }
    }

    // 3) 단가 줄 "95g (10g 당 263원)" → 괄호 밖 왼쪽 용량만
    val unitRe = Regex("^(\\d+(?:\\.\\d+)?(?:ml|mL|ML|L|l|kg|g|G))(?:[(\\[（{<].*|.*당.*|.*원.*)?$")
    var unitLine: com.google.mlkit.vision.text.Text.Line? = null
    var unitVol = ""
    for (ln in lines) {
        if (ln === cl || ln === priceLine || !near(ln, 16f)) continue
        val t = nsp(ln.text)
        val um = unitRe.find(t) ?: continue
        if (!(t.contains("당") || t.contains("(") || t.contains("（") || t.contains("원"))) continue
        val cur = unitLine
        if (cur == null || ln.boundingBox!!.centerY() > cur.boundingBox!!.centerY()) {
            unitLine = ln
            unitVol = um.groupValues[1]
        }
    }

    // 초록 가격표: 가격 옆에 "120g" 처럼 용량만 따로 있는 경우
    if (unitVol.isEmpty()) {
        for (ln in lines) {
            if (ln === cl || ln === priceLine || !near(ln, 16f)) continue
            val t = nsp(ln.text)
            if (Regex("^\\d+(?:\\.\\d+)?(?:ml|g|kg|l)$", RegexOption.IGNORE_CASE).matches(t)) {
                unitVol = t
                break
            }
        }
    }

    // 4) 상품명: 단가 줄(없으면 가격 줄, 없으면 바코드 줄) 바로 위의 줄
    val anchor = unitLine ?: priceLine ?: cl
    val ab = anchor.boundingBox!!
    val maxGapFactor = if (anchor === cl) 9f else 4f
    var nameLine: com.google.mlkit.vision.text.Text.Line? = null
    for (ln in lines) {
        if (ln === cl || ln === priceLine || ln === unitLine) continue
        val b = ln.boundingBox!!
        if (b.bottom > ab.top + b.height() * 0.6f) continue
        if (ab.top - b.bottom > b.height() * maxGapFactor) continue
        if (Math.abs(b.centerX() - cb.centerX()) > cb.width() * 1.3) continue
        val t = nsp(ln.text)
        if (t.length < 2) continue
        if (t.all { it.isDigit() || it == ',' || it == '.' }) continue
        val ko = t.count { it in '가'..'힣' }
        if (ko == 0 && t.count { it.isLetter() } < 3) continue
        if (ko == 0 && Regex("[,.]\\d{3}").containsMatchIn(t)) continue
        val cur = nameLine
        if (cur == null || b.bottom > cur.boundingBox!!.bottom) nameLine = ln
    }
    val nl = nameLine ?: return null

    var name = nsp(nl.text).replace("|", "").replace("\u2502", "").replace("!", "").replace("[", "").replace("]", "")
        .replace(Regex("^[lI1]+(?=[가-힣])"), "")
    var volume = unitVol
    val vm = Regex("^(.+?)(\\d+(?:\\.\\d+)?(?:ml|mL|ML|L|l|kg|g|G))$").find(name)
    if (vm != null) {
        name = vm.groupValues[1]
        if (volume.isEmpty()) volume = vm.groupValues[2]
    }
    // 이 글꼴에서 자주 틀리게 읽히는 글자 바로잡기 (빵→행, 앞자리 2가 빠진 연도)
    name = name.replace("호행", "호빵").replace("찐행", "찐빵").replace("단행", "단빵")
        .replace(Regex("\\)(\\d)년"), ")2$1년")
    if (name.length < 2) return null
    return PcLabelInfo(name, volume, won)
}

// 바코드를 못 읽었을 때: 용지 글자(상품명·용량·가격)만으로 읽기
private fun pcParseLabelNoCode(vt: MlText): PcLabelInfo? {
    val lines = vt.textBlocks.flatMap { it.lines }.filter { it.boundingBox != null }
    fun nsp(t: String) = pcFixUnits(t.replace(" ", "").replace("\u00A0", ""))
    var nameLine: com.google.mlkit.vision.text.Text.Line? = null
    var volume = ""
    var won = 0
    val unitRe = Regex("^(\\d+(?:\\.\\d+)?(?:ml|mL|ML|L|l|kg|g|G))(?:[(\\[（{<].*|.*당.*|.*원.*)?$")
    val priceRe = Regex("^[^\\d]{0,2}(\\d{1,3}(?:[,.]\\d{3})+|\\d{3,6})$")
    var priceH = 0
    for (ln in lines) {
        val t = nsp(ln.text)
        val h = ln.boundingBox!!.height()
        if (t.contains("코리아세븐") || t.contains("www", true) || Regex("20\\d\\d[-.]\\d\\d").containsMatchIn(t)) continue
        val um = unitRe.find(t)
        if (um != null && (t.contains("당") || t.contains("(") || t.contains("원"))) {
            if (volume.isEmpty()) volume = um.groupValues[1]
            continue
        }
        if (volume.isEmpty() && Regex("^\\d+(?:\\.\\d+)?(?:ml|g|kg|l)$", RegexOption.IGNORE_CASE).matches(t)) {
            volume = t
            continue
        }
        if (t.length <= 11 && t.none { it in '가'..'힣' }) {
            val pm = priceRe.find(t)
            if (pm != null) {
                val v = pm.groupValues[1].filter { it.isDigit() }.toIntOrNull() ?: 0
                if (v >= 100 && v % 10 == 0 && h > priceH) { won = v; priceH = h }
                continue
            }
        }
        if (t.count { it in '가'..'힣' } >= 3 && !t.contains("당")) {
            val cur = nameLine
            if (cur == null || h > cur.boundingBox!!.height()) nameLine = ln
        }
    }
    val nl = nameLine ?: return null
    var name = nsp(nl.text).replace("|", "").replace("\u2502", "").replace("!", "").replace("[", "").replace("]", "")
        .replace(Regex("^[lI1]+(?=[가-힣])"), "")
    val vm = Regex("^(.+?)(\\d+(?:\\.\\d+)?(?:ml|mL|ML|L|l|kg|g|G))$").find(name)
    if (vm != null) {
        name = vm.groupValues[1]
        if (volume.isEmpty()) volume = vm.groupValues[2]
    }
    name = name.replace("호행", "호빵").replace("찐행", "찐빵").replace("단행", "단빵")
        .replace(Regex("\\)(\\d)년"), ")2$1년")
    if (name.length < 2) return null
    return PcLabelInfo(name, volume, won)
}

private fun pcPickCodeFromText(plain: String): String {
    val found = Regex("(?<!\\d)\\d{12,13}(?!\\d)").findAll(plain).map { it.value }.toList()
    for (c in found) {
        if (c.length == 13 && isValidEan13(c)) return c
        if (c.length == 12 && isValidUpcA(c)) return c
    }
    return ""
}

private fun pcParsePrice(s: String): Int = s.filter { it.isDigit() }.toIntOrNull() ?: 0

private fun pcFormatWon(n: Int): String = String.format(Locale.US, "%,d", n)

// ---------------------------------------------------------------------
//  그리기 (미리보기와 PDF가 같은 코드를 사용)
//  단위: 모든 좌표는 mm, unit = 1mm 당 픽셀(또는 pt)
// ---------------------------------------------------------------------
private fun pcLoadFont(context: Context, resId: Int, fallback: Typeface): Typeface {
    return try {
        ResourcesCompat.getFont(context, resId) ?: fallback
    } catch (_: Exception) {
        fallback
    }
}

// ---------------------------------------------------------------------
//  바코드 만들기: 입력한 숫자를 그대로 사용 (자릿수 상관없음)
//   13자리=EAN-13, 12자리=UPC-A, 8자리=EAN-8, 그 외=Code128
// ---------------------------------------------------------------------
private val PC_C128 = arrayOf("212222","222122","222221","121223","121322","131222","122213","122312","132212","221213","221312","231212","112232","122132","122231","113222","123122","123221","223211","221132","221231","213212","223112","312131","311222","321122","321221","312212","322112","322211","212123","212321","232121","111323","131123","131321","112313","132113","132311","211313","231113","231311","112133","112331","132131","113123","113321","133121","313121","211331","231131","213113","213311","213131","311123","311321","331121","312113","312311","332111","314111","221411","431111","111224","111422","121124","121421","141122","141221","112214","112412","122114","122411","142112","142211","241211","221114","413111","241112","134111","111242","121142","121241","114212","124112","124211","411212","421112","421211","212141","214121","412121","111143","111341","131141","114113","114311","411113","411311","113141","114131","311141","411131","211412","211214","211232","2331112")
private val PC_L = arrayOf("0001101", "0011001", "0010011", "0111101", "0100011", "0110001", "0101111", "0111011", "0110111", "0001011")
private val PC_G = arrayOf("0100111", "0110011", "0011011", "0100001", "0011101", "0111001", "0000101", "0010001", "0001001", "0010111")
private val PC_R = arrayOf("1110010", "1100110", "1101100", "1000010", "1011100", "1001110", "1010000", "1000100", "1001000", "1110100")
private val PC_PAR = arrayOf("LLLLLL", "LLGLGG", "LLGGLG", "LLGGGL", "LGLLGG", "LGGLLG", "LGGGLL", "LGLGLG", "LGLGGL", "LGGLGL")

private fun pcEan13Bits(code: String): String {
    val sb = StringBuilder("101")
    val p = PC_PAR[code[0].digitToInt()]
    for (i in 1..6) {
        val d = code[i].digitToInt()
        sb.append(if (p[i - 1] == 'L') PC_L[d] else PC_G[d])
    }
    sb.append("01010")
    for (i in 7..12) sb.append(PC_R[code[i].digitToInt()])
    sb.append("101")
    return sb.toString()
}

private fun pcEan8Bits(code: String): String {
    val sb = StringBuilder("101")
    for (i in 0..3) sb.append(PC_L[code[i].digitToInt()])
    sb.append("01010")
    for (i in 4..7) sb.append(PC_R[code[i].digitToInt()])
    sb.append("101")
    return sb.toString()
}

private fun pcCode128Bits(code: String): String {
    val vals = ArrayList<Int>()
    vals.add(105)   // Start C
    var i = 0
    while (i + 1 < code.length) {
        vals.add(code.substring(i, i + 2).toInt())
        i += 2
    }
    if (i < code.length) {
        vals.add(100)                         // Code B 로 전환
        vals.add(code[i].digitToInt() + 16)   // 숫자 한 글자
    }
    var chk = vals[0]
    for (k in 1 until vals.size) chk += k * vals[k]
    vals.add(chk % 103)
    vals.add(106)
    val sb = StringBuilder()
    for (v in vals) {
        var bar = true
        for (ch in PC_C128[v]) {
            val w = ch - '0'
            for (n in 0 until w) sb.append(if (bar) '1' else '0')
            bar = !bar
        }
    }
    return sb.toString()
}

private class PcTextSeg(val text: String, val centerMod: Float, val widthMod: Float)

// 13자리가 아닌 숫자용 바코드 모양 (13자리는 기존 시험 인쇄 위치 그대로 그림)
private class PcGenericBars(
    val bits: String,
    val guard: (Int) -> Boolean,
    val texts: List<PcTextSeg>,
    val outerLeft: String,
    val outerRight: String,
    val plainText: String
)

private fun pcGenericBars(code: String): PcGenericBars? {
    if (code.length < 4 || !code.all { it.isDigit() }) return null
    return when (code.length) {
        12 -> PcGenericBars(
            pcEan13Bits("0" + code),
            { i -> i < 3 || (i in 45..49) || i >= 92 },
            listOf(PcTextSeg(code.substring(1, 6), 24f, 42f), PcTextSeg(code.substring(6, 11), 71f, 42f)),
            code.substring(0, 1), code.substring(11),
            code.substring(0, 1) + " " + code.substring(1, 6) + " " + code.substring(6, 11) + " " + code.substring(11)
        )
        8 -> PcGenericBars(
            pcEan8Bits(code),
            { i -> i < 3 || (i in 31..35) || i >= 64 },
            listOf(PcTextSeg(code.substring(0, 4), 17f, 28f), PcTextSeg(code.substring(4), 50f, 28f)),
            "", "",
            code.substring(0, 4) + " " + code.substring(4)
        )
        else -> {
            val b = pcCode128Bits(code)
            PcGenericBars(b, { _ -> false }, listOf(PcTextSeg(code, b.length / 2f, b.length.toFloat())), "", "", code)
        }
    }
}

private class PcRenderer(context: Context) {
    private val bold: Typeface = pcLoadFont(context, R.font.noto_sans_kr_bold, Typeface.DEFAULT_BOLD)
    private val medium: Typeface = pcLoadFont(context, R.font.noto_sans_kr_medium, Typeface.DEFAULT)

    private fun newPaint(tf: Typeface): Paint {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.typeface = tf
        p.color = AColor.BLACK
        p.isSubpixelText = true
        p.isLinearText = true
        return p
    }

    private val measureBold = newPaint(bold).also { it.textSize = 100f }
    private val measureMedium = newPaint(medium).also { it.textSize = 100f }
    private val drawBold = newPaint(bold)
    private val drawMedium = newPaint(medium)
    private val barPaint = Paint().also {
        it.color = AColor.BLACK
        it.style = Paint.Style.FILL
        it.isAntiAlias = true
    }
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    // 글자 폭(mm) = 100px 기준 폭 * 글자크기(mm) / 100
    private fun widthMm(text: String, fsMm: Float, useBold: Boolean): Float {
        val p = if (useBold) measureBold else measureMedium
        return p.measureText(text) * fsMm / 100f
    }

    private fun tryFit(text: String, maxW: Float, maxFs: Float, minFs: Float, minCond: Float): PcFit {
        val w = widthMm(text, maxFs, true)
        if (w <= maxW) return PcFit(true, maxFs, 1f)
        val cond = maxW / w
        if (cond >= minCond) return PcFit(true, maxFs, cond)
        val fs = maxFs * maxW / (w * minCond)
        if (fs >= minFs) return PcFit(true, fs, minCond)
        return PcFit(false, minFs, minOf(1f, maxW / widthMm(text, minFs, true)))
    }

    private fun volLines(v: String): List<String> {
        val m = Regex("^(.*?(?:ml|mL|ML|L|l|kg|g|G))(.+)$").find(v)
        return if (m != null) listOf(m.groupValues[1], m.groupValues[2]) else listOf(v)
    }

    private fun drawCentered(c: Canvas, text: String, fs: Float, cond: Float, cx: Float, base: Float, unit: Float) {
        drawBold.textSize = fs * unit
        drawBold.textScaleX = cond
        val w = widthMm(text, fs, true) * cond
        c.drawText(text, (cx - w / 2f) * unit, base * unit, drawBold)
    }

    private fun drawStretched(c: Canvas, text: String, fs: Float, targetLen: Float, cx: Float, base: Float, unit: Float) {
        val nat = widthMm(text, fs, false)
        drawMedium.textSize = fs * unit
        drawMedium.textScaleX = if (nat > 0f) targetLen / nat else 1f
        c.drawText(text, (cx - targetLen / 2f) * unit, base * unit, drawMedium)
    }

    // ---- 줄/열별 위치 보정 (SL-M2035W 시험 인쇄 결과로 확정한 값) ----
    private class Calib(val name: Float, val price: Float, val volX: Float, val bc: Float)

    private fun calib(r: Int, col: Int): Calib {
        val d = floatArrayOf(0f, 0f, 0f, 0.2f, 0.4f, 0.6f, 0.8f, 1.0f)[r]
        val old = if (r >= 5) floatArrayOf(0.15f, 0.25f, 0.35f)[r - 5] else 0f
        val cf = floatArrayOf(0.6f, 0.8f, 1f, 1f)[col]
        val ex = if (col == 2 && r >= 3) 0.5f else 0f
        return Calib(
            name = d,
            price = (old + d * 0.5f) * cf + ex,
            volX = r * 0.08f - (if (r >= 6) 0.4f else 0f),
            bc = (old + d) * cf + (if (col >= 2) 0.8f else 0f) + ex - (if (col == 2) 0.5f else 0f)
        )
    }

    private fun ean13Bits(code: String): String {
        val l = arrayOf("0001101", "0011001", "0010011", "0111101", "0100011", "0110001", "0101111", "0111011", "0110111", "0001011")
        val g = arrayOf("0100111", "0110011", "0011011", "0100001", "0011101", "0111001", "0000101", "0010001", "0001001", "0010111")
        val r = arrayOf("1110010", "1100110", "1101100", "1000010", "1011100", "1001110", "1010000", "1000100", "1001000", "1110100")
        val par = arrayOf("LLLLLL", "LLGLGG", "LLGGLG", "LLGGGL", "LGLLGG", "LGGLLG", "LGGGLL", "LGLGLG", "LGLGGL", "LGGLGL")
        val sb = StringBuilder("101")
        val p = par[code[0].digitToInt()]
        for (i in 1..6) {
            val d = code[i].digitToInt()
            sb.append(if (p[i - 1] == 'L') l[d] else g[d])
        }
        sb.append("01010")
        for (i in 7..12) sb.append(r[code[i].digitToInt()])
        sb.append("101")
        return sb.toString()
    }

    private fun drawLabel(c: Canvas, ox: Float, oy: Float, item: PriceCardItem, r: Int, col: Int, unit: Float) {
        val k = calib(r, col)

        // 1) 상품명(+용량) : 한 줄에 못 들어가면 용량은 초록 띠 왼쪽 흰 칸으로 분리
        var nm = pcJoin(item.name, item.volume)
        var fit = tryFit(nm, 41.5f, 3.7f, 3.7f, 0.95f)
        var separate = false
        if (!fit.ok && item.volume.isNotEmpty()) {
            nm = item.name
            fit = tryFit(nm, 41.5f, 3.7f, 2.4f, 0.8f)
            separate = true
        } else if (!fit.ok) {
            fit = tryFit(nm, 41.5f, 3.7f, 2.4f, 0.8f)
        }
        val nameCenterY = oy + 6.8f + k.name
        if (nm.isNotBlank()) drawCentered(c, nm, fit.fs, fit.cond, ox + 22.875f, nameCenterY + 0.436f * fit.fs, unit)

        // 2) 용량 (왼쪽 흰 칸)
        val priceCenterY = oy + 16.2f + k.price
        if (separate) {
            val ls = volLines(item.volume)
            var vfs = 3.0f
            while (vfs > 1.8f && ls.maxOf { widthMm(it, vfs, true) } > 8.0f) vfs -= 0.1f
            val top = priceCenterY - ls.size * 1.15f * vfs / 2f
            for ((i, t) in ls.withIndex()) {
                drawCentered(c, t, vfs, 1f, ox + 5.6f + k.volX, top + i * 1.15f * vfs + 1.011f * vfs, unit)
            }
        }

        // 3) 가격
        val priceText = "₩" + pcFormatWon(item.priceWon)
        val pf = tryFit(priceText, 28f, 5.8f, 4.2f, 0.9f)
        if (item.priceWon > 0) drawCentered(c, priceText, pf.fs, pf.cond, ox + 27f, priceCenterY + 0.436f * pf.fs, unit)

        // 4) 바코드 + 숫자
        val code = item.barcode
        if (code.length == 13 && code.all { it.isDigit() }) {
            val bits = ean13Bits(code)
            val w = 30f
            val h = 4.0f
            val m = w / 95f
            val x0 = 12.5f
            val by = oy + 22.4f + k.bc
            var i = 0
            while (i < bits.length) {
                if (bits[i] == '1') {
                    var j = i
                    while (j < bits.length && bits[j] == '1') j++
                    val guard = i < 3 || (i in 45..49) || i >= 92
                    val bh = if (guard) h + 0.7f else h
                    c.drawRect(
                        (ox + x0 + i * m) * unit,
                        (by + 0.3f) * unit,
                        (ox + x0 + j * m) * unit,
                        (by + 0.3f + bh) * unit,
                        barPaint
                    )
                    i = j
                } else {
                    i++
                }
            }
            val ds = 2.7f
            val base = by + 6.6f
            drawStretched(c, code.substring(0, 1), ds, 1.6f, ox + x0 - 1.6f, base, unit)
            drawStretched(c, code.substring(1, 7), ds, 42f * m - 0.6f, ox + x0 + 24f * m, base, unit)
            drawStretched(c, code.substring(7), ds, 42f * m - 0.6f, ox + x0 + 71f * m, base, unit)
        } else {
            // 13자리가 아닌 번호: 입력한 숫자 그대로 8자리/12자리/그 외 바코드로 그림
            val gb = pcGenericBars(code)
            if (gb != null) {
                val bits = gb.bits
                val n = bits.length
                val m = Math.min(30f / 95f, 30f / n)
                val wMm = n * m
                val x0 = 12.5f + (30f - wMm) / 2f
                val h = 4.0f
                val by = oy + 22.4f + k.bc
                var i = 0
                while (i < n) {
                    if (bits[i] == '1') {
                        var j = i
                        while (j < n && bits[j] == '1') j++
                        val bh = if (gb.guard(i)) h + 0.7f else h
                        c.drawRect((ox + x0 + i * m) * unit, (by + 0.3f) * unit, (ox + x0 + j * m) * unit, (by + 0.3f + bh) * unit, barPaint)
                        i = j
                    } else {
                        i++
                    }
                }
                val ds = 2.7f
                val base = by + 6.6f
                if (gb.outerLeft.isNotEmpty()) drawStretched(c, gb.outerLeft, ds, 1.6f, ox + x0 - 1.6f, base, unit)
                if (gb.outerRight.isNotEmpty()) drawStretched(c, gb.outerRight, ds, 1.6f, ox + x0 + wMm + 1.6f, base, unit)
                for (t in gb.texts) {
                    drawStretched(c, t.text, ds, Math.min(t.widthMod * m - 0.6f, t.text.length * 1.9f), ox + x0 + t.centerMod * m, base, unit)
                }
            }
        }
    }

    // 한 페이지 그리기. preview=true 이면 칸 번호/초록 띠/사용한 칸 표시(인쇄되지 않는 안내)를 함께 그림
    fun drawPage(
        c: Canvas,
        unit: Float,
        cells: List<PcPlacement>,
        dx: Float,
        dy: Float,
        preview: Boolean,
        adj: List<Float> = PC_ZERO_ADJ
    ) {
        if (preview) {
            c.drawColor(AColor.WHITE)
            for (pl in cells) {
                val col = pl.cell % 4
                val row = pl.cell / 4
                val ox = 15.5f + col * 43.75f
                val oy = 29f + row * 29.3f
                // 칸 테두리
                guidePaint.style = Paint.Style.STROKE
                guidePaint.strokeWidth = 0.15f * unit
                guidePaint.color = AColor.rgb(200, 200, 200)
                c.drawRect(ox * unit, oy * unit, (ox + 43.75f) * unit, (oy + 29.3f) * unit, guidePaint)
                // 미리 인쇄된 초록 띠 위치
                guidePaint.style = Paint.Style.FILL
                guidePaint.color = AColor.rgb(196, 232, 130)
                c.drawRoundRect(
                    RectF((ox + 10f) * unit, (oy + 10f) * unit, (ox + 44f) * unit, (oy + 20f) * unit),
                    1.5f * unit, 1.5f * unit, guidePaint
                )
                if (pl.blocked) {
                    guidePaint.color = AColor.argb(170, 120, 120, 120)
                    c.drawRect(ox * unit, oy * unit, (ox + 43.75f) * unit, (oy + 29.3f) * unit, guidePaint)
                }
            }
        }

        c.save()
        c.translate(dx * unit, dy * unit)
        for (pl in cells) {
            val item = pl.item ?: continue
            val col = pl.cell % 4
            val row = pl.cell / 4
            c.save()
            c.translate((adj[row] + adj[16 + col]) * unit, (adj[8 + row] + adj[20 + col]) * unit)
            drawLabel(c, 15.5f + col * 43.75f, 29f + row * 29.3f, item, row, col, unit)
            c.restore()
        }
        c.restore()

        if (preview) {
            // 오입력 의심 카드: 상품명 부분에 투명 붉은 형광펜 + 왼쪽 위 동그라미 (미리보기 전용, PDF에는 인쇄되지 않음)
            c.save()
            c.translate(dx * unit, dy * unit)
            val hp = Paint(Paint.ANTI_ALIAS_FLAG)
            val tp = newPaint(bold)
            tp.color = AColor.WHITE
            tp.textAlign = Paint.Align.CENTER
            for (pl in cells) {
                val it0 = pl.item ?: continue
                val mk = pcMark(it0)
                if (mk == 0) continue
                val rr = pl.cell / 4
                val cc = pl.cell % 4
                c.save()
                c.translate((adj[rr] + adj[16 + cc]) * unit, (adj[8 + rr] + adj[20 + cc]) * unit)
                val ox = 15.5f + (pl.cell % 4) * 43.75f
                val oy = 29f + (pl.cell / 4) * 29.3f
                val fillC = when (mk) { 1 -> AColor.argb(95, 255, 40, 40); 2 -> AColor.argb(150, 190, 255, 0); else -> AColor.argb(85, 30, 123, 225) }
                val circC = when (mk) { 1 -> AColor.argb(235, 225, 30, 30); 2 -> AColor.argb(245, 160, 235, 0); else -> AColor.argb(240, 30, 123, 225) }
                val l1 = when (mk) { 1 -> "오입력"; 2 -> "수기"; else -> "수정" }
                val l2 = when (mk) { 1 -> "의심"; 2 -> "입력"; else -> "완료" }
                tp.color = if (mk == 2) AColor.rgb(30, 50, 0) else AColor.WHITE
                hp.style = Paint.Style.FILL
                hp.color = fillC
                c.drawRoundRect(RectF((ox + 1.2f) * unit, (oy + 3.6f) * unit, (ox + 42.6f) * unit, (oy + 9.8f) * unit), 0.8f * unit, 0.8f * unit, hp)
                hp.color = circC
                c.drawCircle((ox + 4.2f) * unit, (oy + 3.9f) * unit, 3.1f * unit, hp)
                tp.textSize = 1.55f * unit
                c.drawText(l1, (ox + 4.2f) * unit, (oy + 3.7f) * unit, tp)
                c.drawText(l2, (ox + 4.2f) * unit, (oy + 5.4f) * unit, tp)
                c.restore()
            }
            c.restore()
            val np = newPaint(medium)
            for (pl in cells) {
                val col = pl.cell % 4
                val row = pl.cell / 4
                val ox = 15.5f + col * 43.75f
                val oy = 29f + row * 29.3f
                np.color = if (pl.blocked) AColor.WHITE else AColor.rgb(120, 120, 120)
                np.textSize = 2.6f * unit
                c.drawText((pl.cell + 1).toString(), (ox + 0.8f) * unit, (oy + 3.4f) * unit, np)
                if (pl.blocked) {
                    np.color = AColor.WHITE
                    np.textSize = 3.6f * unit
                    c.drawText("사용함", (ox + 14f) * unit, (oy + 16f) * unit, np)
                }
            }
        }
    }

    // POS 스캐너로 읽힐 수 있도록 큰 바코드 그림 (흰 바탕 + 양쪽 여백)
    fun renderBarcodeBitmap(code: String): Bitmap {
        val m = 7f
        val quiet = 12
        val w = ((95 + quiet * 2) * m).toInt()
        val h = 340
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(AColor.WHITE)
        if (code.length == 13 && code.all { it.isDigit() }) {
            val bits = ean13Bits(code)
            var i = 0
            while (i < bits.length) {
                if (bits[i] == '1') {
                    var j = i
                    while (j < bits.length && bits[j] == '1') j++
                    val guard = i < 3 || (i in 45..49) || i >= 92
                    val bottom = if (guard) h - 60f else h - 85f
                    c.drawRect((quiet + i) * m, 20f, (quiet + j) * m, bottom, barPaint)
                    i = j
                } else {
                    i++
                }
            }
            drawMedium.textSize = 54f
            drawMedium.textScaleX = 1f
            val txt = code.substring(0, 1) + " " + code.substring(1, 7) + " " + code.substring(7)
            val tw = drawMedium.measureText(txt)
            c.drawText(txt, (w - tw) / 2f, h - 14f, drawMedium)
        } else {
            val gb = pcGenericBars(code)
            if (gb != null) {
                val n = gb.bits.length
                val mm = Math.min(m, (w - 2 * quiet * m) / n)
                val startX = (w - n * mm) / 2f
                var i = 0
                while (i < n) {
                    if (gb.bits[i] == '1') {
                        var j = i
                        while (j < n && gb.bits[j] == '1') j++
                        val bottom = if (gb.guard(i)) h - 60f else h - 85f
                        c.drawRect(startX + i * mm, 20f, startX + j * mm, bottom, barPaint)
                        i = j
                    } else {
                        i++
                    }
                }
                drawMedium.textSize = 54f
                drawMedium.textScaleX = 1f
                val tw = drawMedium.measureText(gb.plainText)
                c.drawText(gb.plainText, (w - tw) / 2f, h - 14f, drawMedium)
            }
        }
        return bmp
    }

    // viewTop·viewH: 보여 줄 세로 구간(mm). 반쪽 용지는 4줄 부분만 잘라서 보여 준다 (전체는 0 ~ 297)
    fun renderPreview(
        cells: List<PcPlacement>, dx: Float, dy: Float, adj: List<Float> = PC_ZERO_ADJ,
        viewTop: Float = 0f, viewH: Float = 297f
    ): Bitmap {
        val unit = 6f   // 확대해도 선명하도록 해상도를 높임
        val bmp = Bitmap.createBitmap((210f * unit).toInt(), (viewH * unit).toInt(), Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.translate(0f, -viewTop * unit)
        drawPage(cv, unit, cells, dx, dy, true, adj)
        return bmp
    }

    fun buildPdf(all: List<PcPlacement>, lastPage: Int, dx: Float, dy: Float, adj: List<Float> = PC_ZERO_ADJ): ByteArray? {
        return try {
            val doc = PdfDocument()
            val unit = 72f / 25.4f
            for (p in 0..lastPage) {
                val info = PdfDocument.PageInfo.Builder(595, 842, p + 1).create()
                val page = doc.startPage(info)
                drawPage(page.canvas, unit, all.filter { it.page == p }, dx, dy, false, adj)
                doc.finishPage(page)
            }
            val bos = ByteArrayOutputStream()
            doc.writeTo(bos)
            doc.close()
            bos.toByteArray()
        } catch (_: Exception) {
            null
        }
    }
}

// ---------------------------------------------------------------------
//  PDF 저장 / 공유
// ---------------------------------------------------------------------
internal val PC_ZERO_ADJ: List<Float> = List(24) { 0f }

private fun pcFileName(): String =
    "프라이스카드_" + SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date()) + ".pdf"

// 안드로이드 10 이상: 권한 없이 다운로드 폴더에 바로 저장
private fun pcSaveToDownloads(context: Context, bytes: ByteArray, fileName: String): Boolean {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues()
            values.put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            values.put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return false
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return false
            true
        } else {
            false
        }
    } catch (_: Exception) {
        false
    }
}

private fun pcWriteToUri(context: Context, uri: Uri, bytes: ByteArray): Boolean {
    return try {
        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } != null
    } catch (_: Exception) {
        false
    }
}

// 휴대폰 공유 기능(카카오톡, 메일 등)으로 PDF 보내기
private fun pcSharePdf(context: Context, bytes: ByteArray, fileName: String): Boolean {
    return try {
        val dir = File(context.cacheDir, "shared")
        dir.mkdirs()
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, fileName)
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val send = Intent(Intent.ACTION_SEND)
        send.type = "application/pdf"
        send.putExtra(Intent.EXTRA_STREAM, uri)
        send.putExtra(Intent.EXTRA_SUBJECT, fileName)
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val chooser = Intent.createChooser(send, "가격표 PDF 공유")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
        true
    } catch (_: Exception) {
        false
    }
}

// ---------------------------------------------------------------------
//  스캔 상태 (같은 값이 여러 프레임 읽혀야 확정)
// ---------------------------------------------------------------------
private class PcScanState {
    var noCodeSince = 0L          // 바코드는 못 읽고 용지 글자만 보이기 시작한 시각
    var lastNoCodeMs = 0L
    var pending: PcLabelInfo? = null   // 바코드 없이 읽어 둔 상품명·용량·가격 (다음에 제품 바코드를 스캔하면 채워 줌)
    var itemsSig = Int.MIN_VALUE   // 담긴 목록이 바뀐 순간을 알아내기 위한 값
    @Volatile var settleUntil = 0L   // 이 시각까지는 새 상품으로 인식하지 않음 (화면 전환 안정화)
    @Volatile var motionMs = 0L      // 마지막으로 화면이 흔들린(흐려진) 시각
    var verifyCode = ""   // 가격표 수정 중 상품조회 화면과 바코드 일치 여부를 확인할 바코드
    var rescanCode = ""   // 인쇄 용지를 다시 읽어 덮어쓸 바코드
    @Volatile var fixSeenMs = 0L      // 연속 수정 모드: 상품조회 화면이 마지막으로 보인 시각
    @Volatile var fixRemindMs = 0L    // 연속 수정 모드: "상품조회 화면을 비춰주세요" 안내를 마지막으로 한 시각
    @Volatile var fixMismatchMs = 0L  // 연속 수정 모드: "바코드가 일치하지 않습니다" 안내를 마지막으로 한 시각
    var scannerCode = ""
    var scannerMs = 0L
    var cand = ""
    var candCount = 0
    var blocked = ""
    var blockedSeenMs = 0L
    var inquirySince = 0L
    var lastUncertainMs = 0L
    var prodCand = ""
    var prodCount = 0
    var prodBlocked = ""
    var prodBlockedMs = 0L
    var name = ""
    var volume = ""
    var price = ""
    var candStartMs = 0L
    val labelPrice = PcTally()
    val labelName = PcTally()
    val labelVolume = PcTally()
    val nameVoter = StableVoter(2)
    val volumeVoter = StableVoter(2)
    val priceVoter = StableVoter(2)

    fun resetCandidate(code: String) {
        cand = code
        candCount = 1
        labelName.clear()
        labelVolume.clear()
        labelPrice.clear()
        candStartMs = System.currentTimeMillis()
        nameVoter.reset()
        volumeVoter.reset()
        priceVoter.reset()
        name = ""
        volume = ""
        price = ""
    }

    fun resetAll() {
        resetCandidate("")
        candCount = 0
        blocked = ""
        blockedSeenMs = 0L
        inquirySince = 0L
        prodCand = ""
        prodCount = 0
        prodBlocked = ""
        prodBlockedMs = 0L
    }
}

// 화면 선명도(라플라시안 분산): 흔들리거나 초점이 안 맞으면 값이 작아진다
private fun pcSharpness(src: Bitmap): Float {
    val tw = 200
    val th = Math.max(20, (src.height * tw.toFloat() / src.width).toInt())
    val small = Bitmap.createScaledBitmap(src, tw, th, true)
    val px = IntArray(tw * th)
    small.getPixels(px, 0, tw, 0, 0, tw, th)
    if (small !== src) small.recycle()
    val g = IntArray(tw * th)
    for (i in px.indices) {
        val p = px[i]
        g[i] = (((p shr 16) and 0xFF) * 3 + ((p shr 8) and 0xFF) * 6 + (p and 0xFF)) / 10
    }
    var sum = 0.0
    var sum2 = 0.0
    var n = 0
    for (y in 1 until th - 1) {
        for (x in 1 until tw - 1) {
            val i = y * tw + x
            val lap = 4 * g[i] - g[i - 1] - g[i + 1] - g[i - tw] - g[i + tw]
            sum += lap
            sum2 += lap.toDouble() * lap
            n++
        }
    }
    if (n == 0) return 0f
    val mean = sum / n
    return (sum2 / n - mean * mean).toFloat()
}

private fun pcEnhanceForOcr(src: Bitmap): Bitmap {
    val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
    val cv = android.graphics.Canvas(out)
    val gray = android.graphics.ColorMatrix().also { it.setSaturation(0f) }
    val s = 1.7f
    val t = 128f * (1f - s) - 10f
    val contrast = android.graphics.ColorMatrix(floatArrayOf(
        s, 0f, 0f, 0f, t,
        0f, s, 0f, 0f, t,
        0f, 0f, s, 0f, t,
        0f, 0f, 0f, 1f, 0f
    ))
    gray.postConcat(contrast)
    val p = Paint()
    p.colorFilter = android.graphics.ColorMatrixColorFilter(gray)
    cv.drawBitmap(src, 0f, 0f, p)
    return out
}

// 마지막으로 인식한 프레임의 크기와 사진 (행사태그 인식 코드가 가격 위치를 찾을 때 사용)
// 바코드 바로 아래(또는 행사태그 왼쪽 아래)에 인쇄된 숫자 줄을 그대로 바코드 번호로 읽는다 (검산 없이)
// "8 / 801045 / 571638" 처럼 숫자 줄이 나뉘어 읽혀도 같은 높이면 이어 붙인다
private fun pcPrintedCode(vt: MlText, w: Int, h: Int): String {
    class Seg(val d: String, val left: Int, val cy: Int, val hh: Int)
    val segs = ArrayList<Seg>()
    for (ln in vt.textBlocks.flatMap { it.lines }) {
        val b = ln.boundingBox ?: continue
        val t = ln.text.replace(" ", "").replace("\u00A0", "")
        if (t.isNotEmpty() && t.all { it.isDigit() }) segs.add(Seg(t, b.left, b.centerY(), b.height()))
    }
    if (segs.isEmpty()) return ""
    segs.sortBy { it.cy }
    val rows = ArrayList<ArrayList<Seg>>()
    for (sg in segs) {
        val last = rows.lastOrNull()
        if (last != null && Math.abs(last[0].cy - sg.cy) <= Math.max(last[0].hh, sg.hh) * 0.7f) last.add(sg) else rows.add(arrayListOf(sg))
    }
    var bestD = ""
    var bestY = -1
    for (r in rows) {
        r.sortBy { it.left }
        val d = r.joinToString("") { it.d }
        val cy = r.map { it.cy }.average().toInt()
        if (d.length != 8 && d.length != 12 && d.length != 13) continue
        if (cy < h * 0.40f) continue
        if (cy > bestY) {
            bestY = cy
            bestD = d
        }
    }
    return bestD   // 앞에 0을 붙이지 않고 인쇄된 숫자 그대로
}

private object PcCropHolder {
    @Volatile var w = 0
    @Volatile var h = 0
    @Volatile var bmp: Bitmap? = null
    @Volatile var gapMs = 100L   // 프레임 분석 간격 (연속 수정 모드에서는 짧게)
}

private fun pcCodeFromTag(raw: String): String {
    val d = raw.filter { it.isDigit() }
    return when {
        d.length == 13 && isValidEan13(d) -> d
        d.length == 12 && isValidUpcA(d) -> d
        d.length == 8 && pcValidEan8(d) -> d
        else -> ""
    }
}

private class PcCamHolder {
    var provider: ProcessCameraProvider? = null
    var preview: Preview? = null
    var analysis: ImageAnalysis? = null
}

// ---------------------------------------------------------------------
//  카메라 화면
// ---------------------------------------------------------------------
@OptIn(ExperimentalGetImage::class)
@Composable
private fun PcCameraView(
    onText: (MlText) -> Unit,
    onBarcode: (String) -> Unit,
    onMotion: () -> Unit = {}
) {
    val context = LocalContext.current
    val motionState = rememberUpdatedState(onMotion)
    val lifecycleOwner = LocalLifecycleOwner.current
    val textState = rememberUpdatedState(onText)
    val barcodeState = rememberUpdatedState(onBarcode)
    val holder = remember { PcCamHolder() }
    val barcodeScanner = remember { BarcodeScanning.getClient() }
    val recognizer = remember { TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build()) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val lastMs = remember { LongArray(1) }
    val sharp = remember { FloatArray(2) }
    val frameNo = remember { IntArray(1) }   // [0]=최근 최대 선명도, [1]=연속으로 흐렸던 프레임 수

    DisposableEffect(Unit) {
        onDispose {
            try {
                holder.analysis?.clearAnalyzer()
                val pv = holder.preview
                val an = holder.analysis
                if (pv != null && an != null) holder.provider?.unbind(pv, an)
            } catch (_: Exception) {
            }
            try { barcodeScanner.close() } catch (_: Exception) {}
            try { recognizer.close() } catch (_: Exception) {}
            try { executor.shutdown() } catch (_: Exception) {}
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx: Context ->
            val previewView = PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
            val providerFuture = ProcessCameraProvider.getInstance(ctx)
            providerFuture.addListener(
                Runnable {
                    try {
                        val cameraProvider = providerFuture.get()
                        val preview = Preview.Builder().build().also { p ->
                            p.surfaceProvider = previewView.surfaceProvider
                        }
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
                        analysis.setAnalyzer(executor) { imageProxy: ImageProxy ->
                            val now = System.currentTimeMillis()
                            if (now - lastMs[0] < PcCropHolder.gapMs) {
                                imageProxy.close()
                                return@setAnalyzer
                            }
                            lastMs[0] = now
                            // 초록 틀 안쪽만 잘라서 인식 (행사태그 스캔과 같은 방식: 더 크게·빠르게 읽힘)
                            val cropped: Bitmap? = try {
                                pcCropToGuideFrame(imageProxy, previewView.width, previewView.height)
                            } catch (_: Exception) {
                                null
                            }
                            if (cropped == null) {
                                imageProxy.close()
                                return@setAnalyzer
                            }
                            // 흔들리거나 흐린 프레임은 건너뜀 (잘못된 글자가 입력되는 것 방지)
                            val sh = pcSharpness(cropped)
                            sharp[0] = Math.max(sh, sharp[0] * 0.97f)
                            if (sharp[0] > 0f && sh < sharp[0] * 0.55f && sharp[1] < 12f) {
                                sharp[1] += 1f
                                try { motionState.value() } catch (_: Exception) {}
                                imageProxy.close()
                                return@setAnalyzer
                            }
                            if (sh < sharp[0] * 0.55f) sharp[0] = sh
                            sharp[1] = 0f
                            val input = InputImage.fromBitmap(cropped, 0)
                            // 글자 인식용: 흑백 + 대비 강화 (가늘고 옅은 인쇄 글꼴 대응)
                            frameNo[0]++
                            // 짝수 프레임은 원본, 홀수 프레임은 대비 강화본 (옅은 글자가 강화로 깨지는 경우 대비)
                            val ocrBmp = if (frameNo[0] % 2 == 0) cropped else pcEnhanceForOcr(cropped)
                            val ocrInput = InputImage.fromBitmap(ocrBmp, 0)
                            barcodeScanner.process(input)
                                .addOnSuccessListener { list: List<Barcode> ->
                                    // 행사태그처럼 왼쪽 아래 바코드를 먼저 고르고, 없으면 첫 번째 바코드
                                    val blRaw = pickBottomLeftBarcodeForPc(list, cropped.width, cropped.height)
                                    val raw = blRaw.ifBlank { list.firstOrNull()?.rawValue.orEmpty() }.filter { it.isDigit() }
                                    if (raw.isNotEmpty()) barcodeState.value(raw)
                                }
                            recognizer.process(ocrInput)
                                .addOnSuccessListener { vt: MlText ->
                                    PcCropHolder.w = cropped.width
                                    PcCropHolder.h = cropped.height
                                    PcCropHolder.bmp = cropped
                                    textState.value(vt)
                                }
                                .addOnCompleteListener { imageProxy.close() }
                        }
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis
                        )
                        holder.provider = cameraProvider
                        holder.preview = preview
                        holder.analysis = analysis
                    } catch (_: Exception) {
                    }
                },
                ContextCompat.getMainExecutor(ctx)
            )
            previewView
        }
    )
}

// ---------------------------------------------------------------------
//  작은 도우미 화면들
// ---------------------------------------------------------------------
@Composable
private fun PcSmallButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    filled: Boolean = true,
    onClick: () -> Unit
) {
    if (filled) {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.height(38.dp),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
            colors = ButtonDefaults.buttonColors(containerColor = PcGreen, contentColor = Color.White)
        ) {
            Text(text, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.height(38.dp),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
            border = BorderStroke(1.2.dp, PcGreen)
        ) {
            Text(text, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = PcGreen, maxLines = 1)
        }
    }
}

@Composable
private fun PcDialogFrame(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(2.dp, PcGreen),
            modifier = Modifier.fillMaxWidth(0.92f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                content()
            }
        }
    }
}

// 직접 입력 / 수정 창
@Composable
private fun PcEditDialog(
    request: PcEditRequest,
    existingBarcodes: List<String>,
    onSave: (PcEditRequest, PriceCardItem) -> Unit,
    onRescan: (String) -> Unit,
    onSpeak: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    var name by remember(request) { mutableStateOf(request.name) }
    var volume by remember(request) { mutableStateOf(request.volume) }
    var price by remember(request) { mutableStateOf(request.price.filter { it.isDigit() }) }
    var barcode by remember(request) { mutableStateOf(request.barcode) }
    var error by remember(request) { mutableStateOf("") }
    // 상품명 없이 저장을 누르면: 상품명 칸이 빨갛게 3번 깜빡이고 사라짐 + 진동 + 효과음 + 음성
    val dctx = androidx.compose.ui.platform.LocalContext.current
    var flashKey by remember(request) { mutableIntStateOf(0) }
    val flashA = remember(request) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(flashKey) {
        if (flashKey > 0) {
            repeat(3) {
                flashA.animateTo(0.55f, androidx.compose.animation.core.tween(170))
                flashA.animateTo(0f, androidx.compose.animation.core.tween(170))
            }
        }
    }
    val flashing = flashA.value > 0.01f

    PcDialogFrame(onDismiss = onDismiss) {
        Text(
            if (request.index >= 0) "가격표 수정" else "가격표 직접 입력",
            fontSize = 16.sp, fontWeight = FontWeight.Black, color = PcTextDark
        )
        if (request.note.isNotEmpty()) {
            Text(request.note, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PcOrange)
        }
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(40) },
            label = { Text("상품명") },
            singleLine = true,
            isError = flashing,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (flashing) Modifier.background(Color.Red.copy(alpha = flashA.value), RoundedCornerShape(6.dp)) else Modifier)
        )
        OutlinedTextField(
            value = volume,
            onValueChange = { volume = it.take(14) },
            label = { Text("용량") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = price,
            onValueChange = { price = it.filter { ch -> ch.isDigit() }.take(7) },
            label = { Text("판매가격 (숫자만)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = barcode,
            onValueChange = { barcode = it.filter { ch -> ch.isDigit() }.take(13) },
            label = { Text("바코드 숫자") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            "상품명은 꼭 입력해야 저장됩니다. 가격은 비워 두면 나중에 상품조회 화면이나 바코드 인쇄 용지를 비출 때 같은 바코드의 빈 정보를 자동으로 채워 줍니다.",
            fontSize = 10.sp, color = PcTextSub
        )
        if (error.isNotEmpty()) {
            Text(error, color = PcRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        fun doSave(markSuspect: Boolean) {
            val typed = barcode.filter { it.isDigit() }
            // 바코드 숫자를 고치지 않았다면 (인쇄된 숫자를 그대로 읽어 온 경우 포함) 검산 없이 그대로 저장
            val code = if (typed == request.barcode && typed.isNotEmpty()) typed else pcNormalizeBarcode(barcode)
            val won = price.toIntOrNull() ?: 0
            if (name.isBlank()) {
                flashKey += 1
                try {
                    PleasantTonePlayer.vibrateNow(dctx)
                    PleasantTonePlayer.playSoftAlert()
                } catch (_: Exception) {
                }
                onSpeak("상품명을 입력해주세요.")
                return
            }
            val others = if (request.index >= 0) existingBarcodes.filterIndexed { i, _ -> i != request.index } else existingBarcodes
            if (code == null) {
                error = "바코드 숫자를 확인해 주세요. (숫자 4자리 이상)"
            } else if (others.contains(code)) {
                error = "이미 등록된 바코드입니다."
            } else {
                val st = if (markSuspect && name.isNotBlank()) 1
                else if (request.note.isNotEmpty() && name.trim() == request.name.trim() && volume.trim() == request.volume.trim() && name.isNotBlank()) 1
                else 2
                onSave(request, PriceCardItem(code, name.trim(), volume.trim(), won, st))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            PcSmallButton("취소", Modifier.weight(1f), filled = false, onClick = onDismiss)
            PcSmallButton("재스캔", Modifier.weight(1f), filled = false) {
                onRescan(pcNormalizeBarcode(barcode) ?: request.barcode)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            PcSmallButton("오입력 저장", Modifier.weight(1f), filled = false) { doSave(true) }
            PcSmallButton("저장", Modifier.weight(1f)) { doSave(false) }
        }
    }
}

// 바코드만 입력된 가격표: 큰 바코드를 보여 주고 [스캔] / [수정] / [닫기]
@Composable
private fun PcBarcodeDialog(
    renderer: PcRenderer,
    item: PriceCardItem,
    onScan: () -> Unit,
    onRescan: () -> Unit,
    onEdit: () -> Unit,
    onMarkSuspect: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val bmp = remember(item.barcode) { renderer.renderBarcodeBitmap(item.barcode) }
    PcDialogFrame(onDismiss = onDismiss) {
        Text("바코드", fontSize = 16.sp, fontWeight = FontWeight.Black, color = PcTextDark)
        if (item.name.isNotBlank()) {
            Text(pcJoin(item.name, item.volume), fontSize = 12.sp, color = PcTextSub)
        }
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = "바코드",
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, PcBorderMint, RoundedCornerShape(8.dp))
        )
        Text(
            "[상품조회 스캔]을 누른 뒤 상품조회 화면을 비추면 상품명·용량·가격이 상품조회 화면 기준으로 자동 수정됩니다.",
            fontSize = 10.sp, color = PcTextSub
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            PcSmallButton("상품조회 스캔", Modifier.weight(1f), onClick = onScan)
            PcSmallButton("용지 재스캔", Modifier.weight(1f), onClick = onRescan)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            PcSmallButton("수기 입력", Modifier.weight(1f), filled = false, onClick = onEdit)
            if (onMarkSuspect != null) {
                PcSmallButton("오입력 표시", Modifier.weight(1.1f), filled = false, onClick = onMarkSuspect)
            }
            PcSmallButton("닫기", Modifier.weight(1f), filled = false, onClick = onDismiss)
        }
    }
}

// 오입력 연속 수정 화면: 위쪽은 카메라, 아래는 맨 위 상품(상품명+바코드) 1개와 대기 중인 상품명들
// 맨 위 상품이 수정되어 사라지면 아래 상품이 위로 올라온다. 두 번째 상품은 흐릿하게 살짝만 보인다.
@Composable
private fun PcFixModeScreen(
    renderer: PcRenderer,
    list: List<PriceCardItem>,
    cameraOk: Boolean,
    camera: @Composable () -> Unit,
    onAskCamera: () -> Unit,
    onSkip: () -> Unit,
    onClose: () -> Unit
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
    ) {
        Surface(color = Color.White, modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "오입력 수정 · 남은 ${list.size}개",
                        fontSize = 14.sp, fontWeight = FontWeight.Black, color = PcTextDark,
                        modifier = Modifier.weight(1f)
                    )
                    if (!cameraOk) PcSmallButton("권한 허용", Modifier.width(80.dp)) { onAskCamera() }
                    PcSmallButton("닫기", Modifier.width(60.dp), filled = false) { onClose() }
                }
                camera()
                // 맨 위 상품이 바뀔 때마다 목록이 아래에서 통통 튀며 올라온다
                val rise = remember { androidx.compose.animation.core.Animatable(1f) }
                val topCode = list.firstOrNull()?.barcode ?: ""
                LaunchedEffect(topCode) {
                    rise.snapTo(1f)
                    rise.animateTo(
                        0f,
                        androidx.compose.animation.core.spring(
                            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                            stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
                        )
                    )
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .graphicsLayer { translationY = rise.value * 70.dp.toPx() },
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(list, key = { _, it -> it.barcode }) { i, item ->
                        if (i == 0) {
                            val bmp = remember(item.barcode) { renderer.renderBarcodeBitmap(item.barcode) }
                            Column(
                                modifier = Modifier
                                                                        .fillMaxWidth()
                                    .background(Color(0x2200C853), RoundedCornerShape(10.dp))
                                    .border(1.5.dp, PcGreen, RoundedCornerShape(10.dp))
                                    .padding(6.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "1",
                                        fontSize = 16.sp, fontWeight = FontWeight.Black, color = PcGreenDark,
                                        modifier = Modifier.width(30.dp), textAlign = TextAlign.Center
                                    )
                                    Text(
                                        pcJoin(item.name, item.volume),
                                        fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PcTextDark,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "바코드",
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier
                                        .fillMaxWidth(0.55f)
                                        .align(Alignment.CenterHorizontally)
                                        .clip(RoundedCornerShape(6.dp))
                                        .border(1.dp, PcBorderMint, RoundedCornerShape(6.dp))
                                )
                            }
                        } else {
                            // 대기 중인 상품: 두 번째는 흐릿하게, 그 아래는 연하게
                            val second = i == 1
                            Row(
                                modifier = Modifier
                                                                        .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                                    .alpha(if (second) 0.5f else 0.4f)
                                    .blur(if (second) 3.dp else 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${i + 1}",
                                    fontSize = 14.sp, fontWeight = FontWeight.Black, color = PcTextSub,
                                    modifier = Modifier.width(34.dp), textAlign = TextAlign.Center
                                )
                                Text(
                                    pcJoin(item.name, item.volume),
                                    fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PcTextDark,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// 위치 보정 창 (0.1mm 단위): 전체 / 세로 8칸 각각 / 가로 4칸 각각
@Composable
private fun PcCalibDialog(
    dx: Float,
    dy: Float,
    adj: List<Float>,
    onAdj: (List<Float>) -> Unit,
    onChange: (Float, Float) -> Unit,
    onDismiss: () -> Unit
) {
    var selRow by remember { mutableIntStateOf(0) }
    var selCol by remember { mutableIntStateOf(0) }
    fun r1(v: Float): Float = Math.round(v * 10f) / 10f
    fun setAdj(i: Int, v: Float): List<Float> = adj.toMutableList().also { it[i] = r1(v) }
    @Composable
    fun StepRow(label: String, value: Float, onValue: (Float) -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            PcSmallButton("−", Modifier.width(44.dp), filled = false) { onValue(value - 0.1f) }
            Text(String.format(Locale.US, "%.1f", value), fontSize = 14.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(40.dp), textAlign = TextAlign.Center)
            PcSmallButton("+", Modifier.width(44.dp), filled = false) { onValue(value + 0.1f) }
        }
    }
    PcDialogFrame(onDismiss = onDismiss) {
        Column(modifier = Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("인쇄 위치 보정", fontSize = 16.sp, fontWeight = FontWeight.Black, color = PcTextDark)
            Text(
                "시험 출력 후 어긋난 만큼 0.1mm 단위로 옮겨 주세요. 전체 보정에 세로 8칸 보정과 가로 4칸 보정이 더해집니다. (기준 프린터: 삼성 SL-M2035W는 모두 0.0)",
                fontSize = 11.sp, color = PcTextSub
            )
            Text("① 전체", fontSize = 13.sp, fontWeight = FontWeight.Black, color = PcTextDark)
            StepRow("좌우 (+는 오른쪽)", dx) { onChange(r1(it), dy) }
            StepRow("상하 (+는 아래쪽)", dy) { onChange(dx, r1(it)) }

            Text("② 세로 8칸 (위에서부터 1~8번째 칸)", fontSize = 13.sp, fontWeight = FontWeight.Black, color = PcTextDark)
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
                for (r in 0 until 8) {
                    val changed = adj[r] != 0f || adj[8 + r] != 0f
                    PcSmallButton((r + 1).toString() + if (changed) "•" else "", Modifier.weight(1f), filled = selRow == r) { selRow = r }
                }
            }
            StepRow("세로 ${selRow + 1}번째 칸 좌우", adj[selRow]) { onAdj(setAdj(selRow, it)) }
            StepRow("세로 ${selRow + 1}번째 칸 상하", adj[8 + selRow]) { onAdj(setAdj(8 + selRow, it)) }

            Text("③ 가로 4칸 (왼쪽부터 1~4번째 칸)", fontSize = 13.sp, fontWeight = FontWeight.Black, color = PcTextDark)
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
                for (c in 0 until 4) {
                    val changed = adj[16 + c] != 0f || adj[20 + c] != 0f
                    PcSmallButton((c + 1).toString() + if (changed) "•" else "", Modifier.weight(1f), filled = selCol == c) { selCol = c }
                }
            }
            StepRow("가로 ${selCol + 1}번째 칸 좌우", adj[16 + selCol]) { onAdj(setAdj(16 + selCol, it)) }
            StepRow("가로 ${selCol + 1}번째 칸 상하", adj[20 + selCol]) { onAdj(setAdj(20 + selCol, it)) }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                PcSmallButton("전부 0으로", Modifier.weight(1f), filled = false) { onChange(0f, 0f); onAdj(List(24) { 0f }) }
                PcSmallButton("닫기", Modifier.weight(1f), onClick = onDismiss)
            }
        }
    }
}

// 사용한 칸 번호들을 "1~5, 8" 처럼 보기 좋게 묶기 (화면에는 1번부터 표시)
private fun pcFormatCells(cells: Set<Int>): String {
    if (cells.isEmpty()) return "없음"
    val s = cells.sorted()
    val parts = ArrayList<String>()
    var start = s[0]
    var prev = s[0]
    for (i in 1..s.size) {
        val cur = if (i < s.size) s[i] else Int.MIN_VALUE
        if (i < s.size && cur == prev + 1) {
            prev = cur
        } else {
            parts.add(if (start == prev) "${start + 1}" else "${start + 1}~${prev + 1}")
            if (i < s.size) {
                start = cur
                prev = cur
            }
        }
    }
    return parts.joinToString(", ") + "번"
}

// 몇 번부터 몇 번까지 한 번에 '사용한 칸'으로 표시하거나 해제
@Composable
private fun PcRangeDialog(
    skipped: Set<Int>,
    affected: (Set<Int>) -> Int,
    onApply: (Set<Int>) -> Boolean,
    onDismiss: () -> Unit
) {
    var confirmNext by remember { mutableStateOf<Set<Int>?>(null) }
    var confirmCount by remember { mutableIntStateOf(0) }
    var from by remember { mutableStateOf("") }
    var to by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    PcDialogFrame(onDismiss = onDismiss) {
        Text("사용한 칸 범위 지정", fontSize = 16.sp, fontWeight = FontWeight.Black, color = PcTextDark)
        Text("1페이지의 칸 번호(1~32)를 입력하세요. 표시한 칸은 흐리게 가려지고 인쇄되지 않으며, 다른 칸의 가격표는 그 자리에 그대로 있습니다.", fontSize = 11.sp, color = PcTextSub)
        Text("현재 사용한 칸: " + pcFormatCells(skipped), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PcTextDark)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = from,
                onValueChange = { from = it.filter { ch -> ch.isDigit() }.take(2); error = "" },
                label = { Text("시작 번호") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
            Text("~", fontSize = 18.sp, fontWeight = FontWeight.Black)
            OutlinedTextField(
                value = to,
                onValueChange = { to = it.filter { ch -> ch.isDigit() }.take(2); error = "" },
                label = { Text("끝 번호") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
        }
        if (error.isNotEmpty()) Text(error, color = PcRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        fun range(): IntRange? {
            val a = from.toIntOrNull()
            // 끝 번호를 비워 두면 시작 번호 한 칸만
            val b = if (to.isBlank()) a else to.toIntOrNull()
            if (a == null || b == null || a < 1 || b > PC_CELLS_PER_PAGE || a > b) {
                error = "1~${PC_CELLS_PER_PAGE} 사이에서 시작 번호가 끝 번호보다 크지 않게 입력하세요."
                return null
            }
            return (a - 1)..(b - 1)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            PcSmallButton("사용한 칸으로 표시", Modifier.weight(1f)) {
                val r = range() ?: return@PcSmallButton
                val next = skipped + r.toSet()
                val n = affected(next - skipped)
                if (n > 0) {
                    // 이미 가격표가 들어 있는 칸이면 목록에서 빠지므로 한 번 더 확인
                    confirmNext = next
                    confirmCount = n
                } else if (onApply(next)) onDismiss()
            }
            PcSmallButton("표시 해제", Modifier.weight(1f), filled = false) {
                val r = range() ?: return@PcSmallButton
                if (onApply(skipped - r.toSet())) onDismiss()
            }
        }
        val cn = confirmNext
        if (cn != null) {
            Text(
                "선택한 칸에 담긴 가격표 ${confirmCount}개는 이미 인쇄한 것으로 보고 목록에서 뺍니다. 해당 칸은 흐리게 표시되고 인쇄되지 않으며, 나머지 가격표는 제자리에 그대로 남습니다. 진행할까요?",
                fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PcOrange
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                PcSmallButton("취소", Modifier.weight(1f), filled = false) { confirmNext = null }
                PcSmallButton("진행", Modifier.weight(1f)) {
                    if (onApply(cn)) onDismiss() else confirmNext = null
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            PcSmallButton("전체 해제", Modifier.weight(1f), filled = false) {
                if (onApply(emptySet())) onDismiss()
            }
            PcSmallButton("닫기", Modifier.weight(1f), filled = false, onClick = onDismiss)
        }
    }
}

// 미리보기 창
@Composable
private fun PcPreviewDialog(
    renderer: PcRenderer,
    placements: List<PcPlacement>,
    pages: Int,
    dx: Float,
    dy: Float,
    adj: List<Float>,
    half: Int,
    onHalf: (Int) -> Unit,
    onCellTap: (Int, Int) -> Unit,
    onRange: () -> Unit,
    onDeleteCells: (Set<Pair<Int, Int>>) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    var page by remember { mutableIntStateOf(0) }
    if (page >= pages) page = pages - 1
    // 반쪽 용지는 1페이지에서 해당하는 4줄만 보여 준다 (위쪽 흰 여백 없이)
    val vTop = if (page == 0 && half == 1) 27f else if (page == 0 && half == 2) 144.2f else 0f
    val vH = if (page == 0 && half != 0) 122f else 297f
    val bmp = remember(placements, page, dx, dy, adj, half) {
        renderer.renderPreview(placements.filter { it.page == page }, dx, dy, adj, vTop, vH)
    }
    var imgSize by remember { mutableStateOf(IntSize.Zero) }
    // 두 손가락 확대/축소 (1배~5배). 확대 중에는 한 손가락으로 끌어서 이동
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(page) {
        zoom = 1f
        panX = 0f
        panY = 0f
    }

    // 여러 개 선택 삭제: 가격표가 있는 칸을 꾹 누르면 선택 모드가 켜지고, 누른 채 끌면 지나간 칸이 모두 선택됨
    val scrollState = rememberScrollState()
    val dragScope = rememberCoroutineScope()
    var viewH by remember { mutableIntStateOf(0) }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<Pair<Int, Int>>()) }
    var confirmDel by remember { mutableStateOf(false) }
    val itemCells = remember(placements, page) {
        placements.filter { it.page == page && it.item != null }.map { it.cell }.toSet()
    }
    fun cellAt(off: androidx.compose.ui.geometry.Offset): Int? {
        if (imgSize.width <= 0 || imgSize.height <= 0) return null
        val mmX = off.x / imgSize.width * 210f
        val mmY = off.y / imgSize.height * vH + vTop
        val col = Math.floor(((mmX - 15.5f) / 43.75f).toDouble()).toInt()
        val row = Math.floor(((mmY - 29f) / 29.3f).toDouble()).toInt()
        return if (col in 0..3 && row in 0..7) row * 4 + col else null
    }
    fun addCell(cell: Int) {
        if (!itemCells.contains(cell)) return
        selected = selected + Pair(page, cell)
    }
    fun toggleCell(cell: Int) {
        if (!itemCells.contains(cell)) return
        val key = Pair(page, cell)
        selected = if (selected.contains(key)) selected - key else selected + key
        if (selected.isEmpty()) selecting = false
    }

    if (confirmDel) {
        PcDialogFrame(onDismiss = { confirmDel = false }) {
            Text("선택한 가격표 ${selected.size}개를 삭제할까요?", fontSize = 15.sp, fontWeight = FontWeight.Black, color = PcTextDark)
            Text("삭제하면 뒤에 있는 가격표가 앞 칸으로 당겨집니다.", fontSize = 12.sp, color = PcTextSub)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                PcSmallButton("취소", Modifier.weight(1f), filled = false) { confirmDel = false }
                PcSmallButton("삭제", Modifier.weight(1f)) {
                    onDeleteCells(selected)
                    selected = emptySet()
                    selecting = false
                    confirmDel = false
                }
            }
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth(0.97f)
                .fillMaxSize()
                .padding(vertical = 18.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("미리보기", fontSize = 15.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                    PcSmallButton("◀", Modifier.width(44.dp), enabled = page > 0, filled = false) { page-- }
                    Text("${page + 1} / $pages 페이지", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    PcSmallButton("▶", Modifier.width(44.dp), enabled = page < pages - 1, filled = false) { page++ }
                    if (zoom > 1.01f) PcSmallButton("1배", Modifier.width(52.dp), filled = false) {
                        zoom = 1f
                        panX = 0f
                        panY = 0f
                    }
                    PcSmallButton("닫기", Modifier.width(60.dp), onClick = onDismiss)
                }
                Text(
                    "칸 번호와 초록 띠는 화면 안내용이며 인쇄되지 않습니다.\n칸을 누르면 수정·삭제·'사용한 칸' 표시를 할 수 있습니다.\n가격표가 있는 칸을 꾹 누르면 선택 모드가 켜지고, 누른 채 끌거나 다른 칸을 눌러 여러 개를 골라 한 번에 삭제할 수 있습니다.\n두 손가락으로 벌리면 확대되고, 확대 중에는 한 손가락으로 끌어 이동합니다. ([1배]를 누르면 원래대로)",
                    fontSize = 10.sp, color = PcTextSub
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    PcSmallButton("전체 용지", Modifier.weight(1f), filled = half == 0) { onHalf(0) }
                    for (hv in 1..2) {
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            PcSmallButton(
                                if (hv == 1) "상단 반쪽" else "하단 반쪽",
                                Modifier.fillMaxWidth().alpha(if (PC_HALF_ENABLED) 1f else 0.45f),
                                filled = PC_HALF_ENABLED && half == hv
                            ) { if (PC_HALF_ENABLED) onHalf(hv) }
                            if (!PC_HALF_ENABLED) {
                                Text("(개발중)", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = PcTextSub)
                            }
                        }
                    }
                }
                if (half != 0) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFFFEBEE),
                        border = BorderStroke(1.dp, Color(0xFFE53935)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "⚠ 반쪽 인쇄 기능은 페이지 넘김 기능이 없으니, 칸을 모두 채우면 PDF로 저장 후 다음 사용하실 페이지를 선택하시기 바랍니다.",
                            fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB71C1C),
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
                if (half == 0) {
                    PcSmallButton("1페이지 칸 범위로 사용한 칸 표시 (예: 1~5번)", Modifier.fillMaxWidth(), filled = false) { onRange() }
                }
                if (selecting) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        PcSmallButton("선택 취소", Modifier.weight(1f), filled = false) {
                            selecting = false
                            selected = emptySet()
                        }
                        PcSmallButton("선택 삭제 (${selected.size}개)", Modifier.weight(1.4f), enabled = selected.isNotEmpty()) { confirmDel = true }
                    }
                } else {
                    PcSmallButton("전체 삭제", Modifier.fillMaxWidth(), enabled = placements.any { it.item != null }, filled = false) { onClearAll() }
                }
                Column(modifier = Modifier.weight(1f).onSizeChanged { viewH = it.height }.verticalScroll(scrollState)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(210f / vH)
                            .clip(RectangleShape)
                            .onSizeChanged { boxSize = it }
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    do {
                                        val event = awaitPointerEvent()
                                        val pressed = event.changes.count { it.pressed }
                                        if ((pressed >= 2 || zoom > 1.01f) && !event.changes.any { it.isConsumed }) {
                                            val z = event.calculateZoom()
                                            val pan = event.calculatePan()
                                            var nz = zoom
                                            var tx = panX
                                            var ty = panY
                                            if (pressed >= 2) {
                                                nz = (zoom * z).coerceIn(1f, 5f)
                                                val applied = nz / zoom
                                                val c = event.calculateCentroid(useCurrent = true)
                                                val cx = c.x - boxSize.width / 2f
                                                val cy = c.y - boxSize.height / 2f
                                                tx = cx - (cx - panX) * applied
                                                ty = cy - (cy - panY) * applied
                                            }
                                            tx += pan.x
                                            ty += pan.y
                                            if (nz <= 1.01f) {
                                                nz = 1f
                                                tx = 0f
                                                ty = 0f
                                            } else {
                                                val maxX = (nz - 1f) * boxSize.width / 2f
                                                val maxY = (nz - 1f) * boxSize.height / 2f
                                                tx = tx.coerceIn(-maxX, maxX)
                                                ty = ty.coerceIn(-maxY, maxY)
                                            }
                                            zoom = nz
                                            panX = tx
                                            panY = ty
                                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                                        }
                                    } while (event.changes.any { it.pressed })
                                }
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = zoom
                                    scaleY = zoom
                                    translationX = panX
                                    translationY = panY
                                }
                                .onSizeChanged { imgSize = it }
                                .pointerInput(page, itemCells) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        var up: androidx.compose.ui.input.pointer.PointerInputChange? = null
                                        var longPressed = false
                                        try {
                                            withTimeout(viewConfiguration.longPressTimeoutMillis) {
                                                up = waitForUpOrCancellation()
                                            }
                                        } catch (_: PointerEventTimeoutCancellationException) {
                                            longPressed = true
                                        }
                                        if (longPressed) {
                                            val c0 = cellAt(down.position)
                                            if (c0 != null && itemCells.contains(c0)) {
                                                selecting = true
                                                addCell(c0)
                                                down.consume()
                                                // 누른 채 끌면 지나간 칸이 모두 선택됨 (화면 위·아래 끝으로 가면 자동으로 스크롤)
                                                val bw = boxSize.width.toFloat()
                                                val bh = boxSize.height.toFloat()
                                                fun toOuter(q: androidx.compose.ui.geometry.Offset) = androidx.compose.ui.geometry.Offset(
                                                    bw / 2f + (q.x - bw / 2f) * zoom + panX,
                                                    bh / 2f + (q.y - bh / 2f) * zoom + panY
                                                )
                                                fun toInner(o: androidx.compose.ui.geometry.Offset) = androidx.compose.ui.geometry.Offset(
                                                    bw / 2f + (o.x - panX - bw / 2f) / zoom,
                                                    bh / 2f + (o.y - panY - bh / 2f) / zoom
                                                )
                                                val o0 = toOuter(down.position)
                                                var fingerX = o0.x
                                                var fingerY = o0.y - scrollState.value   // 화면(보이는 영역) 기준 높이
                                                var prevInner = down.position
                                                var lastScrollMs = 0L
                                                while (true) {
                                                    val ev = withTimeoutOrNull(40L) { awaitPointerEvent() }
                                                    if (ev != null) {
                                                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                                        if (!ch.pressed) break
                                                        if (ch.positionChanged()) {
                                                            val o = toOuter(ch.position)
                                                            fingerX = o.x
                                                            fingerY = o.y - scrollState.value
                                                            ch.consume()
                                                        }
                                                    }
                                                    val nowMs = System.currentTimeMillis()
                                                    val margin = 110f
                                                    val dy = if (fingerY > viewH - margin) 26f else if (fingerY < margin) -26f else 0f
                                                    if (dy != 0f && nowMs - lastScrollMs >= 16L) {
                                                        lastScrollMs = nowMs
                                                        dragScope.launch { scrollState.scrollBy(dy) }
                                                    }
                                                    val inner = toInner(androidx.compose.ui.geometry.Offset(fingerX, fingerY + scrollState.value))
                                                    // 손가락이 빨리 지나가도 중간 칸이 빠지지 않게 사이 지점도 확인
                                                    val dist = Math.hypot((inner.x - prevInner.x).toDouble(), (inner.y - prevInner.y).toDouble()).toFloat()
                                                    val stepPx = Math.max(8f, imgSize.height / vH * 29.3f / 3f)
                                                    val n = Math.ceil((dist / stepPx).toDouble()).toInt().coerceIn(1, 60)
                                                    for (k in 1..n) {
                                                        val t = k / n.toFloat()
                                                        val pt = androidx.compose.ui.geometry.Offset(
                                                            prevInner.x + (inner.x - prevInner.x) * t,
                                                            prevInner.y + (inner.y - prevInner.y) * t
                                                        )
                                                        cellAt(pt)?.let { addCell(it) }
                                                    }
                                                    prevInner = inner
                                                }
                                            }
                                        } else {
                                            val u = up
                                            if (u != null) {
                                                u.consume()
                                                val c = cellAt(u.position)
                                                if (c != null) {
                                                    if (selecting) toggleCell(c) else onCellTap(page, c)
                                                }
                                            }
                                        }
                                    }
                                }
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "가격표 미리보기",
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize()
                            )
                            // 선택된 칸을 빨갛게 표시
                            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                                for (key in selected) {
                                    if (key.first != page) continue
                                    val col = key.second % 4
                                    val row = key.second / 4
                                    val x = (15.5f + col * 43.75f) / 210f * size.width
                                    val y = (29f + row * 29.3f - vTop) / vH * size.height
                                    val w = 43.75f / 210f * size.width
                                    val h = 29.3f / vH * size.height
                                    drawRect(
                                        color = Color(0x66E53935),
                                        topLeft = androidx.compose.ui.geometry.Offset(x, y),
                                        size = androidx.compose.ui.geometry.Size(w, h)
                                    )
                                    drawRect(
                                        color = Color(0xFFE53935),
                                        topLeft = androidx.compose.ui.geometry.Offset(x, y),
                                        size = androidx.compose.ui.geometry.Size(w, h),
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------
//  프라이스카드인쇄 탭 본체
// ---------------------------------------------------------------------
@Composable
internal fun PriceCardTabContent(soundHelper: SoundAndTtsHelper) {
    val context = LocalContext.current
    val store = remember { PcStore(context) }
    val renderer = remember { PcRenderer(context) }

    var items by remember { mutableStateOf(store.loadItems()) }
    var skipped by remember { mutableStateOf(store.loadSkipped()) }
    var half by remember { mutableStateOf(store.loadHalf()) }   // 0 전체, 1 상단 반쪽, 2 하단 반쪽
    var pages by remember {
        mutableIntStateOf(
            run {
                var p = store.loadPages()
                val loaded = store.loadItems().size
                val sk = store.loadSkipped() + pcHalfBlocked(store.loadHalf())
                while (pcCapacity(p, sk) < loaded) p++
                p
            }
        )
    }
    var memory by remember { mutableStateOf(store.loadMemory()) }
    var dx by remember { mutableStateOf(store.loadDx()) }
    var dy by remember { mutableStateOf(store.loadDy()) }
    var adj by remember { mutableStateOf(store.loadAdj()) }

    var scanOn by remember { mutableStateOf(true) }
    var bannerOpen by remember { mutableStateOf(true) }
    var showPreview by remember { mutableStateOf(false) }
    var showCalib by remember { mutableStateOf(false) }
    var showPageFull by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var editRequest by remember { mutableStateOf<PcEditRequest?>(null) }
    var cellAction by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var showRange by remember { mutableStateOf(false) }
    var barcodeView by remember { mutableStateOf<String?>(null) }
    var editConfirm by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    var lastCount by remember { mutableStateOf(-1) }
    var suspectOpen by remember { mutableStateOf(false) }   // 오입력 의심 목록 창
    var fixQueue by remember { mutableStateOf(false) }      // 의심 목록에서 하나씩 고치는 중
    var fixMode by remember { mutableStateOf(false) }       // 오입력 연속 수정 모드 (세로 목록 + 뒤에서 상품조회 화면 스캔)
    var fixTotal by remember { mutableStateOf(0) }          // 이번 연속 수정에서 고칠 전체 수량
    var fixOrder by remember { mutableStateOf<List<String>>(emptyList()) }   // 수정할 바코드 순서 (맨 위가 지금 수정할 상품)
    var uncertain by remember { mutableStateOf<PcPartial?>(null) }

    var toastText by remember { mutableStateOf("") }
    var toastKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(toastKey) {
        if (toastText.isNotEmpty()) {
            delay(2300L)
            toastText = ""
        }
    }
    fun showToast(msg: String) {
        toastText = msg
        toastKey += 1
    }
    fun speak(msg: String) {
        try {
            soundHelper.speak(msg, interrupt = true)
        } catch (_: Exception) {
        }
    }

    val halfBlocked = pcHalfBlocked(half)
    val placements = remember(items, skipped, pages, half) { pcPlace(items, skipped + halfBlocked, pages) }
    val placed = remember(placements) { placements.filter { it.item != null } }
    val capacity = pcCapacity(pages, skipped + halfBlocked)

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPermission = granted
    }

    // ---- 목록 조작 ----
    fun commitItems(next: List<PriceCardItem>) {
        items = next
        store.saveItems(next)
    }

    // 0: 담김, 1: 중복, 2: 칸이 가득 참
    fun tryAdd(item: PriceCardItem): Int {
        if (items.any { it.barcode == item.barcode }) return 1
        if (items.size >= capacity) return 2
        val next = items + item
        commitItems(next)
        if (next.size >= capacity) {
            showPageFull = true
            if (half != 0) speak("반쪽 용지의 가격표 칸을 모두 채웠습니다. PDF로 저장해 주세요.")
            else speak("${pages}페이지의 가격표 칸을 모두 채웠습니다. 다음 페이지를 추가할까요?")
        }
        return 0
    }

    fun notifyDuplicate() {
        showToast("이미 등록된 바코드입니다.")
        try {
            PleasantTonePlayer.vibrateNow(context)
            PleasantTonePlayer.playSoftAlert()
        } catch (_: Exception) {
        }
        speak("중복입니다.")
    }

    // ---- 카메라 프레임 처리 ----
    val engine = remember { PcScanState() }

    // 오입력 수정 중 "중복" 대신: 화면을 다시 스캔하도록 안내하고 스캔을 계속 켜 둔다
    val lastRescanMsg = remember { LongArray(1) }
    fun askRescanScreen() {
        val t = System.currentTimeMillis()
        engine.resetAll()
        scanOn = true
        if (t - lastRescanMsg[0] < 4000L) return
        lastRescanMsg[0] = t
        showToast("상품조회 화면을 다시 스캔해주세요.")
        speak("화면을 다시 스캔해주세요.")
    }

    // 오입력 연속 수정 모드 시작: 의심 상품을 세로로 쭉 보여 주고, 상품조회 화면을 비추면 맨 위 상품부터 차례로 수정된다
    fun startFixMode() {
        val order = items.filter { pcMark(it) == 1 }.map { it.barcode }
        if (order.isEmpty()) {
            showToast("수정할 오입력 상품이 없습니다.")
            return
        }
        fixOrder = order
        fixTotal = order.size
        fixMode = true
        fixQueue = false
        suspectOpen = false
        barcodeView = null
        if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
        scanOn = true
        engine.resetAll()
        engine.verifyCode = order.first()
        engine.fixSeenMs = System.currentTimeMillis()
        engine.fixRemindMs = 0L
        engine.fixMismatchMs = 0L
        speak("상품조회 화면을 열고 바코드를 스캔해주세요.")
    }

    fun closeFixMode() {
        fixMode = false
        fixOrder = emptyList()
        engine.verifyCode = ""
        engine.resetAll()
    }

    // 의심 목록에서 고치던 중 상품조회 화면으로 수정이 끝나면 → 목록 창으로 돌아가고, 고친 상품은 목록에서 빠진다
    fun afterFixed(code: String) {
        if (fixMode) {
            val rest = fixOrder.filter { it != code }
            fixOrder = rest
            engine.fixSeenMs = System.currentTimeMillis()
            if (rest.isEmpty()) {
                fixMode = false
                engine.verifyCode = ""
                showToast("오입력 상품 ${fixTotal}개를 수정했습니다.")
                try { soundHelper.speak("오입력 상품 ${fixTotal}개를 수정했습니다.", interrupt = false) } catch (_: Exception) {}
            }
            return
        }
        if (!fixQueue) return
        fixQueue = false
        val remain = items.count { it.barcode != code && pcMark(it) == 1 }
        if (remain > 0) suspectOpen = true
        else showToast("오입력 의심 상품을 모두 수정했습니다.")
    }

    fun handleFrame(vt: MlText) {
        // 미리보기·위치보정 창이 떠 있는 동안에는 뒤의 카메라가 태그를 읽지 않는다
        if (showPageFull || editRequest != null || showPreview || showCalib) return
        val now = System.currentTimeMillis()
        val st = engine
        val plain = vt.text.replace(" ", "").replace("\u00A0", "")

        // 오입력 연속 수정 모드: 상품조회 화면이 한동안 안 보이면 비춰 달라고 안내
        if (fixMode) {
            val seenInquiry = plain.contains("운영재고") || plain.contains("매가") || plain.contains("상품조회")
            if (seenInquiry) {
                st.fixSeenMs = now
            } else if (now - st.fixSeenMs > 6000L && now - st.fixRemindMs > 10000L) {
                st.fixRemindMs = now
                showToast("상품조회 화면을 비춰주세요.")
                speak("상품조회 화면을 비춰주세요.")
            }
        }

        // 화면 전환 중 엉뚱한 바코드가 읽히는 것을 막는다
        //  - 상품이 담기거나 목록이 바뀐 직후 1.2초
        //  - 카메라가 흔들려 흐려진 프레임이 있었던 직후 0.5초
        val sig = items.hashCode()
        if (sig != st.itemsSig) {
            if (st.itemsSig != Int.MIN_VALUE) st.settleUntil = now + (if (fixMode) 300L else 1200L)
            st.itemsSig = sig
        }
        if (now < st.settleUntil || now - st.motionMs < (if (fixMode) 120L else 300L)) {
            st.scannerCode = ""
            st.cand = ""
            st.candCount = 0
            st.prodCand = ""
            st.prodCount = 0
            st.inquirySince = 0L
            if (st.blocked.isNotEmpty()) st.blockedSeenMs = now
            if (st.prodBlocked.isNotEmpty()) st.prodBlockedMs = now
            return
        }

        if (st.blocked.isNotEmpty() && now - st.blockedSeenMs > 1500L) st.blocked = ""
        if (st.prodBlocked.isNotEmpty() && now - st.prodBlockedMs > 2000L) st.prodBlocked = ""

        val textCode = pcPickCodeFromText(plain)
        val scanCode = if (st.scannerCode.isNotEmpty() && now - st.scannerMs < 800L) st.scannerCode else ""
        val inquiryWords = plain.contains("운영재고") || plain.contains("매가") || plain.contains("상품조회")
        // 연속 수정 모드에서는 상품조회 화면만 읽는다 (인쇄 용지·제품 바코드는 무시)
        if (fixMode && !inquiryWords) {
            st.cand = ""
            st.candCount = 0
            return
        }
        var labelCode = if (scanCode.isNotEmpty()) scanCode else textCode
        // 초록 띠 프라이스 가격표 / 바코드 인쇄 용지: 가격 줄(₩1,600)이 보이면 가격표로 취급
        val priceLineSeen = vt.textBlocks.flatMap { it.lines }.any { ln ->
            val t = ln.text.replace(" ", "").replace("\u00A0", "")
            t.length <= 10 && Regex("^[^\\d]{0,2}\\d{1,3}[,.]\\d{3}$").matches(t)
        }
        // 가격표·행사태그로 보이는데 바코드를 못 읽었으면: 바코드 아래(왼쪽 아래)에 인쇄된 숫자를 바코드 번호로 사용
        if (!inquiryWords && labelCode.isEmpty() && PcCropHolder.w > 0 &&
            (priceLineSeen || Regex("\\d,\\d{3}\\s*원").containsMatchIn(plain) ||
                    Regex("20\\d\\d[-.]\\d\\d[-.]\\d\\d").containsMatchIn(plain) || plain.contains("코리아세븐"))
        ) {
            labelCode = pcPrintedCode(vt, PcCropHolder.w, PcCropHolder.h)
        }
        var label = if (!inquiryWords && labelCode.isNotEmpty())
            (pcParseLabel(vt, labelCode) ?: pcParseLabelNoCode(vt)?.takeIf { it.priceWon > 0 })
        else null
        // 행사태그: 첫 번째 탭의 행사태그 인식(왼쪽 아래 바코드 숫자, 학습한 상품 목록, 하단 가격 읽기)을 그대로 사용
        var tagCode = ""
        if (!inquiryWords && (label == null || label.priceWon == 0) && PcCropHolder.w > 0) {
            val tg = try {
                parseEventTagForPriceCard(vt, labelCode, PcCropHolder.w, PcCropHolder.h, PcCropHolder.bmp)
            } catch (_: Exception) {
                null
            }
            if (tg != null) {
                val tc = pcCodeFromTag(tg.barcode)
                val useCode = if (tc.isNotEmpty()) tc else labelCode
                val tp = pcParsePrice(tg.price)
                val tn = tg.name.trim().replace(" ", "")
                val ok = useCode.isNotEmpty() && ((tn.isNotEmpty() && tp > 0) || (label == null && (tn.isNotEmpty() || tp > 0)))
                if (ok) {
                    labelCode = useCode
                    if (tc.isNotEmpty()) tagCode = tc
                    label = PcLabelInfo(tn, tg.volume.replace(" ", ""), tp)
                }
            }
        }
        // 바코드 인쇄 용지처럼 보이는데(단가 줄, 가격 표시) 글자를 못 읽은 경우도 용지로 취급
        val labelHint = !inquiryWords && labelCode.isNotEmpty() &&
                (Regex("당\\d*[,.]?\\d*원").containsMatchIn(plain) ||
                        Regex("20\\d\\d[-.]\\d\\d[-.]\\d\\d").containsMatchIn(plain) ||
                        plain.contains("코리아세븐") || plain.contains("7-eleven", true) || plain.contains("eleven.co", true) ||
                        priceLineSeen ||
                        Regex("[\u20A9#W\uFFE6]\\d{1,3}[,.]\\d{3}").containsMatchIn(plain))
        val hasContext = inquiryWords || label != null || labelHint

        // ⓪ 용지(날짜·코리아세븐·단가 줄)는 보이는데 바코드를 못 읽는 경우 → 글자 조합으로 상품명을 만들어 두고 안내
        val paperText = !inquiryWords && labelCode.isEmpty() &&
                (Regex("20\\d\\d[-.]\\d\\d[-.]\\d\\d").containsMatchIn(plain) ||
                        plain.contains("코리아세븐") || plain.contains("7-eleven", true) ||
                        priceLineSeen ||
                        Regex("당\\d*[,.]?\\d*원").containsMatchIn(plain))
        if (paperText) {
            if (st.noCodeSince == 0L) {
                st.noCodeSince = now
                st.labelName.clear(); st.labelVolume.clear(); st.labelPrice.clear()
            }
            val nc = pcParseLabelNoCode(vt)
            st.labelName.add(nc?.name)
            st.labelVolume.add(nc?.volume)
            if ((nc?.priceWon ?: 0) > 0) st.labelPrice.add(nc?.priceWon.toString())
            if (now - st.noCodeSince > 2500L && now - st.lastNoCodeMs > 15000L) {
                val nm = st.labelName.best(1, 0f, true).trim()
                if (nm.isNotEmpty()) {
                    st.lastNoCodeMs = now
                    st.pending = PcLabelInfo(
                        nm,
                        st.labelVolume.best(1, 0f).trim(),
                        st.labelPrice.best(2, 0.5f).toIntOrNull() ?: 0
                    )
                    try { PleasantTonePlayer.playScanChime() } catch (_: Exception) {}
                    showToast("상품명 입력됨: ${nm}${st.pending?.volume ?: ""} · 제품의 바코드를 스캔해 주세요")
                }
            }
            return
        } else if (labelCode.isNotEmpty() || inquiryWords) {
            st.noCodeSince = 0L
        }

        // ① 제품 자체의 바코드만 보이는 경우 → 바코드만 입력하고 직접 입력 화면으로
        if (!hasContext) {
            st.inquirySince = 0L
            val pc = if (scanCode.isNotEmpty()) scanCode else textCode
            if (pc.isEmpty()) {
                st.prodCount = 0
                return
            }
            if (pc == st.prodBlocked) {
                st.prodBlockedMs = now
                return
            }
            if (pc == st.prodCand) st.prodCount += 1 else {
                st.prodCand = pc
                st.prodCount = 1
            }
            if (st.prodCount >= 4) {
                st.prodBlocked = pc
                st.prodBlockedMs = now
                st.prodCount = 0
                st.prodCand = ""
                val idx = items.indexOfFirst { it.barcode == pc }
                if (idx >= 0 && pcIsComplete(items[idx]) && pcMark(items[idx]) != 0) {
                    askRescanScreen()
                } else if (idx >= 0 && pcIsComplete(items[idx])) {
                    notifyDuplicate()
                } else if (idx >= 0) {
                    showToast("이미 담긴 바코드입니다. 상품조회 화면을 비추면 빈 정보를 채워 줍니다.")
                } else {
                    try { PleasantTonePlayer.playScanChime() } catch (_: Exception) {}
                    val mem = memory[pc] ?: pcKnownProduct(pc)
                    val pd = st.pending
                    st.pending = null
                    editRequest = if (pd != null) {
                        PcEditRequest(-1, pc, pd.name, pd.volume, if (pd.priceWon > 0) pd.priceWon.toString() else "", "바코드인쇄 종이는 인식율이 떨어집니다. 기본정보를 임시입력 후 상품조회화면에서 화면스캔으로 수정해주세요.")
                    } else {
                        PcEditRequest(-1, pc, mem?.first ?: "", mem?.second ?: "", "",
                            if (mem == null) "바코드만 스캔되었습니다. 정보를 입력해주세요." else "")
                    }
                    if (pd == null && mem == null) speak("바코드만 스캔되었습니다. 정보를 입력해주세요.")
                }
            }
            return
        }

        // ② 상품조회 화면 또는 바코드 인쇄 용지
        st.prodCount = 0
        val code = if (tagCode.isNotEmpty()) tagCode else if (scanCode.isNotEmpty()) scanCode else if (textCode.isNotEmpty()) textCode else labelCode
        if (st.inquirySince == 0L) st.inquirySince = now

        if (code.isNotEmpty()) {
            if (code == st.blocked) {
                st.blockedSeenMs = now
                st.inquirySince = now
                return
            }
            if (code == st.cand) st.candCount += 1 else st.resetCandidate(code)

            // 연속 수정 모드: 화면의 바코드가 맨 위 상품과 다르면 안내만 하고 스캔은 계속 켜 둔다
            if (fixMode && inquiryWords && st.candCount >= 2) {
                val expected = fixOrder.firstOrNull() ?: ""
                if (expected.isNotEmpty() && code != expected) {
                    st.blocked = code
                    st.blockedSeenMs = now
                    st.resetCandidate("")
                    st.candCount = 0
                    if (now - st.fixMismatchMs > 3000L) {
                        st.fixMismatchMs = now
                        st.fixSeenMs = now
                        try {
                            PleasantTonePlayer.vibrateNow(context)
                            PleasantTonePlayer.playSoftAlert()
                        } catch (_: Exception) {
                        }
                        showToast("바코드가 일치하지 않습니다. 화면의 바코드를 스캔해주세요.")
                        speak("바코드가 일치하지 않습니다. 화면의 바코드를 스캔해주세요.")
                    }
                    return
                }
            }
            // 상품조회 화면의 바코드가 수정 중이던 가격표와 다르면: 안내 후 수정 때 보던 바코드 화면으로 돌아간다
            if (!fixMode && inquiryWords && st.verifyCode.isNotEmpty() && code.isNotEmpty() && code != st.verifyCode && st.candCount >= 3) {
                val vc = st.verifyCode
                st.verifyCode = ""
                st.resetAll()
                scanOn = false
                barcodeView = vc
                try {
                    PleasantTonePlayer.vibrateNow(context)
                    PleasantTonePlayer.playSoftAlert()
                } catch (_: Exception) {
                }
                showToast("바코드가 일치하지 않습니다. 바코드를 다시 스캔해 주세요.")
                speak("바코드가 일치하지 않습니다. 바코드를 다시 스캔해 주세요.")
                return
            }
            if (st.candCount >= (if (fixMode) 1 else if (inquiryWords) 2 else 3)) {
                val idx = items.indexOfFirst { it.barcode == code }
                val existing = if (idx >= 0) items[idx] else null
                val verifying = inquiryWords && st.verifyCode.isNotEmpty() && st.verifyCode == code
                // 정보가 다 있는 이미 담은 바코드 → 중복 알림 (진동 + 경고음 + "중복입니다")
                if (!inquiryWords && existing != null && pcIsComplete(existing) && code != st.rescanCode) {
                    if (pcMark(existing) != 0 || code == st.verifyCode) askRescanScreen() else notifyDuplicate()
                    st.blocked = code
                    st.blockedSeenMs = now
                    st.resetCandidate("")
                    st.candCount = 0
                    st.inquirySince = 0L
                    return
                }
                if (!inquiryWords) {
                    // 바코드 인쇄 용지: 바코드 + 상품명 + 용량 + ₩ 가격
                    st.labelName.add(label?.name)
                    st.labelVolume.add(label?.volume)
                    if ((label?.priceWon ?: 0) > 0) st.labelPrice.add(label?.priceWon.toString())
                    val mem0 = (if (code == st.rescanCode) null else memory[code]) ?: pcKnownProduct(code)
                    // 흔들리거나 흐린 화면의 잘못된 글자를 담지 않도록, 같은 글자가 여러 번(3회 이상, 과반) 나와야 인정
                    // 가격은 확정될 때까지 3.5초 더 읽고, 그래도 안 되면 가격 없이 담는다 (추측해서 넣지 않음)
                    val waitedLong = now - st.candStartMs > 1000L
                    val strictName = (mem0?.first ?: st.labelName.best(2, 0.34f, true)).trim()
                    // 2초가 지나도 확정이 안 되면(인식 불안정) 지금까지 읽은 글자 조합 중 가장 가까운 것으로 상품명을 만들고 바코드는 바로 등록
                    val ln = if (strictName.isNotEmpty() || !waitedLong) strictName else st.labelName.best(1, 0f, true).trim()
                    val lv = (mem0?.second ?: st.labelVolume.best(2, 0.4f)).trim()
                    val lp = st.labelPrice.best(2, 0.5f).toIntOrNull() ?: 0
                    val unstable = strictName.isEmpty() || lp <= 0
                    if ((ln.isNotEmpty() && lp > 0) || waitedLong) {
                        st.blocked = code
                        st.blockedSeenMs = now
                        st.resetCandidate("")
                        st.candCount = 0
                        st.inquirySince = 0L
                        if (existing != null) {
                            val isRescan = code == st.rescanCode
                            var merged = if (isRescan) PriceCardItem(
                                code, ln, lv.ifBlank { existing.volume }, if (lp > 0) lp else existing.priceWon
                            ) else PriceCardItem(
                                code,
                                existing.name.ifBlank { ln },
                                if (existing.name.isBlank()) existing.volume.ifBlank { lv } else existing.volume,
                                if (existing.priceWon > 0) existing.priceWon else lp
                            )
                            if (unstable) merged = merged.copy(status = 1)
                            if (isRescan) st.rescanCode = ""
                            commitItems(items.mapIndexed { i, old -> if (i == idx) merged else old })
                            try { PleasantTonePlayer.playScanChime() } catch (_: Exception) {}
                            showToast("채웠습니다: ${merged.name}${merged.volume}")
                            if (unstable) editRequest = PcEditRequest(idx, code, merged.name, merged.volume, merged.priceWon.toString(), "바코드인쇄 종이는 인식율이 떨어집니다. 기본정보를 임시입력 후 상품조회화면에서 화면스캔으로 수정해주세요.")
                        } else {
                            val newIdx = items.size
                            when (tryAdd(PriceCardItem(code, ln, lv, lp, if (unstable) 1 else 0))) {
                                0 -> {
                                    try { PleasantTonePlayer.playScanChime() } catch (_: Exception) {}
                                    if (!unstable) {
                                        showToast("담았습니다: ${ln}${lv} ₩${pcFormatWon(lp)} (${items.size}/$capacity)")
                                    } else {
                                        showToast("담았습니다: ${ln}${lv}")
                                        editRequest = PcEditRequest(newIdx, code, ln, lv, if (lp > 0) lp.toString() else "", "바코드인쇄 종이는 인식율이 떨어집니다. 기본정보를 임시입력 후 상품조회화면에서 화면스캔으로 수정해주세요.")
                                    }
                                }
                                2 -> {
                                    showToast("가격표 칸이 가득 찼습니다. 페이지를 추가해 주세요.")
                                    showPageFull = true
                                }
                                else -> {}
                            }
                        }
                        return
                    }
                } else {
                val info = parseProductInquiryScreen(vt, code)
                st.nameVoter.feed(info.name)?.let { st.name = it }
                st.volumeVoter.feed(info.volume)?.let { st.volume = it }
                st.priceVoter.feed(info.price)?.let { st.price = it }

                val mem = memory[code]
                val screenName = (mem?.first ?: st.name).trim()
                val screenVolume = (mem?.second ?: st.volume).trim()
                val won = pcParsePrice(st.price)

                if (existing != null) {
                    // 상품조회 화면 기준으로 비교 → 다른 부분은 화면 값으로 모두 변경
                    val sName = st.name.trim()
                    val sVol = st.volume.trim()
                    if (sName.isNotEmpty() && won > 0) {
                        // 의심·수기입력 카드를 상품조회 화면으로 확인하면 "수정완료"
                        val toFixed = pcMark(existing) != 0
                        if (verifying) st.verifyCode = ""
                        val updated = PriceCardItem(
                            code, sName, if (sVol.isNotEmpty()) sVol else existing.volume, won,
                            if (toFixed) 3 else 0
                        )
                        st.blocked = code
                        st.blockedSeenMs = now
                        st.resetCandidate("")
                        st.candCount = 0
                        st.inquirySince = 0L
                        if (updated.copy(status = existing.status) == existing && existing.status == updated.status) {
                            if (verifying) {
                                showToast("바코드가 일치합니다. 수정되었습니다.")
                                speak("바코드가 일치합니다. 수정되었습니다.")
                            } else notifyDuplicate()
                        } else if (updated.copy(status = existing.status) == existing) {
                            commitItems(items.mapIndexed { i, old -> if (i == idx) updated else old })
                            try { PleasantTonePlayer.playScanChime() } catch (_: Exception) {}
                            showToast("수정완료: ${updated.name}${updated.volume} ₩${pcFormatWon(updated.priceWon)}")
                            speak(if (fixMode) "완료" else if (verifying) "바코드가 일치합니다. 수정되었습니다." else "수정완료")
                            store.remember(code, updated.name, updated.volume); memory = store.loadMemory()
                            afterFixed(code)
                        } else {
                            val changed = ArrayList<String>()
                            if (updated.name != existing.name) changed.add("상품명")
                            if (updated.volume != existing.volume) changed.add("용량")
                            if (updated.priceWon != existing.priceWon) changed.add("가격")
                            commitItems(items.mapIndexed { i, old -> if (i == idx) updated else old })
                            try { PleasantTonePlayer.playScanChime() } catch (_: Exception) {}
                            showToast((if (toFixed) "수정완료" else "상품조회 화면 기준으로 변경") + ": ${changed.joinToString("·")} → ${updated.name}${updated.volume} ₩${pcFormatWon(updated.priceWon)}")
                            speak(if (fixMode) "완료" else if (verifying) "바코드가 일치합니다. 수정되었습니다." else if (toFixed) "수정완료" else "상품조회 화면 기준으로 정보를 변경했습니다.")
                            if (toFixed) { store.remember(code, updated.name, updated.volume); memory = store.loadMemory(); afterFixed(code) }
                        }
                        return
                    } else if (pcIsComplete(existing) && now - st.candStartMs > 2500L) {
                        if (pcMark(existing) != 0 || fixQueue || code == st.verifyCode) askRescanScreen() else notifyDuplicate()
                        st.blocked = code
                        st.blockedSeenMs = now
                        st.resetCandidate("")
                        st.candCount = 0
                        st.inquirySince = 0L
                        return
                    }
                } else if (screenName.isNotEmpty() && won > 0) {
                    val item = PriceCardItem(code, screenName, screenVolume, won)
                    st.blocked = code
                    st.blockedSeenMs = now
                    st.resetCandidate("")
                    st.candCount = 0
                    st.inquirySince = 0L
                    when (tryAdd(item)) {
                        0 -> {
                            try { PleasantTonePlayer.playScanChime() } catch (_: Exception) {}
                            showToast("담았습니다: ${screenName}${screenVolume} (${items.size}/$capacity)")
                        }
                        2 -> {
                            showToast("가격표 칸이 가득 찼습니다. 페이지를 추가해 주세요.")
                            showPageFull = true
                        }
                        else -> {}
                    }
                    return
                }
                }
            }
        }

        // 일정 시간 확정이 안 되면 → 다시 스캔 음성 + 직접 입력 안내
        if (now - st.inquirySince > 8000L && now - st.lastUncertainMs > 20000L && uncertain == null) {
            st.lastUncertainMs = now
            uncertain = PcPartial(st.cand, st.name, st.volume, st.price)
        }
    }

    val frameState = rememberUpdatedState({ vt: MlText -> handleFrame(vt) })
    val onTextCallback: (MlText) -> Unit = { vt -> frameState.value(vt) }
    val onBarcodeCallback: (String) -> Unit = { raw ->
        val clean = if (raw.length == 13 && isValidEan13(raw)) raw
        else if (raw.length == 12 && isValidUpcA(raw)) raw
        else if (raw.length == 8 && pcValidEan8(raw)) raw
        else ""
        if (clean.isNotEmpty()) {
            engine.scannerCode = clean
            engine.scannerMs = System.currentTimeMillis()
        }
    }

    // ---- 저장 / 공유 ----
    var pendingBytes by remember { mutableStateOf<ByteArray?>(null) }
    val createDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        val bytes = pendingBytes
        if (uri != null && bytes != null) {
            if (pcWriteToUri(context, uri, bytes)) showToast("PDF 파일을 저장했습니다.")
            else showToast("PDF 저장에 실패했습니다.")
        }
        pendingBytes = null
    }

    fun buildPdfBytes(): ByteArray? {
        val last = placed.maxOfOrNull { it.page } ?: return null
        return renderer.buildPdf(placements, last, dx, dy, adj)
    }

    fun incompleteCount(): Int = items.count { !pcIsComplete(it) }

    fun doSave() {
        if (incompleteCount() > 0) {
            showToast("상품명·가격이 비어 있는 가격표가 ${incompleteCount()}개 있습니다. 먼저 채워 주세요.")
            return
        }
        val bytes = buildPdfBytes()
        if (bytes == null) {
            showToast("PDF를 만들지 못했습니다.")
            return
        }
        val name = pcFileName()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (pcSaveToDownloads(context, bytes, name)) showToast("다운로드 폴더에 저장했습니다: $name")
            else showToast("PDF 저장에 실패했습니다.")
        } else {
            pendingBytes = bytes
            createDocLauncher.launch(name)
        }
    }

    fun doShare() {
        if (incompleteCount() > 0) {
            showToast("상품명·가격이 비어 있는 가격표가 ${incompleteCount()}개 있습니다. 먼저 채워 주세요.")
            return
        }
        val bytes = buildPdfBytes()
        if (bytes == null) {
            showToast("PDF를 만들지 못했습니다.")
            return
        }
        if (!pcSharePdf(context, bytes, pcFileName())) showToast("공유 화면을 열지 못했습니다.")
    }

    // ================= 화면 =================
    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {

            // 상단 경고 문구
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = PcSoftOrange,
                border = BorderStroke(1.2.dp, PcOrange),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { bannerOpen = !bannerOpen },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "⚠ 인쇄 전 꼭 읽어 주세요",
                            fontSize = 12.sp, fontWeight = FontWeight.Black, color = PcRed,
                            modifier = Modifier.weight(1f)
                        )
                        Text(if (bannerOpen) "접기 ▲" else "펼치기 ▼", fontSize = 10.sp, color = PcTextSub)
                    }
                    if (bannerOpen) {
                        val lines = listOf(
                            "• 휴대폰에서 바로 인쇄하는 기능은 없습니다. (PDF파일로 저장됨)",
                            "• 저장한 PDF는 프린터가 연결된 SC PC나 개인 프린터가 연결된 PC에서 출력해야 합니다. (카카오톡·메일 등으로 PC에 보내 인쇄)",
                            "• 프린터 모델과 용지 급지 상태에 따라 인쇄 위치가 틀어질 수 있습니다. (위치 보정 가능)",
                            "• 인쇄할 때 반드시 '실제 크기(100%)'로 출력하세요. (용지에 맞춤 X)",
                            "• 바코드인쇄 종이는 인식율이 떨어질 수 있습니다. (상품조회 화면 스캔으로 수정 가능)",
                            "• 테스트한 프린터: 삼성 SL-M2035W",
                            "• 초록 띠가 미리 인쇄된 A4 32칸(4열×8줄) 전용 용지에 인쇄합니다."
                        )
                        for (l in lines) {
                            Text(l, fontSize = 10.sp, color = PcTextDark, lineHeight = 13.sp)
                        }
                    }
                }
            }

            // 카메라
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(PcTextDark)
                    .border(3.dp, PcGreen, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (scanOn && hasCameraPermission && !fixMode) {
                    PcCameraView(onText = onTextCallback, onBarcode = onBarcodeCallback, onMotion = { engine.motionMs = System.currentTimeMillis() })
                    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                        val l = size.width * PC_GUIDE_LEFT
                        val t = size.height * PC_GUIDE_TOP
                        val r = size.width * PC_GUIDE_RIGHT
                        val bt = size.height * PC_GUIDE_BOTTOM
                        val dim = Color.Black.copy(alpha = 0.45f)
                        drawRect(dim, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Size(size.width, t))
                        drawRect(dim, androidx.compose.ui.geometry.Offset(0f, bt), androidx.compose.ui.geometry.Size(size.width, size.height - bt))
                        drawRect(dim, androidx.compose.ui.geometry.Offset(0f, t), androidx.compose.ui.geometry.Size(l, bt - t))
                        drawRect(dim, androidx.compose.ui.geometry.Offset(r, t), androidx.compose.ui.geometry.Size(size.width - r, bt - t))
                        drawRect(
                            color = Color(0xFF4ADE80),
                            topLeft = androidx.compose.ui.geometry.Offset(l, t),
                            size = androidx.compose.ui.geometry.Size(r - l, bt - t),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5f)
                        )
                    }
                } else if (!hasCameraPermission) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("카메라 권한이 필요합니다.", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        PcSmallButton("📷 카메라 권한 허용", Modifier.width(170.dp)) {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    }
                } else {
                    Text("스캔이 꺼져 있습니다.", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 4.dp),
                    shape = RoundedCornerShape(9.dp),
                    color = PcGreenDark.copy(alpha = 0.88f)
                ) {
                    Text(
                        "초록 틀 안에 상품조회 화면·인쇄 용지를 맞춰 주세요",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black
                    )
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clickable {
                            scanOn = !scanOn
                            engine.resetAll()
                        },
                    shape = RoundedCornerShape(9.dp),
                    color = (if (scanOn) PcOrange else PcGreen).copy(alpha = 0.94f)
                ) {
                    Text(
                        if (scanOn) "스캔 끄기" else "스캔 켜기",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black
                    )
                }
            }

            // 현황 + 도구
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "담은 가격표 ${items.size} / ${capacity}칸 · ${pages}페이지" + (if (half == 1) " · 상단 반쪽" else if (half == 2) " · 하단 반쪽" else ""),
                    fontSize = 12.sp, fontWeight = FontWeight.Black, color = PcTextDark,
                    modifier = Modifier.weight(1f)
                )
                val suspectCount = items.count { pcMark(it) == 1 }
                if (suspectCount > 0) {
                    PcSmallButton("의심 $suspectCount", Modifier.width(74.dp), filled = false) { startFixMode() }
                }
                PcSmallButton("미리보기", Modifier.width(74.dp)) { showPreview = true }
                PcSmallButton("직접 입력", Modifier.width(74.dp), filled = false) {
                    editRequest = PcEditRequest(-1, "", "", "", "")
                }
            }

            // 목록
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.White,
                border = BorderStroke(1.dp, PcBorderMint),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (items.isEmpty()) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Text(
                            "아직 담은 가격표가 없습니다.\n상품조회 화면을 카메라로 비춰 주세요.",
                            fontSize = 12.sp, color = PcTextSub, textAlign = TextAlign.Center
                        )
                    }
                } else {
                    // 새로 담으면 목록이 맨 아래(방금 담은 가격표)로 따라 내려간다
                    LaunchedEffect(items.size) {
                        if (lastCount >= 0 && items.size > lastCount && items.isNotEmpty()) {
                            try { listState.animateScrollToItem(items.lastIndex) } catch (_: Exception) {}
                        }
                        lastCount = items.size
                    }
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(items) { index, item ->
                            val pl = placed.getOrNull(index)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerInput(item.barcode, item.status, item.name, item.priceWon) {
                                        detectTapGestures(
                                            onTap = {
                                                if (!pcIsComplete(item)) {
                                                    barcodeView = item.barcode
                                                } else {
                                                    editConfirm = item.barcode
                                                }
                                            },
                                            // 두 번 터치: 오입력 표시 / 해제
                                            onDoubleTap = {
                                                if (item.status == 1) {
                                                    commitItems(items.map { if (it.barcode == item.barcode) it.copy(status = 0) else it })
                                                    showToast("오입력 표시를 해제했습니다.")
                                                } else if (pcMark(item) == 1) {
                                                    showToast("글자 모양으로 자동 감지된 의심입니다. 수정하면 표시가 사라집니다.")
                                                } else if (item.name.isBlank()) {
                                                    showToast("상품명이 없는 카드는 표시할 수 없습니다.")
                                                } else {
                                                    commitItems(items.map { if (it.barcode == item.barcode) it.copy(status = 1) else it })
                                                    showToast("오입력 의심으로 표시했습니다. (두 번 터치)")
                                                }
                                            }
                                        )
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(shape = RoundedCornerShape(8.dp), color = PcSoftGreen) {
                                    Text(
                                        if (pl != null) "${pl.page + 1}p ${pl.cell + 1}" else "-",
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                        fontSize = 10.sp, fontWeight = FontWeight.Black, color = PcGreenDark
                                    )
                                }
                                val mk = pcMark(item)
                                val sus = mk != 0
                                val hiC = when (mk) { 1 -> Color(0x66FF2D2D); 2 -> Color(0xAAC8FF00); else -> Color(0x551E7BE1) }
                                val circC = when (mk) { 1 -> Color(0xFFE11E1E); 2 -> Color(0xFFA6EB00); else -> Color(0xFF1E7BE1) }
                                val badge = when (mk) { 1 -> "오입력\n의심"; 2 -> "수기\n입력"; else -> "수정\n완료" }
                                Box(modifier = Modifier.weight(1f).padding(top = if (sus) 8.dp else 0.dp)) {
                                    Column {
                                        Text(
                                            if (item.name.isBlank()) "(상품명 미입력 · 상품조회 화면을 비추면 자동 입력)" else pcJoin(item.name, item.volume),
                                            modifier = if (sus) Modifier
                                                .background(hiC, RoundedCornerShape(4.dp))
                                                .padding(start = 22.dp, end = 4.dp) else Modifier,
                                            fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                            color = if (item.name.isBlank()) PcOrange else PcTextDark,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis
                                        )
                                        Text(item.barcode, fontSize = 10.sp, color = PcTextSub)
                                    }
                                    if (sus) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .offset(x = (-2).dp, y = (-9).dp)
                                                .size(30.dp)
                                                .background(circC, androidx.compose.foundation.shape.CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                badge, fontSize = 7.sp, lineHeight = 8.sp,
                                                fontWeight = FontWeight.Black, color = if (mk == 2) Color(0xFF1E3200) else Color.White,
                                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                            )
                                        }
                                    }
                                }
                                Text(
                                    if (item.priceWon > 0) "₩" + pcFormatWon(item.priceWon) else "가격 미입력",
                                    fontSize = if (item.priceWon > 0) 13.sp else 10.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (item.priceWon > 0) PcTextDark else PcOrange
                                )
                                Text(
                                    "✕",
                                    modifier = Modifier
                                        .clickable {
                                            commitItems(items.filterIndexed { i, _ -> i != index })
                                        }
                                        .padding(6.dp),
                                    fontSize = 14.sp, fontWeight = FontWeight.Black, color = PcRed
                                )
                            }
                        }
                    }
                }
            }

            // 하단 버튼
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PcSmallButton("📄 PDF 저장", Modifier.weight(1.2f), enabled = items.isNotEmpty()) { doSave() }
                PcSmallButton("📤 공유", Modifier.weight(1f), enabled = items.isNotEmpty()) { doShare() }
                PcSmallButton("위치보정", Modifier.weight(1f), filled = false) { showCalib = true }
                PcSmallButton("전체삭제", Modifier.weight(1f), enabled = items.isNotEmpty(), filled = false) { confirmClear = true }
            }
        }

        // 아래쪽에 잠깐 떴다가 사라지는 안내
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 54.dp, start = 12.dp, end = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // 인식이 불확실할 때: 화면을 가리지 않는 안내 + 직접 입력 / 다시 스캔
            AnimatedVisibility(visible = uncertain != null, enter = fadeIn(), exit = fadeOut()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF263238),
                    shadowElevation = 6.dp
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "인식이 불확실합니다. 직접 입력하시겠습니까?",
                            color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PcSmallButton("직접 입력", Modifier.width(84.dp)) {
                                val u = uncertain
                                uncertain = null
                                editRequest = PcEditRequest(
                                    -1, u?.barcode ?: "", u?.name ?: "", u?.volume ?: "",
                                    (u?.price ?: "").filter { it.isDigit() }
                                )
                            }
                            PcSmallButton("다시 스캔", Modifier.width(84.dp), filled = false) {
                                uncertain = null
                                engine.resetAll()
                                speak("다시 스캔해 주세요.")
                            }
                            PcSmallButton("닫기", Modifier.width(64.dp), filled = false) {
                                uncertain = null
                            }
                        }
                    }
                }
            }
            AnimatedVisibility(visible = toastText.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
                Surface(shape = RoundedCornerShape(20.dp), color = Color(0xE6263238)) {
                    Text(
                        toastText,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }

    // ================= 대화상자들 =================
    if (showPreview) {
        PcPreviewDialog(
            renderer = renderer,
            placements = placements,
            pages = pages,
            dx = dx,
            dy = dy,
            adj = adj,
            half = half,
            onHalf = { h ->
                if (h != half) {
                    val cap = pcCapacity(pages, skipped + pcHalfBlocked(h))
                    if (items.size > cap) {
                        showToast("담은 가격표가 ${items.size}개라 ${if (h == 0) "전체" else "반쪽"} 용지(${cap}칸)에 다 들어가지 않습니다. 먼저 목록을 줄여 주세요.")
                    } else {
                        half = h
                        store.saveHalf(h)
                        showToast(when (h) { 1 -> "상단 반쪽(1~4줄) 용지로 바꿨습니다."; 2 -> "하단 반쪽(5~8줄) 용지로 바꿨습니다."; else -> "전체 용지로 바꿨습니다." })
                    }
                }
            },
            onCellTap = { p, c -> cellAction = Pair(p, c) },
            onRange = { showRange = true },
            onDeleteCells = { cells ->
                val idx = HashSet<Int>()
                placed.forEachIndexed { i, pl -> if (cells.contains(Pair(pl.page, pl.cell))) idx.add(i) }
                if (idx.isNotEmpty()) commitItems(items.filterIndexed { i, _ -> !idx.contains(i) })
            },
            onClearAll = { confirmClear = true },
            onDismiss = { showPreview = false }
        )
    }

    if (showRange) {
        PcRangeDialog(
            skipped = skipped,
            // 새로 가려질 칸(1페이지)에 이미 들어 있는 가격표 개수
            affected = { newly -> placed.count { it.page == 0 && newly.contains(it.cell) } },
            onApply = { next ->
                val newly = next - skipped
                // 새로 가려질 칸에 있던 가격표는 목록에서 빼고(이미 인쇄한 것), 나머지는 제자리에 둔다
                val removeIdx = HashSet<Int>()
                placed.forEachIndexed { i, pl -> if (pl.page == 0 && newly.contains(pl.cell)) removeIdx.add(i) }
                val remain = items.filterIndexed { i, _ -> !removeIdx.contains(i) }
                if (remain.size > pcCapacity(pages, next + halfBlocked)) {
                    showToast("이미 담은 가격표가 많아 표시할 수 없습니다. 먼저 목록을 줄이거나 페이지를 추가하세요.")
                    false
                } else {
                    if (removeIdx.isNotEmpty()) commitItems(remain)
                    skipped = next
                    store.saveSkipped(next)
                    true
                }
            },
            onDismiss = { showRange = false }
        )
    }

    val ca = cellAction
    if (ca != null) {
        val pl = placements.firstOrNull { it.page == ca.first && it.cell == ca.second }
        val itemIndex = placed.indexOfFirst { it.page == ca.first && it.cell == ca.second }
        PcDialogFrame(onDismiss = { cellAction = null }) {
            Text("${ca.first + 1}페이지 ${ca.second + 1}번 칸", fontSize = 15.sp, fontWeight = FontWeight.Black, color = PcTextDark)
            if (pl?.item != null && itemIndex >= 0) {
                val it0 = pl.item
                Text(pcJoin(it0.name, it0.volume) + "  ₩" + pcFormatWon(it0.priceWon), fontSize = 12.sp, color = PcTextSub)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    PcSmallButton("수정", Modifier.weight(1f)) {
                        cellAction = null
                        editRequest = PcEditRequest(itemIndex, it0.barcode, it0.name, it0.volume, it0.priceWon.toString())
                    }
                    PcSmallButton("삭제", Modifier.weight(1f), filled = false) {
                        commitItems(items.filterIndexed { i, _ -> i != itemIndex })
                        cellAction = null
                    }
                }
            } else if (pl != null && ca.first == 0) {
                val isBlocked = pl.blocked
                Text(
                    if (isBlocked) "이 칸은 '사용한 칸'으로 표시되어 있습니다." else "이미 사용한 칸이면 표시해 두세요. 가격표가 이 칸을 건너뛰고 채워집니다.",
                    fontSize = 12.sp, color = PcTextSub
                )
                PcSmallButton(if (isBlocked) "사용한 칸 표시 해제" else "사용한 칸으로 표시", Modifier.fillMaxWidth()) {
                    val next = if (isBlocked) skipped - ca.second else skipped + ca.second
                    if (items.size > pcCapacity(pages, next + halfBlocked)) {
                        showToast("이미 담은 가격표가 많아 표시할 수 없습니다. 먼저 목록을 줄이거나 페이지를 추가하세요.")
                    } else {
                        skipped = next
                        store.saveSkipped(next)
                    }
                    cellAction = null
                }
            } else {
                Text("빈 칸입니다.", fontSize = 12.sp, color = PcTextSub)
            }
            PcSmallButton("닫기", Modifier.fillMaxWidth(), filled = false) { cellAction = null }
        }
    }

    val er = editRequest
    if (er != null) {
        PcEditDialog(
            request = er,
            existingBarcodes = items.map { it.barcode },
            onSpeak = { speak(it) },
            onRescan = { code ->
                editRequest = null
                if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
                scanOn = true
                engine.resetAll()
                engine.verifyCode = ""
                engine.rescanCode = code
                speak("다시 스캔해 주세요.")
                showToast("가격표나 인쇄 용지를 다시 비춰 주세요.")
            },
            onSave = { req, newItem ->
                if (req.index >= 0) {
                    val next = items.mapIndexed { i, old -> if (i == req.index) newItem else old }
                    commitItems(next)
                    showToast("수정했습니다.")
                } else {
                    when (tryAdd(newItem)) {
                        0 -> showToast("담았습니다: ${newItem.name}${newItem.volume}")
                        2 -> {
                            showToast("가격표 칸이 가득 찼습니다. 페이지를 추가해 주세요.")
                            showPageFull = true
                        }
                        else -> {}
                    }
                }
                // 고친 이름/용량은 같은 바코드를 다시 비출 때 사용하도록 기억
                if (newItem.name.isNotBlank()) {
                    store.remember(newItem.barcode, newItem.name, newItem.volume)
                    memory = store.loadMemory()
                }
                engine.resetAll()
                editRequest = null
            },
            onDismiss = { editRequest = null }
        )
    }

    val ec = editConfirm
    if (ec != null) {
        val eItem = items.firstOrNull { it.barcode == ec }
        if (eItem == null) {
            editConfirm = null
        } else {
            PcDialogFrame(onDismiss = { editConfirm = null }) {
                Text("수정하시겠습니까?", fontSize = 16.sp, fontWeight = FontWeight.Black, color = PcTextDark)
                Text(
                    pcJoin(eItem.name, eItem.volume) + "  ₩" + pcFormatWon(eItem.priceWon) + "\n" + eItem.barcode,
                    fontSize = 12.sp, color = PcTextSub
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    PcSmallButton("수정", Modifier.weight(1f)) {
                        editConfirm = null
                        barcodeView = eItem.barcode
                    }
                    PcSmallButton("닫기", Modifier.weight(1f), filled = false) { editConfirm = null }
                }
            }
        }
    }

    // 연속 수정 모드: 맨 위 상품의 바코드를 기준으로 상품조회 화면과 비교
    val fixTop = fixOrder.firstOrNull()
    LaunchedEffect(fixMode) {
        PcCropHolder.gapMs = if (fixMode) 30L else 100L
    }
    DisposableEffect(Unit) {
        onDispose { PcCropHolder.gapMs = 100L }
    }
    LaunchedEffect(fixMode, fixTop) {
        if (fixMode) engine.verifyCode = fixTop ?: ""
    }
    if (fixMode) {
        val fixList = fixOrder.mapNotNull { c -> items.firstOrNull { it.barcode == c } }
        if (fixList.isEmpty()) {
            closeFixMode()
        } else {
            PcFixModeScreen(
                renderer = renderer,
                list = fixList,
                cameraOk = hasCameraPermission,
                camera = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(PcTextDark)
                            .border(3.dp, PcGreen, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (hasCameraPermission) {
                            PcCameraView(onText = onTextCallback, onBarcode = onBarcodeCallback, onMotion = { engine.motionMs = System.currentTimeMillis() })
                            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                                val l = size.width * PC_GUIDE_LEFT
                                val t = size.height * PC_GUIDE_TOP
                                val r = size.width * PC_GUIDE_RIGHT
                                val bt = size.height * PC_GUIDE_BOTTOM
                                val dim = Color.Black.copy(alpha = 0.45f)
                                drawRect(dim, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Size(size.width, t))
                                drawRect(dim, androidx.compose.ui.geometry.Offset(0f, bt), androidx.compose.ui.geometry.Size(size.width, size.height - bt))
                                drawRect(dim, androidx.compose.ui.geometry.Offset(0f, t), androidx.compose.ui.geometry.Size(l, bt - t))
                                drawRect(dim, androidx.compose.ui.geometry.Offset(r, t), androidx.compose.ui.geometry.Size(size.width - r, bt - t))
                                drawRect(
                                    color = Color(0xFF4ADE80),
                                    topLeft = androidx.compose.ui.geometry.Offset(l, t),
                                    size = androidx.compose.ui.geometry.Size(r - l, bt - t),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5f)
                                )
                            }
                        } else {
                            Text("카메라 권한이 필요합니다.", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Surface(
                            modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp),
                            shape = RoundedCornerShape(9.dp),
                            color = PcGreenDark.copy(alpha = 0.88f)
                        ) {
                            Text(
                                "초록 틀 안에 상품조회 화면을 맞춰 주세요",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black
                            )
                        }
                    }
                },
                onAskCamera = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                onSkip = {
                    if (fixOrder.size > 1) {
                        fixOrder = fixOrder.drop(1) + fixOrder.first()
                        engine.fixSeenMs = System.currentTimeMillis()
                        showToast("건너뛰었습니다. 맨 아래로 보냈습니다.")
                    }
                },
                onClose = { closeFixMode() }
            )
        }
    }

    // 오입력 의심 목록: 하나씩 눌러 바코드를 띄우고 → 상품조회 화면을 비추면 수정되고 목록에서 사라진다
    if (suspectOpen) {
        val list = items.filter { pcMark(it) == 1 }
        if (list.isEmpty()) {
            suspectOpen = false
        } else {
            PcDialogFrame(onDismiss = { suspectOpen = false }) {
                Text("오입력 의심 ${list.size}개", fontSize = 16.sp, fontWeight = FontWeight.Black, color = PcTextDark)
                Text(
                    "상품을 누르면 바코드가 뜹니다. POS에서 바코드를 찍고 [상품조회 스캔]으로 상품조회 화면을 비추면 수정되고 이 목록에서 빠집니다.",
                    fontSize = 11.sp, color = PcTextSub
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (it1 in list) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0x33FF2D2D), RoundedCornerShape(8.dp))
                                .clickable {
                                    suspectOpen = false
                                    fixQueue = true
                                    barcodeView = it1.barcode
                                }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pcJoin(it1.name, it1.volume), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PcTextDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(it1.barcode, fontSize = 10.sp, color = PcTextSub)
                            }
                            Text(if (it1.priceWon > 0) "₩" + pcFormatWon(it1.priceWon) else "가격 미입력", fontSize = 12.sp, fontWeight = FontWeight.Black, color = PcTextDark)
                        }
                    }
                }
                PcSmallButton("닫기", Modifier.fillMaxWidth(), filled = false) { suspectOpen = false }
            }
        }
    }

    val bv = barcodeView
    if (bv != null) {
        val bi = items.indexOfFirst { it.barcode == bv }
        if (bi < 0) {
            barcodeView = null
        } else {
            val bItem = items[bi]
            PcBarcodeDialog(
                renderer = renderer,
                item = bItem,
                onScan = {
                    barcodeView = null
                    if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
                    scanOn = true
                    engine.resetAll()
                    engine.verifyCode = bItem.barcode
                    speak("상품조회 화면을 비춰 주세요.")
                    showToast("상품조회 화면을 비추면 자동으로 채워집니다.")
                },
                onRescan = {
                    barcodeView = null
                    if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
                    scanOn = true
                    engine.resetAll()
                    engine.rescanCode = bItem.barcode
                    engine.verifyCode = ""
                    speak("바코드 인쇄 용지를 비춰 주세요.")
                    showToast("바코드 인쇄 용지를 비추면 다시 읽어 덮어씁니다.")
                },
                onMarkSuspect = null,
                onEdit = {
                    barcodeView = null
                    engine.verifyCode = ""
                    fixQueue = false
                    editRequest = PcEditRequest(bi, bItem.barcode, bItem.name, bItem.volume, bItem.priceWon.toString())
                },
                onDismiss = {
                    barcodeView = null
                    engine.verifyCode = ""
                    if (fixQueue) {
                        fixQueue = false
                        suspectOpen = true
                    }
                }
            )
        }
    }

    if (showPageFull && half != 0) {
        PcDialogFrame(onDismiss = { showPageFull = false; engine.resetAll() }) {
            Text("반쪽 용지가 가득 찼습니다", fontSize = 16.sp, fontWeight = FontWeight.Black, color = PcTextDark)
            Text(
                "반쪽 인쇄 기능은 페이지 넘김 기능이 없으니, 칸을 모두 채우면 PDF로 저장 후 다음 사용하실 페이지를 선택하시기 바랍니다.",
                fontSize = 13.sp, color = PcTextDark
            )
            PcSmallButton("확인", Modifier.fillMaxWidth()) {
                showPageFull = false
                engine.resetAll()
            }
        }
    } else if (showPageFull) {
        PcDialogFrame(onDismiss = { showPageFull = false }) {
            Text("${pages}페이지가 가득 찼습니다", fontSize = 16.sp, fontWeight = FontWeight.Black, color = PcTextDark)
            Text(
                "${pages}페이지의 가격표 칸을 모두 채웠습니다. ${pages + 1}페이지를 추가하시겠습니까?",
                fontSize = 13.sp, color = PcTextDark
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                PcSmallButton("여기까지", Modifier.weight(1f), filled = false) {
                    showPageFull = false
                    engine.resetAll()
                }
                PcSmallButton("${pages + 1}페이지 추가", Modifier.weight(1f)) {
                    pages += 1
                    store.savePages(pages)
                    showPageFull = false
                    engine.resetAll()
                    showToast("${pages}페이지를 추가했습니다.")
                }
            }
        }
    }

    if (showCalib) {
        PcCalibDialog(
            dx = dx,
            dy = dy,
            adj = adj,
            onAdj = { na -> adj = na; store.saveAdj(na) },
            onChange = { nx, ny ->
                dx = nx
                dy = ny
                store.saveCalib(nx, ny)
            },
            onDismiss = { showCalib = false }
        )
    }

    if (confirmClear) {
        PcDialogFrame(onDismiss = { confirmClear = false }) {
            Text("담은 가격표를 모두 지울까요?", fontSize = 15.sp, fontWeight = FontWeight.Black, color = PcTextDark)
            Text("목록과 추가한 페이지가 초기화됩니다. (사용한 칸 표시와 위치 보정은 그대로 유지)", fontSize = 12.sp, color = PcTextSub)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                PcSmallButton("취소", Modifier.weight(1f), filled = false) { confirmClear = false }
                PcSmallButton("모두 삭제", Modifier.weight(1f)) {
                    commitItems(emptyList())
                    pages = 1
                    store.savePages(1)
                    confirmClear = false
                    engine.resetAll()
                }
            }
        }
    }
}


// ---------------------------------------------------------------------
//  한 상품만 스캔하는 창 (폐기달력 등 다른 화면에서 사용)
//   mode 0: 상품 스캔 - 행사태그, 가격표, 바코드인쇄 용지, 상품 바코드, 상품조회 화면 모두 읽는다
//   mode 1: 상품조회 화면으로 수정 - expectedCode 가 있으면 화면의 바코드가 같아야 한다
// ---------------------------------------------------------------------
private class PcQuickState {
    var scannerCode = ""
    var scannerMs = 0L
    var cand = ""
    var candCount = 0
    var candStartMs = 0L
    var prodCand = ""
    var prodCount = 0
    val names = PcTally()
    val volumes = PcTally()
    val nameVoter = StableVoter(2)
    val volumeVoter = StableVoter(2)
    var name = ""
    var volume = ""
    @Volatile var motionMs = 0L
    var seenMs = 0L
    var remindMs = 0L
    var mismatchMs = 0L
    @Volatile var done = false

    fun resetCandidate(code: String) {
        cand = code
        candCount = 1
        candStartMs = System.currentTimeMillis()
        names.clear()
        volumes.clear()
        nameVoter.reset()
        volumeVoter.reset()
        name = ""
        volume = ""
    }
}

@Composable
internal fun PcQuickScanDialog(
    mode: Int,
    expectedCode: String,
    soundHelper: SoundAndTtsHelper,
    onResult: (String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val store = remember { PcStore(context) }
    val memory = remember { store.loadMemory() }
    val st = remember { PcQuickState() }
    val barcodeImg = remember(expectedCode, mode) {
        if (mode == 1 && expectedCode.length >= 8) {
            try {
                pcBarcodeBitmap(context, expectedCode).asImageBitmap()
            } catch (_: Exception) {
                null
            }
        } else null
    }
    var status by remember {
        mutableStateOf(
            if (mode == 1) "상품조회 화면을 초록 틀에 맞춰 주세요."
            else "태그나 상품 바코드를 초록 틀에 맞춰 주세요."
        )
    }
    var hasCam by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> hasCam = ok }

    LaunchedEffect(Unit) {
        st.seenMs = System.currentTimeMillis()
        if (!hasCam) launcher.launch(Manifest.permission.CAMERA)
        PcCropHolder.gapMs = 50L
    }
    DisposableEffect(Unit) {
        onDispose { PcCropHolder.gapMs = 100L }
    }

    fun speak(msg: String) {
        try {
            soundHelper.speak(msg, interrupt = true)
        } catch (_: Exception) {
        }
    }

    fun finish(code: String, name: String, volume: String, learn: Boolean) {
        if (st.done) return
        st.done = true
        if (learn && name.isNotEmpty()) {
            try {
                store.remember(code, name, volume)
            } catch (_: Exception) {
            }
        }
        try {
            PleasantTonePlayer.playScanChime()
        } catch (_: Exception) {
        }
        Handler(Looper.getMainLooper()).post { onResult(code, name, volume) }
    }

    fun handle(vt: MlText) {
        if (st.done) return
        val now = System.currentTimeMillis()
        val plain = vt.text.replace(" ", "").replace("\u00A0", "")
        val inquiry = plain.contains("운영재고") || plain.contains("매가") || plain.contains("상품조회")

        if (mode == 1) {
            if (inquiry) {
                st.seenMs = now
            } else if (now - st.seenMs > 6000L && now - st.remindMs > 10000L) {
                st.remindMs = now
                status = "상품조회 화면을 비춰주세요."
                speak("상품조회 화면을 비춰주세요.")
            }
        }
        if (now - st.motionMs < 150L) {
            st.candCount = 0
            return
        }
        val textCode = pcPickCodeFromText(plain)
        val scanCode = if (st.scannerCode.isNotEmpty() && now - st.scannerMs < 800L) st.scannerCode else ""

        if (mode == 1 && !inquiry) {
            st.cand = ""
            st.candCount = 0
            return
        }

        // 상품조회 화면
        if (inquiry) {
            val code = if (scanCode.isNotEmpty()) scanCode else textCode
            if (code.isEmpty()) return
            if (mode == 1 && expectedCode.isNotEmpty() && code != expectedCode) {
                if (now - st.mismatchMs > 3000L) {
                    st.mismatchMs = now
                    st.seenMs = now
                    try {
                        PleasantTonePlayer.vibrateNow(context)
                        PleasantTonePlayer.playSoftAlert()
                    } catch (_: Exception) {
                    }
                    status = "바코드가 일치하지 않습니다. 화면의 바코드를 스캔해주세요."
                    speak("바코드가 일치하지 않습니다. 화면의 바코드를 스캔해주세요.")
                }
                return
            }
            if (code == st.cand) st.candCount += 1 else st.resetCandidate(code)
            if (st.candCount < 2) return
            val info = parseProductInquiryScreen(vt, code)
            st.nameVoter.feed(info.name)?.let { st.name = it }
            st.volumeVoter.feed(info.volume)?.let { st.volume = it }
            val mem = memory[code]
            val nm = if (mode == 1) st.name.trim() else (mem?.first ?: st.name).trim()
            val vl = if (mode == 1) st.volume.trim() else (mem?.second ?: st.volume).trim()
            if (nm.isNotEmpty()) finish(code, nm, vl, true)
            return
        }

        // 행사태그 / 가격표 / 바코드인쇄 용지
        var labelCode = if (scanCode.isNotEmpty()) scanCode else textCode
        val priceLineSeen = vt.textBlocks.flatMap { it.lines }.any { ln ->
            val t = ln.text.replace(" ", "").replace("\u00A0", "")
            t.length <= 10 && Regex("^[^\\d]{0,2}\\d{1,3}[,.]\\d{3}$").matches(t)
        }
        if (labelCode.isEmpty() && PcCropHolder.w > 0 &&
            (priceLineSeen || Regex("\\d,\\d{3}\\s*원").containsMatchIn(plain) ||
                    Regex("20\\d\\d[-.]\\d\\d[-.]\\d\\d").containsMatchIn(plain) || plain.contains("코리아세븐"))
        ) {
            labelCode = pcPrintedCode(vt, PcCropHolder.w, PcCropHolder.h)
        }
        var label = if (labelCode.isNotEmpty())
            (pcParseLabel(vt, labelCode) ?: pcParseLabelNoCode(vt)?.takeIf { it.priceWon > 0 })
        else null
        var tagCode = ""
        if ((label == null || label.priceWon == 0) && PcCropHolder.w > 0) {
            val tg = try {
                parseEventTagForPriceCard(vt, labelCode, PcCropHolder.w, PcCropHolder.h, PcCropHolder.bmp)
            } catch (_: Exception) {
                null
            }
            if (tg != null) {
                val tc = pcCodeFromTag(tg.barcode)
                val useCode = if (tc.isNotEmpty()) tc else labelCode
                val tp = pcParsePrice(tg.price)
                val tn = tg.name.trim().replace(" ", "")
                val ok = useCode.isNotEmpty() && ((tn.isNotEmpty() && tp > 0) || (label == null && (tn.isNotEmpty() || tp > 0)))
                if (ok) {
                    labelCode = useCode
                    if (tc.isNotEmpty()) tagCode = tc
                    label = PcLabelInfo(tn, tg.volume.replace(" ", ""), tp)
                }
            }
        }
        val labelHint = labelCode.isNotEmpty() &&
                (Regex("당\\d*[,.]?\\d*원").containsMatchIn(plain) ||
                        Regex("20\\d\\d[-.]\\d\\d[-.]\\d\\d").containsMatchIn(plain) ||
                        plain.contains("코리아세븐") || plain.contains("7-eleven", true) || plain.contains("eleven.co", true) ||
                        priceLineSeen)
        val hasContext = label != null || labelHint

        // 제품 자체의 바코드만 보이는 경우
        if (!hasContext) {
            val pc = if (scanCode.isNotEmpty()) scanCode else textCode
            if (pc.isEmpty()) {
                st.prodCount = 0
                return
            }
            if (pc == st.prodCand) st.prodCount += 1 else {
                st.prodCand = pc
                st.prodCount = 1
            }
            if (st.prodCount >= 4) {
                val mem = memory[pc] ?: pcKnownProduct(pc)
                finish(pc, mem?.first ?: "", mem?.second ?: "", false)
            }
            return
        }

        val code = if (tagCode.isNotEmpty()) tagCode else if (scanCode.isNotEmpty()) scanCode else if (textCode.isNotEmpty()) textCode else labelCode
        if (code.isEmpty()) return
        if (code == st.cand) st.candCount += 1 else st.resetCandidate(code)
        if (st.candCount < 3) return
        st.names.add(label?.name)
        st.volumes.add(label?.volume)
        val mem0 = memory[code] ?: pcKnownProduct(code)
        val waited = now - st.candStartMs
        val strict = (mem0?.first ?: st.names.best(2, 0.34f, true)).trim()
        val nm = if (strict.isNotEmpty() || waited <= 1000L) strict else st.names.best(1, 0f, true).trim()
        val vl = (mem0?.second ?: st.volumes.best(2, 0.4f)).trim()
        if (nm.isNotEmpty() || waited > 2500L) finish(code, nm, vl, false)
    }

    val frameState = rememberUpdatedState({ vt: MlText -> handle(vt) })
    val onTextCallback: (MlText) -> Unit = { vt -> frameState.value(vt) }
    val onBarcodeCallback: (String) -> Unit = { raw ->
        val clean = if (raw.length == 13 && isValidEan13(raw)) raw
        else if (raw.length == 12 && isValidUpcA(raw)) raw
        else if (raw.length == 8 && pcValidEan8(raw)) raw
        else ""
        if (clean.isNotEmpty()) {
            st.scannerCode = clean
            st.scannerMs = System.currentTimeMillis()
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(2.dp, PcGreen),
            modifier = Modifier.fillMaxWidth(0.94f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    if (mode == 1) "상품조회 화면으로 수정" else "바코드 스캔",
                    fontSize = 17.sp, fontWeight = FontWeight.Black, color = PcTextDark
                )
                Text(
                    if (mode == 1) {
                        if (expectedCode.isNotEmpty()) "아래 바코드를 포스에서 스캔해 상품조회 화면을 연 뒤 카메라에 비추면 바로 수정됩니다."
                        else "상품조회 화면을 비추면 바코드와 상품명이 화면 기준으로 입력됩니다."
                    } else "행사태그, 가격표, 바코드인쇄 용지, 상품 바코드, 상품조회 화면을 비추면 상품명과 바코드가 입력됩니다.",
                    fontSize = 11.sp, color = PcTextSub
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(PcTextDark)
                        .border(3.dp, PcGreen, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (hasCam) {
                        PcCameraView(onText = onTextCallback, onBarcode = onBarcodeCallback, onMotion = { st.motionMs = System.currentTimeMillis() })
                        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                            val l = size.width * PC_GUIDE_LEFT
                            val t = size.height * PC_GUIDE_TOP
                            val r = size.width * PC_GUIDE_RIGHT
                            val bt = size.height * PC_GUIDE_BOTTOM
                            val dim = Color.Black.copy(alpha = 0.45f)
                            drawRect(dim, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Size(size.width, t))
                            drawRect(dim, androidx.compose.ui.geometry.Offset(0f, bt), androidx.compose.ui.geometry.Size(size.width, size.height - bt))
                            drawRect(dim, androidx.compose.ui.geometry.Offset(0f, t), androidx.compose.ui.geometry.Size(l, bt - t))
                            drawRect(dim, androidx.compose.ui.geometry.Offset(r, t), androidx.compose.ui.geometry.Size(size.width - r, bt - t))
                            drawRect(
                                color = Color(0xFF4ADE80),
                                topLeft = androidx.compose.ui.geometry.Offset(l, t),
                                size = androidx.compose.ui.geometry.Size(r - l, bt - t),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5f)
                            )
                        }
                    } else {
                        Text("카메라 권한이 필요합니다.", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                // 수정 모드: 등록된 바코드를 화면 아래에 만들어 둔다 (포스에서 스캔해 상품조회 화면을 연 뒤 카메라에 비추면 바로 수정)
                if (mode == 1 && barcodeImg != null) {
                    androidx.compose.foundation.Image(
                        bitmap = barcodeImg,
                        contentDescription = "바코드",
                        contentScale = androidx.compose.ui.layout.ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, PcBorderMint, RoundedCornerShape(8.dp))
                    )
                }
                Text(status, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PcGreenDark)
                PcSmallButton("취소", Modifier.fillMaxWidth(), filled = false) { onDismiss() }
            }
        }
    }
}


// 다른 화면(폐기달력 공유 등)에서 쓰는 POS 스캔용 바코드 그림
internal fun pcBarcodeBitmap(context: Context, code: String): Bitmap = PcRenderer(context).renderBarcodeBitmap(code)


// 바코드로 상품명 찾기 (저장된 기억 -> 기본 상품표). 없으면 빈 글자
internal fun pcLookupName(context: Context, code: String): String {
    return try {
        val mem = PcStore(context).loadMemory()[code] ?: pcKnownProduct(code)
        if (mem == null) "" else (mem.first + mem.second).trim()
    } catch (_: Exception) {
        ""
    }
}
