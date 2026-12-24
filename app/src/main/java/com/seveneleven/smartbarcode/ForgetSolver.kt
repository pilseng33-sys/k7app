package com.seveneleven.smartbarcode

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

// =====================================================================
//  건망증해결사 (테스트판)
//  상품/태그를 촬영 → "수량을 말하세요" → 말한 수량이 사진 옆에 자동 입력
//  → "다음 제품을 촬영하세요" 를 반복. 창고를 여러 번 왔다 갔다 하지 않도록 만드는 메모장.
// =====================================================================

internal data class FgItem(val id: Long, val photo: String, val qty: Int)

private fun fgPrefs(ctx: Context) = ctx.getSharedPreferences("forget_memo", Context.MODE_PRIVATE)

private fun fgDir(ctx: Context): File {
    val d = File(ctx.filesDir, "forget")
    if (!d.exists()) d.mkdirs()
    return d
}

private fun fgFile(ctx: Context, name: String): File = File(fgDir(ctx), name)

private fun fgLoad(ctx: Context): List<FgItem> {
    val out = ArrayList<FgItem>()
    try {
        val arr = JSONArray(fgPrefs(ctx).getString("items", "[]") ?: "[]")
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(FgItem(o.optLong("id"), o.optString("photo"), o.optInt("qty", 1)))
        }
    } catch (_: Exception) {
    }
    return out
}

private fun fgSave(ctx: Context, list: List<FgItem>) {
    val arr = JSONArray()
    for (p in list) {
        val o = JSONObject()
        o.put("id", p.id)
        o.put("photo", p.photo)
        o.put("qty", p.qty)
        arr.put(o)
    }
    fgPrefs(ctx).edit().putString("items", arr.toString()).apply()
}


// ---------------------------------------------------------------------
//  빠른 촬영: 파일이 저장되는 즉시 다음 단계로 넘어가고, 사진 줄이기는 뒤에서 처리
// ---------------------------------------------------------------------
private fun fgTakePhoto(context: Context, controller: DnCamController, file: File, onSaved: (Boolean) -> Unit) {
    val cap = controller.capture
    if (cap == null) {
        onSaved(false)
        return
    }
    val opts = ImageCapture.OutputFileOptions.Builder(file).build()
    cap.takePicture(
        opts,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                onSaved(true)
                Thread { fgShrink(file) }.start()
            }

            override fun onError(exception: ImageCaptureException) {
                onSaved(false)
            }
        }
    )
}

private fun fgShrink(file: File) {
    try {
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, b)
        var ss = 1
        while (maxOf(b.outWidth, b.outHeight) / ss > 1600) ss *= 2
        var bmp = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = ss }) ?: return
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
        val tmp = File(file.path + ".tmp")
        FileOutputStream(tmp).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        tmp.renameTo(file)
    } catch (_: Exception) {
    }
}

