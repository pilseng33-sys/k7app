package com.seveneleven.smartbarcode

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Color
import android.speech.tts.TextToSpeech
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class OrderAlarmItem(
    val id: String,
    val date: String,
    val deadlineTime: String,
    val ringTime: String,
    val eventName: String,
    val enabled: Boolean = true
)

data class StockItem(
    val barcode: String,
    val name: String,
    val volume: String = "",
    val price: String = "",
    val promoPrice: String = "",
    val eventInfo: String = "",
    val eventPeriod: String = "",
    val quantity: Int = 0,
    val inStock: Boolean = quantity > 0,
    val updatedAt: String = ""
)

class StorePrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadStockMap(): MutableMap<String, String> {
        val raw = prefs.getString(KEY_STOCK_MAP_JSON, null) ?: return mutableMapOf()
        val result = mutableMapOf<String, String>()
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = obj.optString(key, "")
                if (key.isNotBlank() && value.isNotBlank()) {
                    result[key] = value
                }
            }
        } catch (_: Exception) {
        }
        return result
    }

    fun saveStockMap(stockMap: Map<String, String>) {
        val obj = JSONObject()
        for ((key, value) in stockMap) {
            if (key.isNotBlank() && value.isNotBlank()) {
                obj.put(key, value)
            }
        }
        prefs.edit().putString(KEY_STOCK_MAP_JSON, obj.toString()).apply()
    }

    fun loadStockItems(): MutableList<StockItem> {
        val raw = prefs.getString(KEY_STOCK_ITEMS_JSON, null) ?: return mutableListOf()
        val list = mutableListOf<StockItem>()
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val barcode = obj.optString("barcode", "").trim()
                if (barcode.isEmpty()) continue
                val qty = obj.optInt("quantity", 0).coerceAtLeast(0)
                val inStock = obj.optBoolean("inStock", qty > 0)
                list.add(
                    StockItem(
                        barcode = barcode,
                        name = obj.optString("name", ""),
                        volume = obj.optString("volume", ""),
                        price = obj.optString("price", ""),
                        promoPrice = obj.optString("promoPrice", ""),
                        eventInfo = obj.optString("eventInfo", ""),
                        eventPeriod = obj.optString("eventPeriod", ""),
                        quantity = qty,
                        inStock = inStock,
                        updatedAt = obj.optString("updatedAt", "")
                    )
                )
            }
        } catch (_: Exception) {
        }
        return list
    }

    fun saveStockItems(items: List<StockItem>) {
        val array = JSONArray()
        for (item in items) {
            if (item.barcode.isBlank()) continue
            val obj = JSONObject().apply {
                put("barcode", item.barcode.trim())
                put("name", item.name.trim())
                put("volume", item.volume.trim())
                put("price", item.price.trim())
                put("promoPrice", item.promoPrice.trim())
                put("eventInfo", item.eventInfo.trim())
                put("eventPeriod", item.eventPeriod.trim())
                put("quantity", item.quantity.coerceAtLeast(0))
                put("inStock", item.inStock)
                put("updatedAt", item.updatedAt)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_STOCK_ITEMS_JSON, array.toString()).apply()
    }

    fun upsertStockItem(
        barcode: String,
        name: String,
        volume: String,
        price: String,
        promoPrice: String = "",
        eventInfo: String = "",
        eventPeriod: String = "",
        inStock: Boolean,
        quantity: Int
    ): MutableList<StockItem> {
        val cleanBarcode = barcode.filter { it.isDigit() }
        val currentList = loadStockItems()
        val nowText = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREAN).format(Date())

        val finalQty = if (inStock) {
            quantity.coerceAtLeast(1)
        } else {
            0
        }

        val existing = currentList.firstOrNull { it.barcode == cleanBarcode }
        val updatedItem = StockItem(
            barcode = cleanBarcode,
            name = name.trim().ifBlank { existing?.name ?: "상품($cleanBarcode)" },
            volume = volume.trim().ifBlank { existing?.volume ?: "" },
            price = price.trim().ifBlank { existing?.price ?: "" },
            promoPrice = promoPrice.trim().ifBlank { existing?.promoPrice ?: "" },
            eventInfo = eventInfo.trim().ifBlank { existing?.eventInfo ?: "" },
            eventPeriod = eventPeriod.trim().ifBlank { existing?.eventPeriod ?: "" },
            quantity = finalQty,
            inStock = inStock,
            updatedAt = nowText
        )

        val nextList = mutableListOf<StockItem>()
        nextList.add(updatedItem)
        currentList.filterNot { it.barcode == cleanBarcode }.forEach { nextList.add(it) }
        saveStockItems(nextList)

        val map = loadStockMap()
        map[cleanBarcode] = if (inStock) "in" else "out"
        saveStockMap(map)

        return nextList
    }

    fun updateStockQuantity(barcode: String, newQuantity: Int): MutableList<StockItem> {
        val safeQty = newQuantity.coerceAtLeast(0)
        val nowText = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREAN).format(Date())
        val updatedList = loadStockItems().map { item ->
            if (item.barcode == barcode) {
                item.copy(
                    quantity = safeQty,
                    inStock = safeQty > 0,
                    updatedAt = nowText
                )
            } else {
                item
            }
        }.toMutableList()
        saveStockItems(updatedList)

        val map = loadStockMap()
        map[barcode] = if (safeQty > 0) "in" else "out"
        saveStockMap(map)

        return updatedList
    }

    fun deleteStockItem(barcode: String): MutableList<StockItem> {
        val nextList = loadStockItems().filterNot { it.barcode == barcode }.toMutableList()
        saveStockItems(nextList)

        val map = loadStockMap()
        map.remove(barcode)
        saveStockMap(map)

        return nextList
    }

    fun clearAllStockItems() {
        saveStockItems(emptyList())
        saveStockMap(emptyMap())
    }

    fun loadAlarms(): MutableList<OrderAlarmItem> {
        val raw = prefs.getString(KEY_ALARMS_JSON, null) ?: return mutableListOf()
        val list = mutableListOf<OrderAlarmItem>()
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                if (id.isEmpty()) continue
                list.add(
                    OrderAlarmItem(
                        id = id,
                        date = obj.optString("date", ""),
                        deadlineTime = obj.optString("deadlineTime", obj.optString("ringTime", "")),
                        ringTime = obj.optString("ringTime", ""),
                        eventName = obj.optString("eventName", ""),
                        enabled = obj.optBoolean("enabled", true)
                    )
                )
            }
        } catch (_: Exception) {
        }
        return list
    }

    fun saveAlarms(alarms: List<OrderAlarmItem>) {
        val array = JSONArray()
        for (item in alarms) {
            if (item.id.isBlank()) continue
            val obj = JSONObject().apply {
                put("id", item.id)
                put("date", item.date)
                put("deadlineTime", item.deadlineTime)
                put("ringTime", item.ringTime)
                put("eventName", item.eventName)
                put("enabled", item.enabled)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_ALARMS_JSON, array.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "seveneleven_smartbarcode_prefs"
        private const val KEY_STOCK_MAP_JSON = "stock_map_json"
        private const val KEY_STOCK_ITEMS_JSON = "stock_items_json"
        private const val KEY_ALARMS_JSON = "order_alarms_json"
    }
}

class SoundAndTtsHelper(
    context: Context,
    private val onReady: (() -> Unit)? = null
) {
    private var tts: TextToSpeech? = null
    private var isReady = false
    private var pendingText: String? = null
    private var pendingInterrupt: Boolean = false

    init {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts
                    if (engine != null) {
                        val langResult = engine.setLanguage(Locale.KOREAN)
                        if (langResult == TextToSpeech.LANG_MISSING_DATA ||
                            langResult == TextToSpeech.LANG_NOT_SUPPORTED
                        ) {
                            engine.language = Locale.getDefault()
                        }
                        engine.setSpeechRate(1.05f)
                        engine.setPitch(1.0f)
                        isReady = true
                        onReady?.invoke()

                        val queued = pendingText
                        if (!queued.isNullOrBlank()) {
                            pendingText = null
                            speak(queued, pendingInterrupt)
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    fun speak(text: String, interrupt: Boolean = true) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val engine = tts
        if (!isReady || engine == null) {
            pendingText = clean
            pendingInterrupt = interrupt
            return
        }
        val mode = if (interrupt) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        try {
            engine.speak(clean, mode, null, "SMART_BARCODE_TTS_${System.currentTimeMillis()}")
        } catch (_: Exception) {
        }
    }

    fun stopSpeech() {
        pendingText = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    fun shutdown() {
        pendingText = null
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        isReady = false
    }
}

object CodeGenerator {
    fun generateQrBitmap(content: String, size: Int = 240): Bitmap? {
        val clean = content.trim()
        if (clean.isEmpty()) return null
        return try {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.MARGIN to 1
            )
            val matrix = QRCodeWriter().encode(clean, BarcodeFormat.QR_CODE, size, size, hints)
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            for (x in 0 until size) {
                for (y in 0 until size) {
                    bitmap.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
                }
            }
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    fun generateBarcodeBitmap(content: String, width: Int = 420, height: Int = 140): Bitmap? {
        val clean = content.trim()
        if (clean.isEmpty()) return null
        val format = if (clean.all { it.isDigit() } && (clean.length == 12 || clean.length == 13)) {
            if (clean.length == 13) BarcodeFormat.EAN_13 else BarcodeFormat.UPC_A
        } else {
            BarcodeFormat.CODE_128
        }
        return try {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.MARGIN to 1
            )
            val matrix = MultiFormatWriter().encode(clean, format, width, height, hints)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            for (x in 0 until width) {
                for (y in 0 until height) {
                    bitmap.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
                }
            }
            bitmap
        } catch (_: Exception) {
            null
        }
    }
}