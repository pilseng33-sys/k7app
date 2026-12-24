package com.seveneleven.smartbarcode

import android.Manifest
import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Color as AndroidColor
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Surface
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private val SevenGreen = Color(0xFF1E8E3E)
private val SevenGreenDark = Color(0xFF14662B)
private val SevenOrange = Color(0xFFF58220)
private val SevenRed = Color(0xFFED1C24)

private val BgMint = Color(0xFFF1F7F4)
private val SoftGreen = Color(0xFFE3F3EA)
private val SoftOrange = Color(0xFFFFF2E8)
private val SoftRed = Color(0xFFFFECEF)
private val SoftPurple = Color(0xFFF5F3FF)
private val BorderPurple = Color(0xFF7C3AED)
private val BorderMint = Color(0xFFCDE3D6)
private val TextDark = Color(0xFF102218)
private val TextSub = Color(0xFF476252)

private val TopFixedThreeColorGradient = Brush.horizontalGradient(
    0.0f to SevenOrange,
    0.22f to SevenOrange,
    0.42f to SevenGreen,
    0.72f to SevenGreen,
    0.88f to SevenRed,
    1.0f to SevenRed
)

// ===== 행사태그 인식 틀 (화면 비율, 0.0 ~ 1.0) =====
// 인식이 잘 안 되거나 태그 크기와 안 맞으면 이 숫자만 조절하세요.
internal const val GUIDE_LEFT = 0.08f
internal const val GUIDE_TOP = 0.10f
internal const val GUIDE_RIGHT = 0.92f
internal const val GUIDE_BOTTOM = 0.90f

// 카메라 영상에서 화면의 초록 틀 안쪽만 잘라냅니다. (틀 밖은 인식기에 전달되지 않음)
internal fun cropToGuideFrame(imageProxy: ImageProxy, viewW: Int, viewH: Int): Bitmap? {
    if (viewW <= 0 || viewH <= 0) return null
    val raw = imageProxy.toBitmap()
    val rot = imageProxy.imageInfo.rotationDegrees
    val upright = if (rot != 0) {
        val m = Matrix()
        m.postRotate(rot.toFloat())
        Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
    } else raw

    val w = upright.width
    val h = upright.height
    val scale = max(viewW.toFloat() / w, viewH.toFloat() / h)
    val offX = (viewW - w * scale) / 2f
    val offY = (viewH - h * scale) / 2f

    fun imgX(viewX: Float) = ((viewX - offX) / scale).toInt().coerceIn(0, w - 1)
    fun imgY(viewY: Float) = ((viewY - offY) / scale).toInt().coerceIn(0, h - 1)

    val left = imgX(viewW * GUIDE_LEFT)
    val top = imgY(viewH * GUIDE_TOP)
    val right = imgX(viewW * GUIDE_RIGHT)
    val bottom = imgY(viewH * GUIDE_BOTTOM)
    val cw = right - left
    val ch = bottom - top
    if (cw < 20 || ch < 20) return null
    return Bitmap.createBitmap(upright, left, top, cw, ch)
}

// 틀 안쪽 "왼쪽 아래"에 있는 바코드(실제 바코드 그림)만 인정
private fun pickBottomLeftBarcode(barcodes: List<Barcode>, cropW: Int, cropH: Int): String {
    for (b in barcodes) {
        val box = b.boundingBox ?: continue
        if (box.centerX() > cropW * 0.70f) continue
        if (box.centerY() < cropH * 0.30f) continue
        val norm = normalizeBarcodeDigits(b.rawValue.orEmpty())
        if (norm.isNotBlank()) return norm
    }
    return ""
}

// 틀 안쪽 "왼쪽 아래"에 있는 바코드 숫자 글씨만 읽음
private fun extractBottomLeftBarcodeDigits(visionText: Text, cropW: Int, cropH: Int): String {
    val candidates = visionText.textBlocks.flatMap { it.lines }.mapNotNull { line ->
        val box = line.boundingBox ?: return@mapNotNull null
        if (box.centerX() > cropW * 0.70f) return@mapNotNull null
        if (box.centerY() < cropH * 0.40f) return@mapNotNull null
        if (line.text.contains(":") || line.text.contains("-")) return@mapNotNull null
        val digits = normalizeBarcodeDigits(line.text)
        if (digits.length == 13 || digits.length == 12 || digits.length == 8) digits to box.centerY() else null
    }
    return candidates
        .maxByOrNull { (_, y) -> y }
        ?.first.orEmpty()
}

// ===== 학습한 상품 목록: 업로드해 주신 행사태그에서 확인한 제품명/용량 =====
// 바코드가 같으면 글씨 인식 결과 대신 이 값을 그대로 사용 (오인식 방지)
private val KNOWN_TAG_PRODUCTS: Map<String, Pair<String, String>> = mapOf(
    "8801906152006" to ("PB)왕소라형과자" to "143g"),
    "93682091" to ("마즈)스니커즈피넛바" to "51g"),
    "8801037099973" to ("동서)오레오오즈바" to "24g"),
    "8801045571638" to ("오뚜기)진라면매운맛큰컵" to ""),
    "8801043016025" to ("농심)육개장큰사발" to ""),
    "8809296882916" to ("PB)정통강릉교동짬뽕" to ""),
    "8801043014984" to ("농심)얼큰한너구리봉지" to "120g"),
    "8801045525235" to ("오뚜기)참깨라면봉지" to "115g"),
    "8801043014809" to ("농심)신라면" to "120g"),
    "8801043015929" to ("농심)김치큰사발" to ""),
    "8801045571362" to ("오뚜기)진라면순한맛큰컵" to ""),
    "8801068942200" to ("뉴포켓몬)뮤츠우유치즈케익100" to "95g"),
    "4902750627222" to ("삼경)코로로샤이머스켓48g" to "750g"),
    "4901880110505" to ("엠즈)삿포로겨울이야기500ml1캔" to "500ml"),
    "8801068918816" to ("삼립)26년김치호빵(3입)" to "285g"),
    "8801043015110" to ("농심)오징어짬뽕봉지" to "124g"),
    "8809198250295" to ("제이탭)모찌롤우유110" to "110g"),
    "8809299234842" to ("LG)바디피트내몸에순한면대형16P" to ""),
    "8809299234828" to ("LG)바디피트내몸에순한면중형18P" to ""),
    "8809641113344" to ("라엘)순면커버대형14P" to ""),
    "8809641113337" to ("라엘)순면커버중형16P" to ""),
    "8801166090056" to ("유한)좋은느낌무표백대형14P" to ""),
    "8801166222419" to ("유한)화이트팬티라이너일반24P" to ""),
    "8801166099004" to ("유한)화이트수퍼흡수드림가드수퍼롱3P" to ""),
    "8806011632856" to ("동아)new템포레귤러10입" to ""),
    "8809299235399" to ("LG)바디피트볼록맞춤중형16P" to ""),
    "8809299234446" to ("LG)바디피트볼록맞춤오버4P" to ""),
    "8809016360083" to ("LG)바디피트귀애랑울날중4P" to ""),
    "8801166234399" to ("유한)좋은느낌울트라날개중4P" to ""),
    "8809016369048" to ("LG)바디피트볼록맞춤울날중4P" to ""),
    "8801147125876" to ("보해)고마그라제" to "375ml"),
    "6921093099600" to ("포러스)연태고량주" to "250ml"),
    "4902051032268" to ("젠니혼)하쿠시카쥰마이긴죠팩" to "900ml"),
    "7312040070756" to ("페르)앱솔루트피치" to "700ml"),
    "8809499400191" to ("장민호)호소주" to "375ml"),
    "5010494993080" to ("MH)글렌모렌지오리지널12년" to "350ml"),
    "8801043036436" to ("농심)포스틱" to "84g"),
    "8809859784558" to ("26_711)헬로키티비치타월set" to ""),
    "8804097685889" to ("26창립)산리오샤이닝파우치(단품)" to ""),
    "8809293686760" to ("추성훈)아키유자" to "500ml"),
    "8800318210120" to ("반찬단지)한입단무지" to "130g"),
    "8809844305041" to ("소화가잘되는우유)우유생크림빵" to "108g"),
    "8809844305058" to ("소화가잘되는우유)초코생크림빵" to "108g"),
    "8801858046583" to ("오비)카스" to "740ml"),
    "018200250002" to ("오비)버드와이저" to "740ml"),
    "8801021236087" to ("오비)코로나" to "330ml"),
    "8801858133368" to ("오비)카스라이트큐팩" to "1.6L"),
    "8801858133337" to ("오비)카스큐팩" to "1.6L"),
    "4985011711960" to ("7P)스트롱사와복숭아" to "500ml"),
    "4985011710079" to ("7P)스트롱사와레몬" to "500ml"),
    "8801030951612" to ("롯데)순하리레몬진4.5" to "500ml"),
    "8801022918906" to ("롯데)순하리청레몬진무가당4.5" to "500ml"),
    "5740700987502" to ("하이트)써머스비" to "500ml"),
    "4901004057044" to ("아사히)아사히생맥주캔" to "340ml"),
    "4901004006714" to ("아사히)아사히" to "350ml"),
    "8801858048853" to ("오비)카스제로0.00" to "500ml"),
    "8801858048167" to ("오비)카스레몬7.0" to "500ml"),
    "8801858046910" to ("오비)카스레몬" to "500ml"),
    "8801858042769" to ("오비)카스라이트" to "500ml"),
    "8801858011024" to ("오비)카스" to "500ml"),
    "8594404021423" to ("에이아이)코젤화이트" to "500ml"),
    "8809286695731" to ("할리스)리센느디카페인아메리카노" to "450ml"),
    "8809286695106" to ("할리스)리센느시그니처아메리카노" to "550ml"),
    "8809286695113" to ("할리스)리센느블랙아리아아메리카노" to "550ml"),
    "8809286695120" to ("할리스)리센느바닐라딜라이트로우슈거" to "450ml"),
    "8809396447671" to ("자임)콜라겐젤리복숭아" to "130g"),
    "8809396447718" to ("자임)콜라겐젤리애사비" to "130g"),
    "8800335706767" to ("LG)피지모락셀라섬유유연제" to "1L"),
    "4901880110505" to ("엠즈)삿포로겨울이야기" to "500ml")
)

// ===== 용량: 태그에 적힌 ml / g / L 표기를 그대로 가져옴 =====
// 글씨에 바짝 붙은 경우(아메리카노450ml, 복숭아130g, 섬유유연제1L, 이야기500ml캔)도 인식
private val VOLUME_MAIN_REGEX = Regex(
    """(?<![\d.,])(\d{1,3}(?:,\d{3})+|\d{1,4})(\.\d+)?\s*(ml|mL|ML|Ml|㎖|kg|Kg|KG|g|G|㎏|㎎|mg|ℓ|l|L)(?![A-Za-z])"""
)
private val VOLUME_COUNT_REGEX = Regex("""(?<![\d.,])(\d{1,4})\s*(개입|매입)""")

// OCR이 자주 헷갈리는 글자 보정: 450m1 / 450mI / 450m| / 450mi -> 450ml, 1 L -> 1L
private fun normalizeVolumeOcr(raw: String): String {
    return raw
        .replace(Regex("""(?<=\d)\s*[mM]\s*[1Il|!i](?![A-Za-z])"""), "ml")
        .replace('ℓ', 'L')
        .replace('Ｌ', 'L')
        .replace('ｍ', 'm')
        .replace('ｇ', 'g')
}

// 숫자와 단위 사이의 공백만 붙임 (예: "450 ml" -> "450ml"). 다른 공백은 그대로 둠
private fun tightenUnitSpaces(s: String): String =
    s.replace(Regex("""(\d)\s+(?=(?:ml|mL|ML|Ml|㎖|kg|Kg|KG|g|G|l|L)(?![A-Za-z]))"""), "$1")

private fun findVolumeIn(text: String): String {
    val t = normalizeVolumeOcr(text)
    VOLUME_MAIN_REGEX.find(t)?.let { m ->
        val num = m.groupValues[1].replace(",", "") + m.groupValues[2]
        return num + m.groupValues[3]
    }
    return ""
}

private fun extractVolumeText(visionText: Text, fullText: String): String {
    val sortedLines = visionText.textBlocks.flatMap { it.lines }
        .sortedBy { it.boundingBox?.top ?: Int.MAX_VALUE }
        .map { it.text }
        .filter { !it.contains("당") && !it.contains("단가") }

    // 1) 줄 단위 (원문 그대로)
    for (t in sortedLines) {
        val v = findVolumeIn(t)
        if (v.isNotBlank()) return v
    }
    // 2) 줄 안의 공백 제거 (예: "아메리카노 450 ml")
    for (t in sortedLines) {
        val v = findVolumeIn(tightenUnitSpaces(t))
        if (v.isNotBlank()) return v
    }
    // 3) 숫자와 단위가 다른 줄/조각으로 쪼개진 경우: 인접한 두 줄을 이어서 검사
    for (i in 0 until sortedLines.size - 1) {
        val nextStartsWithUnit = Regex("""^\s*(?:ml|mL|ML|Ml|㎖|kg|Kg|KG|g|G|l|L|m[1Il|])""")
            .containsMatchIn(sortedLines[i + 1])
        if (!nextStartsWithUnit || !Regex("""\d\s*$""").containsMatchIn(sortedLines[i])) continue
        val v = findVolumeIn(sortedLines[i].trimEnd() + sortedLines[i + 1].trimStart())
        if (v.isNotBlank()) return v
    }
    // 4) 전체 글자를 한 줄로 이어서 마지막으로 검사
    val flat = fullText.replace("\n", " ").replace(Regex("""\s+"""), " ")
    findVolumeIn(flat).let { if (it.isNotBlank()) return it }
    findVolumeIn(tightenUnitSpaces(flat)).let { if (it.isNotBlank()) return it }

    // 5) 용량이 없으면 "N개입 / N매입"
    for (t in sortedLines) {
        val m = VOLUME_COUNT_REGEX.find(t) ?: continue
        return m.groupValues[1] + m.groupValues[2]
    }
    return ""
}

// 글씨 영역이 "검정색"인지 판단 (빨강/주황 글씨와 구분)
private fun isBlackTextBox(bmp: Bitmap?, box: android.graphics.Rect?): Boolean {
    if (bmp == null || box == null) return true
    val l = box.left.coerceIn(0, bmp.width - 1)
    val t = box.top.coerceIn(0, bmp.height - 1)
    val r = box.right.coerceIn(l + 1, bmp.width)
    val b = box.bottom.coerceIn(t + 1, bmp.height)
    val stepX = max((r - l) / 40, 1)
    val stepY = max((b - t) / 12, 1)
    val samples = ArrayList<Int>()
    var y = t
    while (y < b) {
        var x = l
        while (x < r) {
            samples.add(bmp.getPixel(x, y))
            x += stepX
        }
        y += stepY
    }
    if (samples.size < 8) return true
    samples.sortBy { c ->
        (0.299 * android.graphics.Color.red(c) + 0.587 * android.graphics.Color.green(c) +
                0.114 * android.graphics.Color.blue(c)).toInt()
    }
    val take = max(samples.size * 15 / 100, 3)
    var sr = 0
    var sg = 0
    var sb = 0
    for (i in 0 until take) {
        sr += android.graphics.Color.red(samples[i])
        sg += android.graphics.Color.green(samples[i])
        sb += android.graphics.Color.blue(samples[i])
    }
    val ar = sr / take
    val ag = sg / take
    val ab = sb / take
    val hi = max(ar, max(ag, ab))
    val lo = min(ar, min(ag, ab))
    return hi < 115 && (hi - lo) < 55
}

// ===== 가격: 행사태그 하단의 검정색 "0,000원" 글씨 =====
private fun extractTagBottomPrice(
    visionText: Text,
    cropBitmap: Bitmap?,
    cropH: Int,
    barcode: String,
    minYRatio: Float = 0.50f
): String {
    val priceRe = Regex("""(\d{1,3}(?:,\d{3})+)\s*원?|(\d{3,6})\s*원""")
    data class Cand(val won: Long, val black: Boolean, val height: Int, val centerY: Float)

    val cands = mutableListOf<Cand>()
    for (line in visionText.textBlocks.flatMap { it.lines }) {
        val box = line.boundingBox ?: continue
        if (box.centerY() < cropH * minYRatio) continue
        val text = line.text.replace(Regex("""\s+"""), " ").replace(Regex("""\s*,\s*"""), ",").trim()
        if (text.contains("당") || text.contains("단가") || Regex("""\d\s*개""").containsMatchIn(text)) continue

        for (m in priceRe.findAll(text)) {
            val digits = (m.groupValues[1].ifBlank { m.groupValues[2] }).replace(",", "")
            val won = digits.toLongOrNull() ?: continue
            if (won !in 100L..500_000L) continue
            if (barcode.isNotBlank() && digits.length >= 6 && barcode.contains(digits)) continue
            cands.add(Cand(won, isBlackTextBox(cropBitmap, box), box.height(), box.exactCenterY()))
        }
    }
    if (cands.isEmpty()) return ""
    val best = cands.maxByOrNull { c ->
        (if (c.black) 100000f else 0f) + c.height * 10f + c.centerY
    } ?: return ""
    return "${String.format(Locale.US, "%,d", best.won)}원"
}

// EAN-13 바코드 검산 (마지막 숫자가 규칙에 맞는지 확인 → 한 글자만 잘못 읽어도 걸러냄)
internal fun isValidEan13(d: String): Boolean {
    if (d.length != 13 || !d.all { it.isDigit() }) return false
    var sum = 0
    for (i in 0 until 12) {
        val n = d[i].digitToInt()
        sum += if (i % 2 == 0) n else n * 3
    }
    return (10 - sum % 10) % 10 == d[12].digitToInt()
}

// UPC-A(12자리) 바코드 검산 (예: 버드와이저 018200250002)
internal fun isValidUpcA(d: String): Boolean {
    if (d.length != 12 || !d.all { it.isDigit() }) return false
    var sum = 0
    for (i in 0 until 11) {
        val n = d[i].digitToInt()
        sum += if (i % 2 == 0) n * 3 else n
    }
    return (10 - sum % 10) % 10 == d[11].digitToInt()
}

// 바코드 숫자를 검산해서 쓸 수 있는 값만 돌려줌 (13자리 EAN / 12자리 UPC-A / 8자리)
// 0으로 시작하는 13자리는 태그에 적힌 12자리 모양으로 통일
private fun normalizeBarcodeDigits(raw: String): String {
    val d = raw.filter { it.isDigit() }
    return when {
        d.length == 13 && isValidEan13(d) ->
            if (d.startsWith("0") && isValidUpcA(d.substring(1))) d.substring(1) else d
        d.length == 12 && isValidUpcA(d) -> d
        d.length == 8 -> d
        else -> ""
    }
}

// 여러 프레임에서 같은 값이 2번 이상 읽혔을 때만 확정하는 투표기
private class ScanVoter {
    private val codeVotes = HashMap<String, Int>()
    private val fieldVotes = HashMap<String, HashMap<String, Int>>()
    private var lastVoteMs = 0L
    var lastCode: String = ""
        private set

    @Synchronized
    fun clearAll() {
        codeVotes.clear()
        fieldVotes.clear()
        lastCode = ""
        lastVoteMs = 0L
    }

    @Synchronized
    fun voteCode(code: String): String {
        if (code.length < 8) return ""
        val now = System.currentTimeMillis()
        if (now - lastVoteMs > 1800L) codeVotes.clear()
        lastVoteMs = now
        val c = (codeVotes[code] ?: 0) + 1
        codeVotes[code] = c
        if (c < 2) return ""
        if (code != lastCode) {
            lastCode = code
            fieldVotes.clear()
            codeVotes.clear()
            codeVotes[code] = 2
        }
        return code
    }

    @Synchronized
    fun voteField(field: String, value: String): String {
        if (value.isBlank()) return ""
        val m = fieldVotes.getOrPut(field) { HashMap() }
        m[value] = (m[value] ?: 0) + 1
        val best = m.maxByOrNull { it.value } ?: return ""
        return if (best.value >= 2) best.key else ""
    }
}

