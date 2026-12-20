package com.anry.monitor

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class RgbStageView(context: Context) : View(context) {
    private val rainbow = intArrayOf(
        Color.parseColor("#FF3B5C"),
        Color.parseColor("#FF8C00"),
        Color.parseColor("#FFE600"),
        Color.parseColor("#00FF88"),
        Color.parseColor("#00E5FF"),
        Color.parseColor("#3B82F6"),
        Color.parseColor("#D946EF")
    )

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE
        textAlign = Paint.Align.CENTER
    }
    private val tmpRect = RectF()
    private val tmpPath = Path()

    var genre: String = "IDLE"
    var hashrateMhs: Double = 0.0
    var flashUntil: Long = 0L

    fun tickAnimation() {
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = (280 * resources.displayMetrics.density).toInt()
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val dp = resources.displayMetrics.density

        val nowMs = System.currentTimeMillis()
        val t = (nowMs % 1_000_000L) / 1000.0
        val ledPhase = (t * 6.5).toInt()
        val flash = nowMs < flashUntil

        // Latar gelap panggung
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#0B0F23")
        tmpRect.set(4 * dp, 4 * dp, w - 4 * dp, h - 4 * dp)
        canvas.drawRoundRect(tmpRect, 14 * dp, 14 * dp, paint)

        // Lampu sorot panggung berayun halus
        val beamCount = 3
        for (b in 0 until beamCount) {
            val beamX = w * (0.20f + b * 0.30f)
            val sway = sin(t * (if (genre == "IDLE") 1.3 else 2.6) + b * 1.5).toFloat() * 42 * dp
            paint.color = rainbow[(b * 2 + ledPhase) % rainbow.size]
            paint.alpha = if (genre == "IDLE") 24 else 46
            tmpPath.reset()
            tmpPath.moveTo(beamX, 12 * dp)
            tmpPath.lineTo(beamX - 64 * dp + sway, h - 24 * dp)
            tmpPath.lineTo(beamX + 64 * dp + sway, h - 24 * dp)
            tmpPath.close()
            canvas.drawPath(tmpPath, paint)
        }
        paint.alpha = 255

        // Garis Lampu RGB Kedap-Kedip Keliling
        val bulbsX = 24
        val bulbsY = 15
        val pad = 7 * dp
        val rBulb = 3.2f * dp
        for (i in 0..bulbsX) {
            val x = pad + (w - 2 * pad) * i / bulbsX
            paint.color = if (flash && ledPhase % 2 == 0) Color.YELLOW else rainbow[(i + ledPhase) % rainbow.size]
            canvas.drawCircle(x, pad, rBulb, paint)
            paint.color = if (flash && ledPhase % 2 == 0) Color.GREEN else rainbow[(i + ledPhase + 3) % rainbow.size]
            canvas.drawCircle(x, h - pad, rBulb, paint)
        }
        for (j in 1 until bulbsY) {
            val y = pad + (h - 2 * pad) * j / bulbsY
            paint.color = if (flash && ledPhase % 2 == 0) Color.CYAN else rainbow[(j + ledPhase) % rainbow.size]
            canvas.drawCircle(pad, y, rBulb, paint)
            paint.color = if (flash && ledPhase % 2 == 0) Color.MAGENTA else rainbow[(j + ledPhase + 4) % rainbow.size]
            canvas.drawCircle(w - pad, y, rBulb, paint)
        }

        // Judul & Gelombang Frekuensi Halus
        textPaint.textSize = 11 * dp
        textPaint.color = Color.parseColor("#00E5FF")
        val mood = when (genre) {
            "DANGDUT" -> "DANGDUT KOPLO (ASOY!)"
            "ROCK"    -> "INDIE / ROCK (HEADBANG!)"
            "REGGAE"  -> "REGGAE (SANTUY~)"
            "POP"     -> "POP INDO (SHUFFLE!)"
            "LAWAS"   -> "LAGU LAWAS (DISKO 80s)"
            else      -> "JOGET SANTUY (MENUNGGU LAGU)"
        }
        canvas.drawText("RADAR WAVE  |  $mood", w / 2f, 24 * dp, textPaint)

        val bars = 30
        val barAreaLeft = 22 * dp
        val barAreaW = w - 44 * dp
        val barW = barAreaW / bars
        val waveBaseY = 70 * dp
        val baseAmp = (if (hashrateMhs > 0.1) (hashrateMhs * 10).coerceIn(13.0, 30.0) else 15.0).toFloat()
        val waveSpeed = if (genre == "DANGDUT" || genre == "ROCK") 7.5 else if (genre == "IDLE") 3.2 else 5.0

        for (i in 0 until bars) {
            val s1 = sin(i * 0.45 + t * waveSpeed).toFloat()
            val s2 = cos(i * 0.25 - t * waveSpeed * 0.7).toFloat()
            val barH = ((baseAmp + (s1 * 0.55f + s2 * 0.35f) * baseAmp * 0.65f) * dp).coerceIn(5 * dp, 36 * dp)
            val x0 = barAreaLeft + i * barW + 1.5f * dp
            val x1 = barAreaLeft + (i + 1) * barW - 1.5f * dp
            paint.color = if (flash) rainbow[(i + ledPhase) % rainbow.size]
                          else if (barH > 26 * dp) Color.parseColor("#D946EF")
                          else if (barH > 18 * dp) Color.parseColor("#FFE600")
                          else Color.parseColor("#00FF88")
            tmpRect.set(x0, waveBaseY - barH, x1, waveBaseY)
            canvas.drawRoundRect(tmpRect, 2 * dp, 2 * dp, paint)
        }

        // Lantai Disko Pelangi
        val floorY = h - 26 * dp
        val tiles = 20
        val tileW = (w - 38 * dp) / tiles
        for (i in 0 until tiles) {
            paint.color = rainbow[(i + ledPhase) % rainbow.size]
            paint.alpha = if (genre == "IDLE") 120 else 255
            val tx = 19 * dp + i * tileW
            val ty = if ((i + ledPhase) % 2 == 0) floorY else floorY + 4 * dp
            tmpRect.set(tx + 1 * dp, ty, tx + tileW - 1 * dp, ty + 7 * dp)
            canvas.drawRoundRect(tmpRect, 2 * dp, 2 * dp, paint)
        }
        paint.alpha = 255

        // 3 Penari Bersendi Penuh (Kiri: Cowok Jas Cyan, Tengah: Cewek Gaun Merah, Kanan: Cowok Jas Ungu)
        drawArticulatedDancer(canvas, w * 0.21f, floorY - 4 * dp, dp, t, phaseOffset = 0.0, isLady = false, accentColor = Color.parseColor("#00E5FF"), scale = 0.94f)
        drawArticulatedDancer(canvas, w * 0.50f, floorY - 4 * dp, dp, t, phaseOffset = 1.1, isLady = true,  accentColor = Color.parseColor("#FF2E63"), scale = 1.08f)
        drawArticulatedDancer(canvas, w * 0.79f, floorY - 4 * dp, dp, t, phaseOffset = 2.2, isLady = false, accentColor = Color.parseColor("#A855F7"), scale = 0.94f)

        // Not musik melayang halus saat lagu aktif
        if (genre != "IDLE") {
            for (n in 0..3) {
                val nx = w * (0.15f + n * 0.23f) + sin(t * 2.5 + n).toFloat() * 14 * dp
                val ny = (waveBaseY + 28 * dp) - ((t * 28 + n * 17) % 26).toFloat() * dp
                textPaint.textSize = 15 * dp
                textPaint.color = rainbow[(n * 2 + ledPhase) % rainbow.size]
                canvas.drawText(if (n % 2 == 0) "♪" else "♫", nx, ny, textPaint)
            }
        }
    }

    private fun drawArticulatedDancer(
        canvas: Canvas,
        cx: Float,
        groundY: Float,
        dp: Float,
        t: Double,
        phaseOffset: Double,
        isLady: Boolean,
        accentColor: Int,
        scale: Float
    ) {
        val s = dp * scale

        // Parameter gerak otomatis berdasarkan genre musik
        val speed: Double
        val hipAmp: Float
        val bounceAmp: Float
        val armSwingAmp: Float
        val headBobAmp: Float

        when (genre) {
            "DANGDUT" -> { speed = 8.8; hipAmp = 14f; bounceAmp = 11f; armSwingAmp = 1.25f; headBobAmp = 5f }
            "ROCK"    -> { speed = 9.5; hipAmp = 8f;  bounceAmp = 15f; armSwingAmp = 1.15f; headBobAmp = 10f }
            "POP"     -> { speed = 6.8; hipAmp = 11f; bounceAmp = 10f; armSwingAmp = 1.10f; headBobAmp = 5f }
            "REGGAE"  -> { speed = 3.6; hipAmp = 13f; bounceAmp = 7f;  armSwingAmp = 0.85f; headBobAmp = 6f }
            "LAWAS"   -> { speed = 4.4; hipAmp = 10f; bounceAmp = 6f;  armSwingAmp = 1.20f; headBobAmp = 4f }
            else      -> { speed = 3.2; hipAmp = 8f;  bounceAmp = 5f;  armSwingAmp = 0.55f; headBobAmp = 4f } // SANTUY
        }

        val wT = t * speed + phaseOffset
        val beat = sin(wT).toFloat()
        val beat2 = sin(wT * 2.0).toFloat()
        val cosB = cos(wT).toFloat()

        val hipSway = beat * hipAmp * s
        val bounceY = abs(beat) * bounceAmp * s
        val jumpOffset = if (genre == "ROCK" && beat2 > 0.78f) -(beat2 - 0.78f) * 45 * s else 0f

        val hipX = cx + hipSway
        val hipY = groundY - 50 * s - bounceY + jumpOffset

        val shX = cx + hipSway * 0.45f - beat * 4 * s
        val shY = hipY - 40 * s + abs(beat2) * 3 * s

        val headX = shX + beat * (if (genre == "ROCK") 7f else 4f) * s
        val headY = shY - 22 * s + abs(beat2) * headBobAmp * s

        // Bayangan kaki di lantai
        paint.style = Paint.Style.FILL
        paint.color = accentColor
        paint.alpha = 90
        tmpRect.set(cx - 26 * s, groundY - 5 * s, cx + 26 * s, groundY + 3 * s)
        canvas.drawOval(tmpRect, paint)
        paint.alpha = 255

        val skinColor = Color.parseColor("#F5C6A5")
        val darkSuit = Color.parseColor("#1E293B")
        val pantsColor = Color.parseColor("#0F172A")

        // 1. Kaki Berengsel (Paha -> Lutut -> Kaki/Sepatu)
        val stepL = if (genre == "POP" || genre == "DANGDUT") maxOf(0f, beat) * 9 * s else maxOf(0f, beat) * 5 * s
        val stepR = if (genre == "POP" || genre == "DANGDUT") maxOf(0f, -beat) * 9 * s else maxOf(0f, -beat) * 5 * s

        val footLX = cx - 13 * s + (if (genre == "POP") beat * 8 * s else -abs(beat) * 3 * s)
        val footLY = groundY - stepL
        val kneeLX = (hipX - 7 * s + footLX) * 0.5f - (6 + abs(beat) * 5) * s
        val kneeLY = (hipY + footLY) * 0.5f - 2 * s

        val footRX = cx + 13 * s + (if (genre == "POP") beat * 8 * s else abs(beat) * 3 * s)
        val footRY = groundY - stepR
        val kneeRX = (hipX + 7 * s + footRX) * 0.5f + (6 + abs(beat) * 5) * s
        val kneeRY = (hipY + footRY) * 0.5f - 2 * s

        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeWidth = 8.5f * s
        paint.color = if (isLady) skinColor else pantsColor
        // Kaki kiri
        tmpPath.reset()
        tmpPath.moveTo(hipX - 6 * s, hipY)
        tmpPath.lineTo(kneeLX, kneeLY)
        tmpPath.lineTo(footLX, footLY)
        canvas.drawPath(tmpPath, paint)
        // Kaki kanan
        tmpPath.reset()
        tmpPath.moveTo(hipX + 6 * s, hipY)
        tmpPath.lineTo(kneeRX, kneeRY)
        tmpPath.lineTo(footRX, footRY)
        canvas.drawPath(tmpPath, paint)

        // Sepatu menyala
        paint.style = Paint.Style.FILL
        paint.color = if (isLady) accentColor else Color.WHITE
        tmpRect.set(footLX - 6 * s, footLY - 3 * s, footLX + 5 * s, footLY + 3 * s)
        canvas.drawOval(tmpRect, paint)
        tmpRect.set(footRX - 5 * s, footRY - 3 * s, footRX + 6 * s, footRY + 3 * s)
        canvas.drawOval(tmpRect, paint)

        // 2. Badan / Kostum (Gaun Merah Berkibar vs Setelan Jas)
        if (isLady) {
            // Rok berkibar mengikuti ayunan pinggul
            val skirtSway = -hipSway * 0.9f
            paint.color = accentColor
            tmpPath.reset()
            tmpPath.moveTo(shX - 11 * s, shY)
            tmpPath.lineTo(shX + 11 * s, shY)
            tmpPath.lineTo(hipX + 10 * s, hipY - 8 * s)
            tmpPath.lineTo(hipX + 26 * s + skirtSway, groundY - 22 * s - bounceY * 0.6f)
            tmpPath.lineTo(hipX - 26 * s + skirtSway, groundY - 22 * s - bounceY * 0.6f)
            tmpPath.lineTo(hipX - 10 * s, hipY - 8 * s)
            tmpPath.close()
            canvas.drawPath(tmpPath, paint)

            // Sabuk emas
            paint.strokeWidth = 3.5f * s
            paint.style = Paint.Style.STROKE
            paint.color = Color.parseColor("#FFE600")
            canvas.drawLine(hipX - 10 * s, hipY - 8 * s, hipX + 10 * s, hipY - 8 * s, paint)
        } else {
            // Jas rapi + dasi neon
            paint.style = Paint.Style.FILL
            paint.color = darkSuit
            tmpPath.reset()
            tmpPath.moveTo(shX - 14 * s, shY)
            tmpPath.lineTo(shX + 14 * s, shY)
            tmpPath.lineTo(hipX + 11 * s, hipY + 2 * s)
            tmpPath.lineTo(hipX - 11 * s, hipY + 2 * s)
            tmpPath.close()
            canvas.drawPath(tmpPath, paint)

            // Kerah & Dasi neon
            paint.color = accentColor
            tmpPath.reset()
            tmpPath.moveTo(shX, shY + 2 * s)
            tmpPath.lineTo(shX - 4 * s, shY + 14 * s)
            tmpPath.lineTo(hipX, hipY - 4 * s)
            tmpPath.lineTo(shX + 4 * s, shY + 14 * s)
            tmpPath.close()
            canvas.drawPath(tmpPath, paint)
        }

        // 3. Lengan Berengsel (Bahu -> Siku -> Tangan)
        val angL: Float
        val angR: Float
        val bendL: Float
        val bendR: Float

        when (genre) {
            "DANGDUT" -> {
                angL = -1.6f + beat * 1.15f
                angR = -1.5f - beat * 1.15f
                bendL = 0.8f + cosB * 0.6f
                bendR = -0.8f + cosB * 0.6f
            }
            "LAWAS" -> {
                // Pose disko 80an: satu tangan menunjuk ke atas, satu ke pinggang bergantian
                if (beat >= 0f) {
                    angL = -2.35f + sin(wT * 2).toFloat() * 0.25f; bendL = 0.2f
                    angR = 0.7f; bendR = -1.2f
                } else {
                    angL = 2.4f; bendL = 1.2f
                    angR = -0.78f + sin(wT * 2).toFloat() * 0.25f; bendR = -0.2f
                }
            }
            "ROCK" -> {
                // Main gitar / headbang angkat tangan
                angL = 0.65f + beat * 0.2f; bendL = -0.9f
                angR = -0.4f + cosB * 0.7f; bendR = -1.3f + beat2 * 0.5f
            }
            "REGGAE" -> {
                angL = -2.1f + beat * 0.55f; bendL = 0.6f + cosB * 0.3f
                angR = -1.0f + beat * 0.55f; bendR = -0.6f + cosB * 0.3f
            }
            else -> {
                // POP & SANTUY
                angL = -2.2f + beat * armSwingAmp
                angR = -0.9f - cosB * armSwingAmp
                bendL = 0.65f + beat * 0.45f
                bendR = -0.65f - cosB * 0.45f
            }
        }

        val upperLen = 20 * s
        val foreLen = 18 * s

        val shLX = shX - 12 * s
        val elbLX = shLX + cos(angL) * upperLen
        val elbLY = shY + 4 * s + sin(angL) * upperLen
        val handLX = elbLX + cos(angL + bendL) * foreLen
        val handLY = elbLY + sin(angL + bendL) * foreLen

        val shRX = shX + 12 * s
        val elbRX = shRX + cos(angR) * upperLen
        val elbRY = shY + 4 * s + sin(angR) * upperLen
        val handRX = elbRX + cos(angR + bendR) * foreLen
        val handRY = elbRY + sin(angR + bendR) * foreLen

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 6.5f * s
        paint.color = if (isLady) skinColor else darkSuit
        tmpPath.reset(); tmpPath.moveTo(shLX, shY + 4 * s); tmpPath.lineTo(elbLX, elbLY); tmpPath.lineTo(handLX, handLY)
        canvas.drawPath(tmpPath, paint)
        tmpPath.reset(); tmpPath.moveTo(shRX, shY + 4 * s); tmpPath.lineTo(elbRX, elbRY); tmpPath.lineTo(handRX, handRY)
        canvas.drawPath(tmpPath, paint)

        // Telapak tangan
        paint.style = Paint.Style.FILL
        paint.color = skinColor
        canvas.drawCircle(handLX, handLY, 4.2f * s, paint)
        canvas.drawCircle(handRX, handRY, 4.2f * s, paint)

        // Gitar neon khusus saat genre ROCK (di penari tengah)
        if (genre == "ROCK" && isLady) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 4 * s
            paint.color = Color.parseColor("#FFE600")
            canvas.drawLine(handLX, handLY, handRX + 16 * s, handRY - 10 * s, paint)
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#00E5FF")
            canvas.drawCircle(handLX + 4 * s, handLY + 2 * s, 9 * s, paint)
        }

        // 4. Kepala, Rambut Berkibar & Wajah Keren
        if (isLady) {
            // Rambut panjang berkibar
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#1E1B4B")
            tmpPath.reset()
            tmpPath.moveTo(headX - 13 * s, headY - 4 * s)
            tmpPath.lineTo(headX + 13 * s, headY - 4 * s)
            tmpPath.lineTo(headX + 18 * s - hipSway * 0.6f, headY + 20 * s)
            tmpPath.lineTo(headX - 18 * s - hipSway * 0.6f, headY + 20 * s)
            tmpPath.close()
            canvas.drawPath(tmpPath, paint)
        }

        // Wajah
        paint.style = Paint.Style.FILL
        paint.color = skinColor
        canvas.drawCircle(headX, headY, 13 * s, paint)

        // Rambut atas
        paint.color = Color.parseColor("#111827")
        tmpRect.set(headX - 13 * s, headY - 14 * s, headX + 13 * s, headY - 1 * s)
        canvas.drawArc(tmpRect, 180f, 180f, true, paint)

        if (!isLady) {
            // Kacamata hitam keren + kilau neon
            paint.color = Color.parseColor("#0F172A")
            tmpRect.set(headX - 10 * s, headY - 4 * s, headX - 1 * s, headY + 2 * s)
            canvas.drawRoundRect(tmpRect, 2 * s, 2 * s, paint)
            tmpRect.set(headX + 1 * s, headY - 4 * s, headX + 10 * s, headY + 2 * s)
            canvas.drawRoundRect(tmpRect, 2 * s, 2 * s, paint)
        } else {
            // Mata berbinar
            paint.color = Color.parseColor("#111827")
            canvas.drawCircle(headX - 4.5f * s, headY - 1 * s, 1.8f * s, paint)
            canvas.drawCircle(headX + 4.5f * s, headY - 1 * s, 1.8f * s, paint)
        }

        // Senyum ceria
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2 * s
        paint.color = Color.parseColor("#991B1B")
        tmpRect.set(headX - 5 * s, headY + 2 * s, headX + 5 * s, headY + 8 * s)
        canvas.drawArc(tmpRect, 15f, 150f, false, paint)
    }
}
