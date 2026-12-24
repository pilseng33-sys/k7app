package com.seveneleven.smartbarcode

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.coroutines.resume

// ---------------------------------------------------------------------
// 홈 화면 날씨: 폰 위치(대략) -> 지역 이름 -> Open-Meteo 날씨 (키 필요 없음)
// ---------------------------------------------------------------------
internal data class WxData(
    val temp: Double,
    val code: Int,
    val isDay: Boolean,
    val place: String,
    val atMillis: Long
)

internal object WxHelper {
    private const val PREF = "weather_cache"

    fun hasPermission(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun alreadyAsked(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean("asked", false)

    fun markAsked(ctx: Context) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putBoolean("asked", true).apply()
    }

    fun loadCache(ctx: Context): WxData? {
        val p = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        if (!p.contains("temp")) return null
        return WxData(
            temp = p.getFloat("temp", 0f).toDouble(),
            code = p.getInt("code", 0),
            isDay = p.getBoolean("isDay", true),
            place = p.getString("place", "") ?: "",
            atMillis = p.getLong("at", 0L)
        )
    }

    fun saveCache(ctx: Context, d: WxData) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putFloat("temp", d.temp.toFloat())
            .putInt("code", d.code)
            .putBoolean("isDay", d.isDay)
            .putString("place", d.place)
            .putLong("at", d.atMillis)
            .apply()
    }

    // 날씨 코드(WMO) -> 말로 읽을 글자
    fun describe(code: Int): String = when (code) {
        0 -> "맑음"
        1 -> "대체로 맑음"
        2 -> "구름 조금"
        3 -> "흐림"
        45, 48 -> "안개"
        51, 53, 55, 56, 57 -> "이슬비"
        61, 63, 65, 66, 67 -> "비"
        71, 73, 75, 77 -> "눈"
        80, 81, 82 -> "소나기"
        85, 86 -> "눈"
        95, 96, 99 -> "천둥번개"
        else -> "흐림"
    }

    // 음성 안내 문장
    fun speech(d: WxData): String {
        val t = Math.round(d.temp).toInt()
        val tt = if (t < 0) "영하 ${-t}도" else "${t}도"
        val where = if (d.place.isBlank() || d.place == "내 위치") "" else "${d.place}의 "
        return "현재 ${where}날씨는 ${describe(d.code)}, 기온은 $tt 입니다."
    }

    // 날씨 코드(WMO) -> 그림 글자
    fun emoji(code: Int, isDay: Boolean): String = when (code) {
        0 -> if (isDay) "☀️" else "🌙"
        1 -> if (isDay) "🌤️" else "🌙"
        2 -> if (isDay) "⛅" else "☁️"
        3 -> "☁️"
        45, 48 -> "🌫️"
        51, 53, 55, 56, 57 -> "🌦️"
        61, 63, 65, 66, 67, 80, 81, 82 -> "🌧️"
        71, 73, 75, 77, 85, 86 -> "❄️"
        95, 96, 99 -> "⛈️"
        else -> "🌤️"
    }

    @SuppressLint("MissingPermission")
    private suspend fun currentLocation(ctx: Context): Location? {
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        var best: Location? = null
        for (p in listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)) {
            try {
                val l = lm.getLastKnownLocation(p)
                if (l != null && (best == null || l.time > best.time)) best = l
            } catch (_: Exception) {
            }
        }
        val b = best
        // 30분 안에 받은 위치면 그대로 쓴다
        if (b != null && System.currentTimeMillis() - b.time < 30 * 60 * 1000L) return b

        val fresh = withTimeoutOrNull(8000L) {
            suspendCancellableCoroutine<Location?> { cont ->
                try {
                    val provider = when {
                        lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                        lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                        else -> null
                    }
                    if (provider == null) {
                        cont.resume(null)
                    } else {
                        val listener = object : LocationListener {
                            override fun onLocationChanged(location: Location) {
                                if (cont.isActive) cont.resume(location)
                            }
                        }
                        cont.invokeOnCancellation {
                            try {
                                lm.removeUpdates(listener)
                            } catch (_: Exception) {
                            }
                        }
                        @Suppress("DEPRECATION")
                        lm.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                    }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
        return fresh ?: b
    }

    private fun placeName(ctx: Context, loc: Location): String {
        return try {
            @Suppress("DEPRECATION")
            val a = Geocoder(ctx, Locale.KOREA).getFromLocation(loc.latitude, loc.longitude, 1)?.firstOrNull()
            if (a == null) {
                "내 위치"
            } else {
                a.locality ?: a.subAdminArea ?: a.subLocality ?: a.adminArea ?: "내 위치"
            }
        } catch (_: Exception) {
            "내 위치"
        }
    }

    // 위치를 잡고 날씨를 받아 온다. 실패하면 null
    suspend fun fetch(ctx: Context): WxData? {
        val loc = currentLocation(ctx) ?: return null
        return withContext(Dispatchers.IO) {
            try {
                val url = String.format(
                    Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,weather_code,is_day,precipitation,rain,showers,snowfall&timezone=auto",
                    loc.latitude, loc.longitude
                )
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val cur = JSONObject(text).getJSONObject("current")
                // 날씨 코드가 '흐림'이어도 실제 강수량이 잡히면 비·눈으로 고쳐 보여 준다
                var code = cur.getInt("weather_code")
                val rain = cur.optDouble("rain", 0.0).let { if (it.isNaN()) 0.0 else it }
                val showers = cur.optDouble("showers", 0.0).let { if (it.isNaN()) 0.0 else it }
                val snow = cur.optDouble("snowfall", 0.0).let { if (it.isNaN()) 0.0 else it }
                val precip = cur.optDouble("precipitation", 0.0).let { if (it.isNaN()) 0.0 else it }
                if (code <= 3 || code == 45 || code == 48) {
                    code = when {
                        snow > 0.0 -> 71
                        showers > 0.0 -> 80
                        rain > 0.0 -> 61
                        precip > 0.0 -> 61
                        else -> code
                    }
                }
                WxData(
                    temp = cur.getDouble("temperature_2m"),
                    code = code,
                    isDay = cur.optInt("is_day", 1) == 1,
                    place = placeName(ctx, loc),
                    atMillis = System.currentTimeMillis()
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}