// ===== 행사가격: "2개 2,500원", "4개 3,600원" 처럼 N개 묶음 가격 =====
// 태그에서 "2개"와 가격이 서로 다른 줄로 읽혀도 가까운 줄끼리 이어서 찾음
private fun extractPromoPriceText(visionText: Text, fullText: String): String {
    val priceNum = """(\d{1,3}(?:\s*,\s*\d{3})+|\d{3,6})"""
    val inLine = Regex("""([2-9])\s*개\s*$priceNum\s*원?""")
    val cntOnly = Regex("""^\s*([2-9])\s*개\s*$""")
    val priceOnly = Regex("""^\s*$priceNum\s*원?\s*$""")

    fun fmt(n: String, raw: String): String {
        val won = raw.replace(Regex("""[\s,]"""), "").toLongOrNull() ?: return ""
        if (won < 100L || won > 500_000L) return ""
        return "${n}개 ${String.format(Locale.US, "%,d", won)}원"
    }

    val lines = visionText.textBlocks.flatMap { it.lines }
    // 1) 한 줄에 "N개 가격원"
    for (line in lines.sortedBy { it.boundingBox?.top ?: Int.MAX_VALUE }) {
        val m = inLine.find(line.text) ?: continue
        val r = fmt(m.groupValues[1], m.groupValues[2])
        if (r.isNotBlank()) return r
    }
    // 2) "N개"만 있는 줄 + 가까운 가격 줄 (오른쪽 또는 바로 아래)
    for (label in lines) {
        val lm = cntOnly.find(label.text) ?: continue
        val lb = label.boundingBox ?: continue
        val best = lines.filter { it !== label }.mapNotNull { cand ->
            val cb = cand.boundingBox ?: return@mapNotNull null
            val pm = priceOnly.find(cand.text.trim()) ?: return@mapNotNull null
            val dy = cb.centerY() - lb.centerY()
            val dx = cb.left - lb.right
            val sameRow = Math.abs(dy) <= lb.height() * 1.2f && dx >= -lb.width() * 0.3f
            val below = dy in 0..(lb.height() * 3) && Math.abs(cb.centerX() - lb.centerX()) <= lb.width() * 3f
            if (!sameRow && !below) return@mapNotNull null
            Triple(Math.abs(dy) + Math.abs(dx.coerceAtLeast(0)), pm.groupValues[1], cand)
        }.minByOrNull { it.first }
        if (best != null) {
            val r = fmt(lm.groupValues[1], best.second)
            if (r.isNotBlank()) return r
        }
    }
    // 3) 전체 글자를 한 줄로 이어서 찾기
    val flat = fullText.replace(Regex("""\s+"""), " ")
    val fm = inLine.find(flat)
    if (fm != null) {
        val r = fmt(fm.groupValues[1], fm.groupValues[2])
        if (r.isNotBlank()) return r
    }
    return ""
}

private data class ParsedTagInfo(
    val barcode: String = "",
    val name: String = "",
    val volume: String = "",
    val price: String = "",
    val promoPrice: String = "",
    val eventInfo: String = "",
    val eventPeriod: String = "",
    val operatingStockQty: Int? = null,
    val shortPeriodEndDate: LocalDate? = null,
    val isGeneralLabel: Boolean = false
)

private fun isLikelyEventTagText(fullText: String, barcodeHint: String): Boolean {
    val clean = fullText.replace(Regex("""\s+"""), " ").trim()
    if (clean.length < 2) return false
    val noSpace = clean.replace(" ", "")

    val hasBarcode = Regex("""\b880\d{9,11}\b|\b8\d{12}\b""").containsMatchIn(noSpace) ||
            barcodeHint.filter { it.isDigit() }.length >= 8
    val hasEventSignal = Regex(
        """[123]\s*\+\s*[123]|\b2\s*개\s*(?:[\d,]+|천|얼마)|행사|증정|할인|교차|묶음|단독|기간|\d{1,2}\s*월\s*\d{1,2}\s*일|\d{1,2}\.\d{1,2}\s*~\s*\d{1,2}\.\d{1,2}"""
    ).containsMatchIn(clean)
    val hasPriceSignal = Regex("""\d[\d,]*\s*원|\d+\s*천\s*원|2\s*개\s*얼마""").containsMatchIn(clean)

    // 행사태그뿐 아니라 일반 가격표(바코드 + 가격)도 인정
    return hasEventSignal || hasBarcode || hasPriceSignal
}

private fun parsePeriodRangeToDates(raw: String, today: LocalDate): Pair<LocalDate?, LocalDate?> {
    val korPeriod = Regex(
        """(?:(\d{4})\s*년\s*)?(\d{1,2})\s*월\s*(\d{1,2})\s*일(?:\s*부터)?\s*~\s*(?:(\d{4})\s*년\s*)?(?:(\d{1,2})\s*월\s*)?(\d{1,2})\s*일(?:\s*까지)?"""
    ).find(raw)
    if (korPeriod != null) {
        val y1 = korPeriod.groupValues[1].toIntOrNull() ?: today.year
        val m1 = korPeriod.groupValues[2].toIntOrNull() ?: return null to null
        val d1 = korPeriod.groupValues[3].toIntOrNull() ?: return null to null
        val m2 = korPeriod.groupValues[5].toIntOrNull() ?: m1
        val d2 = korPeriod.groupValues[6].toIntOrNull() ?: return null to null
        val y2 = korPeriod.groupValues[4].toIntOrNull()
            ?: if (m2 < m1) y1 + 1 else y1
        val start = try { LocalDate.of(y1, m1, d1) } catch (_: Exception) { null }
        val end = try { LocalDate.of(y2, m2, d2) } catch (_: Exception) { null }
        return start to end
    }

    val dayRange = Regex(
        """(?<![\d월.])(\d{1,2})\s*일\s*(?:부터)?\s*[~\-–]\s*(\d{1,2})\s*일"""
    ).find(raw)
    if (dayRange != null && !raw.contains("월")) {
        val d1 = dayRange.groupValues[1].toIntOrNull() ?: return null to null
        val d2 = dayRange.groupValues[2].toIntOrNull() ?: return null to null
        val start = try { LocalDate.of(today.year, today.monthValue, d1) } catch (_: Exception) { null }
        val end = try { LocalDate.of(today.year, today.monthValue, d2) } catch (_: Exception) { null }
        return start to end
    }

    val fullDateRange = Regex(
        """(\d{4})[-./](\d{1,2})[-./](\d{1,2})\s*~\s*(\d{4})[-./](\d{1,2})[-./](\d{1,2})"""
    ).find(raw)
    if (fullDateRange != null) {
        val y1 = fullDateRange.groupValues[1].toIntOrNull() ?: return null to null
        val m1 = fullDateRange.groupValues[2].toIntOrNull() ?: return null to null
        val d1 = fullDateRange.groupValues[3].toIntOrNull() ?: return null to null
        val y2 = fullDateRange.groupValues[4].toIntOrNull() ?: return null to null
        val m2 = fullDateRange.groupValues[5].toIntOrNull() ?: return null to null
        val d2 = fullDateRange.groupValues[6].toIntOrNull() ?: return null to null
        val start = try { LocalDate.of(y1, m1, d1) } catch (_: Exception) { null }
        val end = try { LocalDate.of(y2, m2, d2) } catch (_: Exception) { null }
        return start to end
    }

    val shortDateRange = Regex("""(\d{1,2})\s*[./]\s*(\d{1,2})\s*[~\-]\s*(\d{1,2})\s*[./]\s*(\d{1,2})""").find(raw)
    if (shortDateRange != null) {
        val m1 = shortDateRange.groupValues[1].toIntOrNull() ?: return null to null
        val d1 = shortDateRange.groupValues[2].toIntOrNull() ?: return null to null
        val m2 = shortDateRange.groupValues[3].toIntOrNull() ?: return null to null
        val d2 = shortDateRange.groupValues[4].toIntOrNull() ?: return null to null
        var y1 = today.year
        val approxEnd = try { LocalDate.of(y1, m2, d2) } catch (_: Exception) { null }
        if (approxEnd != null && approxEnd.isBefore(today.minusMonths(2))) {
            y1 += 1
        }
        val y2 = if (m2 < m1) y1 + 1 else y1
        val start = try { LocalDate.of(y1, m1, d1) } catch (_: Exception) { null }
        val end = try { LocalDate.of(y2, m2, d2) } catch (_: Exception) { null }
        return start to end
    }

    return null to null
}

private fun extractTopDatePeriod(
    visionText: Text,
    fullText: String,
    today: LocalDate
): Pair<String, LocalDate?> {
    val allLines = visionText.textBlocks.flatMap { it.lines }
    val minTop = allLines.mapNotNull { it.boundingBox?.top }.minOrNull() ?: 0
    val maxBottom = allLines.mapNotNull { it.boundingBox?.bottom }.maxOrNull() ?: 1
    val tagHeight = max(maxBottom - minTop, 1)
    val topBandLimit = minTop + (tagHeight * 0.35f).toInt()

    val topAndTopRightLines = allLines
        .filter { line ->
            val box = line.boundingBox ?: return@filter false
            box.top <= topBandLimit
        }
        .sortedWith(
            compareBy<Text.Line>(
                { it.boundingBox?.top ?: Int.MAX_VALUE },
                { -(it.boundingBox?.right ?: 0) }
            )
        )

    val orderedTexts = if (topAndTopRightLines.isNotEmpty()) {
        topAndTopRightLines.map { it.text.trim() }.filter { it.isNotBlank() }
    } else {
        fullText.lines().map { it.trim() }.filter { it.isNotBlank() }
    }

    // 상단 줄들을 위→아래, 왼→오른쪽 순으로 합친 문장 (날짜가 두 줄로 쪼개져 읽혀도 인식)
    val joinedTop = topAndTopRightLines
        .sortedWith(compareBy<Text.Line>({ (it.boundingBox?.top ?: 0) / 25 }, { it.boundingBox?.left ?: 0 }))
        .joinToString(" ") { it.text.trim() }
    // 12.1~12.15 형태는 배경 글씨와 상관없이 모든 줄에서 먼저 찾음 (위쪽 줄 우선)
    val mdRangeRe = Regex("""(?<![\d.])\d{1,2}\s*[./]\s*\d{1,2}\s*[~∼～〜\-–—]\s*\d{1,2}\s*[./]\s*\d{1,2}(?![\d])""")
    val rangeLines = allLines
        .filter { mdRangeRe.containsMatchIn(it.text) }
        .sortedBy { it.boundingBox?.top ?: Int.MAX_VALUE }
        .map { it.text.trim() }
    val searchPool = buildList {
        addAll(rangeLines)
        addAll(orderedTexts.take(8))
        if (joinedTop.isNotBlank()) add(joinedTop)
        // 상단에서 못 찾았을 때만 전체 글자에서 마지막으로 시도
        if (topAndTopRightLines.isEmpty()) add(fullText)
    }

    for (candidateRaw in searchPool) {
        val candidate = candidateRaw.replace(Regex("""[∼～〜–—]"""), "~")
        val (startDate, endDate) = parsePeriodRangeToDates(candidate, today)
        if (startDate != null && endDate != null) {
            val matchedStr = Regex(
                """(?:(?:\d{4}\s*년\s*)?\d{1,2}\s*월\s*\d{1,2}\s*일(?:\s*부터)?\s*~\s*(?:(?:\d{4}\s*년\s*)?(?:\d{1,2}\s*월\s*)?)?\d{1,2}\s*일(?:\s*까지)?|\d{4}[-./]\d{1,2}[-./]\d{1,2}\s*~\s*\d{4}[-./]\d{1,2}[-./]\d{1,2}|\d{1,2}\s*[./]\s*\d{1,2}\s*[~\-]\s*\d{1,2}\s*[./]\s*\d{1,2}|\d{1,2}\s*일\s*(?:부터)?\s*[~\-–]\s*\d{1,2}\s*일(?:\s*까지)?)"""
            ).find(candidate)?.value?.let { v ->
                if (Regex("""^\d{1,2}\s*[./]\s*\d{1,2}\s*[~\-]\s*\d{1,2}\s*[./]\s*\d{1,2}$""").matches(v.trim())) {
                    v.replace(Regex("""\s+"""), "").replace("-", "~")
                } else {
                    v.replace(Regex("""\s+"""), " ").trim()
                }
            } ?: candidate

            // 오늘부터 30일 이내에 끝나는 행사만 알람 안내 대상
            val daysLeft = ChronoUnit.DAYS.between(today, endDate)
            val shortEnd = if (daysLeft in 0..30) endDate else null
            return matchedStr to shortEnd
        }

        val korSingleDate = Regex("""(?:(\d{4})\s*년\s*)?(\d{1,2})\s*월\s*(\d{1,2})\s*일(?:\s*까지)?""").find(candidate)
        if (korSingleDate != null) {
            val periodStr = korSingleDate.value.replace(Regex("""\s+"""), " ").trim()
            val sy = korSingleDate.groupValues[1].toIntOrNull() ?: today.year
            val sm = korSingleDate.groupValues[2].toIntOrNull()
            val sd = korSingleDate.groupValues[3].toIntOrNull()
            val single = if (sm != null && sd != null) {
                try { LocalDate.of(sy, sm, sd) } catch (_: Exception) { null }
            } else null
            val shortSingle = if (single != null && !single.isBefore(today)) single else null
            return periodStr to shortSingle
        }

        val dotSingle = Regex("""(?<!\d)(\d{4})[-./](\d{1,2})[-./](\d{1,2})(?!\d)""").find(candidate)
        if (dotSingle != null) {
            val y = dotSingle.groupValues[1].toIntOrNull()
            val m = dotSingle.groupValues[2].toIntOrNull()
            val d = dotSingle.groupValues[3].toIntOrNull()
            val date = if (y != null && m != null && d != null) {
                try { LocalDate.of(y, m, d) } catch (_: Exception) { null }
            } else null
            if (date != null) {
                val text = "${date.year}년 ${date.monthValue}월 ${date.dayOfMonth}일까지"
                return text to (if (!date.isBefore(today)) date else null)
            }
        }

        val mdSingle = Regex("""(?<![\d.])(\d{1,2})[./](\d{1,2})\s*까지""").find(candidate)
        if (mdSingle != null) {
            val m = mdSingle.groupValues[1].toIntOrNull()
            val d = mdSingle.groupValues[2].toIntOrNull()
            val date = if (m != null && d != null) {
                try { LocalDate.of(today.year, m, d) } catch (_: Exception) { null }
            } else null
            if (date != null) {
                val text = "${date.year}년 ${date.monthValue}월 ${date.dayOfMonth}일까지"
                return text to (if (!date.isBefore(today)) date else null)
            }
        }

        val dayOnly = Regex("""(?<!\d)(\d{1,2})\s*일\s*까지""").find(candidate)
        if (dayOnly != null) {
            val d = dayOnly.groupValues[1].toIntOrNull()
            if (d != null) {
                var date = try { LocalDate.of(today.year, today.monthValue, d) } catch (_: Exception) { null }
                if (date != null && date.isBefore(today)) {
                    date = try { date.plusMonths(1) } catch (_: Exception) { null }
                }
                if (date != null) {
                    return "${date.year}년 ${date.monthValue}월 ${date.dayOfMonth}일까지" to date
                }
            }
        }
    }

    return "" to null
}

private fun normalizeKoreanWonString(raw: String): String {
    val clean = raw.replace(Regex("""\s+"""), " ").trim()
    val cheonMatch = Regex("""(\d+)\s*천\s*원""").find(clean)
    if (cheonMatch != null) {
        val wonVal = (cheonMatch.groupValues[1].toIntOrNull() ?: 0) * 1000
        if (wonVal > 0) return "${String.format(Locale.US, "%,d", wonVal)}원"
    }
    val digitsOnly = clean.filter { it.isDigit() }.toLongOrNull()
    if (digitsOnly != null && digitsOnly > 0) {
        return "${String.format(Locale.US, "%,d", digitsOnly)}원"
    }
    return if (clean.endsWith("원")) clean else "${clean}원"
}

private fun extractBottomRightLargestPrice(visionText: Text, barcode: String, volume: String): String {
    val allLines = visionText.textBlocks.flatMap { it.lines }
    val minTop = allLines.mapNotNull { it.boundingBox?.top }.minOrNull() ?: 0
    val maxBottom = allLines.mapNotNull { it.boundingBox?.bottom }.maxOrNull() ?: 1
    val minLeft = allLines.mapNotNull { it.boundingBox?.left }.minOrNull() ?: 0
    val maxRight = allLines.mapNotNull { it.boundingBox?.right }.maxOrNull() ?: 1
    val totalW = max(maxRight - minLeft, 1)
    val totalH = max(maxBottom - minTop, 1)

    data class PriceBoxCandidate(
        val formattedPrice: String,
        val area: Long,
        val bottomRightScore: Float
    )

    val candidates = mutableListOf<PriceBoxCandidate>()

    for (line in allLines) {
        val box = line.boundingBox ?: continue
        val text = line.text.trim()
        val sanitized = text
            .replace(Regex("""\d+(\.\d+)?\s*(ml|mL|ML|l|L|g|kg)\b"""), " ")
            .replace(Regex("""\d+\s*일\s*판매"""), " ")
            .replace(Regex("""\d+\s*개월"""), " ")

        val matches = Regex("""\d[\d,]*\s*원|\d+\s*천\s*원|\b\d{3,6}\b""").findAll(sanitized)
        for (m in matches) {
            val raw = m.value.trim()
            val numVal = if (raw.endsWith("천원") || raw.endsWith("천 원")) {
                (raw.filter { it.isDigit() }.toLongOrNull() ?: 0L) * 1000L
            } else {
                raw.filter { it.isDigit() }.toLongOrNull() ?: 0L
            }
            if (numVal !in 100..500_000) continue
            val digitsStr = numVal.toString()
            if (barcode.isNotBlank() && barcode.contains(digitsStr) && digitsStr.length >= 6) continue
            if (volume.isNotBlank() && volume.filter { it.isDigit() } == digitsStr) continue

            val area = box.width().toLong() * box.height().toLong()
            val normRight = (box.right - minLeft).toFloat() / totalW.toFloat()
            val normBottom = (box.bottom - minTop).toFloat() / totalH.toFloat()
            val brScore = (normRight * 0.55f) + (normBottom * 0.45f)

            candidates.add(
                PriceBoxCandidate(
                    formattedPrice = normalizeKoreanWonString(raw),
                    area = area,
                    bottomRightScore = brScore
                )
            )
        }
    }

    if (candidates.isEmpty()) return ""
    val maxArea = candidates.maxOf { it.area }.coerceAtLeast(1L)
    return candidates.maxByOrNull { cand ->
        val sizeNorm = cand.area.toFloat() / maxArea.toFloat()
        (sizeNorm * 0.70f) + (cand.bottomRightScore * 0.30f)
    }?.formattedPrice.orEmpty()
}

private fun extractTwoForPriceEventText(visionText: Text, fullText: String): String {
    val twoForRegex = Regex(
        """2\s*개\s*(?:얼마|\d[\d,]*(?![\d,])(?!\s*%)\s*원?|\d+\s*천\s*원?)"""
    )

    val allLines = visionText.textBlocks.flatMap { it.lines }
    val minTop = allLines.mapNotNull { it.boundingBox?.top }.minOrNull() ?: 0
    val maxBottom = allLines.mapNotNull { it.boundingBox?.bottom }.maxOrNull() ?: 1
    val tagHeight = max(maxBottom - minTop, 1)
    val topThreshold = minTop + (tagHeight * 0.42f).toInt()
    val maxLineArea = allLines.mapNotNull { l ->
        l.boundingBox?.let { it.width().toLong() * it.height().toLong() }
    }.maxOrNull() ?: 1L

    val rankedTopOrLarge = allLines
        .mapNotNull { line ->
            val box = line.boundingBox ?: return@mapNotNull null
            val raw = line.text.replace(Regex("""\s+"""), " ").trim()
            val match = twoForRegex.find(raw) ?: return@mapNotNull null
            val isTop = box.top <= topThreshold
            val area = box.width().toLong() * box.height().toLong()
            val isLarge = area.toFloat() / maxLineArea.toFloat() >= 0.35f
            if (!isTop && !isLarge) return@mapNotNull null

            val normalized = formatTwoForValue(match.value.trim())
            val priority = (if (isTop) 100 else 0) + (if (isLarge) 50 else 0) + (box.height() / 4)
            priority to normalized
        }
        .maxByOrNull { it.first }
        ?.second

    if (!rankedTopOrLarge.isNullOrBlank()) return rankedTopOrLarge

    val fallbackMatch = twoForRegex.find(fullText.replace(Regex("""\s+"""), " "))
    return fallbackMatch?.value?.trim()?.let { formatTwoForValue(it) }.orEmpty()
}

private fun formatTwoForValue(raw: String): String {
    val clean = raw.replace(Regex("""\s+"""), " ").trim()
    if (clean.contains("얼마")) return "2개 얼마"
    val cheonMatch = Regex("""2\s*개\s*(\d+)\s*천\s*원?""").find(clean)
    if (cheonMatch != null) {
        val won = (cheonMatch.groupValues[1].toIntOrNull() ?: 0) * 1000
        if (won > 0) return "2개 ${String.format(Locale.US, "%,d", won)}원"
    }
    val numMatch = Regex("""2\s*개\s*(\d[\d,]*)\s*원?""").find(clean)
    if (numMatch != null) {
        val won = numMatch.groupValues[1].replace(",", "").toLongOrNull() ?: 0L
        if (won > 0) return "2개 ${String.format(Locale.US, "%,d", won)}원"
    }
    return clean
}

private fun parseEventEndDate(periodRaw: String, today: LocalDate): LocalDate? {
    val (_, endDate) = parsePeriodRangeToDates(periodRaw, today)
    if (endDate != null) return endDate

    val korSingle = Regex("""(?:(\d{4})\s*년\s*)?(\d{1,2})\s*월\s*(\d{1,2})\s*일""").find(periodRaw.trim())
    if (korSingle != null) {
        val y = korSingle.groupValues[1].toIntOrNull() ?: today.year
        val m = korSingle.groupValues[2].toIntOrNull() ?: return null
        val d = korSingle.groupValues[3].toIntOrNull() ?: return null
        return try { LocalDate.of(y, m, d) } catch (_: Exception) { null }
    }
    val dotSingle = Regex("""(?<!\d)(\d{4})[-./](\d{1,2})[-./](\d{1,2})(?!\d)""").find(periodRaw)
    if (dotSingle != null) {
        val y = dotSingle.groupValues[1].toIntOrNull() ?: return null
        val m = dotSingle.groupValues[2].toIntOrNull() ?: return null
        val d = dotSingle.groupValues[3].toIntOrNull() ?: return null
        return try { LocalDate.of(y, m, d) } catch (_: Exception) { null }
    }
    val dayOnly = Regex("""(?<!\d)(\d{1,2})\s*일\s*까지""").find(periodRaw)
    if (dayOnly != null) {
        val d = dayOnly.groupValues[1].toIntOrNull() ?: return null
        val thisMonth = try { LocalDate.of(today.year, today.monthValue, d) } catch (_: Exception) { null }
        return if (thisMonth != null && thisMonth.isBefore(today)) thisMonth.plusMonths(1) else thisMonth
    }
    return null
}