// ---------------------------------------------------------------------
//  말로 한 수량 -> 숫자  ("3", "세 개", "열두 개", "이십삼", "스무 개" ...)
// ---------------------------------------------------------------------
internal fun fgParseQty(raw: String): Int? {
    val t = raw.replace(" ", "")
    if (t.isEmpty()) return null
    // 1) 아라비아 숫자
    Regex("\\d+").find(t)?.let { m ->
        val n = m.value.toIntOrNull()
        return if (n != null && n in 1..9999) n else null
    }
    // 2) 고유어 (하나, 두, 열두, 스무 ...)
    val nat = Regex("(열|스물|스무|서른|마흔|쉰|예순|일흔|여든|아흔)?(하나|한|둘|두|셋|세|석|넷|네|넉|다섯|여섯|일곱|여덟|아홉)?")
    var pos = 0
    while (pos < t.length) {
        val m = nat.find(t, pos)
        if (m == null) break
        if (m.value.isNotEmpty()) {
            val tens = when (m.groupValues[1]) {
                "열" -> 10
                "스물", "스무" -> 20
                "서른" -> 30
                "마흔" -> 40
                "쉰" -> 50
                "예순" -> 60
                "일흔" -> 70
                "여든" -> 80
                "아흔" -> 90
                else -> 0
            }
            val ones = when (m.groupValues[2]) {
                "하나", "한" -> 1
                "둘", "두" -> 2
                "셋", "세", "석" -> 3
                "넷", "네", "넉" -> 4
                "다섯" -> 5
                "여섯" -> 6
                "일곱" -> 7
                "여덟" -> 8
                "아홉" -> 9
                else -> 0
            }
            val n = tens + ones
            if (n > 0) return n
        }
        pos = if (m.value.isEmpty()) m.range.first + 1 else m.range.last + 1
    }
    // 3) 한자어 (일, 이, 삼 ... 십, 백)
    val digit = "일이삼사오육칠팔구"
    val sino = Regex("(?:([$digit])?백)?(?:([$digit])?십)?([$digit])?")
    pos = 0
    while (pos < t.length) {
        val m = sino.find(t, pos)
        if (m == null) break
        if (m.value.isNotEmpty()) {
            fun d(s: String): Int = if (s.isEmpty()) 0 else digit.indexOf(s[0]) + 1
            val hasHundred = m.value.contains("백")
            val hasTen = m.value.contains("십")
            val h = if (hasHundred) (if (m.groupValues[1].isEmpty()) 1 else d(m.groupValues[1])) else 0
            val te = if (hasTen) (if (m.groupValues[2].isEmpty()) 1 else d(m.groupValues[2])) else 0
            val o = d(m.groupValues[3])
            val n = h * 100 + te * 10 + o
            if (n > 0) return n
        }
        pos = if (m.value.isEmpty()) m.range.first + 1 else m.range.last + 1
    }
    return null
}

// 안내 멘트("수량을 말하세요")가 마이크에 같이 들어와도 숫자로 오해하지 않도록 걸러낸다
private fun fgIsEcho(s: String): Boolean {
    val t = s.replace(" ", "")
    return t.contains("수량") || t.contains("말하세요") || t.contains("하세요") || t.contains("촬영")
}

private fun fgStripPrompt(s: String): String =
    s.replace(" ", "")
        .replace("수량을", "").replace("수량", "")
        .replace("말하세요", "").replace("촬영하세요", "").replace("하세요", "")

