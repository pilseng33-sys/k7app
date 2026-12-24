package com.seveneleven.smartbarcode

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Calendar
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------
// 홈 화면: 오늘 할 일 + 기능 메뉴 + 오늘의 팁
// ---------------------------------------------------------------------
private val HmGreen = Color(0xFF1E8E3E)
private val HmGreenDark = Color(0xFF14662B)
private val HmRed = Color(0xFFED1C24)
private val HmOrange = Color(0xFFF58220)
private val HmSoftGreen = Color(0xFFE3F3EA)
private val HmSoftRed = Color(0xFFFFECEF)
private val HmSoftOrange = Color(0xFFFFF2E8)
private val HmBorder = Color(0xFFCDE3D6)
private val HmTextDark = Color(0xFF102218)
private val HmTextSub = Color(0xFF476252)

private val HM_TIPS = listOf(
    "행사태그를 초록 틀 안에 맞추고 1초만 가만히 비추면 가장 잘 읽힙니다.",
    "프라이스인쇄의 [의심 N] 버튼으로 오입력된 가격표를 차례로 자동 수정할 수 있습니다.",
    "폐기달력은 미리 등록해 둘 수 있습니다. 년도와 월을 눌러 원하는 달로 이동하세요.",
    "행사 종료일이 가까우면 발주알람을 등록하라고 앱이 먼저 물어봅니다.",
    "프라이스인쇄 미리보기에서 두 손가락을 벌리면 가격표를 크게 확인할 수 있습니다.",
    "상품조회 화면을 비추면 운영재고를 읽어 재고 탭에 저장합니다.",
    "가격표를 꾹 누르면 여러 개를 한 번에 골라 지울 수 있습니다.",
    "폐기달력에서 날짜를 누르면 그 날짜의 폐기노트 목록이 바로 열립니다.",
    "폐기노트 저장 후 [연속등록]을 고르면 스캔과 등록이 이어져 여러 상품을 빠르게 등록할 수 있습니다.",
    "같은 바코드도 소비기한이 다르면 폐기를 따로 등록할 수 있습니다.",
    "폐기노트의 [바코드 스캔]으로 행사태그, 가격표, 상품 바코드를 비추면 상품명과 바코드가 입력됩니다.",
    "폐기노트 정보가 틀리면 [제품정보수정]으로 상품조회 화면을 스캔해 고칠 수 있습니다.",
    "폐기달력의 [텍스트 전송], [이미지 전송]으로 오늘 폐기를 카카오톡 대화방에 보낼 수 있습니다.",
    "폐기달력 ⚙ 설정에서 백업 파일을 저장해 두면 휴대폰을 바꿔도 폐기 기록을 불러올 수 있습니다.",
    "앱을 켜면 오늘 확인할 폐기와 발주 알람 건수를 음성으로 알려 줍니다. 없으면 오늘의 날씨를 알려 줍니다.",
    "홈 화면의 날씨를 누를 때마다 현재 지역의 날씨와 기온을 음성으로 알려 줍니다.",
    "홈 화면의 발주마감 카운터 색이 초록, 주황, 빨강으로 바뀌며 마감이 다가오는 것을 알려 줍니다."
)

// 홈 화면에서 쓰는 요약 숫자를 읽어 오는 함수들
internal fun hmNextAlarmText(alarms: List<OrderAlarmItem>): String? {
    val now = LocalDateTime.now()
    var best: LocalDateTime? = null
    var bestName = ""
    for (a in alarms) {
        if (!a.enabled) continue
        try {
            val at = LocalDateTime.of(LocalDate.parse(a.date), LocalTime.parse(a.ringTime))
            if (at.isAfter(now) && (best == null || at.isBefore(best))) {
                best = at
                bestName = a.eventName
            }
        } catch (_: Exception) {
        }
    }
    val b = best ?: return null
    val label = "${b.monthValue}월 ${b.dayOfMonth}일 " +
        String.format(java.util.Locale.US, "%02d:%02d", b.hour, b.minute)
    return if (bestName.isBlank()) label else "$label · $bestName"
}

