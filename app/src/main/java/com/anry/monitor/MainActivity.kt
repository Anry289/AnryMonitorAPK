package com.anry.monitor

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    companion object {
        private const val ADMOB_BANNER_ID = "ca-app-pub-3756356853207336/2258873260"
        private const val ADMOB_INTERSTITIAL_ID = "ca-app-pub-3756356853207336/2810225967"
        private const val PREF_NAME = "anry_monitor_prefs_v2"
    }

    private val handler = Handler(Looper.getMainLooper())
    private var exoPlayer: ExoPlayer? = null
    private var adView: AdView? = null
    private var interstitialAd: InterstitialAd? = null
    private var lastInterstitialAt = 0L
    private var toneGen: ToneGenerator? = null

    private lateinit var tvHeader: TextView
    private lateinit var tvMiniPlayer: TextView
    private lateinit var stageView: RgbStageView

    private lateinit var pageMonitor: ScrollView
    private lateinit var pageMusic: ScrollView
    private lateinit var pageGoogle: LinearLayout
    private lateinit var pageAi: LinearLayout
    private val tabBtns = mutableListOf<Button>()
    private var currentTab = 0

    private lateinit var tvWalletStatus: TextView
    private lateinit var tvBalances: TextView
    private lateinit var tvBlockInfo: TextView
    private lateinit var pbBlock: ProgressBar
    private lateinit var tvWorkerSpeed: TextView

    private lateinit var wvGoogle: WebView
    private lateinit var etGoogleQuery: EditText

    private lateinit var wvGeminiWeb: WebView
    private lateinit var aiChatContainer: LinearLayout
    private lateinit var aiChatHistoryLayout: LinearLayout
    private lateinit var aiChatScroll: ScrollView
    private lateinit var etAiPrompt: EditText
    private lateinit var btnAiModeChat: Button
    private lateinit var btnAiModeWeb: Button

    private var wallet = "RWN2NBJ4WSaVcidBny7hapUrdBu41JYhSR"
    private var poolMode = "LUCKPOOL"
    private var headerName = "★ ANRY RACHMAT MONITOR ★"
    private var geminiApiKey = ""
    private var lastPaid = -1.0

    private val pickLocalMp3 = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val genres = arrayOf("Pop Indonesia", "Dangdut / Koplo", "Reggae", "Rock / Indie", "Lagu Lawas")
            val gKeys = arrayOf("POP", "DANGDUT", "REGGAE", "ROCK", "LAWAS")
            AlertDialog.Builder(this)
                .setTitle("Pilih Gaya Joget untuk MP3 Lokal")
                .setItems(genres) { _, which ->
                    playMediaItem(MediaItem.fromUri(uri), "MP3 Lokal HP", gKeys[which])
                }
                .show()
        }
    }

    private val animRunnable = object : Runnable {
        override fun run() {
            stageView.tickAnimation()
            handler.postDelayed(this, 145)
        }
    }

    private val poolRefreshRunnable = object : Runnable {
        override fun run() {
            fetchPoolStats()
            handler.postDelayed(this, 45_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadPrefs()
        lastInterstitialAt = System.currentTimeMillis()

        try { toneGen = ToneGenerator(AudioManager.STREAM_MUSIC, 60) } catch (_: Exception) {}

        exoPlayer = ExoPlayer.Builder(this).build().apply {
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    tvMiniPlayer.text = "♪ Stream terputus. Pilih stasiun lain."
                    stageView.genre = "IDLE"
                }
            })
        }

        val dp = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#070913"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = makeNeonBox("#0F152B", "#00E5FF", 0f, dp)
            setPadding((10 * dp).toInt(), (8 * dp).toInt(), (10 * dp).toInt(), (8 * dp).toInt())
        }
        tvHeader = TextView(this).apply {
            text = headerName
            textSize = 16.5f
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(Color.parseColor("#FFE600"))
            gravity = Gravity.CENTER
        }
        tvMiniPlayer = TextView(this).apply {
            text = "♪ Musik: Belum diputar (Buka tab Musik)"
            textSize = 11.5f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#D946EF"))
            gravity = Gravity.CENTER
            setPadding(0, (2 * dp).toInt(), 0, (6 * dp).toInt())
        }
        topBar.addView(tvHeader)
        topBar.addView(tvMiniPlayer)

        val tabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val tabLabels = listOf("⚡ Monitor", "🎵 Musik", "🔍 Google", "🤖 Google AI")
        tabLabels.forEachIndexed { idx, lbl ->
            val b = Button(this).apply {
                text = lbl
                textSize = 11f
                isAllCaps = false
                layoutParams = LinearLayout.LayoutParams(0, (36 * dp).toInt(), 1f).apply {
                    setMargins((2 * dp).toInt(), 0, (2 * dp).toInt(), 0)
                }
                setOnClickListener { switchTab(idx) }
            }
            tabBtns.add(b)
            tabRow.addView(b)
        }
        topBar.addView(tabRow)
        root.addView(topBar)

        val middleContainer = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }

        buildMonitorPage(dp)
        buildMusicPage(dp)
        buildGooglePage(dp)
        buildAiPage(dp)

        middleContainer.addView(pageMonitor)
        middleContainer.addView(pageMusic)
        middleContainer.addView(pageGoogle)
        middleContainer.addView(pageAi)
        root.addView(middleContainer)

        stageView = RgbStageView(this)
        root.addView(stageView)

        val adContainer = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#04050A"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        root.addView(adContainer)
        setContentView(root)

        try {
            MobileAds.initialize(this) { loadInterstitial() }
            adView = AdView(this).apply {
                setAdSize(AdSize.BANNER)
                adUnitId = ADMOB_BANNER_ID
            }
            adContainer.addView(adView)
            adView?.loadAd(AdRequest.Builder().build())
        } catch (_: Exception) {}

        switchTab(0)
        handler.post(animRunnable)
        handler.post(poolRefreshRunnable)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (currentTab == 2 && wvGoogle.canGoBack()) {
                    wvGoogle.goBack()
                } else if (currentTab == 3 && wvGeminiWeb.visibility == View.VISIBLE && wvGeminiWeb.canGoBack()) {
                    wvGeminiWeb.goBack()
                } else if (currentTab != 0) {
                    switchTab(0)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    private fun loadInterstitial() {
        try {
            InterstitialAd.load(
                this,
                ADMOB_INTERSTITIAL_ID,
                AdRequest.Builder().build(),
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        interstitialAd = ad
                        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                            override fun onAdDismissedFullScreenContent() {
                                interstitialAd = null
                                loadInterstitial()
                            }
                            override fun onAdFailedToShowFullScreenContent(err: AdError) {
                                interstitialAd = null
                            }
                        }
                    }
                    override fun onAdFailedToLoad(err: LoadAdError) {
                        interstitialAd = null
                    }
                }
            )
        } catch (_: Exception) {}
    }

    private fun maybeShowInterstitial() {
        val now = System.currentTimeMillis()
        if (interstitialAd != null && (now - lastInterstitialAt) >= 120_000L) {
            lastInterstitialAt = now
            interstitialAd?.show(this)
        }
    }

    private fun buildMonitorPage(dp: Float) {
        pageMonitor = ScrollView(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (10 * dp).toInt()
            setPadding(p, p, p, p)
        }

        val cardPool = makeCard("#11162E", "#3B82F6", dp)
        tvWalletStatus = makeMono("#00E5FF", 12f).apply {
            text = "Pool: $poolMode • ${wallet.take(14)}..."
            setPadding(0, 0, 0, (6 * dp).toInt())
        }
        tvBalances = makeMono("#00FF88", 13.5f).apply {
            text = "TUNGGU: 0.000000  |  SIAP: 0.000000\nTERKIRIM: 0.000000 VRSC"
        }
        tvBlockInfo = makeMono("#FFE600", 12.5f).apply {
            text = "BLOK: Memuat...  |  SISA: -- BLOK"
            setPadding(0, (6 * dp).toInt(), 0, (4 * dp).toInt())
        }
        pbBlock = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
        }
        tvWorkerSpeed = makeMono("#9CA3AF", 11.5f).apply {
            text = "WORKER POOL: Menghubungkan..."
            setPadding(0, (6 * dp).toInt(), 0, (8 * dp).toInt())
        }

        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnRow.addView(makePillBtn("🔄 Refresh Pool", "#00E5FF", "#070913", dp) { fetchPoolStats() })
        btnRow.addView(makePillBtn("⚙️ Pengaturan", "#D946EF", "#FFFFFF", dp) { openSettingsDialog() })

        cardPool.addView(tvWalletStatus)
        cardPool.addView(tvBalances)
        cardPool.addView(tvBlockInfo)
        cardPool.addView(pbBlock)
        cardPool.addView(tvWorkerSpeed)
        cardPool.addView(btnRow)
        col.addView(cardPool)

        val cardQuick = makeCard("#11162E", "#00FF88", dp).apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = (10 * dp).toInt()
        }
        cardQuick.addView(makeMono("#FFFFFF", 12f).apply {
            text = "PINTASAN CEPAT & HIBURAN"
            setPadding(0, 0, 0, (6 * dp).toInt())
        })
        val qRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        qRow.addView(makePillBtn("🎵 Pilih Lagu", "#FFE600", "#070913", dp) { switchTab(1) })
        qRow.addView(makePillBtn("🔍 Google", "#00FF88", "#070913", dp) { switchTab(2) })
        qRow.addView(makePillBtn("🤖 Google AI", "#3B82F6", "#FFFFFF", dp) { switchTab(3) })
        cardQuick.addView(qRow)
        col.addView(cardQuick)

        pageMonitor.addView(col)
    }

    private fun buildMusicPage(dp: Float) {
        pageMusic = ScrollView(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (10 * dp).toInt()
            setPadding(p, p, p, p)
        }

        val card = makeCard("#11162E", "#D946EF", dp)
        card.addView(makeMono("#00E5FF", 13.5f).apply {
            text = "PEMUTAR MUSIK MP3 INDONESIA (ONLINE)"
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, (8 * dp).toInt())
        })

        val items = listOf(
            Triple("1. Pop Indonesia (Joget Shuffle)", "#00E5FF") { loadRadioStations("pop", "", "POP") },
            Triple("2. Dangdut & Koplo (Joget Goyang Koplo!)", "#FFE600") { loadRadioStations("dangdut", "", "DANGDUT") },
            Triple("3. Reggae Indonesia (Joget Santai)", "#00FF88") { loadRadioStations("reggae", "", "REGGAE") },
            Triple("4. Band Indie & Rock (Joget Headbang!)", "#FF3B5C") { loadRadioStations("rock", "", "ROCK") },
            Triple("5. Lagu Lawas / Kenangan (Joget Klasik)", "#FF8C00") { loadRadioStations("oldies", "", "LAWAS") },
            Triple("6. Semua Genre Indonesia (Auto-Detect)", "#A78BFA") { loadRadioStations("", "", "AUTO") },
            Triple("7. Cari Bebas (Nama Band / Genre / Radio)", "#38BDF8") { openSearchRadioDialog() },
            Triple("8. Putar MP3 Lokal HP (Pilih File Musik)", "#34D399") { pickLocalMp3.launch(arrayOf("audio/*")) },
            Triple("9. Stop Musik", "#6B7280") { stopMusic() }
        )

        items.forEach { (title, hex, action) ->
            val btn = Button(this).apply {
                text = title
                textSize = 12f
                isAllCaps = false
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setPadding((14 * dp).toInt(), 0, (10 * dp).toInt(), 0)
                setTextColor(Color.WHITE)
                background = makeNeonBox("#181F3D", hex, 10f, dp)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, (40 * dp).toInt()
                ).apply { bottomMargin = (6 * dp).toInt() }
                setOnClickListener { action() }
            }
            card.addView(btn)
        }
        col.addView(card)
        pageMusic.addView(col)
    }

    private fun buildGooglePage(dp: Float) {
        pageGoogle = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#11162E"))
            setPadding((6 * dp).toInt(), (6 * dp).toInt(), (6 * dp).toInt(), (6 * dp).toInt())
        }
        etGoogleQuery = EditText(this).apply {
            hint = "Cari di Google atau ketik URL..."
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            textSize = 13f
            isSingleLine = true
            background = makeNeonBox("#070913", "#00E5FF", 8f, dp)
            setPadding((10 * dp).toInt(), (6 * dp).toInt(), (10 * dp).toInt(), (6 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(0, (36 * dp).toInt(), 1f)
        }
        val btnGo = makePillBtn("Cari", "#00E5FF", "#070913", dp) {
            val q = etGoogleQuery.text.toString().trim()
            if (q.isNotEmpty()) {
                val url = if (q.startsWith("http://") || q.startsWith("https://")) q
                          else if ("." in q && " " !in q) "https://$q"
                          else "https://www.google.com/search?q=" + URLEncoder.encode(q, "UTF-8")
                wvGoogle.loadUrl(url)
            }
        }
        val btnBack = makePillBtn("◀", "#252D4D", "#FFFFFF", dp) { if (wvGoogle.canGoBack()) wvGoogle.goBack() }
        val btnHome = makePillBtn("🏠", "#252D4D", "#FFFFFF", dp) { wvGoogle.loadUrl("https://www.google.com") }
        btnGo.layoutParams = LinearLayout.LayoutParams((56 * dp).toInt(), (36 * dp).toInt()).apply { leftMargin = (4 * dp).toInt() }
        btnBack.layoutParams = LinearLayout.LayoutParams((38 * dp).toInt(), (36 * dp).toInt()).apply { leftMargin = (4 * dp).toInt() }
        btnHome.layoutParams = LinearLayout.LayoutParams((38 * dp).toInt(), (36 * dp).toInt()).apply { leftMargin = (4 * dp).toInt() }

        bar.addView(etGoogleQuery)
        bar.addView(btnGo)
        bar.addView(btnBack)
        bar.addView(btnHome)

        wvGoogle = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            loadUrl("https://www.google.com")
        }
        pageGoogle.addView(bar)
        pageGoogle.addView(wvGoogle)
    }

    private fun buildAiPage(dp: Float) {
        pageAi = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val topSwitch = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#11162E"))
            setPadding((6 * dp).toInt(), (6 * dp).toInt(), (6 * dp).toInt(), (6 * dp).toInt())
        }
        btnAiModeChat = makePillBtn("💬 Chat Google AI", "#00FF88", "#070913", dp) { setAiMode(true) }
        btnAiModeWeb = makePillBtn("🌐 Gemini Web", "#252D4D", "#FFFFFF", dp) { setAiMode(false) }
        val btnSetKey = makePillBtn("🔑 API Key", "#FFE600", "#070913", dp) { openSettingsDialog() }
        topSwitch.addView(btnAiModeChat)
        topSwitch.addView(btnAiModeWeb)
        topSwitch.addView(btnSetKey)
        pageAi.addView(topSwitch)

        aiChatContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        aiChatScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        aiChatHistoryLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (10 * dp).toInt()
            setPadding(p, p, p, p)
        }
        addAiBubble(
            "Halo Pak Anry! Saya Google AI di dalam aplikasi Anda.\n" +
            "• Untuk Chat langsung di sini: pasang Gemini API Key gratis dari aistudio.google.com lewat tombol [🔑 API Key].\n" +
            "• Atau ketuk [🌐 Gemini Web] di atas untuk pakai Gemini langsung tanpa API Key!",
            isUser = false
        )
        aiChatScroll.addView(aiChatHistoryLayout)

        val inputBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#11162E"))
            setPadding((8 * dp).toInt(), (6 * dp).toInt(), (8 * dp).toInt(), (6 * dp).toInt())
        }
        etAiPrompt = EditText(this).apply {
            hint = "Tanya apa saja ke Google AI..."
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            textSize = 13f
            background = makeNeonBox("#070913", "#00FF88", 10f, dp)
            setPadding((10 * dp).toInt(), (8 * dp).toInt(), (10 * dp).toInt(), (8 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnSend = makePillBtn("Kirim", "#00FF88", "#070913", dp) { sendPromptToGemini() }
        btnSend.layoutParams = LinearLayout.LayoutParams((70 * dp).toInt(), (40 * dp).toInt()).apply { leftMargin = (6 * dp).toInt() }
        inputBar.addView(etAiPrompt)
        inputBar.addView(btnSend)

        aiChatContainer.addView(aiChatScroll)
        aiChatContainer.addView(inputBar)

        wvGeminiWeb = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            visibility = View.GONE
        }

        pageAi.addView(aiChatContainer)
        pageAi.addView(wvGeminiWeb)
    }

    private fun setAiMode(useNativeChat: Boolean) {
        if (useNativeChat) {
            aiChatContainer.visibility = View.VISIBLE
            wvGeminiWeb.visibility = View.GONE
            btnAiModeChat.background = makeNeonBox("#00FF88", "#00FF88", 10f, resources.displayMetrics.density)
            btnAiModeChat.setTextColor(Color.parseColor("#070913"))
            btnAiModeWeb.background = makeNeonBox("#252D4D", "#3B82F6", 10f, resources.displayMetrics.density)
            btnAiModeWeb.setTextColor(Color.WHITE)
        } else {
            aiChatContainer.visibility = View.GONE
            wvGeminiWeb.visibility = View.VISIBLE
            if (wvGeminiWeb.url == null) wvGeminiWeb.loadUrl("https://gemini.google.com")
            btnAiModeWeb.background = makeNeonBox("#00E5FF", "#00E5FF", 10f, resources.displayMetrics.density)
            btnAiModeWeb.setTextColor(Color.parseColor("#070913"))
            btnAiModeChat.background = makeNeonBox("#252D4D", "#00FF88", 10f, resources.displayMetrics.density)
            btnAiModeChat.setTextColor(Color.WHITE)
        }
    }

    private fun addAiBubble(msg: String, isUser: Boolean) {
        val dp = resources.displayMetrics.density
        val tv = TextView(this).apply {
            text = (if (isUser) "Anda:\n" else "Google AI:\n") + msg
            textSize = 13f
            setTextColor(Color.WHITE)
            background = makeNeonBox(
                if (isUser) "#1E2952" else "#102826",
                if (isUser) "#3B82F6" else "#00FF88",
                12f, dp
            )
            val p = (10 * dp).toInt()
            setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (8 * dp).toInt()
                if (isUser) leftMargin = (28 * dp).toInt() else rightMargin = (28 * dp).toInt()
            }
        }
        aiChatHistoryLayout.addView(tv)
        aiChatScroll.post { aiChatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun sendPromptToGemini() {
        val q = etAiPrompt.text.toString().trim()
        if (q.isEmpty()) return
        if (geminiApiKey.isBlank()) {
            addAiBubble("API Key Gemini belum diisi. Ketuk [🔑 API Key] di atas untuk mengisi, atau pindah ke [🌐 Gemini Web] agar gratis langsung tanpa key.", false)
            return
        }
        etAiPrompt.setText("")
        addAiBubble(q, true)

        thread {
            val reply = callGeminiApi(q, geminiApiKey)
            handler.post { addAiBubble(reply, false) }
        }
    }

    private fun callGeminiApi(prompt: String, apiKey: String): String {
        val models = listOf("gemini-3.8-flash", "gemini-flash-latest")
        val bodyJson = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().apply { put("text", prompt) }))
            }))
        }.toString()

        for (model in models) {
            try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 25000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("x-goog-api-key", apiKey)
                }
                conn.outputStream.use { it.write(bodyJson.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val respStr = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() } ?: ""
                if (code in 200..299) {
                    val j = JSONObject(respStr)
                    val txt = j.optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                        ?.optJSONObject(0)
                        ?.optString("text", "")
                    if (!txt.isNullOrBlank()) return txt.trim()
                } else if (code != 404) {
                    return "Gagal ($code): ${respStr.take(180)}"
                }
            } catch (e: Exception) {
                return "Koneksi error: ${e.message}"
            }
        }
        return "Model AI tidak merespons. Coba cek API Key atau pakai Gemini Web."
    }

    private fun switchTab(idx: Int) {
        val changed = idx != currentTab
        currentTab = idx
        pageMonitor.visibility = if (idx == 0) View.VISIBLE else View.GONE
        pageMusic.visibility = if (idx == 1) View.VISIBLE else View.GONE
        pageGoogle.visibility = if (idx == 2) View.VISIBLE else View.GONE
        pageAi.visibility = if (idx == 3) View.VISIBLE else View.GONE

        stageView.visibility = if (idx == 0 || idx == 1) View.VISIBLE else View.GONE

        val dp = resources.displayMetrics.density
        val activeColors = listOf("#00E5FF", "#D946EF", "#00FF88", "#FFE600")
        tabBtns.forEachIndexed { i, b ->
            if (i == idx) {
                b.background = makeNeonBox(activeColors[i], activeColors[i], 8f, dp)
                b.setTextColor(Color.parseColor("#070913"))
            } else {
                b.background = makeNeonBox("#182040", "#2A345C", 8f, dp)
                b.setTextColor(Color.WHITE)
            }
        }
        if (changed) maybeShowInterstitial()
    }

    private fun makeNeonBox(bgHex: String, borderHex: String, radiusDp: Float, dp: Float) =
        GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            setStroke((1.4f * dp).toInt(), Color.parseColor(borderHex))
            cornerRadius = radiusDp * dp
        }

    private fun makeCard(bgHex: String, borderHex: String, dp: Float) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = makeNeonBox(bgHex, borderHex, 14f, dp)
        val p = (12 * dp).toInt()
        setPadding(p, p, p, p)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    private fun makeMono(hex: String, sp: Float) = TextView(this).apply {
        textSize = sp
        typeface = Typeface.MONOSPACE
        setTextColor(Color.parseColor(hex))
    }

    private fun makePillBtn(label: String, bgHex: String, txtHex: String, dp: Float, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 11.5f
            isAllCaps = false
            setTextColor(Color.parseColor(txtHex))
            background = makeNeonBox(bgHex, bgHex, 10f, dp)
            layoutParams = LinearLayout.LayoutParams(0, (38 * dp).toInt(), 1f).apply {
                setMargins((3 * dp).toInt(), 0, (3 * dp).toInt(), 0)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun fetchPoolStats() {
        tvWorkerSpeed.text = "WORKER POOL: Mengambil data..."
        thread {
            var im = 0.0; var bal = 0.0; var paid = 0.0
            var netH = 0; var pendCnt = 0; var matDone = 0; var matLeft: Int? = null
            var remoteMhs = 0.0; var ok = false

            try {
                if (poolMode == "VIPOR") {
                    httpGet("https://restapi.vipor.net/api/pools/vrsc/miners/$wallet")?.let {
                        val obj = JSONObject(it)
                        im = findJsonNum(obj, setOf("immature", "immaturebalance")) ?: 0.0
                        bal = findJsonNum(obj, setOf("balance", "pendingbalance")) ?: 0.0
                        paid = findJsonNum(obj, setOf("paid", "totalpaid")) ?: 0.0
                        val hr = findJsonNum(obj, setOf("hashrate")) ?: 0.0
                        remoteMhs = if (hr > 1000) hr / 1_000_000.0 else hr
                        ok = true
                    }
                    httpGet("https://restapi.vipor.net/api/pools/vrsc")?.let {
                        netH = (findJsonNum(JSONObject(it), setOf("blockheight", "height")) ?: 0.0).toInt()
                    }
                    httpGet("https://restapi.vipor.net/api/pools/vrsc/blocks")?.let {
                        if (netH > 0) {
                            val pend = extractPendingHeights(it, netH)
                            if (pend.isNotEmpty()) {
                                pendCnt = pend.size
                                matDone = (netH - pend.min()).coerceIn(0, 100)
                                matLeft = (100 - matDone).coerceIn(0, 100)
                            } else { matDone = 100; matLeft = 0 }
                        }
                    }
                } else {
                    httpGet("https://luckpool.net/verus/miner/$wallet")?.let {
                        val obj = JSONObject(it)
                        im = findJsonNum(obj, setOf("immature")) ?: 0.0
                        bal = findJsonNum(obj, setOf("balance")) ?: 0.0
                        paid = findJsonNum(obj, setOf("paid")) ?: 0.0
                        val hr = findJsonNum(obj, setOf("hashrates", "hashrate", "hashrateSols")) ?: 0.0
                        remoteMhs = if (hr > 100_000) hr / 1_000_000.0 else hr
                        ok = true
                    }
                    httpGet("https://luckpool.net/verus/network")?.let {
                        netH = (findJsonNum(JSONObject(it), setOf("height", "blocks")) ?: 0.0).toInt()
                    }
                    httpGet("https://luckpool.net/verus/blocks")?.let {
                        if (netH > 0) {
                            val pend = extractPendingHeights(it, netH)
                            if (pend.isNotEmpty()) {
                                pendCnt = pend.size
                                matDone = (netH - pend.min()).coerceIn(0, 100)
                                matLeft = (100 - matDone).coerceIn(0, 100)
                            } else { matDone = 100; matLeft = 0 }
                        }
                    }
                }
            } catch (_: Exception) {}

            handler.post {
                if (ok) {
                    tvBalances.text = String.format(
                        "TUNGGU: %.6f  |  SIAP: %.6f\nTERKIRIM: %.6f VRSC", im, bal, paid
                    )
                    if (lastPaid >= 0.0 && paid > lastPaid) {
                        stageView.flashUntil = System.currentTimeMillis() + 2500L
                        try { toneGen?.startTone(ToneGenerator.TONE_PROP_ACK, 250) } catch (_: Exception) {}
                    }
                    lastPaid = paid
                    stageView.hashrateMhs = if (remoteMhs > 0) remoteMhs else 1.5
                    tvWorkerSpeed.text = "POOL ($poolMode): Terhubung • Speed: %.2f MH/s".format(remoteMhs)
                } else {
                    tvWorkerSpeed.text = "POOL ($poolMode): Gagal ambil data (Cek internet)"
                }
                if (netH > 0) {
                    val leftTxt = when (matLeft) {
                        null -> "-- BLOK"
                        0 -> "MATANG 100%"
                        else -> "$matLeft BLOK LAGI ($matDone%)"
                    }
                    tvBlockInfo.text = "BLOK: #$netH | ANTRE: $pendCnt | SISA: $leftTxt"
                    pbBlock.progress = matDone
                }
            }
        }
    }

    private fun loadRadioStations(tag: String, query: String, forcedGenre: String) {
        tvMiniPlayer.text = "♪ Mengambil siaran radio Indonesia..."
        thread {
            var list = fetchIndonesianRadios(tag, query)
            if (list.isEmpty() && tag.isNotEmpty()) list = fetchIndonesianRadios("", tag)
            handler.post {
                if (list.isEmpty()) {
                    tvMiniPlayer.text = "♪ Radio tidak ditemukan / internet lambat."
                    return@post
                }
                val titles = list.map { it.first }.toTypedArray()
                AlertDialog.Builder(this)
                    .setTitle("Pilih Radio Indonesia ($forcedGenre)")
                    .setItems(titles) { _, which ->
                        val (name, streamUrl, tags) = list[which]
                        val finalGenre = if (forcedGenre == "AUTO") detectGenre("$query $name $tags") else forcedGenre
                        playMediaItem(MediaItem.fromUri(streamUrl), name, finalGenre)
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            }
        }
    }

    private fun openSearchRadioDialog() {
        val input = EditText(this).apply { hint = "Misal: dangdut, prambors, indie, koplo" }
        AlertDialog.Builder(this)
            .setTitle("Cari Radio / Genre Indonesia")
            .setView(input)
            .setPositiveButton("Cari") { _, _ ->
                val q = input.text.toString().trim()
                if (q.isNotEmpty()) loadRadioStations("", q, "AUTO")
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun playMediaItem(item: MediaItem, title: String, genre: String) {
        exoPlayer?.apply {
            setMediaItem(item)
            prepare()
            playWhenReady = true
        }
        stageView.genre = genre
        tvMiniPlayer.text = "♪ LIVE: $title [$genre]"
    }

    private fun stopMusic() {
        exoPlayer?.stop()
        stageView.genre = "IDLE"
        tvMiniPlayer.text = "♪ Musik dihentikan."
    }

    private fun openSettingsDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 10)
        }
        val etName = EditText(this).apply { setText(headerName); hint = "Nama Header" }
        val etWallet = EditText(this).apply { setText(wallet); hint = "Wallet VRSC (awalan R...)" }
        val etApiKey = EditText(this).apply {
            setText(geminiApiKey)
            hint = "Tempel Gemini API Key (aistudio.google.com)"
        }
        val spPool = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf("LuckPool (Tutup 31 Des 2026)", "Vipor.net Singapore (Aktif)")
            )
            setSelection(if (poolMode == "VIPOR") 1 else 0)
        }
        layout.addView(TextView(this).apply { text = "Nama Judul:" })
        layout.addView(etName)
        layout.addView(TextView(this).apply { text = "Alamat Wallet VRSC:" })
        layout.addView(etWallet)
        layout.addView(TextView(this).apply { text = "Pilih Pool yang Dipantau:" })
        layout.addView(spPool)
        layout.addView(TextView(this).apply { text = "Gemini API Key (Opsional untuk Chat Native):" })
        layout.addView(etApiKey)

        AlertDialog.Builder(this)
            .setTitle("Pengaturan Monitor & Google AI")
            .setView(layout)
            .setPositiveButton("Simpan") { _, _ ->
                headerName = etName.text.toString().ifBlank { headerName }
                val w = etWallet.text.toString().trim()
                if (w.startsWith("R") && w.length >= 30) wallet = w
                poolMode = if (spPool.selectedItemPosition == 1) "VIPOR" else "LUCKPOOL"
                geminiApiKey = etApiKey.text.toString().trim()
                savePrefs()
                tvHeader.text = headerName
                tvWalletStatus.text = "Pool: $poolMode • ${wallet.take(14)}..."
                fetchPoolStats()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun detectGenre(txt: String): String {
        val t = txt.lowercase()
        return when {
            listOf("dangdut", "koplo", "campursari", "tarling", "pantura").any { it in t } -> "DANGDUT"
            listOf("reggae", "ska", "dub", "rasta").any { it in t } -> "REGGAE"
            listOf("rock", "indie", "metal", "punk", "alternative").any { it in t } -> "ROCK"
            listOf("oldies", "lawas", "nostalgia", "kenangan", "80s", "90s", "jazz").any { it in t } -> "LAWAS"
            else -> "POP"
        }
    }

    private fun fetchIndonesianRadios(tag: String, name: String): List<Triple<String, String, String>> {
        val servers = listOf(
            "https://de1.api.radio-browser.info",
            "https://nl1.api.radio-browser.info",
            "https://at1.api.radio-browser.info"
        )
        val sb = StringBuilder("countrycode=ID&hidebroken=true&order=clickcount&reverse=true&limit=15")
        if (tag.isNotEmpty()) sb.append("&tag=").append(URLEncoder.encode(tag, "UTF-8"))
        if (name.isNotEmpty()) sb.append("&name=").append(URLEncoder.encode(name, "UTF-8"))

        for (srv in servers) {
            try {
                val raw = httpGet("$srv/json/stations/search?$sb") ?: continue
                val arr = JSONArray(raw)
                val out = mutableListOf<Triple<String, String, String>>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val sUrl = o.optString("url_resolved").ifEmpty { o.optString("url") }
                    val sName = o.optString("name", "Radio ID").trim()
                    val sTags = o.optString("tags", "").trim()
                    if (sUrl.startsWith("http")) out.add(Triple(sName, sUrl, sTags))
                }
                if (out.isNotEmpty()) return out
            } catch (_: Exception) {}
        }
        return emptyList()
    }

    private fun httpGet(urlStr: String): String? {
        return try {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 7000
                setRequestProperty("User-Agent", "AnryMonitorAPK/2.0")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else null
        } catch (_: Exception) { null }
    }

    private fun findJsonNum(obj: Any?, keys: Set<String>): Double? {
        when (obj) {
            is JSONObject -> {
                val it = obj.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    val v = obj.opt(k)
                    if (k.lowercase() in keys && (v is Number || v is String)) {
                        v.toString().toDoubleOrNull()?.let { return it }
                    }
                }
                val it2 = obj.keys()
                while (it2.hasNext()) {
                    findJsonNum(obj.opt(it2.next()), keys)?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until obj.length()) {
                    findJsonNum(obj.opt(i), keys)?.let { return it }
                }
            }
        }
        return null
    }

    private fun extractPendingHeights(rawJson: String, netH: Int): List<Int> {
        val res = mutableSetOf<Int>()
        val trimmed = rawJson.trim()
        val parsed: Any = if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed)

        fun walk(node: Any?, inPend: Boolean) {
            when (node) {
                is JSONObject -> {
                    val it = node.keys()
                    while (it.hasNext()) {
                        val k = it.next()
                        val v = node.opt(k)
                        if ("pending" in k.lowercase()) walk(v, true)
                        else if (k.lowercase() in setOf("blocks", "recentblocks")) walk(v, inPend)
                    }
                    val h = (findJsonNum(node, setOf("height", "blockheight", "block")) ?: 0.0).toInt()
                    if (h in 1_000_000..50_000_000) {
                        val st = node.optString("status", "").lowercase()
                        val prog = node.optDouble("confirmationProgress", 1.0)
                        val isPend = inPend || "pend" in st || prog < 1.0 || ((h > netH - 100) && h <= netH && st != "confirmed" && st != "paid")
                        if (isPend) res.add(h)
                    }
                }
                is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i), inPend)
                is String -> {
                    for (tok in node.split(":", ",", " ")) {
                        val num = tok.toIntOrNull()
                        if (num != null && num in (netH - 99)..netH && (inPend || num > netH - 100)) {
                            res.add(num)
                        }
                    }
                }
            }
        }
        walk(parsed, false)
        return res.toList()
    }

    private fun loadPrefs() {
        val p = getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        wallet = p.getString("wallet", wallet) ?: wallet
        poolMode = p.getString("pool", poolMode) ?: poolMode
        headerName = p.getString("header", headerName) ?: headerName
        geminiApiKey = p.getString("gemini_key", "") ?: ""
    }

    private fun savePrefs() {
        getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
            .putString("wallet", wallet)
            .putString("pool", poolMode)
            .putString("header", headerName)
            .putString("gemini_key", geminiApiKey)
            .apply()
    }

    override fun onPause() { adView?.pause(); super.onPause() }
    override fun onResume() { super.onResume(); adView?.resume() }
    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        exoPlayer?.release()
        adView?.destroy()
        try { toneGen?.release() } catch (_: Exception) {}
        super.onDestroy()
    }
}