// ---------------------------------------------------------------------
//  화면
// ---------------------------------------------------------------------
@Composable
internal fun ForgetSolverTabContent(onClose: () -> Unit) {
    val context = LocalContext.current
    val controller = remember { DnCamController() }
    val main = remember { Handler(Looper.getMainLooper()) }
    val recHolder = remember { arrayOfNulls<SpeechRecognizer>(1) }
    val list = remember { mutableStateListOf<FgItem>().also { it.addAll(fgLoad(context)) } }
    val listState = rememberLazyListState()

    // 0 = 촬영 대기, 1 = 사진 저장/안내 중, 2 = 수량 듣는 중, 3 = 수량 직접 입력
    var stage by remember { mutableIntStateOf(0) }
    var pendingId by remember { mutableStateOf(0L) }
    var status by remember { mutableStateOf("상품이나 태그를 촬영하세요.") }
    var manualText by remember { mutableStateOf("") }
    var askClear by remember { mutableStateOf(false) }

    var hasCam by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var hasMic by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        hasCam = r[Manifest.permission.CAMERA] ?: hasCam
        hasMic = r[Manifest.permission.RECORD_AUDIO] ?: hasMic
    }

    fun destroyRecognizer() {
        try {
            recHolder[0]?.cancel()
        } catch (_: Exception) {
        }
        try {
            recHolder[0]?.destroy()
        } catch (_: Exception) {
        }
        recHolder[0] = null
    }

    DisposableEffect(Unit) {
        onDispose {
            destroyRecognizer()
        }
    }

    LaunchedEffect(Unit) {
        val need = ArrayList<String>()
        if (!hasCam) need.add(Manifest.permission.CAMERA)
        if (!hasMic) need.add(Manifest.permission.RECORD_AUDIO)
        if (need.isNotEmpty()) permLauncher.launch(need.toTypedArray())
    }

    LaunchedEffect(list.size) {
        if (list.isNotEmpty()) listState.animateScrollToItem(list.size - 1)
    }

    // 수량이 정해졌을 때: 목록에 추가하고 다음 촬영으로
    fun commit(q: Int) {
        destroyRecognizer()
        val id = pendingId
        list.add(FgItem(id, "$id.jpg", q))
        fgSave(context, list)
        pendingId = 0L
        manualText = ""
        stage = 0
        status = "${list.size}번 ${q}개 저장했습니다. 다음 제품을 촬영하세요."
    }

    // 말로 수량 듣기 (못 알아들으면 두 번 더 묻고, 그래도 안 되면 직접 입력)
    fun listen(tries: Int, echo: Int = 0) {
        destroyRecognizer()
        if (!hasMic || !SpeechRecognizer.isRecognitionAvailable(context)) {
            stage = 3
            status = "음성인식을 쓸 수 없어 직접 입력합니다."
            return
        }
        stage = 2
        status = "🎙 수량을 말하세요."
        val rec = try {
            SpeechRecognizer.createSpeechRecognizer(context)
        } catch (_: Exception) {
            null
        }
        if (rec == null) {
            stage = 3
            status = "음성인식을 시작하지 못했습니다. 직접 입력하세요."
            return
        }
        recHolder[0] = rec
        fun fail() {
            destroyRecognizer()
            if (tries < 2) {
                status = "못 알아들었습니다. 다시 말씀하세요."
                main.postDelayed({ listen(tries + 1) }, 150L)
            } else {
                stage = 3
                status = "못 알아들었습니다. 수량을 직접 입력하세요."
                }
        }
        rec.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onError(error: Int) {
                if (stage != 2) return
                if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    destroyRecognizer()
                    stage = 3
                    status = "마이크 권한이 없습니다. 수량을 직접 입력하세요."
                    return
                }
                fail()
            }

            override fun onResults(results: Bundle?) {
                if (stage != 2) return
                val cands = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val q = cands.firstNotNullOfOrNull { fgParseQty(fgStripPrompt(it)) }
                if (q != null) {
                    commit(q)
                } else if (echo < 3 && cands.any { fgIsEcho(it) }) {
                    // 안내 멘트만 들린 경우: 말하지 않고 조용히 다시 듣기
                    destroyRecognizer()
                    main.postDelayed({ if (stage == 2) listen(tries, echo + 1) }, 60L)
                } else {
                    fail()
                }
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        try {
            rec.startListening(intent)
        } catch (_: Exception) {
            fail()
        }
    }

    // 촬영
    fun shoot() {
        if (stage != 0 || !hasCam) return
        stage = 1
        status = "사진을 저장하는 중..."
        val id = System.currentTimeMillis()
        pendingId = id
        fgTakePhoto(context, controller, fgFile(context, "$id.jpg")) { ok ->
            if (!ok) {
                stage = 0
                pendingId = 0L
                status = "촬영에 실패했습니다. 다시 촬영하세요."
                dsToast(context, "촬영에 실패했습니다.")
            } else {
                status = "수량을 말하세요."
                listen(0)
            }
        }
    }

    // 다시찍기: 진행 중이면 이번 사진 취소, 대기 중이면 방금 저장한 항목 삭제
    fun redo() {
        destroyRecognizer()
        if (stage != 0) {
            try {
                fgFile(context, "$pendingId.jpg").delete()
            } catch (_: Exception) {
            }
            pendingId = 0L
            manualText = ""
            stage = 0
            status = "다시 촬영하세요."
        } else if (list.isNotEmpty()) {
            val last = list.removeAt(list.size - 1)
            try {
                fgFile(context, last.photo).delete()
            } catch (_: Exception) {
            }
            fgSave(context, list)
            status = "방금 항목을 지웠습니다. 다시 촬영하세요."
        } else {
            dsToast(context, "지울 항목이 없습니다.")
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // 안내 문구
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (stage == 2) DsSoftRed else DsSoftGreen,
            border = BorderStroke(1.dp, if (stage == 2) DsRed else DsBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                status,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                fontSize = 19.sp,
                fontWeight = FontWeight.Black,
                color = if (stage == 2) DsRed else DsGreenDark
            )
        }

        // 카메라
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.8f)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF101010)),
            contentAlignment = Alignment.Center
        ) {
            if (hasCam) {
                DnCamera(
                    controller = controller,
                    analyzeText = false,
                    analyzeBarcode = false,
                    onText = {},
                    onBarcode = {},
                    modifier = Modifier.fillMaxSize(),
                    fastCapture = true
                )
            } else {
                Text(
                    "카메라 권한이 필요합니다.\n폰 설정에서 카메라를 허용해 주세요.",
                    color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center
                )
            }
        }

        // 수량 직접 입력 (음성이 안 될 때만)
        if (stage == 3) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                DnField(
                    value = manualText,
                    onValueChange = { manualText = it.filter { c -> c.isDigit() }.take(4) },
                    modifier = Modifier.weight(1f).height(42.dp),
                    numeric = true,
                    placeholder = "수량(숫자)"
                )
                DsButton("확인", Modifier.width(90.dp)) {
                    val q = manualText.toIntOrNull()
                    if (q != null && q > 0) commit(q) else dsToast(context, "수량을 숫자로 입력하세요.")
                }
            }
        }

        // 메모 목록: 순번 | 상품사진 | 수량
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "📝 메모 ${list.size}건",
                modifier = Modifier.weight(1f),
                fontSize = 13.sp, fontWeight = FontWeight.Black, color = DsGreenDark
            )
            if (list.isNotEmpty()) {
                Text(
                    "목록 비우기",
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { askClear = true }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    fontSize = 12.sp, fontWeight = FontWeight.Bold, color = DsRed
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color.White,
            border = BorderStroke(1.dp, DsBorder),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            if (list.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "아직 메모가 없습니다.\n촬영하고 수량을 말하면 여기에 쌓입니다.",
                        fontSize = 12.sp, color = DsTextSub, textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(list.size, key = { list[it].id }) { idx ->
                        val p = list[idx]
                        val bmp = remember(p.id) { dnLoadBitmap(fgFile(context, p.photo), 220) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${idx + 1}",
                                modifier = Modifier.width(24.dp),
                                fontSize = 14.sp, fontWeight = FontWeight.Black, color = DsGreenDark
                            )
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Color(0xFFEFF3F0)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "상품 사진",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text("|", fontSize = 16.sp, color = DsBorder)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "수량 ${p.qty}개",
                                modifier = Modifier.weight(1f),
                                fontSize = 16.sp, fontWeight = FontWeight.Black, color = DsTextDark
                            )
                            Text(
                                "🗑",
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        val target = list.firstOrNull { x -> x.id == p.id }
                                        if (target != null) {
                                            try {
                                                fgFile(context, target.photo).delete()
                                            } catch (_: Exception) {
                                            }
                                            list.remove(target)
                                            fgSave(context, list)
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                fontSize = 20.sp
                            )
                        }
                    }
                }
            }
        }
        // 버튼: 왼손 엄지로 누르기 좋게 왼쪽 아래에 큰 정사각형 촬영 버튼
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (stage == 0) DsGreen else Color(0xFF9AA8A0))
                    .clickable { shoot() },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (stage == 0) "📸" else "⏳", fontSize = 36.sp)
                    Text(
                        if (stage == 0) "촬영" else "처리 중",
                        fontSize = 16.sp, fontWeight = FontWeight.Black, color = Color.White
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DsButton("다시찍기", Modifier.fillMaxWidth(), filled = false, color = DsRed) { redo() }
                DsButton("닫기", Modifier.fillMaxWidth(), filled = false) {
                    destroyRecognizer()
                    onClose()
                }
            }
        }
    }

    if (askClear) {
        DsDialogFrame(onDismiss = { askClear = false }) {
            Text("메모 ${list.size}건을 모두 지울까요?", fontSize = 15.sp, fontWeight = FontWeight.Black, color = DsTextDark)
            DsButton("모두 지우기", Modifier.fillMaxWidth(), color = DsRed) {
                for (p in list) {
                    try {
                        fgFile(context, p.photo).delete()
                    } catch (_: Exception) {
                    }
                }
                list.clear()
                fgSave(context, list)
                askClear = false
                status = "상품이나 태그를 촬영하세요."
            }
            DsButton("취소", Modifier.fillMaxWidth(), filled = false) { askClear = false }
        }
    }
}
