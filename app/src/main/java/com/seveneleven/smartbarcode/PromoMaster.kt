package com.seveneleven.smartbarcode

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

// ---------------------------------------------------------------------
//  기간행사 마스터 모드 (사장님 전용)
//  - 홈 화면의 [기간행사 공지] 카드를 "길게" 누르면 열립니다. (일반 점주에게는 보이지 않는 숨김 입구)
//  - 열쇠(GitHub 토큰)를 이 폰에 한 번 저장하면 이 폰이 "마스터 폰"이 됩니다.
//    열쇠는 앱 파일 안에 없고, 사장님 폰의 백업 제외 폴더에만 저장됩니다.
//  - 행사태그를 카메라로 찍으면 제품명·바코드·행사 종류·종료일이 자동으로 담기고, [올리기]를 누르면
//    GitHub 저장소의 promo-data 가지(branch)에 promo.json 으로 저장됩니다. (점주 앱은 이 파일을 읽습니다)
// ---------------------------------------------------------------------
private const val PM_API = "https://api.github.com/repos/$PROMO_GH_OWNER/$PROMO_GH_REPO"
private const val PM_DEFAULT_TITLE = "이번 달 기간행사 제품"

// ----- 마스터 열쇠 보관 (백업에서 제외되는 폴더) -----
private fun pmTokenFile(ctx: Context): File = File(ctx.noBackupFilesDir, "promo_master.key")

internal fun pmToken(ctx: Context): String = try {
    pmTokenFile(ctx).readText().trim()
} catch (_: Exception) {
    ""
}

private fun pmSaveToken(ctx: Context, t: String) {
    try { pmTokenFile(ctx).writeText(t.trim()) } catch (_: Exception) {}
}

private fun pmClearToken(ctx: Context) {
    try { pmTokenFile(ctx).delete() } catch (_: Exception) {}
}

// ----- GitHub 통신 -----
private class PmHttp(val code: Int, val body: String)