// 앱을 새로 실행했을 때의 음성 브리핑 (프로세스당 한 번)
//  - 오늘 확인해야 할 폐기등록 / 오늘 남은 발주 알람이 있으면 건수를 알려 준다
//  - 둘 다 없으면 오늘의 날씨를 알려 준다 (날씨를 못 가져오면 조용히 넘어간다)
private var hmBriefedThisRun = false

internal suspend fun hmBriefing(context: Context, soundHelper: SoundAndTtsHelper, alarms: List<OrderAlarmItem>) {
    if (hmBriefedThisRun) return
    if (!dsBriefingEnabled(context)) return
    hmBriefedThisRun = true
    try {
        val disposalRemain = dsTodaySummary(context)?.second ?: 0
        val now = LocalDateTime.now()
        var alarmCount = 0
        for (a in alarms) {
            if (!a.enabled) continue
            try {
                val at = LocalDateTime.of(LocalDate.parse(a.date), LocalTime.parse(a.ringTime))
                if (at.toLocalDate() == now.toLocalDate() && !at.isBefore(now)) alarmCount++
            } catch (_: Exception) {
            }
        }
        val parts = ArrayList<String>()
        if (disposalRemain > 0) parts.add("폐기노트 ${disposalRemain}건")
        if (alarmCount > 0) parts.add("발주 알람 ${alarmCount}건")
        if (parts.isNotEmpty()) {
            val msg = "오늘 확인해야 할 ${parts.joinToString(", ")} 있습니다."
            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
            soundHelper.speak(msg, interrupt = true)
            return
        }
        // 알릴 것이 없으면 오늘의 날씨
        var d = WxHelper.loadCache(context)
        val fresh = d != null && System.currentTimeMillis() - d.atMillis <= 30 * 60 * 1000L
        if (!fresh && WxHelper.hasPermission(context)) {
            val r = WxHelper.fetch(context)
            if (r != null) {
                WxHelper.saveCache(context, r)
                d = r
            }
        }
        // 3시간 넘은 옛 날씨는 말하지 않는다
        if (d != null && System.currentTimeMillis() - d.atMillis <= 3 * 60 * 60 * 1000L) {
            soundHelper.speak(WxHelper.speech(d), interrupt = true)
        }
    } catch (_: Exception) {
    }
}