// 같은 값이 연속으로 N번 읽혀야 확정하는 안정화 장치 (OCR이 한 프레임 잘못 읽어도 반영되지 않게)
private class StockVoter(private val need: Int) {
    private var last: Int? = null
    private var count = 0
    fun reset() { last = null; count = 0 }
    fun feed(value: Int?): Int? {
        if (value == null) return null
        if (value == last) count++ else { last = value; count = 1 }
        return if (count >= need) value else null
    }
}

private val STOCK_MINUS_CHARS = charArrayOf('-', '−', '–', '—', '－', '~')

// 상품조회 화면에서 "운영재고" 숫자만 읽습니다. (전산재고·금일판매수량·운영재고수정 값은 절대 쓰지 않음)
private fun extractOperatingStockFromVisionText(visionText: Text): Int? {
    val lines = visionText.textBlocks.flatMap { it.lines }
    if (lines.isEmpty()) return null

    fun nsp(s: String) = s.replace(" ", "").replace("\u00A0", "")
    fun isOpLabel(t: String): Boolean {
        val n = nsp(t)
        if (n.contains("수정")) return false
        return n.contains("운영재고") || (n.contains("운영") && (n.contains("재고") || n.contains("제고")))
    }
    fun isJeonLabel(t: String): Boolean {
        val n = nsp(t)
        return n.contains("전산재고") || (n.contains("전산") && (n.contains("재고") || n.contains("제고")))
    }

    // 1단계: 같은 줄 안에서 "운영재고 0" 처럼 붙어 읽힌 경우 (뒤에 오는 전산재고·입고예정 등은 잘라냄)
    for (line in lines) {
        val n = nsp(line.text)
        if (n.contains("수정")) continue
        val idx = n.indexOf("운영재고")
        if (idx < 0) continue
        var after = n.substring(idx + 4)
        for (stop in listOf("전산", "입고", "금일", "최소", "발주", "상품")) {
            val k = after.indexOf(stop)
            if (k >= 0) after = after.substring(0, k)
        }
        val m = Regex("""^([-−–—－~]?)(\d{1,3})""").find(after.trim())
        if (m != null) {
            if (m.groupValues[1].isEmpty()) return m.groupValues[2].toIntOrNull()
            // 마이너스가 붙은 값은 운영재고가 아니므로 사용하지 않음
        }
    }

    // 2단계: 글자 위치로 판단. 운영재고 라벨의 오른쪽, 같은 높이에 있는 숫자만 인정
    val opLines = lines.filter { isOpLabel(it.text) && it.boundingBox != null }
    if (opLines.isEmpty()) return null
    val jeonBoxes = lines.filter { isJeonLabel(it.text) }.mapNotNull { it.boundingBox }

    data class Tok(val text: String, val box: android.graphics.Rect)
    val toks = ArrayList<Tok>()
    for (ln in lines) {
        val els = ln.elements
        if (els.isEmpty()) {
            val bx = ln.boundingBox ?: continue
            toks.add(Tok(ln.text.trim(), bx))
        } else {
            for (el in els) {
                val bx = el.boundingBox ?: continue
                toks.add(Tok(el.text.trim(), bx))
            }
        }
    }
    val numRegex = Regex("""^([-−–—－~]?)(\d{1,3})$""")

    for (opLine in opLines) {
        val opBox = opLine.boundingBox ?: continue
        val opCy = opBox.exactCenterY()
        val band = max(opBox.height() * 0.75f, 24f)
        val maxDx = max(opBox.width() * 4.5f, 360f)

        val cands = toks.mapNotNull { t ->
            val m = numRegex.find(t.text) ?: return@mapNotNull null
            if (m.groupValues[1].isNotEmpty()) return@mapNotNull null // -1 같은 음수는 제외
            val bx = t.box
            // 숫자 바로 왼쪽에 따로 떨어진 마이너스 기호가 있으면 음수로 보고 제외
            val hasMinusBefore = toks.any { o ->
                o.text.length <= 2 && o.text.any { ch -> ch in STOCK_MINUS_CHARS } &&
                        o.box.right <= bx.left + 8 && (bx.left - o.box.right) <= max(bx.height() * 0.9f, 30f) &&
                        abs(o.box.exactCenterY() - bx.exactCenterY()) <= bx.height()
            }
            if (hasMinusBefore) return@mapNotNull null
            if (bx.left < opBox.right - 12) return@mapNotNull null          // 라벨 왼쪽 숫자(금일판매수량 등) 제외
            if (bx.left - opBox.right > maxDx) return@mapNotNull null
            val dyOp = abs(bx.exactCenterY() - opCy)
            if (dyOp > band) return@mapNotNull null                          // 다른 줄(전산재고 줄 등) 제외
            val dyJeon = jeonBoxes.minOfOrNull { abs(bx.exactCenterY() - it.exactCenterY()) }
            if (dyJeon != null && dyJeon < dyOp) return@mapNotNull null      // 전산재고 줄에 더 가까우면 제외
            Triple(dyOp, bx.left, m.groupValues[2].toIntOrNull() ?: return@mapNotNull null)
        }.sortedWith(compareBy({ it.first }, { it.second }))

        if (cands.isNotEmpty()) return cands.first().third
    }
    return null
}

internal data class InquiryInfo(
    val name: String = "",
    val volume: String = "",
    val price: String = "",
    val opQty: Int? = null
)

// 같은 글자(제품명·가격)가 연속으로 N번 읽혀야 확정
internal class StableVoter(private val need: Int) {
    private var last: String? = null
    private var count = 0
    fun reset() { last = null; count = 0 }
    fun feed(v: String?): String? {
        if (v.isNullOrBlank()) return null
        if (v == last) count++ else { last = v; count = 1 }
        return if (count >= need) v else null
    }
}

// 포스 "상품조회" 화면에서 제품명·용량·매가(판매가격)·운영재고를 읽습니다.
internal fun parseProductInquiryScreen(visionText: Text, expectedBarcode: String): InquiryInfo {
    val lines = visionText.textBlocks.flatMap { it.lines }.filter { it.boundingBox != null }
    if (lines.isEmpty()) return InquiryInfo()
    fun nsp(s: String) = s.replace(" ", "").replace(" ", "")

    val uiWords = listOf(
        "운영재고", "전산재고", "상품코드", "상품분류", "발주", "행사", "입고", "폐기",
        "이익률", "점매가", "판매수량", "재고수정", "바코드인쇄", "판매등록", "닫기", "조회", "저장", "금일", "매가"
    )
    fun usable(t: String): Boolean {
        val n = nsp(t)
        if (n.count { it in '가'..'힣' } < 2) return false
        if (uiWords.any { n.contains(it) }) return false
        if (Regex("""[\[\]]|\d\+\d|~""").containsMatchIn(n)) return false   // 행사정보·기간 줄 제외
        if (n.count { it.isDigit() } >= 9) return false
        return true
    }

    // ---- 제품명: 바코드 숫자 줄 바로 위의 큰 글씨 ----
    val anchor = expectedBarcode.filter { it.isDigit() }.takeIf { it.length >= 8 }?.takeLast(8)
    val barcodeLine = if (anchor != null) {
        lines.firstOrNull { nsp(it.text).filter { c -> c.isDigit() }.contains(anchor) }
    } else null

    var rawName: String? = null
    if (barcodeLine != null) {
        val b = barcodeLine.boundingBox!!
        rawName = lines.asSequence()
            .filter { it !== barcodeLine }
            .mapNotNull { l ->
                val bx = l.boundingBox!!
                val gap = b.top - bx.bottom
                if (gap < -b.height() * 0.5f || gap > max(b.height() * 3.5f, 140f)) return@mapNotNull null
                if (abs(bx.left - b.left) > max(b.width() * 0.7f, 160f)) return@mapNotNull null
                if (!usable(l.text)) return@mapNotNull null
                Pair(abs(gap), l.text)
            }
            .minByOrNull { it.first }
            ?.second
    }
    if (rawName == null) {
        rawName = lines
            .filter { Regex("""^[가-힣A-Za-z0-9]{1,10}\)""").containsMatchIn(nsp(it.text)) && usable(it.text) }
            .maxByOrNull { it.boundingBox!!.height() }
            ?.text
    }

    var name = ""
    var volume = ""
    if (rawName != null) {
        val norm = normalizeVolumeOcr(rawName.trim())
        volume = findVolumeIn(tightenUnitSpaces(norm))
        name = cleanProductNameCandidate(norm, volume).trim()
        if (name.length < 2 || name.count { it in '가'..'힣' } < 2) name = ""
    }

    // ---- 판매가격: "매가" 라벨 오른쪽 숫자 ("점매가"는 제외) ----
    fun fmtWon(digitsRaw: String): String {
        val won = digitsRaw.replace(",", "").replace(".", "").toLongOrNull() ?: return ""
        return if (won in 100L..9_999_999L) "${String.format(Locale.US, "%,d", won)}원" else ""
    }
    var price = ""
    for (l in lines) {
        val n = nsp(l.text)
        val k = n.indexOf("매가")
        if (k < 0) continue
        if (k >= 1 && n[k - 1] == '점') continue
        val m = Regex("""^[:|]?(\d{1,3}(?:[,.]\d{3})+|\d{3,6})""").find(n.substring(k + 2))
        if (m != null) {
            price = fmtWon(m.groupValues[1])
            if (price.isNotBlank()) break
        }
    }
    if (price.isBlank()) {
        // 라벨과 숫자가 따로 읽힌 경우: 같은 줄 오른쪽에서 가장 가까운 숫자
        val labelLine = lines.firstOrNull { nsp(it.text) == "매가" }
        val lb = labelLine?.boundingBox
        if (lb != null) {
            val toks = lines.flatMap { ln ->
                if (ln.elements.isEmpty()) listOf(Pair(ln.text.trim(), ln.boundingBox!!))
                else ln.elements.mapNotNull { el -> el.boundingBox?.let { Pair(el.text.trim(), it) } }
            }
            val best = toks.mapNotNull { (t, bx) ->
                val m = Regex("""^(\d{1,3}(?:[,.]\d{3})+|\d{3,6})$""").find(t) ?: return@mapNotNull null
                if (bx.left < lb.right - 6) return@mapNotNull null
                if (abs(bx.exactCenterY() - lb.exactCenterY()) > max(lb.height() * 0.75f, 24f)) return@mapNotNull null
                Pair(bx.left - lb.right, m.groupValues[1])
            }.minByOrNull { it.first }
            if (best != null) price = fmtWon(best.second)
        }
    }

    return InquiryInfo(
        name = name,
        volume = volume,
        price = price,
        opQty = extractOperatingStockFromVisionText(visionText)
    )
}

private fun cleanProductNameCandidate(rawLine: String, volume: String): String {
    var cleaned = normalizeVolumeOcr(rawLine)
        .replace(Regex("""[|•·▪▫▶▷■□★☆※]+"""), " ")
        .replace(Regex("""\b880\d{9,11}\b"""), "")
        .replace(Regex("""\[[^\]]*(?:행사|증정|할인|1\+1|2\+1|3\+1|단독|신상|추천|PB)[^\]]*]"""), "")
        .replace(Regex("""\([^)]*(?:행사|증정|할인|1\+1|2\+1|3\+1|단독|신상|추천)[^)]*\)"""), "")
        .replace(Regex("""[123]\s*\+\s*[123]\s*(?:행사|증정)?"""), "")
        .replace(Regex("""2\s*개\s*(?:얼마|\d[\d,]*(?![\d,])(?!\s*%)\s*원?|\d+\s*천\s*원?)"""), "")
        .replace(Regex("""\d{1,3}(?:,\d{3})+\s*원?|\d+\s*천\s*원"""), "")
        .replace(Regex("""\d{1,3}(?:,\d{3})+\b"""), "")
        .replace(Regex("""외\s*\d+종.*$"""), "")
        .replace(Regex("""(?:단가|개당|100ml당|10g당)\s*[\d,.\s원]+"""), "")

    // "740ml캔", "330ml병" 처럼 용량 바로 뒤에 붙은 용기 글자는 제품명에서 제외
    cleaned = cleaned.replace(
        Regex("""(\d(?:\.\d+)?\s*(?:ml|mL|ML|Ml|㎖|l|L|g|kg)\s*)(?:캔|병)"""), "$1"
    )
    if (volume.isNotBlank()) {
        cleaned = cleaned.replace(Regex(Regex.escape(volume), RegexOption.IGNORE_CASE), "")
    }
    cleaned = cleaned
        .replace(Regex("""\d+(\.\d+)?\s*(ml|mL|ML|l|L|g|kg|개입|매입)\b"""), "")
        .replace(Regex("""\s+"""), " ")
        .trim()
        .trim('-', '/', ':', '.', ',')

    cleaned = cleaned.replace(Regex("""([가-힣A-Za-z0-9]{1,8})\)\s+([가-힣A-Za-z0-9])"""), "$1)$2")
    return cleaned.trim()
}

private fun isNoiseTagLine(line: String, barcode: String, volume: String, eventPeriod: String): Boolean {
    val trimmed = line.trim()
    if (trimmed.isEmpty()) return true
    val noSpace = trimmed.replace(" ", "")

    if (Regex("""(?i)www|\.co\.kr|코리아세븐|7-?eleven|세븐일레븐|당\s*[\d,]+\s*원""").containsMatchIn(trimmed)) return true
    if (Regex("""(?i)골라담기|담기상품|교차구매|구매시행사|행사가적용|세븐APP|쏙보관|쏘옥보관""").containsMatchIn(noSpace)) return true
    if (Regex("""브랜드/?가격|상관없이|보관불가|이상구매|구매시|전통주\d?병|\d+%할인|\d개\d+%|^할인$|^교차$""").containsMatchIn(noSpace)) return true
    if (eventPeriod.isNotBlank() && trimmed.contains(eventPeriod)) return true
    if (Regex("""\d{4}\s*년|\d{1,2}\s*월\s*\d{1,2}\s*일|\d{1,2}[./]\d{1,2}""").containsMatchIn(trimmed)) return true
    if (barcode.isNotBlank() && noSpace.contains(barcode)) return true
    if (volume.isNotBlank() && noSpace.equals(volume, ignoreCase = true)) return true
    if (Regex("""^[\d,.\s원개+\-~()천각%/\\:*#]+$""").matches(trimmed)) return true
    if (!Regex("""[가-힣A-Za-z]{2,}""").containsMatchIn(trimmed)) return true

    val exactStopWords = setOf(
        "상품코드", "매가", "금일 판매 수량", "운영재고", "전산재고",
        "점매가", "이익률", "입고예정수량", "상품분류", "발주가능 요일",
        "폐기대상", "일판매수량", "최소발주량", "행사기간", "행사정보",
        "발주수량", "운영재고수정", "조회", "바코드인쇄", "판매등록", "닫기",
        "세븐일레븐", "7-ELEVEN", "7ELEVEN", "SEVEN ELEVEN",
        "행사상품", "증정행사", "할인행사", "교차증정", "교차가능",
        "신상품", "인기상품", "추천상품", "단독상품", "균일가",
        "주의사항", "유의사항", "안내사항", "문의전화", "고객센터"
    )
    if (trimmed in exactStopWords || noSpace in exactStopWords) return true

    val noiseKeywords = listOf(
        "운영재고", "전산재고", "입고예정", "발주가능", "판매수량",
        "이익률", "상품분류", "상품코드", "바코드인쇄", "판매등록",
        "행사기간", "행사정보", "교차증정", "교차가능", "증정품",
        "100ml당", "10g당", "기준단가", "소비자가", "정상가", "할인가",
        "유의사항", "주의사항", "반품불가", "교환불가", "점포문의", "영업시간"
    )
    if (noiseKeywords.any { noSpace.contains(it) }) return true

    if (Regex("""^(?:[123]\+[123]|동일|교차|증정|할인|행사|구매시|적용|제외|\s)+$""").matches(trimmed)) {
        return true
    }

    return false
}

private fun scoreProductNameCandidate(candidate: String, topBiasBonus: Int = 0): Int {
    if (candidate.length < 2) return -999
    val koreanCount = candidate.count { it in '가'..'힣' }
    val alphaCount = candidate.count { it in 'A'..'Z' || it in 'a'..'z' }
    val digitCount = candidate.count { it.isDigit() }

    if (koreanCount == 0 && alphaCount < 3) return -999

    val hasBrandParen = Regex("""^[가-힣A-Za-z0-9]{1,8}\)[가-힣A-Za-z0-9]""").containsMatchIn(candidate)
    val brandBonus = if (hasBrandParen) 18 else if (candidate.contains(")")) 8 else 0

    val lengthBonus = when (candidate.length) {
        in 4..22 -> 10
        in 2..3 -> 2
        else -> 5
    }

    val koreanBonus = koreanCount * 3
    val alphaBonus = min(alphaCount, 6)
    val digitPenalty = if (digitCount > koreanCount + alphaCount) -12 else 0
    val uiWordPenalty = if (
        listOf("조회", "수량", "재고", "발주", "기간", "매가", "단가", "증정", "교차", "세븐", "안내", "주의").any { candidate.contains(it) }
    ) -18 else 0

    return koreanBonus + alphaBonus + brandBonus + lengthBonus + topBiasBonus + digitPenalty + uiWordPenalty
}