private fun pmCall(token: String, method: String, url: String, body: String? = null): PmHttp {
    var conn: HttpURLConnection? = null
    return try {
        conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 10000
        conn.readTimeout = 15000
        conn.setRequestProperty("Authorization", "Bearer $token")
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        if (body != null) {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        PmHttp(code, text)
    } catch (e: Exception) {
        PmHttp(-1, e.message ?: "")
    } finally {
        try { conn?.disconnect() } catch (_: Exception) {}
    }
}

private fun pmErr(r: PmHttp): String = when (r.code) {
    -1 -> "인터넷 연결을 확인해 주세요."
    401 -> "열쇠(토큰)가 올바르지 않거나 기한이 지났습니다."
    403 -> "쓰기 권한이 없습니다. 토큰 권한에서 Contents 를 Read and write 로 선택해 주세요."
    404 -> "저장소(${PROMO_GH_REPO})에 접근할 수 없습니다. 토큰의 저장소 선택을 확인해 주세요."
    else -> "처리하지 못했습니다. (오류 ${r.code})"
}

// 열쇠가 맞는지 확인 (저장소 읽기)
private fun pmCheckToken(token: String): String? {
    val r = pmCall(token, "GET", PM_API)
    return if (r.code == 200) null else pmErr(r)
}

// promo-data 가지가 없으면 main 에서 만든다 (main 은 건드리지 않으므로 PC 에서 푸시할 때 충돌이 없다)
private fun pmEnsureBranch(token: String): String? {
    val g = pmCall(token, "GET", "$PM_API/git/ref/heads/$PROMO_GH_BRANCH")
    if (g.code == 200) return null
    if (g.code != 404) return pmErr(g)
    val m = pmCall(token, "GET", "$PM_API/git/ref/heads/main")
    if (m.code != 200) return pmErr(m)
    return try {
        val sha = JSONObject(m.body).getJSONObject("object").getString("sha")
        val body = JSONObject()
        body.put("ref", "refs/heads/$PROMO_GH_BRANCH")
        body.put("sha", sha)
        val c = pmCall(token, "POST", "$PM_API/git/refs", body.toString())
        if (c.code == 201) null else pmErr(c)
    } catch (_: Exception) {
        "저장 공간을 만들지 못했습니다."
    }
}

private class PmRemote(val sha: String?, val title: String, val items: List<PromoItem>, val error: String?)

private fun pmLoad(token: String): PmRemote {
    val be = pmEnsureBranch(token)
    if (be != null) return PmRemote(null, "", emptyList(), be)
    val r = pmCall(token, "GET", "$PM_API/contents/$PROMO_GH_FILE?ref=$PROMO_GH_BRANCH")
    if (r.code == 404) return PmRemote(null, "", emptyList(), null)
    if (r.code != 200) return PmRemote(null, "", emptyList(), pmErr(r))
    return try {
        val o = JSONObject(r.body)
        val raw = o.getString("content").replace("\n", "")
        val text = String(android.util.Base64.decode(raw, android.util.Base64.DEFAULT), Charsets.UTF_8)
        val d = promoParse(text)
        PmRemote(o.getString("sha"), d?.title ?: "", d?.items ?: emptyList(), null)
    } catch (_: Exception) {
        PmRemote(null, "", emptyList(), "불러온 내용을 읽지 못했습니다.")
    }
}

private class PmSaveResult(val sha: String?, val error: String?)

private fun pmSave(token: String, sha: String?, title: String, list: List<PromoItem>): PmSaveResult {
    return try {
        val o = JSONObject()
        o.put("title", title)
        o.put("updated", LocalDate.now().toString())
        val arr = JSONArray()
        list.forEach { p ->
            val one = JSONObject()
            one.put("id", p.id)
            one.put("name", p.name)
            one.put("barcode", p.barcode)
            one.put("end", p.end)
            one.put("type", p.type)
            if (p.note.isNotEmpty()) one.put("note", p.note)
            arr.put(one)
        }
        o.put("items", arr)
        val content = o.toString(2)
        val body = JSONObject()
        body.put("message", "promo update " + LocalDate.now())
        body.put("content", android.util.Base64.encodeToString(content.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP))
        body.put("branch", PROMO_GH_BRANCH)
        if (sha != null) body.put("sha", sha)
        val r = pmCall(token, "PUT", "$PM_API/contents/$PROMO_GH_FILE", body.toString())
        when (r.code) {
            200, 201 -> PmSaveResult(JSONObject(r.body).optJSONObject("content")?.optString("sha"), null)
            409, 422 -> PmSaveResult(null, "다른 곳에서 먼저 바뀌었습니다. [다시 불러오기]를 누른 뒤 다시 올려 주세요.")
            else -> PmSaveResult(null, pmErr(r))
        }
    } catch (_: Exception) {
        PmSaveResult(null, "올리지 못했습니다.")
    }
}

// ---------------------------------------------------------------------
//  스캔으로 자동으로 담긴 기간행사 (올리기 전까지 이 폰에만 보관하는 대기 목록)
// ---------------------------------------------------------------------
private fun pmStagePrefs(ctx: Context) = ctx.getSharedPreferences("promo_master_stage", Context.MODE_PRIVATE)

internal fun pmStageLoad(ctx: Context): List<PromoItem> {
    val out = ArrayList<PromoItem>()
    try {
        val arr = JSONArray(pmStagePrefs(ctx).getString("items", "[]") ?: "[]")
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(
                PromoItem(
                    o.optString("id"), o.optString("name"), o.optString("barcode"),
                    o.optString("end"), o.optString("type"), o.optString("note")
                )
            )
        }
    } catch (_: Exception) {
    }
    return out
}

private fun pmStageSave(ctx: Context, list: List<PromoItem>) {
    val arr = JSONArray()
    for (p in list) {
        val o = JSONObject()
        o.put("id", p.id)
        o.put("name", p.name)
        o.put("barcode", p.barcode)
        o.put("end", p.end)
        o.put("type", p.type)
        o.put("note", p.note)
        arr.put(o)
    }
    pmStagePrefs(ctx).edit().putString("items", arr.toString()).apply()
}

internal fun pmStageClear(ctx: Context) {
    pmStagePrefs(ctx).edit().remove("items").apply()
}

// 마스터 목록에 남아 있는 것만 대기 목록에 남긴다 (목록에서 지운 항목이 다시 살아나지 않도록)
internal fun pmStageKeepOnly(ctx: Context, ids: Collection<String>) {
    val keep = pmStageLoad(ctx).filter { it.id in ids }
    pmStageSave(ctx, keep)
}