@Composable
internal fun HomeTabContent(
    alarms: List<OrderAlarmItem>,
    stockCount: Int,
    soundHelper: SoundAndTtsHelper,
    onOpen: (Int) -> Unit
) {
    val context = LocalContext.current
    val disposal = remember { dsTodaySummary(context) }          // (전체, 남은) 또는 null
    val priceCount = remember { pcSavedCount(context) }
    val nextAlarm = remember(alarms) { hmNextAlarmText(alarms) }
    val cal = remember { Calendar.getInstance() }
    val week = listOf("일", "월", "화", "수", "목", "금", "토")
    val dateText = "${cal.get(Calendar.MONTH) + 1}월 ${cal.get(Calendar.DAY_OF_MONTH)}일 (${week[cal.get(Calendar.DAY_OF_WEEK) - 1]})"
    var showManual by remember { androidx.compose.runtime.mutableStateOf(false) }
    if (showManual) ManualWebDialog(onClose = { showManual = false })
    val tip = HM_TIPS[cal.get(Calendar.DAY_OF_YEAR) % HM_TIPS.size]

    // 기간행사 공지: 오늘 확인할 건수 / 새로 올라온 건수 (앱을 켜면 최신 공지를 한 번 받아 온다)
    var promoDue by remember { androidx.compose.runtime.mutableStateOf(promoDueList(context).size) }
    var promoNew by remember { androidx.compose.runtime.mutableStateOf(promoNewCount(context)) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (!PROMO_OPEN) return@LaunchedEffect
        val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { promoFetch(context) }
        if (ok) {
            promoDue = promoDueList(context).size
            promoNew = promoNewCount(context)
        }
    }

    // 화면 높이에 맞춰 홈 화면 전체 크기를 자동으로 줄인다 (스크롤이 안 생기게). 너무 작아지지 않도록 75%까지만 줄이고, 그래도 넘치면 스크롤된다.
    val baseDensity = LocalDensity.current
    var contentDp by remember { androidx.compose.runtime.mutableStateOf(0f) }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val viewportDp = maxHeight.value
    val fitK = if (contentDp <= 0f) 1f else (viewportDp / contentDp).coerceIn(0.75f, 1f)
    CompositionLocalProvider(LocalDensity provides Density(baseDensity.density * fitK, baseDensity.fontScale)) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { sz ->
                val v = sz.height / (baseDensity.density * fitK)
                // 크기를 줄이면 글자 줄바꿈이 달라져 높이가 다시 변하고, 그러면 또 크기가 바뀌며 깜빡이는 문제가 있었다.
                // 그래서 높이가 '커질 때만' 반영한다 (줄어드는 방향으로만 움직이므로 반드시 멈춘다).
                if (v > contentDp + 1f) contentDp = v
            },
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 인사 + 날짜 + 날씨
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("오늘도 수고 많으십니다 😊", fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Black, color = HmTextDark)
                Text("오늘은 $dateText", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = HmTextSub)
            }
            HomeWeather(soundHelper)
        }

        // 매일 아침 발주마감까지 남은 시간 (기준: 새벽 00시 00분)
        HomeOrderCountdown()

        // 오늘 할 일
        Text("오늘 할 일", fontSize = 13.sp, fontWeight = FontWeight.Black, color = HmGreenDark)

        val remain = disposal?.second ?: 0
        HomeInfoCard(
            icon = "🗑️",
            title = when {
                disposal == null -> "오늘 등록된 폐기가 없습니다"
                remain > 0 -> "확인해야 할 폐기 ${remain}건 있습니다"
                else -> "오늘 폐기 ${disposal.first}건을 모두 완료했습니다"
            },
            sub = if (disposal == null) "눌러서 폐기달력에 미리 등록해 보세요" else "눌러서 폐기달력 열기",
            bg = if (remain > 0) HmSoftRed else HmSoftGreen,
            line = if (remain > 0) HmRed else HmBorder,
            titleColor = if (remain > 0) HmRed else HmGreenDark,
            onClick = { onOpen(4) }
        )
        HomeInfoCard(
            icon = "⏰",
            title = if (nextAlarm == null) "예정된 발주알람이 없습니다" else "다음 발주알람",
            sub = nextAlarm ?: "눌러서 발주알람 등록하기",
            bg = HmSoftOrange,
            line = HmOrange,
            titleColor = HmTextDark,
            onClick = { onOpen(2) }
        )
        if (!PROMO_OPEN) {
            // 오픈예정: 누르면 안내 문구만 보여 준다
            HomeInfoCard(
                icon = "📢",
                title = "기간행사 공지",
                sub = "2027년 1월 행사카드 입고 후 열립니다",
                badge = "오픈예정",
                bg = Color(0xFFF1F3F2),
                line = HmBorder,
                titleColor = HmTextSub,
                onClick = {
                    android.widget.Toast.makeText(context, "오픈예정", android.widget.Toast.LENGTH_SHORT).show()
                }
            )
        } else HomeInfoCard(
            icon = "📢",
            title = when {
                promoDue > 0 -> "오늘까지 기간행사 제품 ${promoDue}건"
                promoNew > 0 -> "새 기간행사 제품 ${promoNew}건"
                else -> "이번 달 기간행사 제품"
            },
            sub = if (promoDue > 0) "눌러서 행사태그를 제거하고 완료를 눌러 주세요" else "우리 점포 제품만 체크하면 종료일에 알려 드려요",
            bg = if (promoDue > 0) HmSoftRed else HmSoftGreen,
            line = if (promoDue > 0) HmRed else HmBorder,
            titleColor = if (promoDue > 0) HmRed else HmGreenDark,
            onClick = { onOpen(5) }
        )

        // 기능 메뉴
        Spacer(modifier = Modifier.height(2.dp))
        Text("메뉴선택", fontSize = 13.sp, fontWeight = FontWeight.Black, color = HmGreenDark)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            HomeTile("📷", "바코드·QR", "행사태그 스캔과 바코드 만들기", Modifier.weight(1f)) { onOpen(0) }
            HomeTile("📦", "재고 확인/조회", "저장한 재고 ${stockCount}개", Modifier.weight(1f)) { onOpen(1) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            HomeTile("⏰", "발주알람", "행사 종료 알람 등록", Modifier.weight(1f)) { onOpen(2) }
            HomeTile("🏷️", "프라이스인쇄", "담은 가격표 ${priceCount}장", Modifier.weight(1f)) { onOpen(3) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            HomeTile(
                "📅", "폐기달력",
                if (disposal == null) "지원폐기 미리 등록" else "오늘 ${disposal.first}건 · 남은 ${remain}건",
                Modifier.weight(1f)
            ) { onOpen(4) }
            HomeTile("📖", "사용설명서", "사용법과 업데이트 내용", Modifier.weight(1f)) {
                showManual = true
            }
        }
        HomeTile("🧠", "진열상품메모장", "진열해야 할 상품을 음성으로 메모", Modifier.fillMaxWidth()) { onOpen(6) }

        // 오늘의 팁
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.White,
            border = BorderStroke(1.dp, HmBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text("💡 오늘의 팁", fontSize = 12.sp, fontWeight = FontWeight.Black, color = HmGreenDark)
                Spacer(modifier = Modifier.height(3.dp))
                Text(tip, fontSize = 12.sp, color = HmTextSub, lineHeight = 17.sp)
            }
        }
        // 문의: 인스타그램 (누르면 인스타그램 계정 열기)
        run {
            val ctx = LocalContext.current
            val logoRes = remember { ctx.resources.getIdentifier("ic_instagram", "drawable", ctx.packageName) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White)
                        .border(1.dp, HmBorder, RoundedCornerShape(14.dp))
                        .clickable {
                            // 인스타그램 앱이 있으면 앱의 프로필로 바로 열고, 없으면 브라우저로 연다
                            try {
                                ctx.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("http://instagram.com/_u/7eleven_noamyulgok"))
                                        .setPackage("com.instagram.android")
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            } catch (_: Exception) {
                                try {
                                    ctx.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(HM_INSTAGRAM_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                } catch (_: Exception) {
                                }
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (logoRes != 0) {
                        Image(
                            painter = painterResource(id = logoRes),
                            contentDescription = "인스타그램",
                            modifier = Modifier.size(34.dp)
                        )
                    } else {
                        Text("📷", fontSize = 26.sp)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("인스타그램", fontSize = 13.sp, fontWeight = FontWeight.Black, color = HmGreenDark)
                        Text("문의는 DM주세요.", fontSize = 12.sp, color = HmTextSub)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
    }
    }
    }
}

