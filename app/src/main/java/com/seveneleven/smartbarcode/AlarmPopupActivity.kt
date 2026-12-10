package com.seveneleven.smartbarcode

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class AlarmPopupActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechText: String = ""

    private var bellSwingAnimator: ObjectAnimator? = null
    private val uiHandler = Handler(Looper.getMainLooper())
    private val soundHandler = Handler(Looper.getMainLooper())
    private val vibHandler = Handler(Looper.getMainLooper())
    private val ttsLoopHandler = Handler(Looper.getMainLooper())

    private var activeAudioTrack: AudioTrack? = null
    private var vibrator: Vibrator? = null
    private var isClosing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableWakeAndShowOnLockScreen()
        initVibrator()

        val title = intent?.getStringExtra("title")
            ?: intent?.getStringExtra("alarm_title")
            ?: "행사발주 알람"

        val eventContent = intent?.getStringExtra("message")
            ?: intent?.getStringExtra("content")
            ?: intent?.getStringExtra("event_content")
            ?: intent?.getStringExtra("alarm_message")
            ?: ""

        val dateTimeText = intent?.getStringExtra("date_time")
            ?: intent?.getStringExtra("alarm_time")
            ?: intent?.getStringExtra("scheduled_time")
            ?: SimpleDateFormat("yyyy년 M월 d일 (E) HH:mm", Locale.KOREAN).format(Date())

        val cleanEvent = eventContent.trim()
        val hasEvent = cleanEvent.isNotEmpty() &&
                cleanEvent != "등록된 행사 내용이 없습니다." &&
                cleanEvent != "등록된 행사발주 내용이 없습니다." &&
                cleanEvent != "행사 상품 발주 수량을 확인하세요."

        speechText = if (hasEvent) {
            "지금은 $cleanEvent 발주시간입니다. K7 경영주 앱을 실행시켜 주세요."
        } else {
            "발주시간입니다. 발주확인해주세요."
        }

        val displayEventContent = if (hasEvent) {
            cleanEvent
        } else {
            ""
        }

        val rootView = buildSevenElevenPopupUi(
            title = title,
            dateTimeText = dateTimeText,
            eventContent = displayEventContent
        )
        setContentView(rootView)

        startShortIntervalSoundLoop()
        startShortJingJingJingVibrationLoop()
        initTtsEngine()
    }

    private fun initVibrator() {
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun initTtsEngine() {
        try {
            tts = TextToSpeech(this, this, "com.google.android.tts")
        } catch (_: Exception) {
            tts = TextToSpeech(this, this)
        }
    }

    private fun enableWakeAndShowOnLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun disableClippingRecursive(view: View) {
        if (view is ViewGroup) {
            view.clipChildren = false
            view.clipToPadding = false
            for (i in 0 until view.childCount) {
                disableClippingRecursive(view.getChildAt(i))
            }
        }
    }

    private fun buildSevenElevenPopupUi(
        title: String,
        dateTimeText: String,
        eventContent: String
    ): View {
        val sevenOrange = Color.parseColor("#FF6600")
        val sevenGreen = Color.parseColor("#008060")
        val sevenRed = Color.parseColor("#E31837")
        val darkText = Color.parseColor("#1A1A1A")
        val softCream = Color.parseColor("#FFF8F2")
        val softMint = Color.parseColor("#EEF8F4")

        val outerLayout = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.parseColor("#B3000000"))
            val pad = dp(18)
            setPadding(pad, pad, pad, pad)
        }

        val cardBg = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = dp(16).toFloat()
            setStroke(dp(3), sevenGreen)
        }

        val cardLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg
            elevation = dp(14).toFloat()
            setPadding(dp(18), dp(18), dp(18), dp(18))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }

        val fullGradientBg = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(sevenOrange, sevenGreen, sevenRed)
        ).apply {
            cornerRadius = dp(4).toFloat()
        }

        val brandStrip = View(this).apply {
            background = fullGradientBg
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(7)
            ).apply {
                bottomMargin = dp(12)
            }
        }
        cardLayout.addView(brandStrip)

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val badgeBg = GradientDrawable().apply {
            setColor(Color.parseColor("#FFF3E6"))
            cornerRadius = dp(10).toFloat()
            setStroke(dp(1.5f.toInt()), Color.parseColor("#FFA76B"))
        }

        val alarmBadgeBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = badgeBg
            setPadding(dp(12), dp(7), dp(14), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val bellIconView = TextView(this).apply {
            text = "🔔"
            textSize = 21f
            gravity = Gravity.CENTER
            includeFontPadding = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(7)
            }
        }

        val badgeLabelView = TextView(this).apply {
            text = "행사알람"
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#D84315"))
        }

        alarmBadgeBox.addView(bellIconView)
        alarmBadgeBox.addView(badgeLabelView)

        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 0, 1f)
        }

        val storeTagBg = GradientDrawable().apply {
            setColor(softMint)
            cornerRadius = dp(8).toFloat()
            setStroke(dp(1), sevenGreen)
        }

        val storeTagView = TextView(this).apply {
            text = "7-ELEVEN"
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(sevenGreen)
            background = storeTagBg
            setPadding(dp(10), dp(5), dp(10), dp(5))
        }

        topRow.addView(alarmBadgeBox)
        topRow.addView(spacer)
        topRow.addView(storeTagView)
        cardLayout.addView(topRow)

        val titleView = TextView(this).apply {
            text = title
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(darkText)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(14)
            }
        }
        cardLayout.addView(titleView)

        val dateBoxBg = GradientDrawable().apply {
            setColor(softMint)
            cornerRadius = dp(10).toFloat()
            setStroke(dp(1), Color.parseColor("#B2DFDB"))
        }

        val dateTimeView = TextView(this).apply {
            text = "📅 설정 시각: $dateTimeText"
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(sevenGreen)
            background = dateBoxBg
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
        }
        cardLayout.addView(dateTimeView)

        val contentLabel = TextView(this).apply {
            text = "행사발주 내용"
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(sevenOrange)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
                bottomMargin = dp(4)
            }
        }
        cardLayout.addView(contentLabel)

        val contentBoxBg = GradientDrawable().apply {
            setColor(softCream)
            cornerRadius = dp(10).toFloat()
            setStroke(dp(1.5f.toInt()), Color.parseColor("#FFB74D"))
        }

        val scrollView = ScrollView(this).apply {
            background = contentBoxBg
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(165)
            )
        }

        val contentTextView = TextView(this).apply {
            text = eventContent
            textSize = 16f
            setLineSpacing(dp(4).toFloat(), 1.15f)
            setTextColor(darkText)
        }
        scrollView.addView(contentTextView)
        cardLayout.addView(scrollView)

        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(52)
            ).apply {
                topMargin = dp(16)
            }
        }

        val launchK7BtnBg = GradientDrawable().apply {
            setColor(sevenOrange)
            cornerRadius = dp(12).toFloat()
        }

        val launchK7Button = Button(this).apply {
            text = "K7 경영주앱 실행"
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = launchK7BtnBg
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                1.15f
            ).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                launchK7AppAndClosePopup()
            }
        }

        val closeBtnBg = GradientDrawable().apply {
            setColor(sevenGreen)
            cornerRadius = dp(12).toFloat()
        }

        val closeButton = Button(this).apply {
            text = "알람창 닫기"
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = closeBtnBg
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                0.85f
            )
            setOnClickListener {
                closeAlarmAndPopup()
            }
        }

        buttonRow.addView(launchK7Button)
        buttonRow.addView(closeButton)
        cardLayout.addView(buttonRow)

        outerLayout.addView(cardLayout)
        disableClippingRecursive(outerLayout)

        bellIconView.post {
            bellIconView.pivotX = bellIconView.width / 2f
            bellIconView.pivotY = 0f
            startBellSwing(bellIconView)
        }

        return outerLayout
    }

    private fun launchK7AppAndClosePopup() {
        // 실제 매장에서 쓰는 'K7 경영주' 앱을 실행합니다. (이 도우미 앱이 아님)
        val prefs = getSharedPreferences("k7_launch", Context.MODE_PRIVATE)
        val savedPkg = prefs.getString("pkg", null)

        var pkg: String? = null
        if (!savedPkg.isNullOrBlank() && isInstalled(savedPkg)) {
            pkg = savedPkg
        }
        if (pkg == null) {
            pkg = findK7Package()
        }

        if (pkg != null && startPackage(pkg)) {
            prefs.edit().putString("pkg", pkg).apply()
            uiHandler.postDelayed({ closeAlarmAndPopup() }, 350L)
        } else {
            showAppPicker(prefs)
        }
    }

    private fun isInstalled(pkg: String): Boolean {
        return try {
            packageManager.getLaunchIntentForPackage(pkg) != null
        } catch (_: Exception) {
            false
        }
    }

    private fun startPackage(pkg: String): Boolean {
        return try {
            val intent = packageManager.getLaunchIntentForPackage(pkg) ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun launcherApps(): List<ResolveInfo> {
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val list: List<ResolveInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                mainIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        }
        return list.filter { it.activityInfo?.packageName != packageName }
    }

    private fun labelOf(info: ResolveInfo): String {
        return try {
            info.loadLabel(packageManager)?.toString().orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    private fun findK7Package(): String? {
        return try {
            val apps = launcherApps()
            fun norm(info: ResolveInfo): String =
                labelOf(info).replace(" ", "").replace("\u00A0", "").replace("-", "").uppercase(Locale.ROOT)

            val target = apps.firstOrNull { norm(it) == "K7경영주" }
                ?: apps.firstOrNull { norm(it).contains("K7") && norm(it).contains("경영주") }
                ?: apps.firstOrNull { norm(it).contains("K7") }
                ?: apps.firstOrNull { norm(it).contains("경영주") }
                ?: apps.firstOrNull { norm(it).contains("세븐") || norm(it).contains("7ELEVEN") }
                ?: apps.firstOrNull {
                    val pn = it.activityInfo.packageName.lowercase(Locale.ROOT)
                    pn.contains("k7") || pn.contains("sevenelev") || pn.contains("7eleven")
                }
            target?.activityInfo?.packageName
        } catch (_: Exception) {
            null
        }
    }

    // 자동으로 못 찾으면 설치된 앱 목록에서 한 번만 직접 고르게 합니다. (다음부터는 기억)
    private fun showAppPicker(prefs: android.content.SharedPreferences) {
        try {
            val apps = launcherApps().sortedBy { labelOf(it) }
            if (apps.isEmpty()) {
                Toast.makeText(applicationContext, "실행할 앱을 찾지 못했습니다.", Toast.LENGTH_LONG).show()
                return
            }
            val names = apps.map { labelOf(it) }.toTypedArray()
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("실행할 K7 경영주 앱을 선택하세요")
                .setItems(names) { _, which ->
                    val pkg = apps[which].activityInfo.packageName
                    if (startPackage(pkg)) {
                        prefs.edit().putString("pkg", pkg).apply()
                        uiHandler.postDelayed({ closeAlarmAndPopup() }, 350L)
                    } else {
                        Toast.makeText(applicationContext, "앱을 실행하지 못했습니다.", Toast.LENGTH_LONG).show()
                    }
                }
                .setNegativeButton("취소", null)
                .show()
        } catch (_: Exception) {
            Toast.makeText(applicationContext, "앱 목록을 불러오지 못했습니다.", Toast.LENGTH_LONG).show()
        }
    }

    private fun startBellSwing(bellView: View) {
        stopBellSwing(bellView)

        val rotHolder = PropertyValuesHolder.ofFloat(View.ROTATION, -25f, 25f)
        val txHolder = PropertyValuesHolder.ofFloat(
            View.TRANSLATION_X,
            -dp(5).toFloat(),
            dp(5).toFloat()
        )

        bellSwingAnimator = ObjectAnimator.ofPropertyValuesHolder(bellView, rotHolder, txHolder).apply {
            duration = 220L
            interpolator = AccelerateDecelerateInterpolator()
            repeatCount = ObjectAnimator.INFINITE
            repeatMode = ObjectAnimator.REVERSE
            start()
        }
    }

    private fun stopBellSwing(bellView: View? = null) {
        bellSwingAnimator?.cancel()
        bellSwingAnimator = null
        bellView?.rotation = 0f
        bellView?.translationX = 0f
    }

    private fun startShortIntervalSoundLoop() {
        soundHandler.removeCallbacksAndMessages(null)
        val soundRunnable = object : Runnable {
            override fun run() {
                if (isClosing || isFinishing) return
                playSoftChimeBurst()
                soundHandler.postDelayed(this, 1600L)
            }
        }
        soundHandler.post(soundRunnable)
    }

    private fun playSoftChimeBurst() {
        Thread {
            if (isClosing || isFinishing) return@Thread
            try {
                val sampleRate = 44100
                val durationSec = 0.65
                val numSamples = (sampleRate * durationSec).toInt()
                val pcmData = ShortArray(numSamples)

                val notes = listOf(
                    0.00 to 1046.50,
                    0.09 to 1318.51,
                    0.18 to 1567.98,
                    0.27 to 2093.00
                )

                for (i in 0 until numSamples) {
                    val t = i.toDouble() / sampleRate
                    var sum = 0.0
                    for ((index, note) in notes.withIndex()) {
                        val (start, freq) = note
                        if (t >= start) {
                            val localT = t - start
                            val attack = (localT / 0.008).coerceIn(0.0, 1.0)
                            val decayRate = if (index == notes.lastIndex) 6.5 else 14.0
                            val decay = exp(-localT * decayRate)
                            val env = attack * decay

                            val fundamental = sin(2.0 * PI * freq * localT)
                            val overtone2 = 0.35 * sin(2.0 * PI * (freq * 2.0) * localT) * exp(-localT * 18.0)
                            val overtone3 = 0.12 * sin(2.0 * PI * (freq * 3.0) * localT) * exp(-localT * 25.0)
                            sum += (fundamental + overtone2 + overtone3) * env
                        }
                    }
                    val softSample = (sum * 0.16).coerceIn(-1.0, 1.0)
                    pcmData[i] = (softSample * Short.MAX_VALUE).toInt().toShort()
                }

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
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
                    .setBufferSizeInBytes(pcmData.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                activeAudioTrack = track
                track.write(pcmData, 0, pcmData.size)
                track.play()

                Thread.sleep(660L)
                track.stop()
                track.release()
                if (activeAudioTrack === track) {
                    activeAudioTrack = null
                }
            } catch (_: Exception) {
            }
        }.start()
    }

    private fun startShortJingJingJingVibrationLoop() {
        vibHandler.removeCallbacksAndMessages(null)
        val vibRunnable = object : Runnable {
            override fun run() {
                if (isClosing || isFinishing) return
                triggerShortJingJingJing()
                vibHandler.postDelayed(this, 850L)
            }
        }
        vibHandler.post(vibRunnable)
    }

    private fun triggerShortJingJingJing() {
        if (isClosing || isFinishing) return
        try {
            val vib = vibrator
            if (vib != null && vib.hasVibrator()) {
                val timings = longArrayOf(0L, 55L, 45L, 55L, 45L, 55L)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val amplitudes = intArrayOf(0, 160, 0, 180, 0, 200)
                    vib.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
                } else {
                    @Suppress("DEPRECATION")
                    vib.vibrate(timings, -1)
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun startTtsRepeatLoop() {
        ttsLoopHandler.removeCallbacksAndMessages(null)
        val speakRunnable = object : Runnable {
            override fun run() {
                if (isClosing || isFinishing) return
                speakAlarmMessageOnce()
                ttsLoopHandler.postDelayed(this, 7500L)
            }
        }
        ttsLoopHandler.postDelayed(speakRunnable, 800L)
    }

    private fun stopSoundAndVibration() {
        soundHandler.removeCallbacksAndMessages(null)
        vibHandler.removeCallbacksAndMessages(null)
        ttsLoopHandler.removeCallbacksAndMessages(null)
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        try {
            activeAudioTrack?.pause()
            activeAudioTrack?.stop()
            activeAudioTrack?.release()
        } catch (_: Exception) {
        }
        activeAudioTrack = null
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val engine = tts
            if (engine != null) {
                val langResult = engine.setLanguage(Locale.KOREAN)
                if (langResult == TextToSpeech.LANG_MISSING_DATA ||
                    langResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    engine.language = Locale.getDefault()
                }
                engine.setPitch(1.0f)
                engine.setSpeechRate(1.05f)
                ttsReady = true
                startTtsRepeatLoop()
            }
        }
    }

    private fun speakAlarmMessageOnce() {
        if (!ttsReady || speechText.isBlank() || isClosing || isFinishing) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            tts?.speak(speechText, TextToSpeech.QUEUE_FLUSH, null, "ORDER_ALARM_TTS_ID")
        } else {
            @Suppress("DEPRECATION")
            val params = HashMap<String, String>()
            params[TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID] = "ORDER_ALARM_TTS_ID"
            @Suppress("DEPRECATION")
            tts?.speak(speechText, TextToSpeech.QUEUE_FLUSH, params)
        }
    }

    private fun closeAlarmAndPopup() {
        if (isClosing) return
        isClosing = true

        uiHandler.removeCallbacksAndMessages(null)
        stopSoundAndVibration()
        stopBellSwing()

        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null

        try {
            androidx.core.app.NotificationManagerCompat.from(applicationContext).cancel(7011)
        } catch (_: Exception) {
        }

        val stopIntent = Intent(applicationContext, OrderAlarmService::class.java).apply {
            action = OrderAlarmService.ACTION_STOP_ALARM
        }
        try {
            startService(stopIntent)
        } catch (_: Exception) {
        }

        finish()
    }

    override fun onDestroy() {
        uiHandler.removeCallbacksAndMessages(null)
        stopSoundAndVibration()
        stopBellSwing()
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        super.onDestroy()
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    companion object {
        fun createIntent(
            context: Context,
            title: String,
            message: String,
            dateTimeText: String
        ): Intent {
            return Intent(context, AlarmPopupActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra("title", title)
                putExtra("message", message)
                putExtra("date_time", dateTimeText)
            }
        }
    }
}