// 마스터 목록에서 고친 항목이 대기 목록에도 있으면 같이 바꾼다
internal fun pmStageReplaceIfExists(ctx: Context, p: PromoItem) {
    val cur = pmStageLoad(ctx)
    if (cur.none { it.id == p.id }) return
    pmStageSave(ctx, cur.map { if (it.id == p.id) p else it })
}

private var pmLastStageKey = ""

// 바코드·QR 화면에서 행사태그를 읽었을 때 호출된다.
// 마스터 폰(열쇠가 있는 폰)이고, 기간이 "같은 달 1일~15일"인 태그만 대기 목록에 담는다.
// 새로 담았으면 true.
internal fun promoAutoStage(
    ctx: Context,
    barcode: String,
    name: String,
    eventInfo: String,
    start: LocalDate?,
    end: LocalDate?
): Boolean {
    if (start == null || end == null) return false
    if (!(start.dayOfMonth == 1 && end.dayOfMonth == 15 && start.year == end.year && start.monthValue == end.monthValue)) return false
    if (end.isBefore(LocalDate.now())) return false
    val code = barcode.filter { it.isDigit() }
    if (!((code.length == 13 && ean13Ok(code)) || code.length == 8)) return false
    val nm = name.trim()
    if (nm.isEmpty()) return false
    val key = "$code|$end|$nm"
    if (key == pmLastStageKey) return false      // 같은 화면을 계속 읽는 동안 반복 처리하지 않는다
    pmLastStageKey = key
    if (pmToken(ctx).isEmpty()) return false     // 마스터 폰이 아니면 아무 일도 하지 않는다
    val type = Regex("""([1-3])\s*\+\s*([1-3])""").find(eventInfo)?.let { it.groupValues[1] + "+" + it.groupValues[2] } ?: ""
    val id = code + "_" + end.toString()
    val cur = ArrayList(pmStageLoad(ctx))
    val idx = cur.indexOfFirst { it.id == id }
    if (idx >= 0) {
        // 이미 담겨 있으면 더 완전하게 읽힌(긴) 이름으로만 바꾼다
        if (nm.length > cur[idx].name.length) {
            cur[idx] = cur[idx].copy(name = nm)
            pmStageSave(ctx, cur)
        }
        return false
    }
    cur.add(PromoItem(id, nm, code, end.toString(), type, ""))
    pmStageSave(ctx, cur)
    return true
}

// ---------------------------------------------------------------------
//  화면
// ---------------------------------------------------------------------
@Composable
internal fun PromoMasterDialog(soundHelper: SoundAndTtsHelper, onClose: () -> Unit) {
    val context = LocalContext.current
    var token by remember { mutableStateOf(pmToken(context)) }
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(2.dp, DsGreen),
            modifier = Modifier
                .fillMaxWidth(0.97f)
                .fillMaxHeight(0.95f)
        ) {
            if (token.isEmpty()) {
                PmTokenSetup(onSaved = { token = it }, onClose = onClose)
            } else {
                PmEditor(
                    token = token,
                    soundHelper = soundHelper,
                    onForget = {
                        pmClearToken(context)
                        token = ""
                    },
                    onClose = onClose
                )
            }
        }
    }
}

// 처음 한 번: 열쇠(토큰) 입력
@Composable
private fun PmTokenSetup(onSaved: (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("🔑 마스터 폰 등록", fontSize = 17.sp, fontWeight = FontWeight.Black, color = DsTextDark)
        Text(
            "관리자 열쇠(토큰)를 이 폰에 한 번 저장하면, 이 폰이 마스터 폰이 되어 기간행사를 올릴 수 있습니다. 열쇠는 이 폰에만 저장되고 앱 안에는 들어 있지 않습니다.",
            fontSize = 12.sp, lineHeight = 17.sp, color = DsTextSub
        )
        Text(
            "열쇠 만드는 방법 (PC에서 한 번)\n" +
                "1. GitHub 로그인 → 오른쪽 위 프로필 → Settings\n" +
                "2. 맨 아래 Developer settings → Personal access tokens → Fine-grained tokens → Generate new token\n" +
                "3. Repository access: Only select repositories → ${PROMO_GH_REPO} 선택\n" +
                "4. Permissions → Repository permissions → Contents: Read and write\n" +
                "5. 만든 토큰(github_pat_ 로 시작)을 복사해서 아래에 붙여 넣기",
            fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, color = DsGreenDark
        )
        DnField(text, { text = it.trim() }, Modifier.fillMaxWidth().height(44.dp), placeholder = "github_pat_...")
        if (msg.isNotEmpty()) Text(msg, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = DsRed)
        DsButton(if (busy) "확인 중..." else "저장하고 확인", Modifier.fillMaxWidth()) {
            if (busy) return@DsButton
            if (text.length < 20) {
                msg = "토큰을 붙여 넣어 주세요."
                return@DsButton
            }
            busy = true
            msg = ""
            scope.launch {
                val t = text
                val err = withContext(Dispatchers.IO) { pmCheckToken(t) ?: pmEnsureBranch(t) }
                busy = false
                if (err == null) {
                    pmSaveToken(context, t)
                    onSaved(t)
                } else {
                    msg = err
                }
            }
        }
        DsButton("닫기", Modifier.fillMaxWidth(), filled = false) { onClose() }
    }
}