private const val HM_INSTAGRAM_URL = "https://www.instagram.com/7eleven_noamyulgok/"

// 사용설명서: 앱 안에서 웹페이지를 보여 준다 (집 버튼 / 뒤로 가기로 바로 앱 홈으로 돌아옴)
private const val HM_MANUAL_URL = "https://store-helper.netlify.app/"

@Composable
private fun ManualWebDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    var web by remember { androidx.compose.runtime.mutableStateOf<android.webkit.WebView?>(null) }
    var canBack by remember { androidx.compose.runtime.mutableStateOf(false) }
    var loading by remember { androidx.compose.runtime.mutableStateOf(true) }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = {
            val w = web
            if (w != null && w.canGoBack()) w.goBack() else onClose()
        },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color.White) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (canBack) HmSoftGreen else Color(0xFFF2F2F2))
                            .clickable(enabled = canBack) { web?.goBack() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("◀", fontSize = 15.sp, color = if (canBack) HmGreenDark else Color(0xFFB0B0B0))
                    }
                    Text(
                        if (loading) "사용설명서 (불러오는 중...)" else "사용설명서",
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black,
                        color = HmTextDark,
                        textAlign = TextAlign.Center
                    )
                    HomeIconButton(onClick = onClose)
                }
                androidx.compose.ui.viewinterop.AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    factory = { ctx ->
                        android.webkit.WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            webViewClient = object : android.webkit.WebViewClient() {
                                override fun onPageFinished(view: android.webkit.WebView?, url: String?) {
                                    loading = false
                                    canBack = view?.canGoBack() == true
                                }

                                override fun doUpdateVisitedHistory(view: android.webkit.WebView?, url: String?, isReload: Boolean) {
                                    canBack = view?.canGoBack() == true
                                }
                            }
                            // 앱(APK) 내려받기 등은 휴대폰 기본 브라우저로 넘긴다
                            setDownloadListener { dl, _, _, _, _ ->
                                try {
                                    ctx.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(dl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                } catch (_: Exception) {
                                }
                            }
                            loadUrl(HM_MANUAL_URL)
                            web = this
                        }
                    },
                    onRelease = { it.destroy() }
                )
            }
        }
    }
}