private fun parseTagDetails(
    visionText: Text,
    barcodeHint: String,
    cropW: Int = 0,
    cropH: Int = 0,
    cropBitmap: Bitmap? = null
): ParsedTagInfo {
    val fullText = visionText.text
    if (!isLikelyEventTagText(fullText, barcodeHint)) {
        return ParsedTagInfo()
    }

    val lines = fullText.lines()
        .map { it.trim() }
        .filter { it.isNotBlank() }

    val allDigitsCandidates = Regex("""\b880\d{9,11}\b|\b\d{12,14}\b""")
        .findAll(fullText.replace(" ", ""))
        .map { it.value }
        .toList()

    val bottomLeftBarcode = if (cropW > 0 && cropH > 0) {
        extractBottomLeftBarcodeDigits(visionText, cropW, cropH)
    } else ""

    val barcode = when {
        bottomLeftBarcode.isNotBlank() -> bottomLeftBarcode
        cropW > 0 -> barcodeHint   // 틀 스캔 중에는 왼쪽 하단 숫자만 인정
        allDigitsCandidates.isNotEmpty() -> allDigitsCandidates.first()
        else -> barcodeHint
    }

    val volume = extractVolumeText(visionText, fullText)

    val today = LocalDate.now()
    val earlyPlus = Regex("""[123]\s*\+\s*[123]""").containsMatchIn(fullText)
    val earlyTwoFor = extractTwoForPriceEventText(visionText, fullText).isNotBlank()
    val rangeSignal = Regex(
        """(?<![\d.])\d{1,2}\s*[./]\s*\d{1,2}\s*[~∼～〜\-–—]\s*\d{1,2}\s*[./]\s*\d{1,2}(?!\d)|\d{1,2}\s*월\s*\d{1,2}\s*일\s*(?:부터|~|까지)|\d{1,2}\s*일\s*(?:부터)?\s*~\s*\d{1,2}\s*일|까지|행사|증정|교차|기간|덤"""
    ).containsMatchIn(fullText)
    // 배경에 보이는 "2+1" 스티커만으로는 행사태그로 보지 않음 (행사기간·행사 글자가 함께 있어야 인정)
    val isEventTag = earlyTwoFor || rangeSignal
    val (eventPeriod, shortPeriodEndDate) = if (isEventTag) {
        extractTopDatePeriod(visionText, fullText, today)
    } else {
        "" to null
    }
    val operatingStockQty = extractOperatingStockFromVisionText(visionText)

    val plusMatch = Regex("""([123])\s*\+\s*([123])""").find(fullText)
    val plusCode = plusMatch?.let { "${it.groupValues[1]}+${it.groupValues[2]}" } ?: ""
    val twoForText = extractTwoForPriceEventText(visionText, fullText)

    val gollaCount = Regex("""([2-9])\s*개\s*골\s*라\s*담\s*기""").find(fullText)?.groupValues?.get(1)
    val promoForInfo = if (isEventTag) extractPromoPriceText(visionText, fullText) else ""
    val pctMatch = Regex("""([2-9])\s*개\s*(\d{1,2})\s*%\s*할\s*인""").find(fullText)
    val pctCount = pctMatch?.groupValues?.get(1)?.toIntOrNull()
    val pctRate = pctMatch?.groupValues?.get(2)?.toIntOrNull()
    val saleOnly = lines.any { it.replace(" ", "") == "할인" }
    val eventInfo = if (!isEventTag) "" else when {
        pctCount != null && pctRate != null -> "${pctCount}개 ${pctRate}% 할인"
        plusCode.isNotBlank() && twoForText.isNotBlank() -> "$plusCode / $twoForText"
        plusCode.isNotBlank() -> "${plusCode}행사"
        gollaCount != null -> "${gollaCount}개 골라담기"
        twoForText.isNotBlank() -> twoForText
        saleOnly && promoForInfo.isBlank() -> "할인"
        promoForInfo.isNotBlank() -> "${promoForInfo.substringBefore("개")}개 골라담기"
        else -> {
            val rawEventLine = lines.firstOrNull { line ->
                val isPeriod = eventPeriod.isNotBlank() && line.contains(eventPeriod)
                !isPeriod && !line.contains("행사기간") &&
                        !line.contains("구매시") && !line.contains("적용") &&
                        (line.contains("행사") || line.contains("+") || line.contains("천원"))
            }.orEmpty()
            rawEventLine
        }
    }

    val tagBottomPrice = if (cropW > 0 && cropH > 0) {
        extractTagBottomPrice(visionText, cropBitmap, cropH, barcode, if (isEventTag) 0.50f else 0.30f)
    } else ""
    val bottomRightPrice = tagBottomPrice.ifBlank {
        extractBottomRightLargestPrice(visionText, barcode, volume)
    }
    val basePriceWon = bottomRightPrice.filter { it.isDigit() }.toLongOrNull()
    val promoPrice = if (!isEventTag) {
        ""
    } else if (pctCount != null && pctRate != null) {
        if (basePriceWon != null && basePriceWon > 0) {
            val total = basePriceWon * pctCount * (100 - pctRate) / 100
            "${pctCount}개 ${String.format(Locale.US, "%,d", total)}원"
        } else ""
    } else {
        extractPromoPriceText(visionText, fullText).ifBlank {
            if (twoForText.isNotBlank() && !twoForText.contains("얼마")) twoForText
            else if (saleOnly && basePriceWon != null && basePriceWon > 0) bottomRightPrice
            else ""
        }
    }

    val visionLines = visionText.textBlocks.flatMap { it.lines }
    val validVisionEntries = visionLines.mapNotNull { vLine ->
        val raw = vLine.text.trim()
        // 상품명이 두 줄일 때 둘째 줄이 "바24g" 처럼 한두 글자 + 용량뿐인 경우: 글자만 이어 붙이기용으로 남김
        val shortTail = Regex("""^([가-힣]{1,2})\s*\d+(?:\.\d+)?\s*(?:ml|mL|ML|g|kg|l|L)$""").find(raw)
        if (shortTail != null && vLine.boundingBox != null) {
            return@mapNotNull Triple(shortTail.groupValues[1], vLine.boundingBox, raw)
        }
        if (isNoiseTagLine(raw, barcode, volume, eventPeriod)) return@mapNotNull null
        val cleaned = cleanProductNameCandidate(raw, volume)
        if (cleaned.length < 2) return@mapNotNull null
        Triple(cleaned, vLine.boundingBox, raw)
    }

    val scoredCandidates = mutableListOf<Pair<String, Int>>()

    validVisionEntries.forEachIndexed { idx, (cleaned, box, _) ->
        val topBonus = when {
            idx == 0 -> 6
            idx == 1 -> 4
            idx == 2 -> 2
            else -> 0
        }
        val isTailOnly = Regex("""^([가-힣]{1,2})\s*\d+(?:\.\d+)?\s*(?:ml|mL|ML|g|kg|l|L)$""").matches(validVisionEntries[idx].third)
        if (!isTailOnly) scoredCandidates.add(cleaned to scoreProductNameCandidate(cleaned, topBonus))

        if (box != null && idx + 1 < validVisionEntries.size) {
            val (nextCleaned, nextBox, _) = validVisionEntries[idx + 1]
            if (nextBox != null) {
                val verticalGap = nextBox.top - box.bottom
                val maxLineHeight = max(box.height(), nextBox.height()).coerceAtLeast(24)
                val looksLikeContinuation = verticalGap in -10..(maxLineHeight * 1.35).toInt() &&
                        !nextCleaned.contains(")") &&
                        (cleaned.length + nextCleaned.length) <= 26
                if (looksLikeContinuation) {
                    val merged = "$cleaned$nextCleaned"
                    scoredCandidates.add(merged to (scoreProductNameCandidate(merged, topBonus) + 4))
                }
            }
        }
    }

    if (scoredCandidates.isEmpty()) {
        lines.forEachIndexed { idx, line ->
            if (!isNoiseTagLine(line, barcode, volume, eventPeriod)) {
                val cleaned = cleanProductNameCandidate(line, volume)
                if (cleaned.length >= 2) {
                    val topBonus = if (idx <= 2) 4 else 0
                    scoredCandidates.add(cleaned to scoreProductNameCandidate(cleaned, topBonus))
                }
            }
        }
    }

    val bestName = scoredCandidates
        .maxByOrNull { it.second }
        ?.takeIf { it.second > 0 }
        ?.first
        ?: ""

    // 글자와 붙어 있는 숫자 1이 ] 로, 단위 g가 9로 읽히는 오인식 바로잡기 (예: "과자]439" → "과자143g")
    var fixName = bestName.replace(Regex("""(?<=[가-힣A-Za-z])[\]\[|!](?=\d)"""), "1")
    var fixVolume = volume
    if (fixVolume.isBlank()) {
        val tm = Regex("""^(.*[가-힣A-Za-z)])(\d{2,3})9$""").find(fixName)
        if (tm != null) {
            fixName = tm.groupValues[1]
            fixVolume = tm.groupValues[2] + "g"
        }
    } else if (Regex("""^\d{2,3}9$""").matches(fixVolume)) {
        fixVolume = fixVolume.dropLast(1) + "g"
    }

    return ParsedTagInfo(
        barcode = barcode,
        name = fixName,
        volume = fixVolume,
        price = bottomRightPrice,
        promoPrice = promoPrice,
        eventInfo = eventInfo,
        eventPeriod = eventPeriod,
        operatingStockQty = operatingStockQty,
        shortPeriodEndDate = shortPeriodEndDate,
        isGeneralLabel = !isEventTag
    )
}

// ===== 프라이스인쇄 탭에서 행사태그 인식을 그대로 쓰기 위한 연결 함수 =====
internal data class PcTagLite(val barcode: String, val name: String, val volume: String, val price: String)

internal fun parseEventTagForPriceCard(
    visionText: Text,
    barcodeHint: String,
    cropW: Int,
    cropH: Int,
    cropBitmap: Bitmap?
): PcTagLite? {
    val p = parseTagDetails(visionText, barcodeHint, cropW, cropH, cropBitmap)
    val code = extractBottomLeftBarcodeDigits(visionText, cropW, cropH)
    val known = KNOWN_TAG_PRODUCTS[code]
    val name = known?.first ?: p.name
    val volume = known?.second?.ifBlank { p.volume } ?: p.volume
    if (name.isBlank() && p.price.isBlank()) return null
    return PcTagLite(code, name, volume, p.price)
}

// 틀 안쪽 왼쪽 아래 바코드를 우선 고르고, 없으면 첫 번째 바코드
internal fun pickBottomLeftBarcodeForPc(barcodes: List<Barcode>, cropW: Int, cropH: Int): String =
    pickBottomLeftBarcode(barcodes, cropW, cropH)

@Composable
private fun VisualBarcodePreview(
    code: String,
    bitmap: Bitmap?,
    modifier: Modifier = Modifier
) {
    val clean = code.filter { it.isDigit() }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "바코드",
            modifier = modifier
        )
    } else if (clean.isNotEmpty()) {
        val pattern = remember(clean) {
            buildList {
                clean.forEachIndexed { idx, ch ->
                    val digit = ch.digitToInt()
                    add(true to (1 + (digit % 3)))
                    add(false to 1)
                    add(true to (1 + ((digit + idx) % 2)))
                    add(false to 1)
                }
            }
        }
        val totalUnits = remember(pattern) { pattern.sumOf { it.second }.coerceAtLeast(1) }
        Canvas(modifier = modifier) {
            var xCursor = 0f
            val unitWidth = size.width / totalUnits.toFloat()
            for ((isBar, units) in pattern) {
                val w = units * unitWidth
                if (isBar) {
                    drawRect(
                        color = Color.Black,
                        topLeft = Offset(xCursor, 0f),
                        size = Size(max(w, 1.5f), size.height)
                    )
                }
                xCursor += w
            }
        }
    }
}

@Composable
private fun VisualQrPreview(
    code: String,
    bitmap: Bitmap?,
    modifier: Modifier = Modifier
) {
    val clean = code.trim()
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "QR 코드",
            modifier = modifier
        )
    } else if (clean.isNotEmpty()) {
        val gridSize = 15
        val matrix = remember(clean) {
            val arr = Array(gridSize) { BooleanArray(gridSize) }
            fun drawFinder(r0: Int, c0: Int) {
                for (r in 0 until 5) {
                    for (c in 0 until 5) {
                        val border = r == 0 || r == 4 || c == 0 || c == 4
                        val center = r in 1..3 && c in 1..3
                        arr[r0 + r][c0 + c] = border || center
                    }
                }
            }
            drawFinder(0, 0)
            drawFinder(0, gridSize - 5)
            drawFinder(gridSize - 5, 0)

            var hash = 2166136261L
            for (ch in clean) {
                hash = (hash xor ch.code.toLong()) * 16777619L
            }
            for (r in 0 until gridSize) {
                for (c in 0 until gridSize) {
                    val inTopLeft = r < 6 && c < 6
                    val inTopRight = r < 6 && c >= gridSize - 6
                    val inBottomLeft = r >= gridSize - 6 && c < 6
                    if (!inTopLeft && !inTopRight && !inBottomLeft) {
                        val bit = ((hash ushr ((r * gridSize + c) % 48)) and 1L) == 1L
                        arr[r][c] = bit || ((r + c) % 4 == 0)
                    }
                }
            }
            arr
        }
        Canvas(modifier = modifier) {
            val cellW = size.width / gridSize.toFloat()
            val cellH = size.height / gridSize.toFloat()
            for (r in 0 until gridSize) {
                for (c in 0 until gridSize) {
                    if (matrix[r][c]) {
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset(c * cellW, r * cellH),
                            size = Size(cellW + 0.4f, cellH + 0.4f)
                        )
                    }
                }
            }
        }
    }
}

object PleasantTonePlayer {
    private val audioExecutor = Executors.newSingleThreadExecutor()

    @Volatile
    private var alarmLoopPlaying = false

    private fun playBlockingSequence(
        notes: List<Triple<Double, Int, Double>>,
        usage: Int = AudioAttributes.USAGE_ALARM
    ) {
        try {
            val sampleRate = 44100
            val totalSamples = notes.sumOf { (_, durationMs, _) ->
                (sampleRate * durationMs) / 1000
            }
            if (totalSamples <= 0) return

            val pcm = ShortArray(totalSamples)
            var cursor = 0

            for ((freq, durationMs, gain) in notes) {
                val count = (sampleRate * durationMs) / 1000
                val attackSamples = (sampleRate * 0.025).toInt().coerceAtLeast(1)
                val durationSec = durationMs / 1000.0

                for (i in 0 until count) {
                    if (cursor + i >= pcm.size) break
                    val t = i.toDouble() / sampleRate
                    val progress = (i.toDouble() / count).coerceIn(0.0, 1.0)
                    val attack = if (i < attackSamples) i.toDouble() / attackSamples else 1.0
                    val decay = exp(-2.7 * progress) * (1.0 - progress * 0.25)
                    val envelope = attack * decay * gain * (1.0 / (1.0 + 0.12 * durationSec))

                    val wave = sin(2.0 * PI * freq * t) * 0.78 +
                            sin(2.0 * PI * (freq * 2.0) * t + 0.2) * 0.16 +
                            sin(2.0 * PI * (freq * 0.5) * t) * 0.06

                    val sampleValue = (wave * envelope * Short.MAX_VALUE).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    pcm[cursor + i] = sampleValue.toShort()
                }
                cursor += count
            }

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(usage)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep((notes.sumOf { it.second } + 80).toLong().coerceAtLeast(100L))
            track.stop()
            track.release()
        } catch (_: Exception) {
        }
    }

    private fun playToneSequence(notes: List<Triple<Double, Int, Double>>) {
        audioExecutor.execute {
            playBlockingSequence(notes, AudioAttributes.USAGE_ALARM)
        }
    }

    fun playGentleAlarmBell() {
        if (alarmLoopPlaying) return
        alarmLoopPlaying = true
        audioExecutor.execute {
            try {
                val gentlePattern = listOf(
                    Triple(523.25, 220, 0.10),
                    Triple(659.25, 220, 0.10),
                    Triple(783.99, 240, 0.11),
                    Triple(1046.50, 340, 0.11),
                    Triple(783.99, 220, 0.09),
                    Triple(659.25, 320, 0.09)
                )
                while (alarmLoopPlaying) {
                    playBlockingSequence(gentlePattern, AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    var waited = 0
                    while (alarmLoopPlaying && waited < 4500) {
                        Thread.sleep(100L)
                        waited += 100
                    }
                }
            } catch (_: Exception) {
            } finally {
                alarmLoopPlaying = false
            }
        }
    }

    fun stopGentleAlarmBell() {
        alarmLoopPlaying = false
    }

    fun playScanChime() {
        playToneSequence(
            listOf(
                Triple(698.46, 85, 0.18),
                Triple(880.00, 90, 0.18),
                Triple(1046.50, 190, 0.19)
            )
        )
    }

    fun playSuccessBell() {
        playToneSequence(
            listOf(
                Triple(523.25, 85, 0.16),
                Triple(659.25, 85, 0.16),
                Triple(783.99, 95, 0.17),
                Triple(1046.50, 240, 0.17)
            )
        )
    }

    fun playSoftAlert() {
        playToneSequence(
            listOf(
                Triple(783.99, 120, 0.16),
                Triple(659.25, 200, 0.16)
            )
        )
    }

    fun vibrateNow(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(
                    VibrationEffect.createWaveform(longArrayOf(0, 240, 220, 240), -1)
                )
            } else {
                @Suppress("DEPRECATION")
                val vib = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vib.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 240, 220, 240), -1))
                } else {
                    @Suppress("DEPRECATION")
                    vib.vibrate(450)
                }
            }
        } catch (_: Exception) {
        }
    }

    fun stopVibration(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.cancel()
            } else {
                @Suppress("DEPRECATION")
                val vib = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                vib.cancel()
            }
        } catch (_: Exception) {
        }
    }
}

private data class ShortPeriodAlarmPrompt(
    val endDay: Int,
    val message: String,
    val targetAlarmDate: String,
    val targetDisplayLabel: String,
    val eventTitle: String,
    val isSingleDate: Boolean = false,
    val titlePrefix: String = "",
    val code: String = ""
)

