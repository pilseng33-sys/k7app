package com.seveneleven.smartbarcode

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

// ---------------------------------------------------------------------
//  앱 업데이트 알림 (새 버전이 있으면 안내 → 다운로드 → 설치 화면)
//  version.json 은 설명 페이지(index.html)와 같은 Netlify 주소에 올려 둡니다.
// ---------------------------------------------------------------------
private const val UPDATE_INFO_URL = "https://store-helper.netlify.app/version.json"

private data class UpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val notes: List<String>,
    val minVersionCode: Long
)

private fun currentVersionCode(context: Context): Long = try {
    context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
} catch (_: Exception) {
    0L
}

// 인터넷에서 version.json 을 읽는다 (실패하면 null: 조용히 넘어감)
private fun fetchUpdateInfo(): UpdateInfo? {
    var conn: HttpURLConnection? = null
    return try {
        conn = URL(UPDATE_INFO_URL + "?t=" + System.currentTimeMillis()).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.useCaches = false
        conn.setRequestProperty("Cache-Control", "no-cache")
        if (conn.responseCode != 200) return null
        val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val o = JSONObject(text)
        val notes = ArrayList<String>()
        val arr = o.optJSONArray("notes")
        if (arr != null) for (i in 0 until arr.length()) notes.add(arr.optString(i))
        val url = o.optString("apkUrl")
        // 보안: https 주소만 허용
        if (!url.startsWith("https://")) return null
        UpdateInfo(
            o.optLong("versionCode", 0L),
            o.optString("versionName"),
            url,
            o.optString("sha256").trim().lowercase(),
            notes,
            o.optLong("minVersionCode", 0L)
        )
    } catch (_: Exception) {
        null
    } finally {
        try { conn?.disconnect() } catch (_: Exception) {}
    }
}

// APK 를 내려받는다. onProgress: 0.0 ~ 1.0 (크기를 모르면 -1)
private fun downloadApk(context: Context, info: UpdateInfo, onProgress: (Float) -> Unit): File? {
    var conn: HttpURLConnection? = null
    return try {
        val dir = File(context.cacheDir, "shared")
        dir.mkdirs()
        val out = File(dir, "update.apk")
        if (out.exists()) out.delete()
        conn = URL(info.apkUrl).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.instanceFollowRedirects = true
        if (conn.responseCode != 200) return null
        val total = conn.contentLengthLong
        val md = MessageDigest.getInstance("SHA-256")
        var done = 0L
        conn.inputStream.use { input ->
            out.outputStream().use { os ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    os.write(buf, 0, n)
                    md.update(buf, 0, n)
                    done += n
                    onProgress(if (total > 0) done.toFloat() / total else -1f)
                }
            }
        }
        if (info.sha256.isNotEmpty()) {
            val hex = md.digest().joinToString("") { "%02x".format(it) }
            if (hex != info.sha256) {
                out.delete()
                return null
            }
        }
        out
    } catch (_: Exception) {
        null
    } finally {
        try { conn?.disconnect() } catch (_: Exception) {}
    }
}

// 시스템 설치 화면을 연다. 아직 "출처를 알 수 없는 앱 설치"가 허용되지 않았으면 설정 화면으로 안내
private fun launchInstall(context: Context, apk: File): Boolean {
    return try {
        if (!context.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(context, "이 앱의 '출처를 알 수 없는 앱 설치'를 허용한 뒤 다시 [업데이트]를 눌러 주세요.", Toast.LENGTH_LONG).show()
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return false
        }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", apk)
        val i = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
        true
    } catch (_: Exception) {
        Toast.makeText(context, "설치 화면을 열지 못했습니다.", Toast.LENGTH_LONG).show()
        false
    }
}

@Composable
fun AppUpdateGate() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<UpdateInfo?>(null) }
    var dismissed by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var failed by remember { mutableStateOf(false) }

    // 앱을 켤 때 한 번 확인 (인터넷이 안 되면 아무 일도 없음)
    LaunchedEffect(Unit) {
        val got = withContext(Dispatchers.IO) { fetchUpdateInfo() }
        if (got != null && got.versionCode > currentVersionCode(context)) info = got
    }

    val u = info ?: return
    if (dismissed) return
    val forced = currentVersionCode(context) < u.minVersionCode

    AlertDialog(
        onDismissRequest = { if (!forced && !downloading) dismissed = true },
        title = { Text("새 버전 ${u.versionName} 이 있습니다") },
        text = {
            Column(modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                if (u.notes.isNotEmpty()) {
                    u.notes.forEach { Text("• $it") }
                    Spacer(Modifier.height(8.dp))
                }
                if (forced) Text("이 버전부터는 업데이트해야 사용할 수 있습니다.")
                if (failed) Text("내려받지 못했습니다. 인터넷 연결을 확인하고 다시 눌러 주세요.")
                if (downloading) {
                    Spacer(Modifier.height(8.dp))
                    if (progress >= 0f) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(if (progress >= 0f) "내려받는 중… ${(progress * 100).toInt()}%" else "내려받는 중…")
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !downloading,
                onClick = {
                    failed = false
                    downloading = true
                    progress = 0f
                    scope.launch {
                        val f = withContext(Dispatchers.IO) {
                            downloadApk(context, u) { p -> progress = p }
                        }
                        downloading = false
                        if (f == null) failed = true else launchInstall(context, f)
                    }
                }
            ) { Text("업데이트") }
        },
        dismissButton = {
            if (!forced) TextButton(enabled = !downloading, onClick = { dismissed = true }) { Text("나중에") }
        }
    )
}