// 매일 아침 발주마감 시각 (시, 분)
private const val HM_DEADLINE_HOUR = 9
private const val HM_DEADLINE_MIN = 33

@Composable
private fun HomeOrderCountdown() {
    var nowMin by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(java.time.LocalTime.now().let { it.hour * 60 + it.minute })
    }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            val t = java.time.LocalTime.now()
            nowMin = t.hour * 60 + t.minute
            // 다음 분이 시작될 때까지 기다린다
            kotlinx.coroutines.delay((60 - t.second) * 1000L + 200L)
        }
    }
    val deadline = HM_DEADLINE_HOUR * 60 + HM_DEADLINE_MIN
    val left = deadline - nowMin
    val closed = left <= 0
    val color = when {
        closed -> Color(0xFF8A8A8A)
        left > 180 -> HmGreen
        left > 60 -> HmOrange
        else -> HmRed
    }
    val dl = String.format(java.util.Locale.US, "%02d:%02d", HM_DEADLINE_HOUR, HM_DEADLINE_MIN)
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            androidx.compose.ui.text.buildAnnotatedString {
                append("⏳ 발주마감 ")
                withStyle(androidx.compose.ui.text.SpanStyle(color = HmTextDark, fontWeight = FontWeight.Black)) { append(dl) }
            },
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = HmTextSub,
            textAlign = TextAlign.Center
        )
        Text(
            if (closed) "오늘 발주마감 시간이 지났습니다" else {
                val h = left / 60
                val m = left % 60
                (if (h > 0) "${h}시간 " else "") + "${m}분 남았습니다"
            },
            fontSize = 14.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Black,
            color = color,
            textAlign = TextAlign.Center
        )
        // 00:00 → 마감 시각까지 진행 막대
        val frac = if (closed) 1f else (nowMin.toFloat() / deadline.toFloat()).coerceIn(0f, 1f)
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .fillMaxWidth(0.6f)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(0xFFE6EEE9))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(frac)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun HomeInfoCard(
    icon: String,
    title: String,
    sub: String,
    bg: Color,
    line: Color,
    titleColor: Color,
    onClick: () -> Unit,
    badge: String? = null,
    onLongClick: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.2.dp, line),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onLongClick != null) Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
                else Modifier.clickable(onClick = onClick)
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(icon, fontSize = 24.sp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    fontSize = 14.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Black,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    sub,
                    fontSize = 12.sp,
                    color = HmTextSub,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (badge != null) {
                // 오른쪽의 작은 표시 상자 (예: 오픈예정)
                Text(
                    badge,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(HmOrange)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text("›", fontSize = 22.sp, fontWeight = FontWeight.Black, color = HmTextSub)
        }
    }
}