// 마스터 편집 화면
@Composable
private fun PmEditor(token: String, soundHelper: SoundAndTtsHelper, onForget: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val list = remember { mutableStateListOf<PromoItem>() }
    var title by remember { mutableStateOf(PM_DEFAULT_TITLE) }
    var sha by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var msg by remember { mutableStateOf("") }
    var isErr by remember { mutableStateOf(false) }
    var dirty by remember { mutableStateOf(false) }
    var showScan by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<PromoItem?>(null) }
    var askForget by remember { mutableStateOf(false) }
    var askClose by remember { mutableStateOf(false) }
    var askPurge by remember { mutableStateOf(false) }


    fun expiredCount(): Int {
        val today = LocalDate.now()
        return list.count { p -> try { LocalDate.parse(p.end).isBefore(today) } catch (_: Exception) { false } }
    }

    fun load() {
        scope.launch {
            loading = true
            msg = "불러오는 중..."
            isErr = false
            val r = withContext(Dispatchers.IO) { pmLoad(token) }
            if (r.error != null) {
                msg = r.error
                isErr = true
            } else {
                list.clear()
                list.addAll(r.items.sortedWith(compareBy({ it.end }, { it.name })))
                title = r.title.ifEmpty { PM_DEFAULT_TITLE }
                sha = r.sha
                // 바코드 화면에서 스캔해 자동으로 담아 둔 항목을 합친다 (올리기 전까지 보관)
                var added = 0
                for (sp in pmStageLoad(context)) {
                    if (list.none { it.id == sp.id }) {
                        list.add(sp)
                        added++
                    }
                }
                list.sortWith(compareBy({ it.end }, { it.name }))
                dirty = added > 0
                msg = if (added > 0) "스캔으로 담긴 ${added}건이 있습니다. 확인한 뒤 ☁ 올리기를 누르세요." else "불러왔습니다. (${list.size}건)"
            }
            loading = false
        }
    }

    fun upload() {
        if (loading) return
        scope.launch {
            loading = true
            msg = "올리는 중..."
            isErr = false
            val snapshot = list.toList()
            val t = title.ifBlank { PM_DEFAULT_TITLE }
            val s = sha
            val r = withContext(Dispatchers.IO) { pmSave(token, s, t, snapshot) }
            if (r.error != null) {
                msg = r.error
                isErr = true
            } else {
                sha = r.sha
                dirty = false
                pmStageClear(context)
                msg = "올렸습니다. 점주 앱에는 몇 분 안에 반영됩니다."
            }
            loading = false
        }
    }

    fun addItem(p: PromoItem) {
        val idx = list.indexOfFirst { it.id == p.id }
        if (idx >= 0) list[idx] = p else list.add(p)
        list.sortWith(compareBy({ it.end }, { it.name }))
        dirty = true
        pmStageReplaceIfExists(context, p)
    }

    LaunchedEffect(Unit) { load() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "🔧 기간행사 마스터",
                modifier = Modifier.weight(1f),
                fontSize = 17.sp, fontWeight = FontWeight.Black, color = DsTextDark
            )
            DsButton("닫기", Modifier.width(70.dp), filled = false, small = true) {
                if (dirty) askClose = true else onClose()
            }
        }
        DnField(title, { title = it; dirty = true }, Modifier.fillMaxWidth().height(40.dp), placeholder = "공지 제목")
        Text(
            msg,
            fontSize = 12.sp, fontWeight = FontWeight.Bold,
            color = if (isErr) DsRed else DsGreenDark
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DsButton("📷 행사태그 스캔", Modifier.weight(1f)) { showScan = true }
            DsButton("✍ 직접 추가", Modifier.weight(1f), filled = false) { showAdd = true }
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (list.isEmpty()) {
                Text(
                    if (loading) "" else "아직 담긴 행사 제품이 없습니다.\n[행사태그 스캔]으로 추가하세요.",
                    modifier = Modifier.align(Alignment.Center),
                    fontSize = 13.sp, color = DsTextSub, textAlign = TextAlign.Center
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(list, key = { it.id }) { p ->
                        val end = try { LocalDate.parse(p.end) } catch (_: Exception) { null }
                        val past = end != null && end.isBefore(LocalDate.now())
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (past) Color(0xFFF1F3F2) else DsSoftGreen,
                            border = BorderStroke(1.dp, DsBorder),
                            modifier = Modifier.fillMaxWidth().clickable { editing = p }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        p.name, fontSize = 14.sp, fontWeight = FontWeight.Black,
                                        color = if (past) DsTextSub else DsTextDark,
                                        textDecoration = if (past) androidx.compose.ui.text.style.TextDecoration.LineThrough else null
                                    )
                                    Text(
                                        (if (p.type.isNotEmpty()) "[${p.type}] " else "") +
                                            "~ " + (end?.let { "${it.monthValue}/${it.dayOfMonth}(${DS_WEEK[it.dayOfWeek.value % 7]})" } ?: p.end) +
                                            (if (past) " · 종료" else ""),
                                        fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (past) DsTextSub else DsBlue
                                    )
                                    if (p.barcode.isNotEmpty()) Text("바코드 ${p.barcode}", fontSize = 11.sp, color = DsTextSub)
                                }
                                Text(
                                    "✕",
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            list.remove(p)
                                            dirty = true
                                            pmStageKeepOnly(context, list.map { it.id })
                                        }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    fontSize = 18.sp, fontWeight = FontWeight.Black, color = DsRed
                                )
                            }
                        }
                    }
                }
            }
        }
        DsButton(
            if (loading) "처리 중..." else if (dirty) "☁ 올리기 (점주 앱에 반영)" else "☁ 올리기",
            Modifier.fillMaxWidth(),
            color = if (dirty) DsRed else DsGreen
        ) { upload() }
        DsButton(
            "🗑 기간 지난 상품 전체삭제 (${expiredCount()}건)",
            Modifier.fillMaxWidth(), filled = false, small = true, color = DsRed
        ) {
            if (loading) return@DsButton
            if (expiredCount() == 0) { msg = "기간이 지난 상품이 없습니다."; isErr = false } else askPurge = true
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DsButton("🔄 다시 불러오기", Modifier.weight(1f), filled = false, small = true) { if (!loading) load() }
            DsButton("🔑 이 폰 마스터 해제", Modifier.weight(1f), filled = false, small = true, color = DsRed) { askForget = true }
        }
    }

    if (showScan) {
        PmScanDialog(
            onAdd = { addItem(it) },
            onClose = { showScan = false }
        )
    }
    if (showAdd) {
        PmItemDialog(
            soundHelper = soundHelper,
            initial = null,
            onSave = { addItem(it); showAdd = false },
            onDismiss = { showAdd = false }
        )
    }
    editing?.let { cur ->
        PmItemDialog(
            soundHelper = soundHelper,
            initial = cur,
            onSave = { p ->
                list.remove(cur)
                addItem(p)
                editing = null
            },
            onDismiss = { editing = null }
        )
    }
    if (askPurge) {
        DsDialogFrame(onDismiss = { askPurge = false }) {
            Text("기간이 지난 상품 ${expiredCount()}건을 목록에서 지울까요?", fontSize = 15.sp, fontWeight = FontWeight.Black, color = DsTextDark)
            Text("지운 뒤 '올리기'를 눌러야 점주 앱에 반영됩니다.", fontSize = 12.sp, color = DsTextSub)
            DsButton("전체삭제", Modifier.fillMaxWidth(), color = DsRed) {
                val today = LocalDate.now()
                list.removeAll { p -> try { LocalDate.parse(p.end).isBefore(today) } catch (_: Exception) { false } }
                dirty = true
                pmStageKeepOnly(context, list.map { it.id })
                askPurge = false
                msg = "지웠습니다. '올리기'를 눌러 반영하세요."
                isErr = false
            }
            DsButton("취소", Modifier.fillMaxWidth(), filled = false) { askPurge = false }
        }
    }
    if (askForget) {
        DsDialogFrame(onDismiss = { askForget = false }) {
            Text("이 폰의 마스터 권한을 해제할까요?", fontSize = 15.sp, fontWeight = FontWeight.Black, color = DsTextDark)
            Text("저장된 열쇠가 지워지고, 다시 올리려면 열쇠를 새로 입력해야 합니다.", fontSize = 12.sp, color = DsTextSub)
            DsButton("해제", Modifier.fillMaxWidth(), color = DsRed) {
                askForget = false
                onForget()
            }
            DsButton("취소", Modifier.fillMaxWidth(), filled = false) { askForget = false }
        }
    }
    if (askClose) {
        DsDialogFrame(onDismiss = { askClose = false }) {
            Text("올리지 않은 변경이 있습니다.", fontSize = 15.sp, fontWeight = FontWeight.Black, color = DsTextDark)
            Text("닫으면 담아 둔 내용이 사라집니다.", fontSize = 12.sp, color = DsTextSub)
            DsButton("올리기", Modifier.fillMaxWidth()) {
                askClose = false
                upload()
            }
            DsButton("저장 없이 닫기", Modifier.fillMaxWidth(), filled = false, color = DsRed) {
                askClose = false
                onClose()
            }
            DsButton("취소", Modifier.fillMaxWidth(), filled = false) { askClose = false }
        }
    }
}