class MainActivity : ComponentActivity() {
    private var ringingAlarmState by mutableStateOf<OrderAlarmItem?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT
            )
        )
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        actionBar?.hide()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        try {
            OrderAlarmNotificationHelper.ensureChannel(this)
        } catch (_: Exception) {
        }
        handleIncomingAlarmIntent(intent)

        setContent {
            SmartBarcodeApp(
                incomingRingingAlarm = ringingAlarmState,
                onClearIncomingRingingAlarm = { ringingAlarmState = null },
                onDismissRingingAlarm = { dismissedId ->
                    clearAlarmIntentExtras()
                    ringingAlarmState = null
                    stopAlarmServiceNow()
                    PleasantTonePlayer.stopGentleAlarmBell()
                    PleasantTonePlayer.stopVibration(this)
                    try {
                        OrderAlarmNotificationHelper.cancelAlarm(this, dismissedId)
                    } catch (_: Exception) {
                    }
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingAlarmIntent(intent)
    }

    override fun onDestroy() {
        PleasantTonePlayer.stopGentleAlarmBell()
        super.onDestroy()
    }

    private fun stopAlarmServiceNow() {
        try {
            val stopIntent = Intent(this, OrderAlarmService::class.java).apply {
                action = OrderAlarmService.ACTION_STOP_ALARM
            }
            startService(stopIntent)
        } catch (_: Exception) {
        }
    }

    private fun clearAlarmIntentExtras() {
        intent?.removeExtra(OrderAlarmReceiver.EXTRA_TRIGGER_ALARM)
        intent?.removeExtra(OrderAlarmReceiver.EXTRA_ALARM_ID)
        intent?.removeExtra(OrderAlarmReceiver.EXTRA_ALARM_DATE)
        intent?.removeExtra(OrderAlarmReceiver.EXTRA_ALARM_TIME)
        intent?.removeExtra(OrderAlarmReceiver.EXTRA_ALARM_EVENT)
        intent?.removeExtra(OrderAlarmReceiver.EXTRA_RINGING_ALARM_ID)
        intent?.removeExtra(OrderAlarmReceiver.EXTRA_DATE)
        intent?.removeExtra(OrderAlarmReceiver.EXTRA_EVENT_NAME)
        intent?.action = Intent.ACTION_MAIN
    }

    private fun handleIncomingAlarmIntent(intent: Intent?) {
        if (intent == null) return
        val fromCustom = intent.getBooleanExtra(OrderAlarmReceiver.EXTRA_TRIGGER_ALARM, false)
        val alarmId = intent.getStringExtra(OrderAlarmReceiver.EXTRA_ALARM_ID)
            ?: intent.getStringExtra(OrderAlarmReceiver.EXTRA_RINGING_ALARM_ID)
        if (!fromCustom && alarmId == null) return

        val dateStr = intent.getStringExtra(OrderAlarmReceiver.EXTRA_ALARM_DATE)
            ?: intent.getStringExtra(OrderAlarmReceiver.EXTRA_DATE)
            ?: LocalDate.now().toString()
        val timeStr = intent.getStringExtra(OrderAlarmReceiver.EXTRA_ALARM_TIME)
            ?: "${String.format(Locale.US, "%02d", LocalDateTime.now().hour)}:${String.format(Locale.US, "%02d", LocalDateTime.now().minute)}"
        val eventName = intent.getStringExtra(OrderAlarmReceiver.EXTRA_ALARM_EVENT)
            ?: intent.getStringExtra(OrderAlarmReceiver.EXTRA_EVENT_NAME)
            ?: ""

        ringingAlarmState = OrderAlarmItem(
            id = alarmId ?: "alarm_${System.currentTimeMillis()}",
            date = dateStr,
            deadlineTime = timeStr,
            ringTime = timeStr,
            eventName = eventName,
            enabled = true
        )
        PleasantTonePlayer.playGentleAlarmBell()
    }
}

@Composable
private fun AlarmPermRow(
    title: String,
    desc: String,
    ok: Boolean,
    onOpen: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (ok) SoftGreen else SoftOrange)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            if (ok) "✔" else "✖",
            color = if (ok) SevenGreen else SevenRed,
            fontSize = 18.sp,
            fontWeight = FontWeight.Black
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TextDark, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            Text(desc, color = TextSub, fontSize = 12.sp)
        }
        if (!ok) {
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onOpen,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SevenGreen, contentColor = Color.White)
            ) {
                Text("설정", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
fun SmartBarcodeApp(
    incomingRingingAlarm: OrderAlarmItem?,
    onClearIncomingRingingAlarm: () -> Unit,
    onDismissRingingAlarm: (String) -> Unit
) {
    val context = LocalContext.current
    val storePrefs = remember { StorePrefs(context) }

    // 새 버전이 있으면 안내창을 띄움 (version.json 확인)
    AppUpdateGate()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        try {
            OrderAlarmNotificationHelper.rescheduleAllEnabledAlarms(context)
        } catch (_: Exception) {
        }
    }

    var activeTab by remember { mutableIntStateOf(-1) }   // -1 = 홈 화면
    var showPromoMaster by remember { mutableStateOf(false) }   // 마스터 모드(버전 글자를 길게 누르면 열림)
    var scannerReady by remember { mutableStateOf(false) }

    // ===== 뒤로가기 종료 확인 팝업 =====
    var showExitConfirm by remember { mutableStateOf(false) }
    BackHandler(enabled = !showExitConfirm) {
        showExitConfirm = true
    }
    if (showExitConfirm) {
        Dialog(
            onDismissRequest = { showExitConfirm = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier
                    .width(260.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White)
            ) {
                // 세븐일레븐 3색 띠 (주황 · 초록 · 빨강)
                Row(modifier = Modifier.fillMaxWidth().height(6.dp)) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight().background(SevenOrange))
                    Box(modifier = Modifier.weight(1f).fillMaxHeight().background(SevenGreen))
                    Box(modifier = Modifier.weight(1f).fillMaxHeight().background(SevenRed))
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "경영주 도우미앱을",
                        color = TextDark,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        "종료하시겠습니까?",
                        color = SevenGreen,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showExitConfirm = false },
                            modifier = Modifier.weight(1f).height(42.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.5.dp, SevenGreen)
                        ) {
                            Text("취소", color = SevenGreen, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Button(
                            onClick = {
                                showExitConfirm = false
                                (context as? android.app.Activity)?.finish()
                            },
                            modifier = Modifier.weight(1f).height(42.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SevenRed, contentColor = Color.White)
                        ) {
                            Text("종료", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }

    // ===== 앱이 종료돼도 알람 팝업이 뜨기 위한 권한 안내 =====
    var permRefresh by remember { mutableIntStateOf(0) }
    var permDialogDismissed by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val owner = context as? androidx.lifecycle.LifecycleOwner
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) permRefresh++
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
    val overlayOk = remember(permRefresh) { OrderAlarmNotificationHelper.canDrawOverlay(context) }
    val fullScreenOk = remember(permRefresh) { OrderAlarmNotificationHelper.canUseFullScreen(context) }
    val batteryOk = remember(permRefresh) { OrderAlarmNotificationHelper.isIgnoringBatteryOptimizations(context) }
    val openSettings: (Intent) -> Unit = { target ->
        try {
            context.startActivity(target)
        } catch (_: Exception) {
            try {
                context.startActivity(
                    Intent(
                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:${context.packageName}")
                    )
                )
            } catch (_: Exception) {
            }
        }
    }
    if ((!overlayOk || !fullScreenOk || !batteryOk) && !permDialogDismissed && !showExitConfirm) {
        Dialog(
            onDismissRequest = { permDialogDismissed = true },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White)
            ) {
                Row(modifier = Modifier.fillMaxWidth().height(6.dp)) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight().background(SevenOrange))
                    Box(modifier = Modifier.weight(1f).fillMaxHeight().background(SevenGreen))
                    Box(modifier = Modifier.weight(1f).fillMaxHeight().background(SevenRed))
                }
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("알람 팝업 설정", color = TextDark, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        "앱을 종료해도 알람 시간에 팝업이 뜨고 알람이 울리려면 아래 3가지를 모두 허용해 주세요.",
                        color = TextSub,
                        fontSize = 13.sp
                    )
                    AlarmPermRow(
                        title = "다른 앱 위에 표시",
                        desc = "앱이 꺼져 있어도 알람 팝업을 띄웁니다",
                        ok = overlayOk,
                        onOpen = { openSettings(OrderAlarmNotificationHelper.overlaySettingsIntent(context)) }
                    )
                    AlarmPermRow(
                        title = "전체 화면 알림",
                        desc = "화면이 꺼져 있거나 잠겨 있을 때 팝업을 띄웁니다",
                        ok = fullScreenOk,
                        onOpen = { openSettings(OrderAlarmNotificationHelper.fullScreenSettingsIntent(context)) }
                    )
                    AlarmPermRow(
                        title = "배터리 사용 제한 해제",
                        desc = "절전 모드에서도 알람이 정확히 울립니다",
                        ok = batteryOk,
                        onOpen = { openSettings(OrderAlarmNotificationHelper.batterySettingsIntent(context)) }
                    )
                    OutlinedButton(
                        onClick = { permDialogDismissed = true },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, SevenGreen)
                    ) {
                        Text("나중에", color = SevenGreen, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }

    var scanResetToken by remember { mutableIntStateOf(0) }
    var lastSpokenCode by remember { mutableStateOf("") }
    var lastScanBeepMs by remember { mutableStateOf(0L) }
    var announceSavedStockOnNextScan by remember { mutableStateOf(false) }
    var spokenSavedBarcodeSet by remember { mutableStateOf(setOf<String>()) }
    var lastAnnouncedStockCode by remember { mutableStateOf("") }

    var popupEditItem by remember { mutableStateOf<StockItem?>(null) }
    var popupSessionToken by remember { mutableIntStateOf(0) }

    var expiredEventNotice by remember { mutableStateOf("") }
    var checkedPeriodKeys by remember { mutableStateOf(setOf<String>()) }
    var promptedShortPeriodKeys by remember { mutableStateOf(setOf<String>()) }
    var shortPeriodPrompt by remember { mutableStateOf<ShortPeriodAlarmPrompt?>(null) }
    var pendingShortPrompt by remember { mutableStateOf<ShortPeriodAlarmPrompt?>(null) }

    var barcodeInput by remember { mutableStateOf("") }
    var parsedName by remember { mutableStateOf("") }
    var parsedVolume by remember { mutableStateOf("") }
    var parsedPrice by remember { mutableStateOf("") }
    var parsedPromoPrice by remember { mutableStateOf("") }
    var parsedEventInfo by remember { mutableStateOf("") }
    var parsedEventPeriod by remember { mutableStateOf("") }
    var stockQuantity by remember { mutableIntStateOf(1) }
    val mainStockVoter = remember { StockVoter(2) }
    var codeStampTrigger by remember { mutableIntStateOf(0) }
    var nameLockedBySaved by remember { mutableStateOf(false) }

    var stockDb by remember {
        mutableStateOf<MutableMap<String, String>>(
            try {
                storePrefs.loadStockMap().toMutableMap()
            } catch (_: Exception) {
                mutableMapOf()
            }
        )
    }
    var stockItems by remember {
        mutableStateOf<MutableList<StockItem>>(
            try {
                storePrefs.loadStockItems().toMutableList()
            } catch (_: Exception) {
                mutableListOf()
            }
        )
    }
    var alarms by remember {
        mutableStateOf<MutableList<OrderAlarmItem>>(
            try {
                storePrefs.loadAlarms().toMutableList()
            } catch (_: Exception) {
                mutableListOf()
            }
        )
    }
    var ringingAlarm by remember { mutableStateOf<OrderAlarmItem?>(null) }

    var showRegisteredBanner by remember { mutableStateOf(false) }
    var registeredBannerTitle by remember { mutableStateOf("✅ 등록완료") }
    var registeredBannerText by remember { mutableStateOf("") }

    LaunchedEffect(showRegisteredBanner) {
        if (showRegisteredBanner) {
            delay(1800L)
            showRegisteredBanner = false
        }
    }

    var startupPromptSpoken by remember { mutableStateOf(false) }
    val soundHelper = remember {
        SoundAndTtsHelper(context) {
            scannerReady = true
        }
    }

    LaunchedEffect(scannerReady, activeTab, popupEditItem, ringingAlarm) {
        if (scannerReady && !startupPromptSpoken && activeTab == 0 && popupEditItem == null && ringingAlarm == null) {
            startupPromptSpoken = true
            try {
                soundHelper.speak("행사태그를 비춰주세요.", interrupt = true)
            } catch (_: Exception) {
            }
        }
    }

    // 폐기달력 아침 브리핑: 앱을 켜면(하루 한 번) 확인해야 할 폐기 건수를 음성으로 안내
    // 오늘 할 일 알림 예약 (앱을 켤 때마다 다음 알림 시각을 다시 맞춘다)
    LaunchedEffect(Unit) {
        BriefingNotifier.scheduleNext(context)
    }

    // (음성 준비 신호가 늦거나 오지 않아도 앱 시작 2.5초 뒤에는 한 번 시도한다)
    LaunchedEffect(Unit) {
        delay(2500)
        hmBriefing(context, soundHelper, alarms)
    }
    LaunchedEffect(scannerReady) {
        if (scannerReady) hmBriefing(context, soundHelper, alarms)
    }

    // 행사기간 입력칸에 값이 들어오는 순간 (바코드/QR 생성 후) 알람 안내 팝업
    LaunchedEffect(parsedEventPeriod, barcodeInput) {
        val period = parsedEventPeriod.trim()
        val code = barcodeInput.filter { ch -> ch.isDigit() }
        if (period.isEmpty() || code.length < 8) return@LaunchedEffect
        val today = LocalDate.now()
        val endDate = parseEventEndDate(period, today) ?: return@LaunchedEffect
        if (endDate.isBefore(today)) return@LaunchedEffect
        val isSingle = !period.contains("~") && !period.contains("-") && !period.contains("부터")
        if (!isSingle) {
            val (startDate, _) = parsePeriodRangeToDates(period, today)
            val span = if (startDate != null) ChronoUnit.DAYS.between(startDate, endDate) else 0L
            // 한 달 전체(1일~30/31일)짜리 행사는 알람 안내 제외
            if (span >= 27L) return@LaunchedEffect
            if (ChronoUnit.DAYS.between(today, endDate) > 30L) return@LaunchedEffect
        }

        val alreadyRegistered = alarms.any { al ->
            al.date == endDate.toString() && al.eventName.contains(code)
        }
        val promptKey = "${endDate}|$code"
        if (alreadyRegistered || promptKey in promptedShortPeriodKeys) return@LaunchedEffect
        if (shortPeriodPrompt != null || pendingShortPrompt != null) return@LaunchedEffect
        promptedShortPeriodKeys = promptedShortPeriodKeys + promptKey

        val y = endDate.year
        val m = endDate.monthValue
        val d = endDate.dayOfMonth
        pendingShortPrompt = if (isSingle) {
            ShortPeriodAlarmPrompt(
                endDay = d,
                message = "행사기간이 ${y}년 ${m}월 ${d}일까지 입니다. 알람을 등록할까요?",
                targetAlarmDate = endDate.toString(),
                targetDisplayLabel = "${y}년 ${m}월 ${d}일 낮 12:00",
                eventTitle = "",
                isSingleDate = true,
                titlePrefix = "${y}년 ${m}월 ${d}일까지 행사",
                code = code
            )
        } else {
            ShortPeriodAlarmPrompt(
                endDay = d,
                message = "${m}월 ${d}일까지 행사입니다. ${m}월 ${d}일에 알람을 등록할까요?",
                targetAlarmDate = endDate.toString(),
                targetDisplayLabel = "${m}월 ${d}일 낮 12:00",
                eventTitle = "",
                isSingleDate = false,
                titlePrefix = "${m}월 ${d}일 행사종료",
                code = code
            )
        }
    }

    LaunchedEffect(pendingShortPrompt) {
        val pending = pendingShortPrompt
        if (pending != null) {
            delay(900L)
            val finalName = parsedName.trim().ifBlank { "상품" }
            shortPeriodPrompt = pending.copy(
                eventTitle = "${pending.titlePrefix}, 바코드 ${pending.code}, $finalName"
            )
            pendingShortPrompt = null
            try {
                soundHelper.speak(pending.message, interrupt = true)
            } catch (_: Exception) {
            }
        }
    }

    var badgeColorIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            badgeColorIndex = (badgeColorIndex + 1) % 3
        }
    }
    val targetBadgeColor = when (badgeColorIndex) {
        0 -> SevenGreen
        1 -> SevenRed
        else -> SevenOrange
    }
    val animatedBadgeColor by animateColorAsState(
        targetValue = targetBadgeColor,
        animationSpec = tween(durationMillis = 250),
        label = "seven_badge_color"
    )

    var blinkTextVisible by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            blinkTextVisible = !blinkTextVisible
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                PleasantTonePlayer.stopGentleAlarmBell()
                soundHelper.shutdown()
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(incomingRingingAlarm) {
        if (incomingRingingAlarm != null) {
            ringingAlarm = incomingRingingAlarm
            PleasantTonePlayer.playGentleAlarmBell()
            onClearIncomingRingingAlarm()
        }
    }

    val activeRinging = ringingAlarm
    LaunchedEffect(activeRinging) {
        if (activeRinging != null) {
            val cleanEvent = activeRinging.eventName.trim()
            val hasEvent = cleanEvent.isNotEmpty() &&
                    cleanEvent != "등록된 행사 내용이 없습니다." &&
                    cleanEvent != "등록된 행사발주 내용이 없습니다." &&
                    cleanEvent != "행사 상품 발주 수량을 확인하세요."
            val announcement = if (hasEvent) {
                "지금은 $cleanEvent 발주시간입니다. K7 경영주 앱을 실행시켜 주세요."
            } else {
                "발주시간입니다. 발주확인해주세요."
            }
            delay(1300L)
            while (ringingAlarm != null) {
                try {
                    soundHelper.speak(announcement, interrupt = true)
                } catch (_: Exception) {
                }
                delay(6500L)
            }
        }
    }

    fun dismissRingingDialog(alarmToDismiss: OrderAlarmItem) {
        ringingAlarm = null
        PleasantTonePlayer.stopGentleAlarmBell()
        try {
            soundHelper.stopSpeech()
        } catch (_: Exception) {
        }
        PleasantTonePlayer.stopVibration(context)
        try {
            val stopIntent = Intent(context, OrderAlarmService::class.java).apply {
                action = OrderAlarmService.ACTION_STOP_ALARM
            }
            context.startService(stopIntent)
        } catch (_: Exception) {
        }
        val remaining: MutableList<OrderAlarmItem> =
            alarms.filterNot { item: OrderAlarmItem -> item.id == alarmToDismiss.id }.toMutableList()
        alarms = remaining
        try {
            storePrefs.saveAlarms(remaining)
        } catch (_: Exception) {
        }
        onDismissRingingAlarm(alarmToDismiss.id)
    }

    fun resetForNewScan(fromTagScanButton: Boolean = false, fromRescanButton: Boolean = false) {
        popupEditItem = null
        lastSpokenCode = ""
        lastScanBeepMs = 0L
        barcodeInput = ""
        parsedName = ""
        parsedVolume = ""
        parsedPrice = ""
        parsedPromoPrice = ""
        parsedEventInfo = ""
        parsedEventPeriod = ""
        stockQuantity = 1
        codeStampTrigger = 0
        nameLockedBySaved = false
        spokenSavedBarcodeSet = emptySet()
        checkedPeriodKeys = emptySet()
        announceSavedStockOnNextScan = fromTagScanButton
        lastAnnouncedStockCode = ""
        promptedShortPeriodKeys = emptySet()
        scanResetToken += 1
        activeTab = 0

        if (fromRescanButton) {
            try {
                soundHelper.speak("재스캔을 합니다. 행사태그를 비춰주세요.", interrupt = true)
            } catch (_: Exception) {
            }
        } else {
            try {
                soundHelper.speak("행사태그를 비춰주세요.", interrupt = true)
            } catch (_: Exception) {
            }
        }
    }

    fun speakSavedStockSummaryIfNeeded(code: String, fallbackName: String, fallbackEvent: String) {
        if (code.length < 8) return
        if (code == lastAnnouncedStockCode) return
        // 이전에 저장(체크)된 행사태그만 음성으로 안내
        val savedItem = stockItems.firstOrNull { it.barcode.filter { ch -> ch.isDigit() } == code } ?: return
        lastAnnouncedStockCode = code
        val namePart = savedItem.name.ifBlank { fallbackName }.ifBlank { "상품" }
        val hasStock = savedItem.inStock && savedItem.quantity > 0
        val msg = if (hasStock) {
            "$namePart, 재고 있음, ${savedItem.quantity}개"
        } else {
            "$namePart, 재고 없음"
        }
        try {
            soundHelper.speak(msg, interrupt = false)
        } catch (_: Exception) {
        }
    }

    fun persistCurrentQuantity(newQty: Int) {
        val safeQty = newQty.coerceAtLeast(1)
        stockQuantity = safeQty
        val code = barcodeInput.filter { it.isDigit() }
        if (code.isNotBlank()) {
            val nextMap = stockDb.toMutableMap().apply {
                put(code, "in")
            }
            stockDb = nextMap
            try {
                storePrefs.saveStockMap(nextMap)
            } catch (_: Exception) {
            }

            val existingItem = stockItems.firstOrNull { it.barcode == code }
            val finalName = parsedName.trim()
                .ifBlank { existingItem?.name?.trim().orEmpty() }
                .ifBlank { "상품($code)" }
            val finalVolume = parsedVolume.ifBlank { existingItem?.volume.orEmpty() }
            val finalPrice = parsedPrice.ifBlank { existingItem?.price.orEmpty() }
            val finalPromoPrice = parsedPromoPrice.ifBlank { existingItem?.promoPrice.orEmpty() }
            val finalEventInfo = parsedEventInfo.ifBlank { existingItem?.eventInfo.orEmpty() }
            val finalEventPeriod = parsedEventPeriod.ifBlank { existingItem?.eventPeriod.orEmpty() }

            if (parsedName.isBlank() && existingItem?.name?.isNotBlank() == true) {
                parsedName = existingItem.name
            }

            val updatedList = storePrefs.upsertStockItem(
                barcode = code,
                name = finalName,
                volume = finalVolume,
                price = finalPrice,
                promoPrice = finalPromoPrice,
                eventInfo = finalEventInfo,
                eventPeriod = finalEventPeriod,
                inStock = true,
                quantity = safeQty
            )
            stockItems = updatedList
            stockDb = storePrefs.loadStockMap()
        }

        try {
            soundHelper.speak("${safeQty}개로 수정되었습니다.", interrupt = true)
        } catch (_: Exception) {
        }
    }

    fun evaluateEventPeriodAndAlarmPrompt(info: ParsedTagInfo) {
        val periodStr = info.eventPeriod.trim()
        val today = LocalDate.now()

        if (periodStr.isEmpty()) return

        // 마스터 폰: 1일~15일 기간행사 태그는 기간행사 등록 대기 목록에 자동으로 담는다 (마스터 폰이 아니면 아무 일도 없음)
        try {
            val (ps, pe) = parsePeriodRangeToDates(periodStr, today)
            // 바코드를 못 읽은 프레임에서는, 지금 보는 태그와 같은 제품일 때만 직전 바코드를 쓴다 (다른 제품 바코드가 섞이지 않게)
            val sameTag = info.name.isBlank() || parsedName.contains(info.name.take(4))
            val code = info.barcode.filter { it.isDigit() }.ifBlank { if (sameTag) barcodeInput.filter { it.isDigit() } else "" }
            val nm = info.name.ifBlank { parsedName }
            if (promoAutoStage(context, code, nm, info.eventInfo, ps, pe)) {
                android.widget.Toast.makeText(context, "기간행사 등록 목록에 담았습니다: " + nm.take(20), android.widget.Toast.LENGTH_SHORT).show()
            }
        } catch (_: Exception) {
        }

        val endDate = parseEventEndDate(periodStr, today) ?: return
        val dedupeKey = "${info.barcode}|${info.name}|$periodStr"
        if (dedupeKey in checkedPeriodKeys) return
        checkedPeriodKeys = checkedPeriodKeys + dedupeKey

        if (endDate.isBefore(today)) {
            expiredEventNotice = "행사기간이 끝났습니다."
            try {
                soundHelper.speak("행사기간이 끝났습니다.", interrupt = true)
            } catch (_: Exception) {
            }
        }
    }

    fun saveShortPeriodNoonOrderAlarm(prompt: ShortPeriodAlarmPrompt) {
        val alarmTime = "12:00"
        val newItem = OrderAlarmItem(
            id = "alarm_${System.currentTimeMillis()}_${(1000..9999).random()}",
            date = prompt.targetAlarmDate,
            deadlineTime = alarmTime,
            ringTime = alarmTime,
            eventName = prompt.eventTitle,
            enabled = true
        )
        try {
            OrderAlarmNotificationHelper.scheduleAlarm(context, newItem)
        } catch (_: Exception) {
        }
        val nextList = (listOf(newItem) + alarms).toMutableList()
        alarms = nextList
        try {
            storePrefs.saveAlarms(nextList)
        } catch (_: Exception) {
        }
        shortPeriodPrompt = null
        pendingShortPrompt = null
        activeTab = 0
        PleasantTonePlayer.playSuccessBell()
        try {
            soundHelper.speak("알람을 등록했습니다.", interrupt = true)
        } catch (_: Exception) {
        }
        registeredBannerTitle = "✅ 발주알람 등록완료"
        registeredBannerText = prompt.targetDisplayLabel
        showRegisteredBanner = true
    }

    val currentCode = barcodeInput
    val currentStockStatus: String = stockDb[currentCode] ?: ""
    val qrBitmap = remember(currentCode) {
        if (currentCode.isBlank()) null
        else try {
            CodeGenerator.generateQrBitmap(currentCode)
        } catch (_: Exception) {
            null
        }
    }
    val barcodeBitmap = remember(currentCode) {
        val clean = currentCode.filter { it.isDigit() }
        if (clean.length < 8) null
        else try {
            CodeGenerator.generateBarcodeBitmap(clean)
        } catch (_: Exception) {
            null
        }
    }

    // 홈이 아닌 화면에서 뒤로가기를 누르면 앱이 닫히지 않고 홈으로 간다
    androidx.activity.compose.BackHandler(enabled = activeTab != -1) {
        activeTab = -1
    }

    val openTab: (Int) -> Unit = { t: Int ->
        if (t == 1) {
            stockItems = storePrefs.loadStockItems()
        }
        activeTab = t
    }

    val headerTitle = when (activeTab) {
        -1 -> "경영주 도우미"
        0 -> "스마트 바코드·QR 생성기"
        1 -> "재고 확인/조회"
        2 -> "발주 알람 설정"
        3 -> "프라이스카드 인쇄"
        5 -> "이번 달 기간행사 공지"
        6 -> "진열상품메모장"
        else -> "폐기달력 · 지원폐기 등록"
    }

    fun applyConfirmedBarcode(digits: String) {
        val clean = digits.filter { ch: Char -> ch.isDigit() }
        if (clean.length < 8) return

        val changed = clean != barcodeInput
        if (changed) {
            if (barcodeInput.isNotEmpty()) {
                parsedName = ""
                parsedVolume = ""
                parsedPrice = ""
                parsedPromoPrice = ""
                parsedEventInfo = ""
                parsedEventPeriod = ""
                stockQuantity = 1
                pendingShortPrompt = null
                nameLockedBySaved = false
            }
            // 이미 저장한 상품이면 저장된 제품명/용량을 그대로 사용 (오인식 방지)
            val saved = stockItems.firstOrNull { it.barcode.filter { d -> d.isDigit() } == clean }
            if (saved != null && saved.name.isNotBlank()) {
                parsedName = saved.name
                if (saved.volume.isNotBlank()) parsedVolume = saved.volume
                nameLockedBySaved = true
            } else {
                val known = KNOWN_TAG_PRODUCTS[clean]
                if (known != null) {
                    parsedName = known.first
                    parsedVolume = known.second
                    nameLockedBySaved = true
                }
            }
        }
        barcodeInput = clean
        if (changed) {
            codeStampTrigger += 1
            val now = System.currentTimeMillis()
            if (now - lastScanBeepMs > 450L) {
                lastScanBeepMs = now
                PleasantTonePlayer.playScanChime()
            }
            if (clean != lastSpokenCode) {
                lastSpokenCode = clean
            }
        }
        speakSavedStockSummaryIfNeeded(clean, parsedName, parsedEventInfo)
    }

    fun applyParsedTagInfo(info: ParsedTagInfo) {
        val cleanCode = info.barcode.filter { it.isDigit() }
        val activeCode = barcodeInput.filter { it.isDigit() }

        // 지금 행사태그 정보가 떠 있는데 태그가 아닌 화면(일반 글씨)이 읽히면 무시 → 정보 유지
        if (info.isGeneralLabel &&
            (parsedEventInfo.isNotBlank() || parsedEventPeriod.isNotBlank() || parsedPromoPrice.isNotBlank())
        ) {
            return
        }

        val hasAnyTagData = cleanCode.length >= 8 ||
                info.name.isNotBlank() ||
                info.price.isNotBlank() ||
                info.promoPrice.isNotBlank() ||
                info.eventInfo.isNotBlank() ||
                info.eventPeriod.isNotBlank()
        if (!hasAnyTagData) return

        val isSwitchingToNewTag = cleanCode.length >= 8 &&
                activeCode.isNotEmpty() &&
                cleanCode != activeCode

        if (isSwitchingToNewTag) {
            barcodeInput = cleanCode
            parsedName = info.name
            parsedVolume = info.volume
            parsedPrice = info.price
            parsedPromoPrice = info.promoPrice
            parsedEventInfo = info.eventInfo
            parsedEventPeriod = info.eventPeriod
            mainStockVoter.reset()
            stockQuantity = 1
            codeStampTrigger += 1
            val now = System.currentTimeMillis()
            if (now - lastScanBeepMs > 450L) {
                lastScanBeepMs = now
                PleasantTonePlayer.playScanChime()
            }
            speakSavedStockSummaryIfNeeded(cleanCode, parsedName, parsedEventInfo)
            evaluateEventPeriodAndAlarmPrompt(info)
            return
        }

        if (activeCode.isNotEmpty() && cleanCode.isEmpty() && info.name.isNotBlank()) {
            val isExactOrCoreMatch = info.name.contains(parsedName.take(4).ifBlank { "___" }) ||
                    parsedName.contains(info.name.take(4).ifBlank { "___" })
            if (!isExactOrCoreMatch && parsedName.isNotBlank()) {
                return
            }
        }

        if (!nameLockedBySaved && info.name.isNotBlank() && (parsedName.isBlank() || info.name.length >= parsedName.length)) {
            parsedName = info.name
        }
        if (!nameLockedBySaved && info.volume.isNotBlank()) parsedVolume = info.volume
        if (info.price.isNotBlank()) parsedPrice = info.price
        if (info.promoPrice.isNotBlank()) parsedPromoPrice = info.promoPrice
        if (info.eventInfo.isNotBlank()) parsedEventInfo = info.eventInfo
        if (info.eventPeriod.isNotBlank()) parsedEventPeriod = info.eventPeriod
        mainStockVoter.feed(info.operatingStockQty)?.let { confirmedQty -> stockQuantity = max(confirmedQty, 1) }

        if (cleanCode.length >= 8 && cleanCode != barcodeInput) {
            barcodeInput = cleanCode
            codeStampTrigger += 1
            val now = System.currentTimeMillis()
            if (now - lastScanBeepMs > 450L) {
                lastScanBeepMs = now
                PleasantTonePlayer.playScanChime()
            }
            speakSavedStockSummaryIfNeeded(cleanCode, parsedName, parsedEventInfo)
        }
        evaluateEventPeriodAndAlarmPrompt(info)
    }

    fun saveStockCheck(type: String) {
        val code = barcodeInput.filter { it.isDigit() }
        if (code.isBlank()) return

        val isInStock = type == "in"
        val nextMap: MutableMap<String, String> = stockDb.toMutableMap()
        val currentStatus = nextMap[code] ?: ""

        if (currentStatus == type && !isInStock) {
            nextMap.remove(code)
            stockDb = nextMap
            val nextItems = storePrefs.deleteStockItem(code)
            stockItems = nextItems
            try {
                storePrefs.saveStockMap(nextMap)
            } catch (_: Exception) {
            }
            return
        }

        val qtyToSave = if (isInStock) stockQuantity.coerceAtLeast(1) else 0
        val existingItem = stockItems.firstOrNull { it.barcode == code }
        val finalName = parsedName.trim()
            .ifBlank { existingItem?.name?.trim().orEmpty() }
            .ifBlank { "상품($code)" }
        val finalVolume = parsedVolume.ifBlank { existingItem?.volume ?: "" }
        val finalPrice = parsedPrice.ifBlank { existingItem?.price ?: "" }
        val finalPromoPrice = parsedPromoPrice.ifBlank { existingItem?.promoPrice ?: "" }
        val finalEventInfo = parsedEventInfo.ifBlank { existingItem?.eventInfo ?: "" }
        val finalEventPeriod = parsedEventPeriod.ifBlank { existingItem?.eventPeriod ?: "" }

        val updatedList = storePrefs.upsertStockItem(
            barcode = code,
            name = finalName,
            volume = finalVolume,
            price = finalPrice,
            promoPrice = finalPromoPrice,
            eventInfo = finalEventInfo,
            eventPeriod = finalEventPeriod,
            inStock = isInStock,
            quantity = qtyToSave
        )
        stockItems = updatedList
        stockDb = storePrefs.loadStockMap()

        PleasantTonePlayer.playScanChime()

        registeredBannerTitle = "✅ 재고 저장완료"
        registeredBannerText = if (isInStock) {
            "$finalName · 재고 있음 (${qtyToSave}개)"
        } else {
            "$finalName · 재고 없음 (0개)"
        }
        showRegisteredBanner = true
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = BgMint,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White)
                        .statusBarsPadding()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .background(TopFixedThreeColorGradient)
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = animatedBadgeColor
                            ) {
                                Text(
                                    text = "7-ELEVEN",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 0.6.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = headerTitle,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Black,
                                    color = TextDark
                                )
                                Text(
                                    text = "세븐일레븐 점포 운영 도우미",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextSub
                                )
                            }
                            if (activeTab != -1) {
                                HomeIconButton(onClick = { activeTab = -1 })
                            }
                        }

                    }
                }
            },
            bottomBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    val appVersionName = remember {
                        try {
                            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
                        } catch (_: Exception) {
                            ""
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "세븐일레븐 본사 앱이 아닌 비공식 보조앱입니다",
                            color = TextSub,
                            fontSize = 10.sp,
                            modifier = Modifier.weight(1f)
                        )
                        if (appVersionName.isNotEmpty()) {
                            Text(
                                text = "v$appVersionName",
                                color = TextSub,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.pointerInput(Unit) {
                                    detectTapGestures(
                                        onLongPress = { showPromoMaster = true }
                                    )
                                }
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .background(TopFixedThreeColorGradient)
                    )
                }
            }
        ) { innerPadding ->
            if (showPromoMaster) PromoMasterDialog(soundHelper = soundHelper, onClose = { showPromoMaster = false })
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                when (activeTab) {
                    0 -> {
                        ScannerTabContent(
                            scanResetToken = scanResetToken,
                            scanPaused = shortPeriodPrompt != null || pendingShortPrompt != null,
                            blinkTextVisible = blinkTextVisible,
                            onUnlockRescan = { resetForNewScan(fromRescanButton = true) },
                            barcodeInput = barcodeInput,
                            parsedName = parsedName,
                            parsedVolume = parsedVolume,
                            parsedPrice = parsedPrice,
                            parsedPromoPrice = parsedPromoPrice,
                            parsedEventInfo = parsedEventInfo,
                            parsedEventPeriod = parsedEventPeriod,
                            stockQuantity = stockQuantity,
                            codeStampTrigger = codeStampTrigger,
                            onBarcodeInputChange = { raw: String ->
                                val clean = raw.filter { ch: Char -> ch.isDigit() }
                                barcodeInput = clean
                                if (clean.length >= 8) {
                                    codeStampTrigger += 1
                                }
                            },
                            onNameChange = { parsedName = it },
                            onVolumeChange = { parsedVolume = it },
                            onPriceChange = { parsedPrice = it },
                            onPromoPriceChange = { parsedPromoPrice = it },
                            onEventInfoChange = { parsedEventInfo = it },
                            onEventPeriodChange = { parsedEventPeriod = it },
                            onQuantityChange = { nextQty: Int ->
                                persistCurrentQuantity(nextQty)
                            },
                            qrBitmap = qrBitmap,
                            barcodeBitmap = barcodeBitmap,
                            currentStockStatus = currentStockStatus,
                            savedCount = stockItems.size,
                            onToggleInStock = { saveStockCheck("in") },
                            onToggleOutStock = { saveStockCheck("out") },
                            onClearStockDb = {
                                storePrefs.clearAllStockItems()
                                stockDb = mutableMapOf()
                                stockItems = mutableListOf()
                            },
                            onEngineReady = {
                                scannerReady = true
                            },
                            onDetectedDigits = { digits: String ->
                                applyConfirmedBarcode(digits)
                            },
                            onParsedTagInfo = { info: ParsedTagInfo ->
                                applyParsedTagInfo(info)
                            }
                        )
                    }

                    1 -> {
                        StockCheckTabContent(
                            items = stockItems,
                            onStartEditItem = { target: StockItem ->
                                popupEditItem = target
                                popupSessionToken += 1
                            },
                            onChangeQuantity = { barcode: String, newQty: Int ->
                                val safeQty = newQty.coerceAtLeast(0)
                                val updated = storePrefs.updateStockQuantity(barcode, safeQty)
                                stockItems = updated
                                stockDb = storePrefs.loadStockMap()
                                try {
                                    soundHelper.speak("${safeQty}개로 수정되었습니다.", interrupt = true)
                                } catch (_: Exception) {
                                }
                            },
                            onDeleteItem = { barcode: String ->
                                stockItems = storePrefs.deleteStockItem(barcode)
                                stockDb = storePrefs.loadStockMap()
                            },
                            onClearAll = {
                                storePrefs.clearAllStockItems()
                                stockItems = mutableListOf()
                                stockDb = mutableMapOf()
                            }
                        )
                    }

                    3 -> {
                        PriceCardTabContent(soundHelper = soundHelper)
                    }

                    4 -> {
                        DisposalTabContent(soundHelper = soundHelper)
                    }

                    5 -> {
                        PromoNoticeTabContent()
                    }

                    6 -> {
                        ForgetSolverTabContent(onClose = { activeTab = -1 })
                    }

                    -1 -> {
                        HomeTabContent(
                            alarms = alarms,
                            stockCount = stockItems.size,
                            soundHelper = soundHelper,
                            onOpen = openTab
                        )
                    }

                    else -> {
                        AlarmTabContent(
                            alarms = alarms,
                            soundHelper = soundHelper,
                            onAlarmRegisteredBanner = { label: String ->
                                registeredBannerTitle = "✅ 발주알람 등록완료"
                                registeredBannerText = label
                                showRegisteredBanner = true
                            },
                            onAlarmsUpdated = { updatedList: List<OrderAlarmItem> ->
                                val nextList: MutableList<OrderAlarmItem> = updatedList.toMutableList()
                                alarms = nextList
                                try {
                                    storePrefs.saveAlarms(nextList)
                                } catch (_: Exception) {
                                }
                            }
                        )
                    }
                }
            }
        }

        val currentPrompt = shortPeriodPrompt
        if (currentPrompt != null) {
            Dialog(
                onDismissRequest = { },
                properties = DialogProperties(dismissOnClickOutside = false, dismissOnBackPress = false)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White,
                    border = BorderStroke(2.dp, SevenGreen),
                    shadowElevation = 14.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "⏰ 발주알람 설정 안내",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = SevenGreenDark
                        )
                        Text(
                            text = currentPrompt.message,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextDark,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "등록 시각: ${currentPrompt.targetDisplayLabel}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextSub,
                            textAlign = TextAlign.Center
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { saveShortPeriodNoonOrderAlarm(currentPrompt) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = SevenGreen)
                            ) {
                                Text(
                                    "알람등록하기",
                                    fontWeight = FontWeight.Black,
                                    color = Color.White
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    try {
                                        soundHelper.stopSpeech()
                                    } catch (_: Exception) {
                                    }
                                    shortPeriodPrompt = null
                                    pendingShortPrompt = null
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.2.dp, BorderMint)
                            ) {
                                Text("취소", fontWeight = FontWeight.Bold, color = TextDark)
                            }
                        }
                    }
                }
            }
        }

        val currentPopupItem = popupEditItem
        if (currentPopupItem != null) {
            TallProductLookupPopupDialog(
                targetItem = currentPopupItem,
                sessionToken = popupSessionToken,
                soundHelper = soundHelper,
                blinkTextVisible = blinkTextVisible,
                onDismiss = {
                    popupEditItem = null
                },
                onMismatchReturnToScanner = { itemForReturn: StockItem ->
                    popupEditItem = null
                    val refCode = itemForReturn.barcode.filter { it.isDigit() }
                    barcodeInput = refCode
                    parsedName = itemForReturn.name
                    parsedVolume = itemForReturn.volume
                    parsedPrice = itemForReturn.price
                    parsedPromoPrice = itemForReturn.promoPrice
                    parsedEventInfo = itemForReturn.eventInfo
                    parsedEventPeriod = itemForReturn.eventPeriod
                    stockQuantity = max(itemForReturn.quantity, 1)
                    codeStampTrigger += 1
                    activeTab = 0
                    try {
                        soundHelper.speak(
                            "바코드 불일치. 화면에 떠있는 바코드를 포스상품조회 화면에서 다시 스캔해 주세요.",
                            interrupt = true
                        )
                    } catch (_: Exception) {
                    }
                },
                onAppliedOperatingStock = { updatedExistingItem: StockItem, newQty: Int, appliedName: String, appliedVolume: String, appliedPrice: String ->
                    val latestSaved = stockItems.firstOrNull {
                        it.barcode.filter { ch -> ch.isDigit() } == updatedExistingItem.barcode.filter { ch -> ch.isDigit() }
                    }
                    val fixedName = appliedName.trim()
                        .ifBlank { latestSaved?.name?.trim().orEmpty() }
                        .ifBlank { updatedExistingItem.name.trim() }
                        .ifBlank { "상품(${updatedExistingItem.barcode})" }

                    val updatedList = storePrefs.upsertStockItem(
                        barcode = updatedExistingItem.barcode,
                        name = fixedName,
                        volume = appliedVolume.ifBlank { latestSaved?.volume ?: updatedExistingItem.volume },
                        price = appliedPrice.ifBlank { latestSaved?.price ?: updatedExistingItem.price },
                        promoPrice = latestSaved?.promoPrice ?: updatedExistingItem.promoPrice,
                        eventInfo = latestSaved?.eventInfo ?: updatedExistingItem.eventInfo,
                        eventPeriod = latestSaved?.eventPeriod ?: updatedExistingItem.eventPeriod,
                        inStock = newQty > 0,
                        quantity = newQty
                    )
                    stockItems = updatedList
                    stockDb = storePrefs.loadStockMap()
                    if (barcodeInput.filter { it.isDigit() } == updatedExistingItem.barcode.filter { it.isDigit() }) {
                        parsedName = fixedName
                        if (appliedVolume.isNotBlank()) parsedVolume = appliedVolume
                        if (appliedPrice.isNotBlank()) parsedPrice = appliedPrice
                        stockQuantity = max(newQty, 1)
                    }
                    popupEditItem = null

                    PleasantTonePlayer.playSuccessBell()
                    registeredBannerTitle = "바코드 일치"
                    registeredBannerText = "${newQty}개로 수정되었습니다. ($fixedName)"
                    showRegisteredBanner = true
                }
            )
        }

        if (expiredEventNotice.isNotBlank()) {
            Dialog(onDismissRequest = { expiredEventNotice = "" }) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White,
                    border = BorderStroke(2.dp, SevenRed),
                    shadowElevation = 12.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "⚠️ 행사기간 만료",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = SevenRed
                        )
                        Text(
                            text = expiredEventNotice,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextDark,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = { expiredEventNotice = "" },
                            modifier = Modifier.fillMaxWidth(0.65f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SevenRed)
                        ) {
                            Text("확인", fontWeight = FontWeight.Black, color = Color.White)
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showRegisteredBanner,
            enter = fadeIn(animationSpec = tween(220)) + scaleIn(initialScale = 0.86f, animationSpec = tween(240)),
            exit = fadeOut(animationSpec = tween(350)) + scaleOut(targetScale = 0.9f, animationSpec = tween(320)),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 28.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SevenGreenDark,
                border = BorderStroke(2.dp, SevenOrange),
                shadowElevation = 10.dp
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = registeredBannerTitle,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = if (registeredBannerTitle.contains("알람")) {
                            "발주알람 탭에 등록되었습니다."
                        } else {
                            "재고확인 목록에 반영되었습니다."
                        },
                        color = Color(0xFFD1FAE5),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (registeredBannerText.isNotBlank()) {
                        Text(
                            text = registeredBannerText,
                            color = Color(0xFFFDE68A),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }

    val currentRinging = ringingAlarm
    if (currentRinging != null) {
        Dialog(
            onDismissRequest = { dismissRingingDialog(currentRinging) }
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.White,
                border = BorderStroke(3.dp, SevenGreen),
                shadowElevation = 14.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, SevenOrange, RoundedCornerShape(24.dp))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = SoftGreen,
                        border = BorderStroke(1.dp, SevenGreen)
                    ) {
                        Text(
                            text = "7-ELEVEN 발주 알람",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = SevenGreenDark
                        )
                    }

                    Text(
                        text = currentRinging.ringTime,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Black,
                        color = SevenGreen
                    )

                    Text(
                        text = "설정 날짜: ${currentRinging.date}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SoftOrange,
                        border = BorderStroke(1.5.dp, SevenOrange),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "행사내용",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = SevenOrange
                            )
                            Text(
                                text = currentRinging.eventName.trim().let { raw ->
                                    if (raw.isBlank() || raw == "행사 상품 발주 수량을 확인하세요.") "" else raw
                                },
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                color = TextDark,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Text(
                        text = if (currentRinging.eventName.isNotBlank() &&
                            currentRinging.eventName != "행사 상품 발주 수량을 확인하세요."
                        ) {
                            "${currentRinging.eventName} 발주시간입니다. K7 경영주 앱을 실행시켜 주세요."
                        } else {
                            "발주시간입니다. 발주확인해주세요."
                        },
                        fontSize = 12.sp,
                        color = TextSub,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Button(
                        onClick = { dismissRingingDialog(currentRinging) },
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(46.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SevenGreen)
                    ) {
                        Text(
                            text = "알람닫기",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun TallProductLookupPopupDialog(
    targetItem: StockItem,
    sessionToken: Int,
    soundHelper: SoundAndTtsHelper,
    blinkTextVisible: Boolean,
    onDismiss: () -> Unit,
    onMismatchReturnToScanner: (StockItem) -> Unit,
    onAppliedOperatingStock: (StockItem, Int, String, String, String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = context as? ComponentActivity
    val expectedBarcode = remember(targetItem.barcode) { targetItem.barcode.filter { it.isDigit() } }
    val fixedItemName = remember(targetItem.name, targetItem.barcode) {
        targetItem.name.trim().ifBlank { "상품(${targetItem.barcode})" }
    }

    DisposableEffect(sessionToken) {
        try {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } catch (_: Exception) {
        }
        onDispose {
            try {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } catch (_: Exception) {
            }
        }
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted: Boolean ->
        hasCameraPermission = granted
    }

    var rescanCounter by remember(sessionToken) { mutableIntStateOf(0) }
    var statusMessage by remember(sessionToken) { mutableStateOf("바코드 확인 대기 중...") }
    var matchedBarcode by remember(sessionToken) { mutableStateOf(false) }
    var matchSpoken by remember(sessionToken) { mutableStateOf(false) }
    var mismatchTriggered by remember(sessionToken) { mutableStateOf(false) }
    var appliedDone by remember(sessionToken) { mutableStateOf(false) }
    var showMatchedAlertDialog by remember(sessionToken) { mutableStateOf(false) }
    var savedNewQty by remember(sessionToken) { mutableIntStateOf(targetItem.quantity) }
    val popupStockVoter = remember(sessionToken) { StockVoter(3) }
    val popupNameVoter = remember(sessionToken) { StableVoter(2) }
    val popupVolumeVoter = remember(sessionToken) { StableVoter(2) }
    val popupPriceVoter = remember(sessionToken) { StableVoter(2) }
    var scannedName by remember(sessionToken) { mutableStateOf("") }
    var scannedVolume by remember(sessionToken) { mutableStateOf("") }
    var scannedPrice by remember(sessionToken) { mutableStateOf("") }
    var extraWaitFrames by remember(sessionToken) { mutableIntStateOf(0) }

    fun resetPopupScanSession(speakRescanLabel: Boolean) {
        popupStockVoter.reset()
        popupNameVoter.reset()
        popupVolumeVoter.reset()
        popupPriceVoter.reset()
        scannedName = ""
        scannedVolume = ""
        scannedPrice = ""
        extraWaitFrames = 0
        matchedBarcode = false
        matchSpoken = false
        mismatchTriggered = false
        appliedDone = false
        showMatchedAlertDialog = false
        savedNewQty = targetItem.quantity
        statusMessage = "바코드 확인 대기 중..."
        rescanCounter += 1
        if (speakRescanLabel) {
            try {
                soundHelper.speak("재스캔", interrupt = true)
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(sessionToken) {
        resetPopupScanSession(speakRescanLabel = false)
        delay(220L)
        try {
            soundHelper.speak("상품조회화면을 비춰주세요.", interrupt = true)
        } catch (_: Exception) {
        }
    }

    fun triggerMismatch() {
        if (mismatchTriggered || appliedDone || matchedBarcode) return
        mismatchTriggered = true
        statusMessage = "바코드 불일치"
        PleasantTonePlayer.playSoftAlert()
        onMismatchReturnToScanner(targetItem)
    }

    fun evaluateExplicitBarcode(digits: String) {
        if (appliedDone || mismatchTriggered) return
        val clean = digits.filter { it.isDigit() }
        if (clean.length < 8 || expectedBarcode.isBlank()) return

        if (clean == expectedBarcode) {
            matchedBarcode = true
            statusMessage = "바코드 일치 · 운영재고 확인 중..."
            if (!matchSpoken) {
                matchSpoken = true
                try {
                    soundHelper.speak("바코드 일치", interrupt = true)
                } catch (_: Exception) {
                }
            }
        } else {
            triggerMismatch()
        }
    }

    fun evaluateVision(visionText: Text) {
        if (appliedDone || mismatchTriggered) return
        val fullNoSpace = visionText.text.replace(" ", "")
        val ocrBarcodes = Regex("""\b880\d{9,11}\b|\b\d{12,14}\b""")
            .findAll(fullNoSpace)
            .map { it.value }
            .toList()

        if (ocrBarcodes.isNotEmpty()) {
            val matchedCode = ocrBarcodes.firstOrNull { it == expectedBarcode }
            if (matchedCode != null) {
                evaluateExplicitBarcode(matchedCode)
            } else {
                if (!matchedBarcode) {
                    triggerMismatch()
                    return
                }
            }
        }

        if (!matchedBarcode) return

        val inquiry = parseProductInquiryScreen(visionText, expectedBarcode)
        // 제품명·용량·가격: 같은 값이 2번 연속 읽히면 확정
        popupNameVoter.feed(inquiry.name)?.let { scannedName = it }
        popupVolumeVoter.feed(inquiry.volume)?.let { scannedVolume = it }
        popupPriceVoter.feed(inquiry.price)?.let { scannedPrice = it }
        // 같은 운영재고 값이 3번 연속 읽혀야 확정 (전산재고 등 잘못 읽힌 값이 한 번 섞여도 반영되지 않음)
        val opQty = popupStockVoter.feed(inquiry.opQty)
        if (opQty != null && opQty in 0..999) {
            // 제품명이 확정될 때까지 잠시(최대 약 20프레임) 더 기다림
            if (scannedName.isBlank() && extraWaitFrames < 20) {
                extraWaitFrames += 1
                return
            }
            appliedDone = true
            savedNewQty = opQty
            statusMessage = "바코드 일치 · ${scannedName.ifBlank { fixedItemName }} · ${opQty}개로 수정되었습니다."
            try {
                soundHelper.speak("${opQty}개로 수정되었습니다.", interrupt = true)
            } catch (_: Exception) {
            }
            showMatchedAlertDialog = true
        }
    }

    val latestEvaluateBarcode by rememberUpdatedState(::evaluateExplicitBarcode)
    val latestEvaluateVision by rememberUpdatedState(::evaluateVision)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            border = BorderStroke(2.dp, SevenGreen),
            shadowElevation = 14.dp,
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .fillMaxHeight(0.64f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SoftOrange,
                    border = BorderStroke(1.2.dp, SevenOrange),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "$fixedItemName (${targetItem.barcode})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = statusMessage,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (matchedBarcode) SevenGreenDark else TextSub,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(TextDark),
                    contentAlignment = Alignment.Center
                ) {
                    if (hasCameraPermission) {
                        val barcodeScanner = remember { BarcodeScanning.getClient() }
                        val koreanRecognizer = remember {
                            TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
                        }
                        val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
                        var lastAnalyzedMs by remember(sessionToken, rescanCounter) { mutableStateOf(0L) }

                        DisposableEffect(sessionToken) {
                            onDispose {
                                try {
                                    barcodeScanner.close()
                                } catch (_: Exception) {
                                }
                                try {
                                    koreanRecognizer.close()
                                } catch (_: Exception) {
                                }
                                try {
                                    analyzerExecutor.shutdown()
                                } catch (_: Exception) {
                                }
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
                                            val preview = Preview.Builder()
                                                .setTargetRotation(Surface.ROTATION_0)
                                                .build()
                                                .also { p ->
                                                    p.surfaceProvider = previewView.surfaceProvider
                                                }
                                            val analysis = ImageAnalysis.Builder()
                                                .setTargetRotation(Surface.ROTATION_0)
                                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                                .build()

                                            analysis.setAnalyzer(analyzerExecutor) { imageProxy: ImageProxy ->
                                                val now = System.currentTimeMillis()
                                                if (now - lastAnalyzedMs < 95L) {
                                                    imageProxy.close()
                                                    return@setAnalyzer
                                                }
                                                lastAnalyzedMs = now

                                                val mediaImage = imageProxy.image
                                                if (mediaImage == null) {
                                                    imageProxy.close()
                                                    return@setAnalyzer
                                                }

                                                val rotation = imageProxy.imageInfo.rotationDegrees
                                                val inputImage = try {
                                                    InputImage.fromMediaImage(mediaImage, rotation)
                                                } catch (_: Exception) {
                                                    null
                                                }

                                                if (inputImage == null) {
                                                    imageProxy.close()
                                                    return@setAnalyzer
                                                }

                                                barcodeScanner.process(inputImage)
                                                    .addOnSuccessListener { barcodes ->
                                                        val rawValue = barcodes.firstOrNull()?.rawValue.orEmpty()
                                                            .filter { ch: Char -> ch.isDigit() }
                                                        if (rawValue.length >= 8) {
                                                            latestEvaluateBarcode(rawValue)
                                                        }
                                                    }

                                                koreanRecognizer.process(inputImage)
                                                    .addOnSuccessListener { visionText: Text ->
                                                        latestEvaluateVision(visionText)
                                                    }
                                                    .addOnCompleteListener {
                                                        imageProxy.close()
                                                    }
                                            }

                                            cameraProvider.unbindAll()
                                            cameraProvider.bindToLifecycle(
                                                lifecycleOwner,
                                                CameraSelector.DEFAULT_BACK_CAMERA,
                                                preview,
                                                analysis
                                            )
                                        } catch (_: Exception) {
                                        }
                                    },
                                    ContextCompat.getMainExecutor(ctx)
                                )
                                previewView
                            }
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text("카메라 권한이 필요합니다.", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Button(
                                onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                colors = ButtonDefaults.buttonColors(containerColor = SevenGreen)
                            ) {
                                Text("📷 카메라 권한 허용", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.5.dp, Color(0xFF4ADE80), RoundedCornerShape(10.dp))
                            .padding(6.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .alpha(if (blinkTextVisible) 1f else 0f),
                            shape = RoundedCornerShape(9.dp),
                            color = SevenGreenDark.copy(alpha = 0.88f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.7f))
                        ) {
                            Text(
                                text = "상품조회화면을 비춰주세요.",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                textAlign = TextAlign.Center
                            )
                        }

                        Row(
                            modifier = Modifier.align(Alignment.BottomEnd),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                modifier = Modifier.clickable {
                                    resetPopupScanSession(speakRescanLabel = true)
                                },
                                shape = RoundedCornerShape(9.dp),
                                color = SevenOrange.copy(alpha = 0.94f),
                                border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.85f))
                            ) {
                                Text(
                                    text = "재스캔",
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }

                            Surface(
                                modifier = Modifier.clickable {
                                    if (showMatchedAlertDialog) {
                                        onAppliedOperatingStock(targetItem, savedNewQty, scannedName, scannedVolume, scannedPrice)
                                    } else {
                                        onDismiss()
                                    }
                                },
                                shape = RoundedCornerShape(9.dp),
                                color = SevenGreenDark.copy(alpha = 0.92f),
                                border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.85f))
                            ) {
                                Text(
                                    text = "닫기",
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }
                }

                if (showMatchedAlertDialog) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SoftGreen,
                        border = BorderStroke(1.5.dp, SevenGreen),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "바코드 일치",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    color = SevenGreenDark
                                )
                                Text(
                                    text = "${savedNewQty}개로 수정되었습니다. (${scannedName.ifBlank { fixedItemName }})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextDark
                                )
                            }
                            Button(
                                onClick = {
                                    onAppliedOperatingStock(targetItem, savedNewQty, scannedName, scannedVolume, scannedPrice)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SevenGreen),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text("확인", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabPillButton(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(11.dp),
        color = if (selected) SevenGreen else Color.Transparent
    ) {
        val sp = text.indexOf(' ')
        val icon = if (sp > 0) text.substring(0, sp) else ""
        val label = if (sp > 0) text.substring(sp + 1) else text
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp, horizontal = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon.isNotEmpty()) {
                Text(text = icon, fontSize = 10.sp, lineHeight = 12.sp)
                Spacer(modifier = Modifier.width(1.dp))
            }
            Text(
                text = label,
                modifier = Modifier.weight(1f, fill = false),
                textAlign = TextAlign.Center,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                color = if (selected) Color.White else TextSub
            )
        }
    }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun ScannerTabContent(
    scanResetToken: Int,
    scanPaused: Boolean,
    blinkTextVisible: Boolean,
    onUnlockRescan: () -> Unit,
    barcodeInput: String,
    parsedName: String,
    parsedVolume: String,
    parsedPrice: String,
    parsedPromoPrice: String,
    parsedEventInfo: String,
    parsedEventPeriod: String,
    stockQuantity: Int,
    codeStampTrigger: Int,
    onBarcodeInputChange: (String) -> Unit,
    onNameChange: (String) -> Unit,
    onVolumeChange: (String) -> Unit,
    onPriceChange: (String) -> Unit,
    onPromoPriceChange: (String) -> Unit,
    onEventInfoChange: (String) -> Unit,
    onEventPeriodChange: (String) -> Unit,
    onQuantityChange: (Int) -> Unit,
    qrBitmap: Bitmap?,
    barcodeBitmap: Bitmap?,
    currentStockStatus: String,
    savedCount: Int,
    onToggleInStock: () -> Unit,
    onToggleOutStock: () -> Unit,
    onClearStockDb: () -> Unit,
    onEngineReady: () -> Unit,
    onDetectedDigits: (String) -> Unit,
    onParsedTagInfo: (ParsedTagInfo) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted: Boolean ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var stampScale by remember { mutableStateOf(1f) }
    var stampAlpha by remember { mutableStateOf(1f) }
    LaunchedEffect(codeStampTrigger) {
        if (codeStampTrigger > 0) {
            stampAlpha = 0.25f
            stampScale = 0.78f
            delay(35L)
            stampAlpha = 1f
            stampScale = 1.24f
            delay(130L)
            stampScale = 1f
        } else {
            stampScale = 1f
            stampAlpha = 1f
        }
    }
    val animatedStampScale by animateFloatAsState(
        targetValue = stampScale,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "code_stamp_scale"
    )
    val animatedStampAlpha by animateFloatAsState(
        targetValue = stampAlpha,
        animationSpec = tween(durationMillis = 160),
        label = "code_stamp_alpha"
    )

    val latestBarcodeInput by rememberUpdatedState(barcodeInput)
    val latestOnEngineReady by rememberUpdatedState(onEngineReady)
    val latestOnDetectedDigits by rememberUpdatedState(onDetectedDigits)
    val latestOnParsedTagInfo by rememberUpdatedState(onParsedTagInfo)
    val latestScanPaused by rememberUpdatedState(scanPaused)
    val voter = remember { ScanVoter() }
    LaunchedEffect(scanResetToken) {
        voter.clearAll()
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.White,
            border = BorderStroke(1.5.dp, BorderMint),
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(TextDark),
                contentAlignment = Alignment.Center
            ) {
                if (hasCameraPermission) {
                    val barcodeScanner = remember { BarcodeScanning.getClient() }
                    val koreanRecognizer = remember {
                        TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
                    }
                    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
                    var notifiedReady by remember { mutableStateOf(false) }
                    var lastAnalyzedMs by remember { mutableStateOf(0L) }

                    LaunchedEffect(scanResetToken) {
                        lastAnalyzedMs = 0L
                    }

                    DisposableEffect(Unit) {
                        onDispose {
                            try {
                                barcodeScanner.close()
                            } catch (_: Exception) {
                            }
                            try {
                                koreanRecognizer.close()
                            } catch (_: Exception) {
                            }
                            try {
                                analyzerExecutor.shutdown()
                            } catch (_: Exception) {
                            }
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

                                        analysis.setAnalyzer(analyzerExecutor) { imageProxy: ImageProxy ->
                                            val now = System.currentTimeMillis()
                                            if (latestScanPaused || now - lastAnalyzedMs < 220L) {
                                                imageProxy.close()
                                                return@setAnalyzer
                                            }
                                            lastAnalyzedMs = now

                                            if (!notifiedReady) {
                                                notifiedReady = true
                                                latestOnEngineReady()
                                            }

                                            // 초록 틀 안쪽만 잘라내기 (틀 밖은 인식 대상에서 완전히 제외)
                                            val cropped: Bitmap? = try {
                                                cropToGuideFrame(imageProxy, previewView.width, previewView.height)
                                            } catch (_: Exception) {
                                                null
                                            }
                                            if (cropped == null) {
                                                imageProxy.close()
                                                return@setAnalyzer
                                            }

                                            val inputImage = InputImage.fromBitmap(cropped, 0)

                                            barcodeScanner.process(inputImage)
                                                .addOnSuccessListener { barcodes ->
                                                    val digits = pickBottomLeftBarcode(barcodes, cropped.width, cropped.height)
                                                    if (digits.length >= 8) {
                                                        val confirmed = voter.voteCode(digits)
                                                        if (confirmed.isNotBlank()) latestOnDetectedDigits(confirmed)
                                                    }
                                                }

                                            koreanRecognizer.process(inputImage)
                                                .addOnSuccessListener { visionText: Text ->
                                                    val parsed = parseTagDetails(
                                                        visionText,
                                                        latestBarcodeInput,
                                                        cropped.width,
                                                        cropped.height,
                                                        cropped
                                                    )
                                                    // 글씨로 읽은 바코드 숫자도 검산 후 투표에 참여
                                                    val ocrCode = extractBottomLeftBarcodeDigits(visionText, cropped.width, cropped.height)
                                                    if (ocrCode.isNotBlank()) {
                                                        val confirmed = voter.voteCode(ocrCode)
                                                        if (confirmed.isNotBlank()) latestOnDetectedDigits(confirmed)
                                                    }
                                                    val voted = parsed.copy(
                                                        barcode = "",
                                                        name = voter.voteField("name", parsed.name),
                                                        volume = voter.voteField("volume", parsed.volume),
                                                        price = voter.voteField("price", parsed.price),
                                                        promoPrice = voter.voteField("promo", parsed.promoPrice),
                                                        eventInfo = voter.voteField("event", parsed.eventInfo),
                                                        eventPeriod = voter.voteField("period", parsed.eventPeriod)
                                                    )
                                                    if (voted.name.isNotBlank() || voted.volume.isNotBlank() ||
                                                        voted.eventInfo.isNotBlank() || voted.price.isNotBlank() ||
                                                        voted.promoPrice.isNotBlank() || voted.eventPeriod.isNotBlank()
                                                    ) {
                                                        latestOnParsedTagInfo(voted)
                                                    }
                                                }
                                                .addOnCompleteListener {
                                                    imageProxy.close()
                                                }
                                        }

                                        cameraProvider.unbindAll()
                                        cameraProvider.bindToLifecycle(
                                            lifecycleOwner,
                                            CameraSelector.DEFAULT_BACK_CAMERA,
                                            preview,
                                            analysis
                                        )
                                    } catch (_: Exception) {
                                    }
                                },
                                ContextCompat.getMainExecutor(ctx)
                            )
                            previewView
                        }
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("카메라 권한이 필요합니다.", color = Color.White, fontSize = 11.sp)
                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                            colors = ButtonDefaults.buttonColors(containerColor = SevenGreen),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("📷 카메라 권한 허용", color = Color.White, fontSize = 11.sp)
                        }
                    }
                }

                // 행사태그 인식 틀 (틀 밖은 어둡게 표시, 인식 제외)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val l = size.width * GUIDE_LEFT
                    val t = size.height * GUIDE_TOP
                    val r = size.width * GUIDE_RIGHT
                    val b = size.height * GUIDE_BOTTOM
                    val dim = Color.Black.copy(alpha = 0.55f)
                    drawRect(dim, Offset(0f, 0f), Size(size.width, t))
                    drawRect(dim, Offset(0f, b), Size(size.width, size.height - b))
                    drawRect(dim, Offset(0f, t), Size(l, b - t))
                    drawRect(dim, Offset(r, t), Size(size.width - r, b - t))
                    drawRect(
                        color = Color(0xFF4ADE80),
                        topLeft = Offset(l, t),
                        size = Size(r - l, b - t),
                        style = Stroke(width = 3.dp.toPx())
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .border(1.5.dp, Color(0xFF4ADE80), RoundedCornerShape(9.dp))
                        .padding(6.dp)
                ) {
                    Surface(
                        modifier = Modifier.align(Alignment.TopStart),
                        shape = CircleShape,
                        color = SevenGreenDark.copy(alpha = 0.78f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = "SCANNING",
                            modifier = Modifier
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                .alpha(if (blinkTextVisible) 1f else 0f),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.5.sp
                        )
                    }

                    if (barcodeInput.isNotBlank() || parsedName.isNotBlank()) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .clickable(onClick = onUnlockRescan),
                            shape = RoundedCornerShape(9.dp),
                            color = SevenGreenDark.copy(alpha = 0.92f),
                            border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.85f))
                        ) {
                            Text(
                                text = "재스캔",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.White,
            border = BorderStroke(1.5.dp, BorderMint),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    LabeledMiniField(
                        label = "제품명",
                        value = parsedName,
                        placeholder = "",
                        borderColor = SevenGreen,
                        modifier = Modifier.weight(1.35f),
                        onValueChange = onNameChange
                    )
                    LabeledMiniField(
                        label = "용량",
                        value = parsedVolume,
                        placeholder = "",
                        borderColor = BorderPurple,
                        modifier = Modifier.weight(0.75f),
                        onValueChange = onVolumeChange
                    )
                    LabeledMiniField(
                        label = "가격",
                        value = parsedPrice,
                        placeholder = "",
                        borderColor = SevenOrange,
                        modifier = Modifier.weight(0.85f),
                        onValueChange = onPriceChange
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    LabeledMiniField(
                        label = "행사내역",
                        value = parsedEventInfo,
                        placeholder = "",
                        borderColor = SevenRed,
                        modifier = Modifier.weight(1.1f),
                        onValueChange = onEventInfoChange
                    )
                    LabeledMiniField(
                        label = "행사가격",
                        value = parsedPromoPrice,
                        placeholder = "",
                        borderColor = SevenOrange,
                        modifier = Modifier.weight(1.0f),
                        onValueChange = onPromoPriceChange
                    )
                }

                LabeledMiniField(
                    label = "행사기간",
                    value = parsedEventPeriod,
                    placeholder = "",
                    borderColor = SevenGreenDark,
                    modifier = Modifier.fillMaxWidth(),
                    onValueChange = onEventPeriodChange
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "상품 바코드 번호",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = BorderPurple
                    )
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = SoftPurple,
                        border = BorderStroke(1.2.dp, BorderPurple),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(32.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp)
                        ) {
                            BasicTextField(
                                value = barcodeInput,
                                onValueChange = onBarcodeInputChange,
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextDark
                                ),
                                cursorBrush = SolidColor(BorderPurple),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .scale(animatedStampScale)
                        .alpha(animatedStampAlpha),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = BgMint,
                        border = BorderStroke(1.dp, SevenGreen),
                        modifier = Modifier
                            .weight(0.9f)
                            .height(56.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("QR CODE", fontSize = 8.sp, fontWeight = FontWeight.Black, color = SevenGreen)
                            VisualQrPreview(
                                code = barcodeInput,
                                bitmap = qrBitmap,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = BgMint,
                        border = BorderStroke(1.dp, SevenOrange),
                        modifier = Modifier
                            .weight(1.35f)
                            .height(56.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("BARCODE", fontSize = 8.sp, fontWeight = FontWeight.Black, color = SevenOrange)
                            VisualBarcodePreview(
                                code = barcodeInput,
                                bitmap = barcodeBitmap,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(38.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(BgMint)
                        .border(1.dp, BorderMint, RoundedCornerShape(9.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "재고수량 (조절 시 자동저장)",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .size(24.dp)
                                .clickable { onQuantityChange(stockQuantity - 1) },
                            shape = CircleShape,
                            color = Color.White,
                            border = BorderStroke(1.dp, BorderMint)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("-", fontWeight = FontWeight.Black, fontSize = 13.sp, color = TextDark)
                            }
                        }
                        Text(
                            text = "${stockQuantity}개",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = SevenGreenDark
                        )
                        Surface(
                            modifier = Modifier
                                .size(24.dp)
                                .clickable { onQuantityChange(stockQuantity + 1) },
                            shape = CircleShape,
                            color = SevenGreen
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("+", fontWeight = FontWeight.Black, fontSize = 13.sp, color = Color.White)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "체크 시 재고 확인/조회 탭에 자동 저장",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextSub
                    )
                    Text(
                        text = "저장 ${savedCount}건",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = SevenGreen
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val inSelected = currentStockStatus == "in"
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onToggleInStock),
                        shape = RoundedCornerShape(9.dp),
                        color = if (inSelected) SoftGreen else Color.White,
                        border = BorderStroke(1.2.dp, if (inSelected) SevenGreen else BorderMint)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = inSelected,
                                onCheckedChange = { onToggleInStock() },
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "재고 있음",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (inSelected) SevenGreen else TextDark
                            )
                        }
                    }

                    val outSelected = currentStockStatus == "out"
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onToggleOutStock),
                        shape = RoundedCornerShape(9.dp),
                        color = if (outSelected) SoftRed else Color.White,
                        border = BorderStroke(1.2.dp, if (outSelected) SevenRed else BorderMint)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = outSelected,
                                onCheckedChange = { onToggleOutStock() },
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "재고 없음",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (outSelected) SevenRed else TextDark
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onClearStockDb,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier.height(22.dp)
                    ) {
                        Text("저장기록 전체 초기화", color = SevenRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun LabeledMiniField(
    label: String,
    value: String,
    placeholder: String,
    borderColor: Color,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            color = borderColor
        )
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = BgMint,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
        ) {
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 7.dp)
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        fontSize = 10.sp,
                        color = TextSub.copy(alpha = 0.6f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    ),
                    cursorBrush = SolidColor(borderColor),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun StockCheckTabContent(
    items: List<StockItem>,
    onStartEditItem: (StockItem) -> Unit,
    onChangeQuantity: (String, Int) -> Unit,
    onDeleteItem: (String) -> Unit,
    onClearAll: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("all") }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val showScrollTopButton by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 120
        }
    }

    val inStockCount = items.count { it.inStock && it.quantity > 0 }
    val outStockCount = items.size - inStockCount

    val filteredItems = remember(items, searchQuery, filterMode) {
        val q = searchQuery.trim().lowercase(Locale.KOREAN)
        items.filter { item ->
            val matchesFilter = when (filterMode) {
                "in" -> item.inStock && item.quantity > 0
                "out" -> !item.inStock || item.quantity <= 0
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                    item.name.lowercase(Locale.KOREAN).contains(q) ||
                    item.volume.lowercase(Locale.KOREAN).contains(q) ||
                    item.barcode.contains(q) ||
                    item.eventInfo.lowercase(Locale.KOREAN).contains(q) ||
                    item.eventPeriod.lowercase(Locale.KOREAN).contains(q) ||
                    item.promoPrice.lowercase(Locale.KOREAN).contains(q) ||
                    item.price.lowercase(Locale.KOREAN).contains(q)
            matchesFilter && matchesQuery
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(9.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(1.5.dp, BorderMint),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "📦 재고 확인/조회",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                color = TextDark
                            )
                            if (items.isNotEmpty()) {
                                TextButton(
                                    onClick = onClearAll,
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Text("전체삭제", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = SevenRed)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SummaryBadgeCard(
                                label = "전체",
                                count = "${items.size}건",
                                bgColor = BgMint,
                                textColor = TextDark,
                                modifier = Modifier.weight(1f)
                            )
                            SummaryBadgeCard(
                                label = "재고 있음",
                                count = "${inStockCount}건",
                                bgColor = SoftGreen,
                                textColor = SevenGreenDark,
                                modifier = Modifier.weight(1f)
                            )
                            SummaryBadgeCard(
                                label = "재고 없음",
                                count = "${outStockCount}건",
                                bgColor = SoftRed,
                                textColor = SevenRed,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(11.dp),
                            color = BgMint,
                            border = BorderStroke(1.2.dp, BorderMint),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp)
                            ) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "제품명, 행사내역, 행사기간, 행사가격, 바코드로 검색",
                                        fontSize = 12.sp,
                                        color = TextSub.copy(alpha = 0.7f)
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextDark
                                    ),
                                    cursorBrush = SolidColor(SevenGreen),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChipPill("전체", filterMode == "all", Modifier.weight(1f)) { filterMode = "all" }
                            FilterChipPill("재고있음", filterMode == "in", Modifier.weight(1f)) { filterMode = "in" }
                            FilterChipPill("재고없음", filterMode == "out", Modifier.weight(1f)) { filterMode = "out" }
                        }
                    }
                }
            }

            if (filteredItems.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White,
                        border = BorderStroke(1.2.dp, BorderMint),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "저장된 재고 상품이 없습니다.",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextDark
                            )
                            Text(
                                text = "바코드·QR 탭에서 행사태그나 상품조회 화면을 비춰 재고를 저장해 보세요.",
                                fontSize = 12.sp,
                                color = TextSub,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(filteredItems, key = { it.barcode }) { item: StockItem ->
                    val activeStock = item.inStock && item.quantity > 0
                    val displayPromoPrice = item.promoPrice.ifBlank { item.price }
                    val hiddenQrPayload = "QR:${item.barcode}|${item.name}|${item.volume}"
                    Surface(
                        shape = RoundedCornerShape(15.dp),
                        color = Color.White,
                        border = BorderStroke(1.5.dp, if (activeStock) SevenGreen else SevenRed.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = item.name.trim().ifBlank { "상품(${item.barcode})" },
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Black,
                                            color = TextDark,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (item.volume.isNotBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = SoftPurple
                                            ) {
                                                Text(
                                                    text = item.volume,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = BorderPurple
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Box(
                                        modifier = Modifier
                                            .height(14.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(BgMint)
                                    ) {
                                        Text(
                                            text = "${item.barcode} · $hiddenQrPayload",
                                            fontSize = 9.sp,
                                            color = TextSub.copy(alpha = 0.08f),
                                            maxLines = 1,
                                            modifier = Modifier.blur(12.dp)
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (activeStock) SoftGreen else SoftRed
                                ) {
                                    Text(
                                        text = if (activeStock) "재고 있음" else "재고 없음",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (activeStock) SevenGreenDark else SevenRed
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = BgMint,
                                border = BorderStroke(1.dp, BorderMint),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "날짜: ${item.updatedAt.ifBlank { "-" }}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextSub
                                        )
                                        Text(
                                            text = "재고수량: ${item.quantity}개",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Black,
                                            color = if (activeStock) SevenGreenDark else SevenRed
                                        )
                                    }
                                    if (item.eventPeriod.isNotBlank()) {
                                        Text(
                                            text = "행사기간: ${item.eventPeriod}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextDark
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "행사내역: ${item.eventInfo.ifBlank { "-" }}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = SevenRed,
                                            modifier = Modifier.weight(1.2f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "행사가격: ${displayPromoPrice.ifBlank { "-" }}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Black,
                                            color = SevenOrange,
                                            textAlign = TextAlign.End,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { onStartEditItem(item) },
                                    border = BorderStroke(1.2.dp, SevenOrange),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Text("📷 수정", fontSize = 11.sp, fontWeight = FontWeight.Black, color = SevenOrange)
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clickable { onChangeQuantity(item.barcode, item.quantity - 1) },
                                        shape = CircleShape,
                                        color = BgMint,
                                        border = BorderStroke(1.dp, BorderMint)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("-", fontWeight = FontWeight.Black, fontSize = 14.sp, color = TextDark)
                                        }
                                    }
                                    Text(
                                        text = "${item.quantity}개",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Black,
                                        color = TextDark
                                    )
                                    Surface(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clickable { onChangeQuantity(item.barcode, item.quantity + 1) },
                                        shape = CircleShape,
                                        color = SevenGreen
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("+", fontWeight = FontWeight.Black, fontSize = 14.sp, color = Color.White)
                                        }
                                    }
                                    TextButton(
                                        onClick = { onDeleteItem(item.barcode) },
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                        modifier = Modifier.height(28.dp)
                                    ) {
                                        Text("삭제", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = SevenRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showScrollTopButton) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 10.dp, bottom = 10.dp)
                    .clickable {
                        coroutineScope.launch {
                            listState.animateScrollToItem(0)
                        }
                    },
                shape = CircleShape,
                color = SevenGreenDark,
                border = BorderStroke(1.5.dp, Color.White),
                shadowElevation = 8.dp
            ) {
                Text(
                    text = "▲ 맨위로",
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }
    }
}

@Composable
private fun SummaryBadgeCard(
    label: String,
    count: String,
    bgColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = bgColor
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = textColor)
            Text(text = count, fontSize = 13.sp, fontWeight = FontWeight.Black, color = textColor)
        }
    }
}

@Composable
private fun FilterChipPill(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(9.dp),
        color = if (selected) SevenGreen else BgMint,
        border = BorderStroke(1.dp, if (selected) SevenGreen else BorderMint)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(vertical = 6.dp),
            textAlign = TextAlign.Center,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (selected) Color.White else TextSub
        )
    }
}

@Composable
private fun AlarmTabContent(
    alarms: List<OrderAlarmItem>,
    soundHelper: SoundAndTtsHelper,
    onAlarmRegisteredBanner: (String) -> Unit,
    onAlarmsUpdated: (List<OrderAlarmItem>) -> Unit
) {
    val context = LocalContext.current
    var selectedDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var selectedHour by remember { mutableIntStateOf(9) }
    var selectedMinute by remember { mutableIntStateOf(30) }
    var hourMenuOpen by remember { mutableStateOf(false) }
    var minuteMenuOpen by remember { mutableStateOf(false) }

    var eventName by remember { mutableStateOf("") }
    var showMissingPrompt by remember { mutableStateOf(false) }
    var showClearAllConfirm by remember { mutableStateOf(false) }
    var exactAlarmAllowed by remember {
        mutableStateOf(
            try {
                OrderAlarmNotificationHelper.canScheduleExactAlarms(context)
            } catch (_: Exception) {
                true
            }
        )
    }

    val warningTransition = rememberInfiniteTransition(label = "missing_warning_blink")
    val warningBlinkAlpha by warningTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 420, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "warning_alpha"
    )

    val hoursList = remember { (0..23).toList() }
    val minutesList = remember { (0..59).toList() }

    val formattedTime = String.format(Locale.US, "%02d:%02d", selectedHour, selectedMinute)
    val selectedDateTimeLabel = "$selectedDate · ${String.format(Locale.US, "%02d", selectedHour)}시 ${String.format(Locale.US, "%02d", selectedMinute)}분"

    fun openDatePicker() {
        try {
            val parsed = try {
                LocalDate.parse(selectedDate)
            } catch (_: Exception) {
                LocalDate.now()
            }
            DatePickerDialog(
                context,
                android.R.style.Theme_DeviceDefault_Light_Dialog,
                { _, year: Int, month: Int, dayOfMonth: Int ->
                    selectedDate = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
                },
                parsed.year,
                parsed.monthValue - 1,
                parsed.dayOfMonth
            ).show()
        } catch (_: Exception) {
        }
    }

    fun commitAlarm(finalEvent: String) {
        val chosenTime = formattedTime
        val newItem = OrderAlarmItem(
            id = "alarm_${System.currentTimeMillis()}_${(1000..9999).random()}",
            date = selectedDate,
            deadlineTime = chosenTime,
            ringTime = chosenTime,
            eventName = finalEvent,
            enabled = true
        )
        try {
            OrderAlarmNotificationHelper.scheduleAlarm(context, newItem)
        } catch (_: Exception) {
        }
        exactAlarmAllowed = try {
            OrderAlarmNotificationHelper.canScheduleExactAlarms(context)
        } catch (_: Exception) {
            true
        }
        onAlarmsUpdated(listOf(newItem) + alarms)
        eventName = ""
        showMissingPrompt = false

        PleasantTonePlayer.playSuccessBell()
        try {
            soundHelper.speak("알람을 설정했습니다.", interrupt = true)
        } catch (_: Exception) {
        }
        onAlarmRegisteredBanner(selectedDateTimeLabel)
    }

    fun submitAlarm() {
        val trimmed = eventName.trim()
        if (trimmed.isEmpty()) {
            showMissingPrompt = true
            PleasantTonePlayer.playSoftAlert()
            try {
                soundHelper.speak("행사내용이 입력되지 않았습니다.", interrupt = true)
            } catch (_: Exception) {
            }
            return
        }
        commitAlarm(trimmed)
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (!exactAlarmAllowed) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SoftRed,
                    border = BorderStroke(1.5.dp, SevenRed),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "⚠️ 정확한 시각 알람 권한이 꺼져 있습니다.",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            color = SevenRed
                        )
                        Text(
                            text = "화면 꺼짐·앱 종료 중에도 정확히 울리려면 '알람 및 리마인더' 권한을 허용해 주세요.",
                            fontSize = 12.sp,
                            color = TextDark
                        )
                        Button(
                            onClick = {
                                try {
                                    OrderAlarmNotificationHelper.openExactAlarmSettingsIfNeeded(context)
                                } catch (_: Exception) {
                                }
                                exactAlarmAllowed = try {
                                    OrderAlarmNotificationHelper.canScheduleExactAlarms(context)
                                } catch (_: Exception) {
                                    true
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SevenRed),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("권한 설정 열기", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.White,
                border = BorderStroke(1.5.dp, BorderMint),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(13.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("발주 알람 설정", fontWeight = FontWeight.Black, fontSize = 15.sp, color = TextDark)
                        Surface(
                            shape = CircleShape,
                            color = SoftGreen
                        ) {
                            Text(
                                text = "등록 ${alarms.size}건",
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp,
                                color = SevenGreen
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { openDatePicker() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(11.dp),
                        border = BorderStroke(1.2.dp, BorderMint)
                    ) {
                        Text("📅 발주 날짜: $selectedDate", color = TextDark, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedButton(
                                onClick = { hourMenuOpen = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(11.dp),
                                border = BorderStroke(1.2.dp, SevenGreen)
                            ) {
                                Text(
                                    text = "🕒 ${String.format(Locale.US, "%02d", selectedHour)}시",
                                    color = SevenGreenDark,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            DropdownMenu(
                                expanded = hourMenuOpen,
                                onDismissRequest = { hourMenuOpen = false }
                            ) {
                                hoursList.forEach { h: Int ->
                                    DropdownMenuItem(
                                        text = { Text("${String.format(Locale.US, "%02d", h)}시") },
                                        onClick = {
                                            selectedHour = h
                                            hourMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedButton(
                                onClick = { minuteMenuOpen = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(11.dp),
                                border = BorderStroke(1.2.dp, SevenOrange)
                            ) {
                                Text(
                                    text = "⏱ ${String.format(Locale.US, "%02d", selectedMinute)}분",
                                    color = Color(0xFF9A3412),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            DropdownMenu(
                                expanded = minuteMenuOpen,
                                onDismissRequest = { minuteMenuOpen = false }
                            ) {
                                minutesList.forEach { m: Int ->
                                    DropdownMenuItem(
                                        text = { Text(String.format(Locale.US, "%02d분", m)) },
                                        onClick = {
                                            selectedMinute = m
                                            minuteMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SoftOrange,
                        border = BorderStroke(1.5.dp, Color(0xFFFDBA74)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                onClick = { submitAlarm() },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = SevenOrange)
                            ) {
                                Text(
                                    text = "현재 선택한 날짜와 시간으로 알람 등록하기",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Text(
                                text = "${selectedDateTimeLabel}으로 알람이 예약됩니다.",
                                fontSize = 12.sp,
                                color = Color(0xFF9A3412),
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "행사내용",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextDark
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            border = BorderStroke(1.2.dp, BorderMint),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.dp)
                            ) {
                                if (eventName.isEmpty()) {
                                    Text(
                                        text = "행사내용을 입력하세요.",
                                        fontSize = 13.sp,
                                        color = TextSub.copy(alpha = 0.65f)
                                    )
                                }
                                BasicTextField(
                                    value = eventName,
                                    onValueChange = { nextText: String ->
                                        eventName = nextText
                                        if (nextText.isNotBlank()) showMissingPrompt = false
                                    },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextDark
                                    ),
                                    cursorBrush = SolidColor(SevenGreen),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    if (showMissingPrompt) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SoftRed,
                            border = BorderStroke(2.dp, SevenRed.copy(alpha = warningBlinkAlpha)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Text(
                                    text = "⚠️ 행사내용이 입력되지 않았습니다!",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .alpha(warningBlinkAlpha),
                                    color = SevenRed,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    Button(
                                        onClick = { showMissingPrompt = false },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = SevenRed)
                                    ) {
                                        Text("행사내용 입력하기", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            try {
                                                soundHelper.stopSpeech()
                                            } catch (_: Exception) {
                                            }
                                            commitAlarm("")
                                        },
                                        modifier = Modifier.weight(1f),
                                        border = BorderStroke(1.dp, SevenRed)
                                    ) {
                                        Text("그냥 추가하기", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SevenRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.White,
                border = BorderStroke(1.5.dp, BorderMint),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(13.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("등록된 알람 목록", fontWeight = FontWeight.Black, fontSize = 15.sp, color = TextDark)
                        TextButton(
                            onClick = {
                                if (alarms.isNotEmpty()) {
                                    val nextOpen = !showClearAllConfirm
                                    showClearAllConfirm = nextOpen
                                    if (nextOpen) {
                                        PleasantTonePlayer.playSoftAlert()
                                        try {
                                            soundHelper.speak(
                                                "등록된 발주 알람을 모두 삭제합니다. 신중히 선택해 주세요.",
                                                interrupt = true
                                            )
                                        } catch (_: Exception) {
                                        }
                                    }
                                }
                            }
                        ) {
                            Text("전체 삭제", color = SevenRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }

                    if (showClearAllConfirm) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SoftRed,
                            border = BorderStroke(1.5.dp, SevenRed),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "⚠️ 모두 삭제합니다!",
                                    color = SevenRed,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Button(
                                        onClick = {
                                            try {
                                                soundHelper.stopSpeech()
                                            } catch (_: Exception) {
                                            }
                                            alarms.forEach { item: OrderAlarmItem ->
                                                try {
                                                    OrderAlarmNotificationHelper.cancelAlarm(context, item.id)
                                                } catch (_: Exception) {
                                                }
                                            }
                                            showClearAllConfirm = false
                                            onAlarmsUpdated(emptyList())
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = SevenRed),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text("전체 삭제", fontSize = 11.sp, color = Color.White)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            try {
                                                soundHelper.stopSpeech()
                                            } catch (_: Exception) {
                                            }
                                            showClearAllConfirm = false
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text("취소", fontSize = 11.sp, color = TextDark)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        items(alarms, key = { item: OrderAlarmItem -> item.id }) { item: OrderAlarmItem ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (item.enabled) Color.White else Color(0xFFF8FAFC),
                border = BorderStroke(1.5.dp, if (item.enabled) SevenGreen else BorderMint),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "🔔 ${item.ringTime} 울림",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            color = if (item.enabled) SevenGreen else TextSub
                        )
                        Switch(
                            checked = item.enabled,
                            onCheckedChange = { checked: Boolean ->
                                val updated: MutableList<OrderAlarmItem> = alarms.map { current: OrderAlarmItem ->
                                    if (current.id == item.id) current.copy(enabled = checked) else current
                                }.toMutableList()
                                val target = updated.first { current: OrderAlarmItem -> current.id == item.id }
                                try {
                                    OrderAlarmNotificationHelper.scheduleAlarm(context, target)
                                } catch (_: Exception) {
                                }
                                onAlarmsUpdated(updated)
                            }
                        )
                    }

                    Text(
                        text = "${item.date} · 예약시간 ${item.ringTime}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )

                    if (item.eventName.isNotBlank() && item.eventName != "행사 상품 발주 수량을 확인하세요.") {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = SoftGreen
                        ) {
                            Text(
                                text = "행사: ${item.eventName}",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = SevenGreenDark
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("설정 시각 ${item.ringTime} 기준", fontSize = 11.sp, color = TextSub)
                        TextButton(
                            onClick = {
                                try {
                                    OrderAlarmNotificationHelper.cancelAlarm(context, item.id)
                                } catch (_: Exception) {
                                }
                                onAlarmsUpdated(
                                    alarms.filterNot { current: OrderAlarmItem -> current.id == item.id }
                                )
                            }
                        ) {
                            Text("삭제", color = SevenRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// 프라이스인쇄 탭에서 학습된 상품 조회용
internal fun pcKnownProduct(code: String): Pair<String, String>? = KNOWN_TAG_PRODUCTS[code]
