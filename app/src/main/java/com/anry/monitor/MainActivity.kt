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
import android.speech.tts.TextToSpeech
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
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    companion object {
        private const val ADMOB_BANNER_ID = "ca-app-pub-3756356853207336/2258873260"
        private const val ADMOB_INTERSTITIAL_ID = "ca-app-pub-3756356853207336/2810225967"
        private const val PREF_NAME = "radar_crypto_bang_arie_prefs"
    }

    private val handler = Handler(Looper.getMainLooper())
    private var exoPlayer: ExoPlayer? = null
    private var adView: AdView? = null
    private var interstitialAd: InterstitialAd? = null
    private var lastInterstitialAt = 0L
    private var toneGen: ToneGenerator? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private lateinit var tvHeader: TextView
    private lateinit var tvMiniPlayer: TextView
    private lateinit var stageView: RgbStageView

    private lateinit var pageRadar: ScrollView
    private lateinit var pageMusic: ScrollView
    private lateinit var pageGoogle: LinearLayout
    private lateinit var pageAi: LinearLayout
    private val tabBtns = mutableListOf<Button>()
    private var currentTab = 0

    // Radar Indodax Views
    private lateinit var tvRadarInfo: TextView
    private lateinit var tvAdviceBody: TextView
    private lateinit var radarPosLayout: LinearLayout
    private lateinit var radarListLayout: LinearLayout
    private val modeBtns = mutableListOf<Button>()
    private val filterBtns = mutableListOf<Button>()
    private var radarScanning = false
    private var lastScanAt = 0L
    private var lastSpeechSummary = "Belum ada hasil scan market Indodax. Tekan tombol Scan terlebih dahulu."

    // Google & AI Views
    private lateinit var wvGoogle: WebView
    private lateinit var etGoogleQuery: EditText
    private lateinit var wvGeminiWeb: WebView
    private lateinit var aiChatContainer: LinearLayout
    private lateinit var aiChatHistoryLayout: LinearLayout
    private lateinit var aiChatScroll: ScrollView
    private lateinit var etAiPrompt: EditText
    private lateinit var btnAiModeChat: Button
    private lateinit var btnAiModeWeb: Button

    // Preferensi Tersimpan
    private var headerName = "★ RADAR CRYPTO INDODAX BANG ARIE ★"
    private var tradingMode = "SWING"      // SCALP (15m), SWING (60m), TREND (240m)
    private var coinFilter = "LIQUID"      // LIQUID, POTENTIAL, BLUECHIP, GAINERS
    private var minVolIdr = 1_500_000_000.0
    private var autoRefreshSec = 60
    private var soundAlert = true
    private var autoVoiceOnScan = true
    private var geminiApiKey = ""
    private var indodaxPosJson = "[]"

    private val memeCoins = setOf(
        "PEPE", "SHIB", "DOGE", "FLOKI", "BONK", "WIF", "FARTCOIN",
        "JELLYJELLY", "TRUMP", "PENGU", "MEME", "BABYDOGE", "PNUT", "BOME", "POPCAT", "NEIRO", "TURBO"
    )
    private val bluechipCoins = setOf(
        "BTC", "ETH", "SOL", "BNB", "XRP", "ADA", "DOGE", "LINK", "AVAX", "TRX", "TON", "SUI"
    )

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
            handler.postDelayed(this, 33)
        }
    }

    private val autoRadarRunnable = object : Runnable {
        override fun run() {
            if (autoRefreshSec > 0 && !radarScanning) {
                val now = System.currentTimeMillis()
                if (now - lastScanAt >= autoRefreshSec * 1000L) {
                    scanIndodaxMarket(manualTrigger = false)
                }
            }
            handler.postDelayed(this, 10_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadPrefs()
        lastInterstitialAt = System.currentTimeMillis()

        try { toneGen = ToneGenerator(AudioManager.STREAM_MUSIC, 65) } catch (_: Exception) {}

        // Inisialisasi Suara Bahasa Indonesia (Text-to-Speech)
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val res = tts?.setLanguage(Locale("id", "ID"))
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.setLanguage(Locale.getDefault())
                }
                tts?.setSpeechRate(0.95f)
                ttsReady = true
            }
        }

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

        // Top Bar Header
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = makeNeonBox("#0F152B", "#FFE600", 0f, dp)
            setPadding((8 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt())
        }
        tvHeader = TextView(this).apply {
            text = headerName
            textSize = 14.5f
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(Color.parseColor("#FFE600"))
            gravity = Gravity.CENTER
        }
        tvMiniPlayer = TextView(this).apply {
            text = "♪ Musik: Belum diputar (Buka tab 🎵 Musik)"
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#D946EF"))
            gravity = Gravity.CENTER
            setPadding(0, (2 * dp).toInt(), 0, (6 * dp).toInt())
        }
        topBar.addView(tvHeader)
        topBar.addView(tvMiniPlayer)

        val tabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val tabLabels = listOf("📈 Radar", "🎵 Musik", "🔍 Google", "🤖 AI")
        tabLabels.forEachIndexed { idx, lbl ->
            val b = Button(this).apply {
                text = lbl
                textSize = 11f
                isAllCaps = false
                setPadding(2, 0, 2, 0)
                layoutParams = LinearLayout.LayoutParams(0, (36 * dp).toInt(), 1f).apply {
                    setMargins((2 * dp).toInt(), 0, (2 * dp).toInt(), 0)
                }
                setOnClickListener { switchTab(idx) }
            }
            tabBtns.add(b)
            tabRow.addView(b)
        }
        val btnSetTop = Button(this).apply {
            text = "⚙️"
            textSize = 13f
            setPadding(0, 0, 0, 0)
            background = makeNeonBox("#252D4D", "#D946EF", 8f, dp)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams((42 * dp).toInt(), (36 * dp).toInt()).apply {
                leftMargin = (3 * dp).toInt()
            }
            setOnClickListener { openSettingsDialog() }
        }
        tabRow.addView(btnSetTop)
        topBar.addView(tabRow)
        root.addView(topBar)

        val middleContainer = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }

        buildRadarPage(dp)
        buildMusicPage(dp)
        buildGooglePage(dp)
        buildAiPage(dp)

        middleContainer.addView(pageRadar)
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
        scanIndodaxMarket(manualTrigger = false)
        handler.post(animRunnable)
        handler.postDelayed(autoRadarRunnable, 10_000)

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

    private fun speakAdvice(text: String) {
        if (!ttsReady) {
            Toast.makeText(this, "Suara sedang disiapkan...", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "radar_${System.currentTimeMillis()}")
        } catch (_: Exception) {}
    }

    private fun stopSpeech() {
        try { tts?.stop() } catch (_: Exception) {}
    }

    private fun loadInterstitial() {
        try {
            InterstitialAd.load(
                this, ADMOB_INTERSTITIAL_ID, AdRequest.Builder().build(),
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        interstitialAd = ad
                        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                            override fun onAdDismissedFullScreenContent() {
                                interstitialAd = null; loadInterstitial()
                            }
                            override fun onAdFailedToShowFullScreenContent(err: AdError) {
                                interstitialAd = null
                            }
                        }
                    }
                    override fun onAdFailedToLoad(err: LoadAdError) { interstitialAd = null }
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

    // ================= TAB 1: RADAR, SARAN, BERITA & RESIKO =================
    private fun buildRadarPage(dp: Float) {
        pageRadar = ScrollView(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (9 * dp).toInt()
            setPadding(p, p, p, p)
        }

        val ctrlCard = makeCard("#11162E", "#00E5FF", dp)
        ctrlCard.addView(makeMono("#FFE600", 11.5f).apply {
            text = "PILIHAN TRADING (TIMEFRAME & STRATEGI)"
        })

        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (4 * dp).toInt(), 0, (6 * dp).toInt())
        }
        val modes = listOf("⚡Scalp 15m" to "SCALP", "📊Swing 1J" to "SWING", "🚀Tren 4J" to "TREND")
        modes.forEach { (lbl, key) ->
            val b = makePillBtn(lbl, "#182040", "#FFFFFF", dp) {
                tradingMode = key; savePrefs(); refreshFilterStyles(dp)
                scanIndodaxMarket(manualTrigger = true)
            }
            modeBtns.add(b); modeRow.addView(b)
        }
        ctrlCard.addView(modeRow)

        ctrlCard.addView(makeMono("#00E5FF", 11.5f).apply {
            text = "PILIHAN KATEGORI KOIN BERPOTENSI"
        })
        val fRow1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (4 * dp).toInt(), 0, (4 * dp).toInt())
        }
        listOf("🔥Terlikuid" to "LIQUID", "🟢Potensi Beli" to "POTENTIAL").forEach { (lbl, key) ->
            val b = makePillBtn(lbl, "#182040", "#FFFFFF", dp) {
                coinFilter = key; refreshFilterStyles(dp); scanIndodaxMarket(manualTrigger = true)
            }
            filterBtns.add(b); fRow1.addView(b)
        }
        val fRow2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, (6 * dp).toInt())
        }
        listOf("💎Bluechip" to "BLUECHIP", "🚀Top Gainers" to "GAINERS").forEach { (lbl, key) ->
            val b = makePillBtn(lbl, "#182040", "#FFFFFF", dp) {
                coinFilter = key; refreshFilterStyles(dp); scanIndodaxMarket(manualTrigger = true)
            }
            filterBtns.add(b); fRow2.addView(b)
        }
        ctrlCard.addView(fRow1); ctrlCard.addView(fRow2)

        val actionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actionRow.addView(makePillBtn("🔄 Scan", "#00E5FF", "#070913", dp) { scanIndodaxMarket(manualTrigger = true) })
        actionRow.addView(makePillBtn("🔎 Cek Koin", "#FFE600", "#070913", dp) { openSingleCoinCheckDialog() })
        actionRow.addView(makePillBtn("➕ Catat Beli", "#00FF88", "#070913", dp) { openAddIndodaxPosDialog("", 0.0) })
        actionRow.addView(makePillBtn("⚙️ Atur", "#D946EF", "#FFFFFF", dp) { openSettingsDialog() })
        ctrlCard.addView(actionRow)

        tvRadarInfo = makeMono("#9CA3AF", 11f).apply {
            text = "Data resmi Indodax • Analisa teknikal & berita, bukan jaminan profit."
            setPadding(0, (6 * dp).toInt(), 0, 0)
        }
        ctrlCard.addView(tvRadarInfo)
        col.addView(ctrlCard)

        // PANEL SARAN, KOIN BERMASALAH & PENJELASAN RESIKO (TEKS + SUARA)
        val adviceCard = makeCard("#121A2B", "#00FF88", dp).apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = (8 * dp).toInt()
        }
        adviceCard.addView(makeMono("#00FF88", 12.5f).apply {
            text = "🧠 SARAN, BERITA & RESIKO (TEKS + SUARA)"
        })
        val voiceRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (5 * dp).toInt(), 0, (6 * dp).toInt())
        }
        voiceRow.addView(makePillBtn("🔊 Bacakan Saran", "#00FF88", "#070913", dp) { speakAdvice(lastSpeechSummary) })
        voiceRow.addView(makePillBtn("🔇 Stop Suara", "#FF3B5C", "#FFFFFF", dp) { stopSpeech() })
        adviceCard.addView(voiceRow)

        tvAdviceBody = makeMono("#E5E7EB", 11.5f).apply {
            text = "Menunggu hasil scan untuk memeriksa berita koin bermasalah, saran koin sehat, dan penjelasannya..."
        }
        adviceCard.addView(tvAdviceBody)
        col.addView(adviceCard)

        radarPosLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * dp).toInt() }
        }
        col.addView(radarPosLayout)

        radarListLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * dp).toInt() }
        }
        col.addView(radarListLayout)

        refreshFilterStyles(dp)
        pageRadar.addView(col)
    }

    private fun refreshFilterStyles(dp: Float) {
        val mKeys = listOf("SCALP", "SWING", "TREND")
        modeBtns.forEachIndexed { i, b ->
            val active = mKeys[i] == tradingMode
            b.background = makeNeonBox(if (active) "#FFE600" else "#182040", "#FFE600", 8f, dp)
            b.setTextColor(if (active) Color.parseColor("#070913") else Color.WHITE)
        }
        val fKeys = listOf("LIQUID", "POTENTIAL", "BLUECHIP", "GAINERS")
        filterBtns.forEachIndexed { i, b ->
            val active = fKeys[i] == coinFilter
            b.background = makeNeonBox(if (active) "#00FF88" else "#182040", "#00FF88", 8f, dp)
            b.setTextColor(if (active) Color.parseColor("#070913") else Color.WHITE)
        }
    }

    private fun getTfParams(): Triple<String, Int, Int> {
        return when (tradingMode) {
            "SCALP" -> Triple("15", 5, 13)
            "TREND" -> Triple("240", 9, 21)
            else    -> Triple("60", 9, 21)
        }
    }

    private fun getDefaultTpSl(): Pair<Double, Double> {
        return when (tradingMode) {
            "SCALP" -> 2.5 to 1.5
            "TREND" -> 8.0 to 4.0
            else    -> 5.0 to 3.0
        }
    }

    private fun fetchCoinNewsRisk(coin: String): Triple<String, String, List<String>> {
        // Returns: (status "NEGATIF"|"POSITIF"|"NETRAL", ringkasan alasan, list judul berita)
        val q = URLEncoder.encode("$coin crypto", "UTF-8")
        val urls = listOf(
            "https://news.google.com/rss/search?q=$q&hl=id&gl=ID&ceid=ID:id",
            "https://news.google.com/rss/search?q=$q&hl=en-US&gl=US&ceid=US:en"
        )
        val negKeywords = mapOf(
            "lawsuit" to "gugatan hukum", "sue" to "tuntutan hukum", "court" to "sengketa pengadilan",
            "tax" to "isu pajak", "estate" to "pelepasan warisan", "unlock" to "jadwal token unlock besar",
            "hack" to "isu peretasan", "exploit" to "celah keamanan", "delist" to "ancaman delisting",
            "plunge" to "tekanan jual tajam", "crash" to "kejatuhan harga", "drop" to "penurunan tajam",
            "dump" to "aksi jual besar", "bankrupt" to "kebangkrutan", "scam" to "indikasi penipuan",
            "fraud" to "kecurangan", "anjlok" to "penurunan tajam", "gugatan" to "gugatan hukum",
            "sidang" to "proses sidang", "peretasan" to "isu peretasan", "sengketa" to "sengketa"
        )
        val posKeywords = listOf(
            "surge", "rally", "etf", "partnership", "upgrade", "launch",
            "approve", "adoption", "breakout", "bullish", "naik", "menguat", "rebound", "adopsi"
        )

        val titles = mutableListOf<String>()
        val reasons = mutableSetOf<String>()
        var negScore = 0
        var posScore = 0

        for (u in urls) {
            val xml = httpGet(u) ?: continue
            val matches = Regex("<item>.*?<title>(.*?)</title>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)).findAll(xml)
            for (m in matches) {
                val t = m.groupValues[1]
                    .replace("<![CDATA[", "").replace("]]>", "")
                    .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
                    .trim()
                if (t.isNotEmpty() && t !in titles) {
                    titles.add(t)
                    val tl = t.lowercase()
                    for ((kw, indoReason) in negKeywords) {
                        if (kw in tl) { negScore++; reasons.add(indoReason) }
                    }
                    if (posKeywords.any { it in tl }) posScore++
                }
                if (titles.size >= 4) break
            }
            if (titles.size >= 4) break
        }

        val status = when {
            negScore > 0 && negScore >= posScore -> "NEGATIF"
            posScore > negScore -> "POSITIF"
            else -> "NETRAL"
        }
        val reasonTxt = if (reasons.isNotEmpty()) reasons.take(3).joinToString(", ") else "tidak ada isu negatif menonjol"
        return Triple(status, reasonTxt, titles.take(2))
    }

    private fun buildRiskProfile(coin: String, rsi: Double, chg24: Double, vol: Double, spread: Double, newsStatus: String): String {
        val tags = mutableListOf<String>()
        if (coin in memeCoins) tags.add("KOIN MEME (Volatilitas Ekstrem, bisa naik/turun mendadak 20-50%)")
        if (newsStatus == "NEGATIF") tags.add("ADA BERITA NEGATIF")
        if (chg24 <= -10.0) tags.add("Jatuh tajam 24 jam (jangan asal tangkap pisau jatuh)")
        if (rsi >= 68.0) tags.add("Sudah jenuh beli / rawan koreksi pucuk")
        if (spread > 0.8) tags.add("Spread lebar (${String.format(Locale.US, "%.2f%%", spread)})")
        if (vol < 2_000_000_000.0) tags.add("Volume relatif tipis")
        if (tags.isEmpty()) {
            return if (coin in bluechipCoins) "Resiko Relatif Terukur (Bluechip likuid, tetap jaga Stop Loss)"
                   else "Resiko Menengah (Tetap wajib pasang batas Stop Loss)"
        }
        return tags.joinToString(" • ")
    }

    private fun scanIndodaxMarket(manualTrigger: Boolean) {
        if (radarScanning) return
        radarScanning = true
        lastScanAt = System.currentTimeMillis()
        tvRadarInfo.text = "Memindai market Indodax & memeriksa berita koin..."

        thread {
            val dp = resources.displayMetrics.density
            val rows = mutableListOf<Map<String, Any>>()
            var tickersObj: JSONObject? = null
            var errMsg = ""
            val (tfParam, fastP, slowP) = getTfParams()

            val adviceTextSb = StringBuilder()
            val speechSb = StringBuilder()
            var urgentTpSlHit = false
            val urgentSpeechSb = StringBuilder()

            try {
                val sumRaw = httpGet("https://indodax.com/api/summaries")
                if (sumRaw == null) {
                    errMsg = "Gagal terhubung ke API Indodax."
                } else {
                    val sumJson = JSONObject(sumRaw)
                    tickersObj = sumJson.optJSONObject("tickers")
                    val p24 = sumJson.optJSONObject("prices_24h")
                    val skip = setOf("usdt", "usdc", "dai", "busd", "tusd", "idk")

                    data class Cand(
                        val pair: String, val coin: String, val last: Double,
                        val high: Double, val low: Double, val vol: Double,
                        val chg24: Double, val pos24: Double, val spread: Double
                    )
                    val candList = mutableListOf<Cand>()

                    if (tickersObj != null) {
                        val keys = tickersObj.keys()
                        while (keys.hasNext()) {
                            val pair = keys.next()
                            if (!pair.endsWith("_idr")) continue
                            val coin = pair.removeSuffix("_idr")
                            if (coin in skip) continue
                            if (coinFilter == "BLUECHIP" && coin.uppercase() !in bluechipCoins) continue

                            val info = tickersObj.optJSONObject(pair) ?: continue
                            val last = info.optString("last", "0").toDoubleOrNull() ?: 0.0
                            val high = info.optString("high", "0").toDoubleOrNull() ?: 0.0
                            val low  = info.optString("low", "0").toDoubleOrNull() ?: 0.0
                            val buy  = info.optString("buy", "0").toDoubleOrNull() ?: 0.0
                            val sell = info.optString("sell", "0").toDoubleOrNull() ?: 0.0
                            val vol  = info.optString("vol_idr", "0").toDoubleOrNull() ?: 0.0

                            if (last <= 0.0) continue
                            if (coinFilter != "BLUECHIP" && vol < minVolIdr) continue
                            val spread = (sell - buy) / last * 100.0
                            if (spread > 1.5) continue

                            val old24 = p24?.optString(pair.replace("_", ""), last.toString())?.toDoubleOrNull() ?: last
                            val chg24 = if (old24 > 0.0) (last - old24) / old24 * 100.0 else 0.0
                            val pos24 = if (high > low) (last - low) / (high - low) * 100.0 else 50.0
                            candList.add(Cand(pair, coin.uppercase(), last, high, low, vol, chg24, pos24, spread))
                        }
                    }

                    if (coinFilter == "GAINERS") candList.sortByDescending { it.chg24 }
                    else candList.sortByDescending { it.vol }

                    val targetLimit = if (coinFilter == "POTENTIAL") 18 else 12
                    val topCands = candList.take(targetLimit)
                    val nowSec = System.currentTimeMillis() / 1000L
                    val frmSec = nowSec - (tfParam.toLong() * 60L * 80L)

                    for (c in topCands) {
                        val closes = fetchIndodaxCandles(c.pair, tfParam, frmSec, nowSec)
                        if (closes.size < slowP + 2) continue
                        val rsi = calcRsi(closes, 14)
                        val emaF = calcEma(closes, fastP)
                        val emaS = calcEma(closes, slowP)
                        val prevF = calcEma(closes.dropLast(1), fastP)
                        val prevS = calcEma(closes.dropLast(1), slowP)

                        var sig = "TUNGGU"
                        var sigHex = "#9CA3AF"
                        var score = 0
                        val buyRsiCut = if (tradingMode == "SCALP") 32.0 else 36.0
                        if (rsi <= buyRsiCut && c.pos24 <= 40.0) {
                            sig = "AREA BELI"; sigHex = "#00FF88"; score = 3
                        } else if ((prevF <= prevS && emaF > emaS && rsi < 62.0) || (emaF > emaS && rsi in 42.0..58.0 && c.chg24 > 0.5)) {
                            sig = "TREN NAIK"; sigHex = "#00E5FF"; score = 2
                        } else if (rsi >= 68.0 || c.pos24 >= 90.0) {
                            sig = "AREA JUAL"; sigHex = "#FF3B5C"; score = 1
                        }

                        if (coinFilter == "POTENTIAL" && score < 2) continue

                        rows.add(
                            mapOf(
                                "pair" to c.pair, "coin" to c.coin, "last" to c.last,
                                "high" to c.high, "low" to c.low, "vol" to c.vol,
                                "spread" to c.spread, "chg24" to c.chg24, "rsi" to rsi,
                                "sig" to sig, "hex" to sigHex, "score" to score, "pos24" to c.pos24
                            )
                        )
                    }
                    if (coinFilter != "GAINERS") {
                        rows.sortWith(compareByDescending<Map<String, Any>> { it["score"] as Int }
                            .thenBy { abs(50.0 - (it["rsi"] as Double)) })
                    }

                    // 1. Cek Berita & Resiko untuk Posisi Koin User (misal ONDO)
                    val posArr = try { JSONArray(indodaxPosJson) } catch (_: Exception) { JSONArray() }
                    val userCoins = mutableSetOf<String>()
                    for (i in 0 until posArr.length()) {
                        val p = posArr.getJSONObject(i)
                        val uc = p.optString("coin").uppercase()
                        val pair = p.optString("pair")
                        val buyP = p.optDouble("buy", 0.0)
                        val tp = p.optDouble("tp", 5.0)
                        val sl = p.optDouble("sl", 3.0)
                        val cur = tickersObj?.optJSONObject(pair)?.optString("last", "0")?.toDoubleOrNull() ?: 0.0
                        if (uc.isNotEmpty()) userCoins.add(uc)
                        if (cur > 0 && buyP > 0) {
                            val pnl = (cur - buyP) / buyP * 100.0
                            if (pnl >= tp) {
                                urgentTpSlHit = true
                                urgentSpeechSb.append("Perhatian Bang Arie! Koin $uc sudah mencapai target untung sebesar ${String.format(Locale.US, "%.1f", pnl)} persen. Silakan pertimbangkan ambil profit. ")
                            } else if (pnl <= -sl) {
                                urgentTpSlHit = true
                                urgentSpeechSb.append("Peringatan! Koin $uc menyentuh batas rugi minus ${String.format(Locale.US, "%.1f", abs(pnl))} persen. ")
                            }
                        }
                    }

                    if (userCoins.isNotEmpty()) {
                        adviceTextSb.append("⚠️ PANTAUAN BERITA POSISI ANDA:\n")
                        for (uc in userCoins.take(3)) {
                            val (nStatus, nReason, headlines) = fetchCoinNewsRisk(uc)
                            if (nStatus == "NEGATIF") {
                                adviceTextSb.append("• $uc [WASPADA BERITA NEGATIF]: Terdeteksi $nReason.\n")
                                headlines.firstOrNull()?.let { adviceTextSb.append("  Berita: \"${it.take(68)}...\"\n") }
                                adviceTextSb.append("  Saran & Resiko: Jangan terburu-buru tambah modal sebelum isu mereda. Jika harga jebol batas support, resiko turun lebih dalam.\n")
                                speechSb.append("Peringatan untuk koin $uc milik Anda. Saat ini terdeteksi berita negatif berupa $nReason. Sebaiknya jangan terburu-buru menambah modal sebelum tren membaik, dan tetap waspadai risiko penurunan lanjutan. ")
                            } else if (nStatus == "POSITIF") {
                                adviceTextSb.append("• $uc [BERITA POSITIF]: Terdeteksi sentimen bagus. Tetap jaga target TP/SL.\n")
                                speechSb.append("Berita untuk koin $uc terlihat cukup positif, namun tetap disiplin jaga target jual dan batas rugi Anda. ")
                            } else {
                                adviceTextSb.append("• $uc [BERITA NETRAL]: Tidak ada isu besar terdeteksi. Pantau pergerakan Bitcoin.\n")
                                speechSb.append("Berita untuk koin $uc terpantau netral. ")
                            }
                        }
                    }

                    // 2. Pilih Kandidat Koin Teknikal Bagus & Cek Berita + Resiko
                    val candidates = rows.filter { (it["score"] as Int) >= 2 }
                    val bestSafe = candidates.firstOrNull { (it["coin"] as String) !in memeCoins } ?: candidates.firstOrNull()

                    if (bestSafe != null) {
                        val bc = bestSafe["coin"] as String
                        val bp = bestSafe["last"] as Double
                        val brsi = bestSafe["rsi"] as Double
                        val bsig = bestSafe["sig"] as String
                        val bvol = bestSafe["vol"] as Double
                        val bspr = bestSafe["spread"] as Double
                        val bchg = bestSafe["chg24"] as Double
                        val (bNews, bReason, _) = fetchCoinNewsRisk(bc)
                        val riskTxt = buildRiskProfile(bc, brsi, bchg, bvol, bspr, bNews)

                        adviceTextSb.append("\n💡 KOIN POTENSIAL TERPILIH SAAT INI:\n")
                        adviceTextSb.append("• $bc (Rp ${fmtRp(bp)}) -> Status: $bsig | RSI: ${brsi.roundToInt()}\n")
                        adviceTextSb.append("• Berita: $bNews ($bReason)\n")
                        adviceTextSb.append("• Resiko: $riskTxt\n")

                        if (bNews == "NEGATIF") {
                            adviceTextSb.append("• Saran: Tahan dulu! Teknikal menarik tapi ada berita negatif.\n")
                            speechSb.append("Kandidat teratas $bc sedang di $bsig, tetapi terdeteksi berita negatif $bReason, jadi sebaiknya tahan dulu dan waspadai resikonya. ")
                        } else if (bc in memeCoins) {
                            adviceTextSb.append("• Saran: $bc adalah koin meme. Bisa dipakai modal kecil saja dengan Stop Loss ketat!\n")
                            speechSb.append("Koin yang sedang di posisi $bsig adalah $bc di harga ${bp.roundToInt()} rupiah. Namun hati-hati, $bc adalah koin meme dengan risiko fluktuasi ekstrem. Gunakan modal kecil saja dan wajib pasang batas rugi ketat. ")
                        } else {
                            adviceTextSb.append("• Saran: Kondisi teknikal sehat (vol Rp ${fmtRp(bvol)}). Tetap gunakan uang dingin & Stop Loss!\n")
                            speechSb.append("Koin yang secara teknikal paling menarik saat ini adalah $bc dengan status $bsig, RSI ${brsi.roundToInt()}, di harga ${bp.roundToInt()} rupiah, dan berita terpantau $bNews. Ingat, ini bukan jaminan pasti untung, tetap gunakan uang dingin dan pasang batas rugi. ")
                        }
                    } else {
                        adviceTextSb.append("\n💡 KOIN POTENSIAL:\n• Belum ada koin yang masuk zona beli sehat saat ini. Lebih aman menunggu (Wait & See) daripada memaksakan beli di harga nanggung.\n")
                        speechSb.append("Saat ini belum ada koin dengan sinyal beli yang benar-benar sehat. Lebih baik menunggu peluang yang lebih aman daripada memaksakan masuk pasar. ")
                    }

                    // 3. Tandai koin berisiko tinggi (meme / jatuh tajam) di daftar
                    val riskyInList = rows.filter {
                        val cn = it["coin"] as String
                        val ch = it["chg24"] as Double
                        cn in memeCoins || ch <= -10.0
                    }.map { it["coin"] as String }
                    if (riskyInList.isNotEmpty()) {
                        adviceTextSb.append("\n🔥 KOIN RESIKO TINGGI DI DAFTAR: ${riskyInList.joinToString(", ")} (volatil / pergerakan liar).")
                    }
                }
            } catch (e: Exception) {
                errMsg = "Error: ${e.message}"
            }

            handler.post {
                radarScanning = false
                if (errMsg.isNotEmpty()) {
                    tvRadarInfo.text = errMsg
                    return@post
                }

                val (tpSug, slSug) = getDefaultTpSl()
                tvRadarInfo.text = "Mode $tradingMode (${tfParam}m) • TP:${tpSug}% SL:${slSug}% • ${rows.size} koin"
                tvAdviceBody.text = adviceTextSb.toString().trim()
                lastSpeechSummary = speechSb.toString().trim()

                // Render Posisi Beli Bang Arie
                radarPosLayout.removeAllViews()
                val posArr = try { JSONArray(indodaxPosJson) } catch (_: Exception) { JSONArray() }
                var triggerTone = false
                if (posArr.length() > 0 && tickersObj != null) {
                    val pCard = makeCard("#17132B", "#D946EF", dp)
                    pCard.addView(makeMono("#D946EF", 12.5f).apply {
                        text = "POSISI SAYA (KETUK UTK HAPUS)"
                    })

                    for (i in 0 until posArr.length()) {
                        val p = posArr.getJSONObject(i)
                        val coin = p.optString("coin")
                        val pair = p.optString("pair")
                        val buyP = p.optDouble("buy", 0.0)
                        val tp = p.optDouble("tp", 5.0)
                        val sl = p.optDouble("sl", 3.0)
                        val cur = tickersObj.optJSONObject(pair)?.optString("last", "0")?.toDoubleOrNull() ?: 0.0
                        if (cur > 0 && buyP > 0) {
                            val pnl = (cur - buyP) / buyP * 100.0
                            val (aksi, aCol) = when {
                                pnl >= tp -> { triggerTone = true; "JUAL (TP!)" to "#00FF88" }
                                pnl <= -sl -> { triggerTone = true; "CUT LOSS!" to "#FF3B5C" }
                                else -> "TAHAN" to "#FFE600"
                            }
                            pCard.addView(makeMono(aCol, 11.5f).apply {
                                text = String.format(
                                    Locale.US,
                                    "%s | Beli:%s Kini:%s (%+.2f%%) -> %s",
                                    coin, fmtRp(buyP), fmtRp(cur), pnl, aksi
                                )
                                setPadding(0, (4 * dp).toInt(), 0, (4 * dp).toInt())
                                setOnClickListener { confirmRemovePosition(i, coin) }
                            })
                        }
                    }
                    radarPosLayout.addView(pCard)
                }

                // Render Daftar Koin Hasil Scan
                radarListLayout.removeAllViews()
                for (r in rows) {
                    val coin = r["coin"] as String
                    val last = r["last"] as Double
                    val low  = r["low"] as Double
                    val high = r["high"] as Double
                    val chg = r["chg24"] as Double
                    val rsi = r["rsi"] as Double
                    val sig = r["sig"] as String
                    val hex = r["hex"] as String
                    val riskTag = if (coin in memeCoins) " [MEME!]" else if (coin in bluechipCoins) " [BLUECHIP]" else ""
                    if (sig == "AREA BELI" || sig == "TREN NAIK") triggerTone = true

                    val rowCard = makeCard("#11162E", hex, dp).apply {
                        (layoutParams as LinearLayout.LayoutParams).bottomMargin = (6 * dp).toInt()
                        setOnClickListener { openCoinDetailAction(coin, last, sig, rsi, chg, low, high) }
                    }
                    rowCard.addView(makeMono(hex, 13f).apply {
                        text = String.format(Locale.US, "%-5s Rp %-9s | %s%s", coin, fmtRp(last), sig, riskTag)
                    })
                    val chgTxt = String.format(Locale.US, "%+.1f%%", chg)
                    rowCard.addView(makeMono("#9CA3AF", 11f).apply {
                        text = "24J: $chgTxt | RSI:${rsi.roundToInt()} | Ketuk utk Berita & Catat"
                    })
                    radarListLayout.addView(rowCard)
                }

                stageView.hashrateMhs = (rows.count { (it["score"] as Int) >= 2 } + 1).toDouble()
                if (triggerTone && soundAlert) {
                    try { toneGen?.startTone(ToneGenerator.TONE_PROP_BEEP, 220) } catch (_: Exception) {}
                }
                if (autoVoiceOnScan) {
                    if (manualTrigger) {
                        speakAdvice(lastSpeechSummary)
                    } else if (urgentTpSlHit) {
                        speakAdvice(urgentSpeechSb.toString())
                    }
                }
            }
        }
    }

    private fun openCoinDetailAction(coin: String, price: Double, sig: String, rsi: Double, chg: Double, low: Double, high: Double) {
        Toast.makeText(this, "Mengecek berita & resiko $coin...", Toast.LENGTH_SHORT).show()
        thread {
            val (nStatus, nReason, headlines) = fetchCoinNewsRisk(coin)
            val riskDesc = buildRiskProfile(coin, rsi, chg, 2_000_000_000.0, 0.2, nStatus)
            val newsBlock = if (headlines.isNotEmpty()) headlines.joinToString("\n• ", prefix = "• ") else "Tidak ada berita menonjol."
            val fullMsg = "Harga: Rp ${fmtRp(price)} | Sinyal: $sig\n" +
                          "RSI-14: ${rsi.roundToInt()} | Low: ${fmtRp(low)} | High: ${fmtRp(high)}\n\n" +
                          "Status Berita: $nStatus ($nReason)\n$newsBlock\n\n" +
                          "Analisa Resiko:\n$riskDesc"
            val spoken = "Analisa koin $coin di harga ${price.roundToInt()} rupiah. Sinyal saat ini $sig dengan RSI ${rsi.roundToInt()}. Status berita $nStatus, $nReason. Catatan resiko: $riskDesc."

            handler.post {
                AlertDialog.Builder(this)
                    .setTitle("Detail & Berita $coin")
                    .setMessage(fullMsg)
                    .setPositiveButton("Catat Beli") { _, _ -> openAddIndodaxPosDialog(coin, price) }
                    .setNeutralButton("🔊 Bacakan") { _, _ -> speakAdvice(spoken) }
                    .setNegativeButton("Tutup", null)
                    .show()
            }
        }
    }

    private fun openSingleCoinCheckDialog() {
        val input = EditText(this).apply { hint = "Ketik simbol koin (misal: ONDO, BTC, DOGE, PEPE)" }
        AlertDialog.Builder(this)
            .setTitle("Cek Analisa, Berita & Resiko Koin")
            .setView(input)
            .setPositiveButton("Analisa") { _, _ ->
                val sym = input.text.toString().trim().uppercase()
                if (sym.isEmpty()) return@setPositiveButton
                tvRadarInfo.text = "Menganalisa & cek berita ${sym}_IDR..."
                thread {
                    val (tfParam, fastP, slowP) = getTfParams()
                    var msg = "Koin $sym tidak ditemukan di pasar IDR Indodax."
                    var spoken = "Koin $sym tidak ditemukan."
                    var lastPrice = 0.0
                    try {
                        val raw = httpGet("https://indodax.com/api/ticker/${sym.lowercase()}_idr")
                        if (raw != null) {
                            val tk = JSONObject(raw).optJSONObject("ticker")
                            if (tk != null) {
                                lastPrice = tk.optString("last", "0").toDoubleOrNull() ?: 0.0
                                val high = tk.optString("high", "0").toDoubleOrNull() ?: 0.0
                                val low  = tk.optString("low", "0").toDoubleOrNull() ?: 0.0
                                val buy  = tk.optString("buy", "0").toDoubleOrNull() ?: 0.0
                                val sell = tk.optString("sell", "0").toDoubleOrNull() ?: 0.0
                                val vol  = tk.optString("vol_idr", "0").toDoubleOrNull() ?: 0.0
                                val spread = if (lastPrice > 0) (sell - buy) / lastPrice * 100.0 else 0.0
                                val pos24 = if (high > low) (lastPrice - low) / (high - low) * 100.0 else 50.0

                                val nowSec = System.currentTimeMillis() / 1000L
                                val frmSec = nowSec - (tfParam.toLong() * 60L * 80L)
                                val closes = fetchIndodaxCandles("${sym.lowercase()}_idr", tfParam, frmSec, nowSec)
                                val rsi = if (closes.size >= 15) calcRsi(closes, 14) else 50.0
                                val emaF = calcEma(closes, fastP)
                                val emaS = calcEma(closes, slowP)

                                val (nStatus, nReason, headlines) = fetchCoinNewsRisk(sym)
                                val riskTxt = buildRiskProfile(sym, rsi, 0.0, vol, spread, nStatus)

                                val saran = when {
                                    nStatus == "NEGATIF"          -> "WASPADA! Ada berita negatif ($nReason). Sebaiknya tahan dulu."
                                    rsi <= 35.0 && pos24 <= 40.0  -> "AREA BELI (Jenuh jual dekat support)"
                                    emaF > emaS && rsi < 62.0     -> "TREN NAIK (Momentum positif)"
                                    rsi >= 68.0 || pos24 >= 90.0  -> "AREA JUAL / TAKE PROFIT (Sudah tinggi)"
                                    else                          -> "NETRAL / TUNGGU KONFIRMASI"
                                }
                                val newsTxt = if (headlines.isNotEmpty()) headlines.joinToString("\n• ", prefix = "• ") else "Tidak ada berita menonjol."
                                msg = "Harga: Rp ${fmtRp(lastPrice)} | RSI(${tfParam}m): ${rsi.roundToInt()}\n" +
                                      "Support: Rp ${fmtRp(low)} | High: Rp ${fmtRp(high)}\n" +
                                      "Vol: Rp ${fmtRp(vol)} | Spread: ${String.format(Locale.US, "%.2f%%", spread)}\n\n" +
                                      "Berita ($nStatus - $nReason):\n$newsTxt\n\n" +
                                      "Resiko: $riskTxt\n\nSaran: $saran"
                                spoken = "Analisa koin $sym di harga ${lastPrice.roundToInt()} rupiah. Status berita $nStatus, $nReason. $saran. Catatan resiko: $riskTxt."
                            }
                        }
                    } catch (_: Exception) {}
                    handler.post {
                        tvRadarInfo.text = "Selesai analisa $sym."
                        val dlg = AlertDialog.Builder(this)
                            .setTitle("Analisa & Berita ${sym}_IDR")
                            .setMessage(msg)
                            .setNegativeButton("Tutup", null)
                        if (lastPrice > 0) {
                            dlg.setPositiveButton("Catat Beli") { _, _ -> openAddIndodaxPosDialog(sym, lastPrice) }
                            dlg.setNeutralButton("🔊 Bacakan") { _, _ -> speakAdvice(spoken) }
                        }
                        dlg.show()
                    }
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun confirmRemovePosition(idx: Int, coin: String) {
        AlertDialog.Builder(this)
            .setTitle("Hapus Posisi $coin?")
            .setMessage("Hapus catatan koin $coin dari pantauan?")
            .setPositiveButton("Hapus") { _, _ ->
                val arr = try { JSONArray(indodaxPosJson) } catch (_: Exception) { JSONArray() }
                val newArr = JSONArray()
                for (i in 0 until arr.length()) {
                    if (i != idx) newArr.put(arr.get(i))
                }
                indodaxPosJson = newArr.toString()
                savePrefs()
                scanIndodaxMarket(manualTrigger = false)
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun openAddIndodaxPosDialog(prefillCoin: String, prefillPrice: Double) {
        val (tpDef, slDef) = getDefaultTpSl()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(40, 20, 40, 10)
        }
        val etCoin = EditText(this).apply { setText(prefillCoin); hint = "Simbol koin (ONDO, DOGE, BTC)" }
        val etBuy = EditText(this).apply {
            if (prefillPrice > 0) setText(prefillPrice.toLong().toString())
            hint = "Harga beli (angka saja tanpa titik, misal: 2822)"
        }
        val etTp = EditText(this).apply { setText(tpDef.toString()); hint = "Target Take Profit (%)" }
        val etSl = EditText(this).apply { setText(slDef.toString()); hint = "Batas Stop Loss (%)" }

        layout.addView(TextView(this).apply { text = "Koin:" }); layout.addView(etCoin)
        layout.addView(TextView(this).apply { text = "Harga Beli (Rp, TANPA TITIK):" }); layout.addView(etBuy)
        layout.addView(TextView(this).apply { text = "Target Take Profit (%):" }); layout.addView(etTp)
        layout.addView(TextView(this).apply { text = "Batas Stop Loss (%):" }); layout.addView(etSl)

        AlertDialog.Builder(this)
            .setTitle("Catat Beli Koin Indodax")
            .setView(layout)
            .setPositiveButton("Simpan") { _, _ ->
                val c = etCoin.text.toString().trim().uppercase()
                val b = etBuy.text.toString().trim().replace(".", "").replace(",", "").toDoubleOrNull()
                val tp = etTp.text.toString().trim().toDoubleOrNull() ?: tpDef
                val sl = etSl.text.toString().trim().toDoubleOrNull() ?: slDef
                if (c.isNotEmpty() && b != null && b > 0) {
                    val arr = try { JSONArray(indodaxPosJson) } catch (_: Exception) { JSONArray() }
                    arr.put(JSONObject().apply {
                        put("coin", c); put("pair", "${c.lowercase()}_idr")
                        put("buy", b); put("tp", tp); put("sl", sl)
                    })
                    indodaxPosJson = arr.toString()
                    savePrefs()
                    scanIndodaxMarket(manualTrigger = false)
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun fetchIndodaxCandles(pairId: String, tf: String, frm: Long, to: Long): List<Double> {
        val out = mutableListOf<Double>()
        try {
            val sym = pairId.replace("_", "")
            val raw = httpGet("https://indodax.com/tradingview/history_v2?from=$frm&to=$to&symbol=$sym&tf=$tf") ?: return out
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val v = o.optDouble("Close", o.optDouble("close", o.optDouble("c", Double.NaN)))
                if (!v.isNaN()) out.add(v)
            }
        } catch (_: Exception) {}
        return out
    }

    private fun calcRsi(closes: List<Double>, period: Int): Double {
        if (closes.size < period + 1) return 50.0
        var sumG = 0.0; var sumL = 0.0
        for (i in 1..period) {
            val d = closes[i] - closes[i - 1]
            if (d >= 0) sumG += d else sumL -= d
        }
        var avgG = sumG / period; var avgL = sumL / period
        for (i in (period + 1) until closes.size) {
            val d = closes[i] - closes[i - 1]
            val g = if (d > 0) d else 0.0
            val l = if (d < 0) -d else 0.0
            avgG = (avgG * (period - 1) + g) / period
            avgL = (avgL * (period - 1) + l) / period
        }
        if (avgL == 0.0) return 100.0
        val rs = avgG / avgL
        return 100.0 - (100.0 / (1.0 + rs))
    }

    private fun calcEma(vals: List<Double>, period: Int): Double {
        if (vals.isEmpty()) return 0.0
        if (vals.size < period) return vals.last()
        val k = 2.0 / (period + 1)
        var ema = vals.take(period).average()
        for (i in period until vals.size) ema = vals[i] * k + ema * (1.0 - k)
        return ema
    }

    private fun fmtRp(p: Double): String {
        return when {
            p >= 1_000_000_000.0 -> String.format(Locale.US, "%.2fM", p / 1_000_000_000.0)
            p >= 1_000_000.0 -> String.format(Locale.US, "%.2fJt", p / 1_000_000.0)
            p >= 1_000.0 -> String.format(Locale.US, "%,d", p.toLong()).replace(',', '.')
            p >= 10.0 -> String.format(Locale.US, "%.1f", p)
            else -> String.format(Locale.US, "%.2f", p)
        }
    }

    // ================= TAB 2: MUSIK ANRY MONITOR (9 MENU + JOGET) =================
    private fun buildMusicPage(dp: Float) {
        pageMusic = ScrollView(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (10 * dp).toInt()
            setPadding(p, p, p, p)
        }
        val card = makeCard("#11162E", "#D946EF", dp)
        card.addView(makeMono("#00E5FF", 13.5f).apply {
            text = "MUSIK INDONESIA - RADAR CRYPTO BANG ARIE"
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
                text = title; textSize = 12f; isAllCaps = false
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

    // ================= TAB 3: GOOGLE PENCARIAN =================
    private fun buildGooglePage(dp: Float) {
        pageGoogle = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#11162E"))
            setPadding((6 * dp).toInt(), (6 * dp).toInt(), (6 * dp).toInt(), (6 * dp).toInt())
        }
        etGoogleQuery = EditText(this).apply {
            hint = "Cari berita kripto / Google..."
            setHintTextColor(Color.GRAY); setTextColor(Color.WHITE); textSize = 13f; isSingleLine = true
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

        bar.addView(etGoogleQuery); bar.addView(btnGo); bar.addView(btnBack); bar.addView(btnHome)
        wvGoogle = WebView(this).apply {
            settings.javaScriptEnabled = true; settings.domStorageEnabled = true
            webViewClient = WebViewClient(); webChromeClient = WebChromeClient()
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            loadUrl("https://www.google.com")
        }
        pageGoogle.addView(bar); pageGoogle.addView(wvGoogle)
    }

    // ================= TAB 4: GOOGLE AI =================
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
        topSwitch.addView(btnAiModeChat); topSwitch.addView(btnAiModeWeb); topSwitch.addView(btnSetKey)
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
            val p = (10 * dp).toInt(); setPadding(p, p, p, p)
        }
        addAiBubble("Halo Bang Arie! Saya Google AI siap membantu analisa berita kripto atau apa saja.", isUser = false)
        aiChatScroll.addView(aiChatHistoryLayout)

        val inputBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#11162E"))
            setPadding((8 * dp).toInt(), (6 * dp).toInt(), (8 * dp).toInt(), (6 * dp).toInt())
        }
        etAiPrompt = EditText(this).apply {
            hint = "Tanya ke Google AI..."
            setHintTextColor(Color.GRAY); setTextColor(Color.WHITE); textSize = 13f
            background = makeNeonBox("#070913", "#00FF88", 10f, dp)
            setPadding((10 * dp).toInt(), (8 * dp).toInt(), (10 * dp).toInt(), (8 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnSend = makePillBtn("Kirim", "#00FF88", "#070913", dp) { sendPromptToGemini() }
        btnSend.layoutParams = LinearLayout.LayoutParams((70 * dp).toInt(), (40 * dp).toInt()).apply { leftMargin = (6 * dp).toInt() }
        inputBar.addView(etAiPrompt); inputBar.addView(btnSend)
        aiChatContainer.addView(aiChatScroll); aiChatContainer.addView(inputBar)

        wvGeminiWeb = WebView(this).apply {
            settings.javaScriptEnabled = true; settings.domStorageEnabled = true
            webViewClient = WebViewClient(); webChromeClient = WebChromeClient()
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            visibility = View.GONE
        }
        pageAi.addView(aiChatContainer); pageAi.addView(wvGeminiWeb)
    }

    private fun setAiMode(useNativeChat: Boolean) {
        val dp = resources.displayMetrics.density
        if (useNativeChat) {
            aiChatContainer.visibility = View.VISIBLE; wvGeminiWeb.visibility = View.GONE
            btnAiModeChat.background = makeNeonBox("#00FF88", "#00FF88", 10f, dp)
            btnAiModeChat.setTextColor(Color.parseColor("#070913"))
            btnAiModeWeb.background = makeNeonBox("#252D4D", "#3B82F6", 10f, dp)
            btnAiModeWeb.setTextColor(Color.WHITE)
        } else {
            aiChatContainer.visibility = View.GONE; wvGeminiWeb.visibility = View.VISIBLE
            if (wvGeminiWeb.url == null) wvGeminiWeb.loadUrl("https://gemini.google.com")
            btnAiModeWeb.background = makeNeonBox("#00E5FF", "#00E5FF", 10f, dp)
            btnAiModeWeb.setTextColor(Color.parseColor("#070913"))
            btnAiModeChat.background = makeNeonBox("#252D4D", "#00FF88", 10f, dp)
            btnAiModeChat.setTextColor(Color.WHITE)
        }
    }

    private fun addAiBubble(msg: String, isUser: Boolean) {
        val dp = resources.displayMetrics.density
        val tv = TextView(this).apply {
            text = (if (isUser) "Bang Arie:\n" else "Google AI:\n") + msg
            textSize = 13f; setTextColor(Color.WHITE)
            background = makeNeonBox(if (isUser) "#1E2952" else "#102826", if (isUser) "#3B82F6" else "#00FF88", 12f, dp)
            val p = (10 * dp).toInt(); setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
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
            addAiBubble("API Key belum diisi. Ketuk [🔑 API Key] untuk pasang, atau pilih [🌐 Gemini Web] agar gratis tanpa key.", false)
            return
        }
        etAiPrompt.setText(""); addAiBubble(q, true)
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
                val conn = (URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"; connectTimeout = 15000; readTimeout = 25000; doOutput = true
                    setRequestProperty("Content-Type", "application/json"); setRequestProperty("x-goog-api-key", apiKey)
                }
                conn.outputStream.use { it.write(bodyJson.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val respStr = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
                if (code in 200..299) {
                    val txt = JSONObject(respStr).optJSONArray("candidates")?.optJSONObject(0)
                        ?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)?.optString("text", "")
                    if (!txt.isNullOrBlank()) return txt.trim()
                } else if (code != 404) return "Gagal ($code): ${respStr.take(180)}"
            } catch (e: Exception) { return "Koneksi error: ${e.message}" }
        }
        return "Model AI tidak merespons. Coba pakai Gemini Web."
    }

    private fun switchTab(idx: Int) {
        val changed = idx != currentTab
        currentTab = idx
        pageRadar.visibility  = if (idx == 0) View.VISIBLE else View.GONE
        pageMusic.visibility  = if (idx == 1) View.VISIBLE else View.GONE
        pageGoogle.visibility = if (idx == 2) View.VISIBLE else View.GONE
        pageAi.visibility     = if (idx == 3) View.VISIBLE else View.GONE
        stageView.visibility  = if (idx == 0 || idx == 1) View.VISIBLE else View.GONE

        val dp = resources.displayMetrics.density
        val activeColors = listOf("#FFE600", "#D946EF", "#00FF88", "#3B82F6")
        tabBtns.forEachIndexed { i, b ->
            if (i == idx) {
                b.background = makeNeonBox(activeColors[i], activeColors[i], 8f, dp)
                b.setTextColor(if (i == 3) Color.WHITE else Color.parseColor("#070913"))
            } else {
                b.background = makeNeonBox("#182040", "#2A345C", 8f, dp)
                b.setTextColor(Color.WHITE)
            }
        }
        if (changed) maybeShowInterstitial()
    }

    private fun openSettingsDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(40, 20, 40, 10)
        }
        val etName = EditText(this).apply { setText(headerName) }
        val spVol = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Min Vol: Rp 500 Juta", "Min Vol: Rp 1,5 Miliar", "Min Vol: Rp 5 Miliar"))
            setSelection(when { minVolIdr <= 600_000_000 -> 0; minVolIdr >= 4_000_000_000 -> 2; else -> 1 })
        }
        val spRef = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Auto-Refresh: Mati", "Auto-Refresh: 60 Detik", "Auto-Refresh: 2 Menit"))
            setSelection(when (autoRefreshSec) { 0 -> 0; 120 -> 2; else -> 1 })
        }
        val cbSound = CheckBox(this).apply { text = "Alarm Beep Sinyal Beli / TP / SL"; isChecked = soundAlert }
        val cbVoice = CheckBox(this).apply { text = "Suara Otomatis Bacakan Saran Saat Scan"; isChecked = autoVoiceOnScan }
        val etApiKey = EditText(this).apply { setText(geminiApiKey); hint = "Gemini API Key (Opsional)" }

        layout.addView(TextView(this).apply { text = "Judul Aplikasi:" }); layout.addView(etName)
        layout.addView(TextView(this).apply { text = "Filter Minimal Volume 24 Jam:" }); layout.addView(spVol)
        layout.addView(TextView(this).apply { text = "Update Radar Otomatis:" }); layout.addView(spRef)
        layout.addView(cbSound); layout.addView(cbVoice)
        layout.addView(TextView(this).apply { text = "Gemini API Key (Opsional):" }); layout.addView(etApiKey)

        AlertDialog.Builder(this)
            .setTitle("Pengaturan RADAR CRYPTO BANG ARIE")
            .setView(layout)
            .setPositiveButton("Simpan") { _, _ ->
                headerName = etName.text.toString().ifBlank { headerName }
                minVolIdr = when (spVol.selectedItemPosition) { 0 -> 500_000_000.0; 2 -> 5_000_000_000.0; else -> 1_500_000_000.0 }
                autoRefreshSec = when (spRef.selectedItemPosition) { 0 -> 0; 2 -> 120; else -> 60 }
                soundAlert = cbSound.isChecked
                autoVoiceOnScan = cbVoice.isChecked
                geminiApiKey = etApiKey.text.toString().trim()
                savePrefs()
                tvHeader.text = headerName
                scanIndodaxMarket(manualTrigger = false)
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    // ================= UTILITAS UI, RADIO & NETWORK =================
    private fun makeNeonBox(bgHex: String, borderHex: String, radiusDp: Float, dp: Float) =
        GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            setStroke((1.4f * dp).toInt(), Color.parseColor(borderHex))
            cornerRadius = radiusDp * dp
        }

    private fun makeCard(bgHex: String, borderHex: String, dp: Float) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = makeNeonBox(bgHex, borderHex, 14f, dp)
        val p = (11 * dp).toInt(); setPadding(p, p, p, p)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun makeMono(hex: String, sp: Float) = TextView(this).apply {
        textSize = sp; typeface = Typeface.MONOSPACE; setTextColor(Color.parseColor(hex))
    }

    private fun makePillBtn(label: String, bgHex: String, txtHex: String, dp: Float, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label; textSize = 10.5f; isAllCaps = false; setPadding(4, 0, 4, 0)
            setTextColor(Color.parseColor(txtHex))
            background = makeNeonBox(bgHex, bgHex, 9f, dp)
            layoutParams = LinearLayout.LayoutParams(0, (35 * dp).toInt(), 1f).apply {
                setMargins((2 * dp).toInt(), 0, (2 * dp).toInt(), 0)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun loadRadioStations(tag: String, query: String, forcedGenre: String) {
        tvMiniPlayer.text = "♪ Mengambil siaran radio Indonesia..."
        thread {
            var list = fetchIndonesianRadios(tag, query)
            if (list.isEmpty() && tag.isNotEmpty()) list = fetchIndonesianRadios("", tag)
            handler.post {
                if (list.isEmpty()) { tvMiniPlayer.text = "♪ Radio tidak ditemukan / internet lambat."; return@post }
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
        exoPlayer?.apply { setMediaItem(item); prepare(); playWhenReady = true }
        stageView.genre = genre
        tvMiniPlayer.text = "♪ LIVE: $title [$genre]"
    }

    private fun stopMusic() {
        exoPlayer?.stop(); stageView.genre = "IDLE"
        tvMiniPlayer.text = "♪ Musik dihentikan."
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
        val servers = listOf("https://de1.api.radio-browser.info", "https://nl1.api.radio-browser.info", "https://at1.api.radio-browser.info")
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
                connectTimeout = 7000; readTimeout = 7000
                setRequestProperty("User-Agent", "RadarCryptoBangArie/2.3")
            }
            if (conn.responseCode in 200..299) conn.inputStream.bufferedReader().use { it.readText() } else null
        } catch (_: Exception) { null }
    }

    private fun loadPrefs() {
        val p = getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        headerName = p.getString("header", headerName) ?: headerName
        tradingMode = p.getString("mode", tradingMode) ?: tradingMode
        coinFilter = p.getString("filter", coinFilter) ?: coinFilter
        minVolIdr = p.getFloat("min_vol", minVolIdr.toFloat()).toDouble()
        autoRefreshSec = p.getInt("auto_ref", autoRefreshSec)
        soundAlert = p.getBoolean("sound", soundAlert)
        autoVoiceOnScan = p.getBoolean("auto_voice", autoVoiceOnScan)
        geminiApiKey = p.getString("gemini_key", "") ?: ""
        indodaxPosJson = p.getString("indodax_pos", "[]") ?: "[]"
    }

    private fun savePrefs() {
        getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
            .putString("header", headerName)
            .putString("mode", tradingMode)
            .putString("filter", coinFilter)
            .putFloat("min_vol", minVolIdr.toFloat())
            .putInt("auto_ref", autoRefreshSec)
            .putBoolean("sound", soundAlert)
            .putBoolean("auto_voice", autoVoiceOnScan)
            .putString("gemini_key", geminiApiKey)
            .putString("indodax_pos", indodaxPosJson)
            .apply()
    }

    override fun onPause() { adView?.pause(); super.onPause() }
    override fun onResume() { super.onResume(); adView?.resume() }
    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        exoPlayer?.release()
        adView?.destroy()
        try { tts?.stop(); tts?.shutdown() } catch (_: Exception) {}
        try { toneGen?.release() } catch (_: Exception) {}
        super.onDestroy()
    }
}