@Composable
private fun HomeTile(
    icon: String,
    title: String,
    sub: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
        border = BorderStroke(1.2.dp, HmBorder),
        modifier = modifier
            .height(72.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(HmSoftGreen),
                contentAlignment = Alignment.Center
            ) {
                Text(icon, fontSize = 14.sp)
            }
            Column {
                Text(
                    title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                    color = HmTextDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    sub,
                    fontSize = 10.sp,
                    color = HmTextSub,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 12.sp
                )
            }
        }
    }
}

// 각 화면 오른쪽 위에 놓는 초록 집 모양 홈 버튼
@Composable
internal fun HomeIconButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(HmSoftGreen)
            .border(1.2.dp, HmGreen, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(22.dp)) {
            val w = size.width
            val h = size.height
            // 지붕
            val roof = Path().apply {
                moveTo(w * 0.5f, h * 0.06f)
                lineTo(w * 0.98f, h * 0.48f)
                lineTo(w * 0.02f, h * 0.48f)
                close()
            }
            drawPath(roof, HmGreen)
            // 몸통
            drawRect(
                color = HmGreen,
                topLeft = Offset(w * 0.16f, h * 0.46f),
                size = androidx.compose.ui.geometry.Size(w * 0.68f, h * 0.48f)
            )
            // 문
            drawRect(
                color = Color.White,
                topLeft = Offset(w * 0.42f, h * 0.62f),
                size = androidx.compose.ui.geometry.Size(w * 0.16f, h * 0.32f)
            )
        }
    }
}

// 홈 오른쪽 위 날씨: 그림 + 현재 기온 + 지역. 누르면 위치를 다시 잡아 새로 받아 온다.
@Composable
private fun HomeWeather(soundHelper: SoundAndTtsHelper) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var wx by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(WxHelper.loadCache(context)) }
    var loading by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var msg by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }

    fun speakWx(d: WxData?) {
        if (d == null) return
        try { soundHelper.speak(WxHelper.speech(d), interrupt = true) } catch (_: Exception) {}
    }

    fun refresh(speak: Boolean = false) {
        if (loading) return
        scope.launch {
            loading = true
            msg = ""
            val r = WxHelper.fetch(context)
            if (r != null) {
                wx = r
                WxHelper.saveCache(context, r)
                if (speak) speakWx(r)
            } else {
                msg = if (wx == null) "날씨를 불러오지 못했습니다" else "새로고침 실패"
                if (speak) speakWx(wx)
            }
            loading = false
        }
    }

    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { res ->
        if (res.values.any { it }) refresh(true) else msg = "위치 권한이 필요합니다"
    }

    fun askOrRefresh(speak: Boolean = false) {
        if (WxHelper.hasPermission(context)) {
            refresh(speak)
        } else {
            WxHelper.markAsked(context)
            launcher.launch(
                arrayOf(
                    android.Manifest.permission.ACCESS_COARSE_LOCATION,
                    android.Manifest.permission.ACCESS_FINE_LOCATION
                )
            )
        }
    }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        val old = wx
        val stale = old == null || System.currentTimeMillis() - old.atMillis > 30 * 60 * 1000L
        if (WxHelper.hasPermission(context)) {
            if (stale) refresh()
        } else if (!WxHelper.alreadyAsked(context)) {
            askOrRefresh()
        }
    }

    val d = wx
    Column(
        modifier = Modifier
            .width(72.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable { askOrRefresh(true) },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            if (d != null) WxHelper.emoji(d.code, d.isDay) else "🌤️",
            fontSize = 22.sp,
            lineHeight = 24.sp
        )
        Text(
            when {
                d != null -> "${Math.round(d.temp)}°"
                loading -> "..."
                else -> "날씨"
            },
            fontSize = 15.sp,
            fontWeight = FontWeight.Black,
            color = HmTextDark,
            lineHeight = 17.sp
        )
        Text(
            when {
                loading -> "불러오는 중"
                msg.isNotEmpty() -> msg
                d != null -> d.place
                else -> "눌러서 보기"
            },
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (msg.isNotEmpty()) HmRed else HmTextSub,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 11.sp
        )
    }
}