// 제품 한 줄 직접 입력/수정
@Composable
private fun PmItemDialog(soundHelper: SoundAndTtsHelper, initial: PromoItem?, onSave: (PromoItem) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var showInquiry by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var barcode by remember { mutableStateOf(initial?.barcode ?: "") }
    var type by remember { mutableStateOf(initial?.type ?: "1+1") }
    var end by remember { mutableStateOf(initial?.end ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var err by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            border = BorderStroke(2.dp, DsGreen),
            modifier = Modifier.fillMaxWidth(0.94f)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(if (initial == null) "행사 제품 추가" else "행사 제품 수정", fontSize = 16.sp, fontWeight = FontWeight.Black, color = DsTextDark)
                DsButton("📺 상품조회로 수정", Modifier.fillMaxWidth(), filled = false) { showInquiry = true }
                Text("상품조회 화면을 비추면 제품명·바코드가 바뀝니다. (종료일·행사 종류는 그대로)", fontSize = 11.sp, color = DsTextSub)
                Text("제품명", fontSize = 11.sp, color = DsTextSub)
                DnField(name, { name = it }, Modifier.fillMaxWidth().height(40.dp), placeholder = "예) 삼양)탱글갈릭오일파스타")
                Text("바코드 (숫자)", fontSize = 11.sp, color = DsTextSub)
                DnField(barcode, { barcode = it.filter { c -> c.isDigit() } }, Modifier.fillMaxWidth().height(40.dp), numeric = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("행사 종류", fontSize = 11.sp, color = DsTextSub)
                        DnField(type, { type = it }, Modifier.fillMaxWidth().height(40.dp), placeholder = "1+1")
                    }
                    Column(modifier = Modifier.weight(1.4f)) {
                        Text("종료일 (YYYY-MM-DD)", fontSize = 11.sp, color = DsTextSub)
                        DnField(end, { end = it.trim() }, Modifier.fillMaxWidth().height(40.dp), placeholder = "2027-01-15")
                    }
                }
                Text("메모 (선택)", fontSize = 11.sp, color = DsTextSub)
                DnField(note, { note = it }, Modifier.fillMaxWidth().height(40.dp))
                if (err.isNotEmpty()) Text(err, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = DsRed)
                DsButton("저장", Modifier.fillMaxWidth()) {
                    val d = try { LocalDate.parse(end) } catch (_: Exception) { null }
                    when {
                        name.isBlank() -> err = "제품명을 입력해 주세요."
                        d == null -> err = "종료일을 2027-01-15 형식으로 입력해 주세요."
                        else -> onSave(
                            PromoItem(
                                id = initial?.id ?: (barcode + "_" + d.toString()),
                                name = name.trim(),
                                barcode = barcode,
                                end = d.toString(),
                                type = type.trim(),
                                note = note.trim()
                            )
                        )
                    }
                }
                DsButton("취소", Modifier.fillMaxWidth(), filled = false) { onDismiss() }
            }
        }
    }
    if (showInquiry) {
        PcQuickScanDialog(
            mode = 1,
            expectedCode = "",
            soundHelper = soundHelper,
            onResult = { code, nm, vol ->
                val full = (nm + vol).trim()
                if (code.isNotEmpty()) barcode = code
                if (full.isNotEmpty()) name = full
                showInquiry = false
                dsToast(context, if (full.isNotEmpty()) "제품명이 수정되었습니다: $full" else "바코드만 입력되었습니다. 제품명을 확인해 주세요.")
            },
            onDismiss = { showInquiry = false }
        )
    }
}

// ---------------------------------------------------------------------
//  행사태그 스캔 (촬영 -> 글자 읽기 -> 확인 -> 목록에 담기, 연속 촬영)
// ---------------------------------------------------------------------
private fun pmScore(t: PromoTag): Int =
    (if (t.type != null) 1 else 0) + (if (t.end != null) 1 else 0) + (if (t.barcodeOk) 2 else 0) + (if (t.name != null) 1 else 0)

@Composable
private fun PmScanDialog(onAdd: (PromoItem) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val controller = remember { DnCamController() }
    var hasCam by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> hasCam = ok }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("행사태그 전체가 화면에 보이게 맞추고 촬영하세요.") }
    var live by remember { mutableStateOf("") }
    var tag by remember { mutableStateOf<PromoTag?>(null) }
    var rName by remember { mutableStateOf("") }
    var rBarcode by remember { mutableStateOf("") }
    var added by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        if (!hasCam) launcher.launch(Manifest.permission.CAMERA)
    }

    fun showResult(t: PromoTag) {
        tag = t
        rBarcode = t.barcode ?: ""
        val looked = if (t.barcodeOk && t.barcode != null) pcLookupName(context, t.barcode) else ""
        rName = if (looked.isNotBlank()) looked else (t.name ?: "")
        busy = false
        status = ""
    }

    fun shoot() {
        if (busy) return
        busy = true
        status = "촬영 중..."
        val file = dnFile(context, "promo_tag_tmp.jpg")
        dnTakePhoto(context, controller, file) { ok ->
            if (!ok) {
                busy = false
                status = "촬영에 실패했습니다. 다시 눌러 주세요."
                return@dnTakePhoto
            }
            status = "행사태그를 읽는 중..."
            val bmp = dnLoadBitmap(file, 2200)
            try { file.delete() } catch (_: Exception) {}
            if (bmp == null) {
                busy = false
                status = "사진을 읽지 못했습니다. 다시 촬영해 주세요."
                return@dnTakePhoto
            }
            val rec = TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
            fun closeRec() { try { rec.close() } catch (_: Exception) {} }
            fun readOnce(b: Bitmap, done: (PromoTag?) -> Unit) {
                rec.process(InputImage.fromBitmap(b, 0))
                    .addOnSuccessListener { vt -> done(parsePromoTag(vt.text)) }
                    .addOnFailureListener { done(null) }
            }
            // 1차: 원본, 모자라면 2차: 줄여서 한 번 더 읽고 더 많이 읽힌 쪽을 쓴다
            readOnce(bmp) { t1 ->
                if (t1 != null && pmScore(t1) >= 5) {
                    closeRec()
                    showResult(t1)
                } else {
                    val small = try {
                        Bitmap.createScaledBitmap(bmp, maxOf(1, bmp.width * 60 / 100), maxOf(1, bmp.height * 60 / 100), true)
                    } catch (_: Exception) {
                        null
                    }
                    if (small == null) {
                        closeRec()
                        showResult(t1 ?: PromoTag())
                    } else {
                        readOnce(small) { t2 ->
                            closeRec()
                            val best = listOfNotNull(t1, t2).maxByOrNull { pmScore(it) } ?: PromoTag()
                            showResult(best)
                        }
                    }
                }
            }
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(2.dp, DsGreen),
            modifier = Modifier.fillMaxWidth(0.95f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("📷 행사태그 스캔" + (if (added > 0) "  (담은 제품 ${added}건)" else ""), fontSize = 16.sp, fontWeight = FontWeight.Black, color = DsTextDark)
                val t = tag
                if (t == null) {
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
                                analyzeText = !busy,
                                analyzeBarcode = false,
                                onText = { vt ->
                                    val p = parsePromoTag(vt.text)
                                    live = if (p.type != null || p.end != null) {
                                        "인식 중: " + (p.type ?: "?") + " · " +
                                            (p.end?.let { "${it.monthValue}/${it.dayOfMonth}까지" } ?: "기간 ?") +
                                            (p.name?.let { " · $it" } ?: "")
                                    } else ""
                                },
                                onBarcode = { },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text("카메라 권한이 필요합니다.", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        if (live.isNotEmpty() && !busy) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(8.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xCC000000))
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(live, color = Color(0xFF4ADE80), fontSize = 12.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                    Text(status, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = DsGreenDark)
                    DsButton(if (busy) "처리 중..." else "📸 촬영", Modifier.fillMaxWidth()) { shoot() }
                    DsButton(if (added > 0) "완료" else "닫기", Modifier.fillMaxWidth(), filled = false) { onClose() }
                } else {
                    val half = t.halfMonth
                    val noEnd = t.end == null
                    val bcBad = rBarcode.length != 13 || !ean13Ok(rBarcode)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (noEnd || !half) DsSoftRed else DsSoftGreen,
                        border = BorderStroke(1.dp, DsBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("읽은 결과 (틀린 곳은 고쳐 주세요)", fontSize = 12.sp, fontWeight = FontWeight.Black, color = DsGreenDark)
                            Text(
                                "행사: " + (t.type ?: "읽지 못함") +
                                    "   기간: " + (if (t.start != null && t.end != null)
                                    "${t.start.monthValue}/${t.start.dayOfMonth} ~ ${t.end.monthValue}/${t.end.dayOfMonth}" else "읽지 못함"),
                                fontSize = 13.sp, fontWeight = FontWeight.Bold, color = DsTextDark
                            )
                            if (t.qty != null || t.price != null) {
                                Text(
                                    (if (t.qty != null) "${t.qty}개 " else "") + (if (t.price != null) "${t.price}원" else ""),
                                    fontSize = 12.sp, color = DsTextSub
                                )
                            }
                        }
                    }
                    Text("제품명", fontSize = 11.sp, color = DsTextSub)
                    DnField(rName, { rName = it }, Modifier.fillMaxWidth().height(40.dp), placeholder = "제품명")
                    Text("바코드", fontSize = 11.sp, color = DsTextSub)
                    DnField(rBarcode, { rBarcode = it.filter { c -> c.isDigit() } }, Modifier.fillMaxWidth().height(40.dp), numeric = true)
                    if (noEnd) {
                        Text("행사 기간을 읽지 못했습니다. 다시 촬영하거나 [직접 추가]로 입력해 주세요.", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = DsRed)
                    } else if (!half) {
                        Text("1일~15일 행사태그가 아닙니다. (등록 대상 아님)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = DsRed)
                    }
                    if (bcBad) {
                        Text(
                            "바코드 숫자를 확인해 주세요." + (if (t.barcodeFixed != null && rBarcode == t.barcode) " (끝자리가 ${t.barcodeFixed.last()} 일 수 있습니다)" else ""),
                            fontSize = 12.sp, fontWeight = FontWeight.Bold, color = DsRed
                        )
                    }
                    if (rName.isBlank()) {
                        Text("제품명을 입력해 주세요.", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = DsRed)
                    }
                    if (!noEnd) {
                        DsButton(if (half) "✅ 목록에 담기" else "그래도 담기", Modifier.fillMaxWidth(), color = if (half) DsGreen else DsRed) {
                            if (rName.isBlank()) return@DsButton
                            val endIso = t.end.toString()
                            onAdd(
                                PromoItem(
                                    id = rBarcode + "_" + endIso,
                                    name = rName.trim(),
                                    barcode = rBarcode,
                                    end = endIso,
                                    type = t.type ?: "",
                                    note = ""
                                )
                            )
                            added += 1
                            dsToast(context, "담았습니다. 다음 태그를 촬영하세요.")
                            tag = null
                            live = ""
                            status = "담았습니다. 다음 행사태그를 촬영하세요."
                        }
                    }
                    DsButton("🔄 다시 촬영", Modifier.fillMaxWidth(), filled = false) {
                        tag = null
                        live = ""
                        status = "행사태그 전체가 화면에 보이게 맞추고 촬영하세요."
                    }
                    DsButton(if (added > 0) "완료" else "닫기", Modifier.fillMaxWidth(), filled = false) { onClose() }
                }
            }
        }
    }
}
