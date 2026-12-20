package com.anry.monitor

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.sin
import kotlin.random.Random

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
    private val emojiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }

    var genre: String = "IDLE"
    var hashrateMhs: Double = 0.0
    var phase: Int = 0
    var flashUntil: Long = 0L

    fun tickAnimation() {
        phase++
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = (315 * resources.displayMetrics.density).toInt()
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val dp = resources.displayMetrics.density
        val flash = System.currentTimeMillis() < flashUntil

        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#0B0F23")
        canvas.drawRoundRect(RectF(4 * dp, 4 * dp, w - 4 * dp, h - 4 * dp), 14 * dp, 14 * dp, paint)

        if (genre != "IDLE") {
            for (b in 0..2) {
                val beamX = w * (0.21f + b * 0.29f)
                val sway = sin((phase * 0.35 + b * 1.4)).toFloat() * 38 * dp
                paint.color = rainbow[(b * 2 + phase) % rainbow.size]
                paint.alpha = 42
                val path = Path().apply {
                    moveTo(beamX, 14 * dp)
                    lineTo(beamX - 62 * dp + sway, h - 24 * dp)
                    lineTo(beamX + 62 * dp + sway, h - 24 * dp)
                    close()
                }
                canvas.drawPath(path, paint)
            }
            paint.alpha = 255
        }

        val bulbsX = 24
        val bulbsY = 15
        val pad = 7 * dp
        val rBulb = 3.2f * dp
        for (i in 0..bulbsX) {
            val x = pad + (w - 2 * pad) * i / bulbsX
            paint.color = if (flash && phase % 2 == 0) Color.YELLOW else rainbow[(i + phase) % rainbow.size]
            canvas.drawCircle(x, pad, rBulb, paint)
            paint.color = if (flash && phase % 2 == 0) Color.GREEN else rainbow[(i + phase + 3) % rainbow.size]
            canvas.drawCircle(x, h - pad, rBulb, paint)
        }
        for (j in 1 until bulbsY) {
            val y = pad + (h - 2 * pad) * j / bulbsY
            paint.color = if (flash && phase % 2 == 0) Color.CYAN else rainbow[(j + phase) % rainbow.size]
            canvas.drawCircle(pad, y, rBulb, paint)
            paint.color = if (flash && phase % 2 == 0) Color.MAGENTA else rainbow[(j + phase + 4) % rainbow.size]
            canvas.drawCircle(w - pad, y, rBulb, paint)
        }

        textPaint.textSize = 11 * dp
        textPaint.color = Color.parseColor("#00E5FF")
        val mood = when (genre) {
            "DANGDUT" -> "DANGDUT KOPLO (GOYANG!)"
            "ROCK"    -> "INDIE / ROCK (HEADBANG!)"
            "REGGAE"  -> "REGGAE (SANTAI~)"
            "POP"     -> "POP INDO (SHUFFLE!)"
            "LAWAS"   -> "LAGU LAWAS (KLASIK♪)"
            else      -> "MENUNGGU MUSIK"
        }
        canvas.drawText("FREKUENSI  |  $mood", w / 2f, 24 * dp, textPaint)

        val bars = 30
        val barAreaLeft = 22 * dp
        val barAreaW = w - 44 * dp
        val barW = barAreaW / bars
        val waveBaseY = 72 * dp
        val baseAmp = (if (hashrateMhs > 0.1) (hashrateMhs * 10).coerceIn(12.0, 32.0) else 14.0).toFloat()

        for (i in 0 until bars) {
            val s = sin(i * 0.45 + phase * 0.65).toFloat()
            val barH = ((baseAmp + s * (baseAmp * 0.48f) + Random.nextInt(-2, 4)) * dp).coerceIn(5 * dp, 38 * dp)
            val x0 = barAreaLeft + i * barW + 1.5f * dp
            val x1 = barAreaLeft + (i + 1) * barW - 1.5f * dp
            paint.color = if (flash) rainbow[(i + phase) % rainbow.size]
                          else if (barH > 28 * dp) Color.parseColor("#D946EF")
                          else if (barH > 20 * dp) Color.parseColor("#FFE600")
                          else Color.parseColor("#00FF88")
            canvas.drawRoundRect(RectF(x0, waveBaseY - barH, x1, waveBaseY), 2 * dp, 2 * dp, paint)
        }

        val floorY = h - 28 * dp
        val tiles = 20
        val tileW = (w - 38 * dp) / tiles
        for (i in 0 until tiles) {
            paint.color = if (genre == "IDLE") Color.parseColor("#242942")
                          else rainbow[(i + phase) % rainbow.size]
            val tx = 19 * dp + i * tileW
            val ty = if ((i + phase) % 2 == 0) floorY else floorY + 5 * dp
            canvas.drawRoundRect(RectF(tx + 1 * dp, ty, tx + tileW - 1 * dp, ty + 8 * dp), 2 * dp, 2 * dp, paint)
        }

        val tempoDiv = when (genre) {
            "REGGAE", "LAWAS" -> 2
            "IDLE" -> 4
            else -> 1
        }
        val step = (phase / tempoDiv) % 6
        val dancerEmojis = arrayOf("🕺🏻", "💃🏻", "🕺🏻")
        val dancerX = floatArrayOf(w * 0.21f, w * 0.50f, w * 0.79f)
        val dancerSizes = floatArrayOf(70 * dp, 84 * dp, 70 * dp)

        for (idx in 0..2) {
            emojiPaint.textSize = dancerSizes[idx]
            val s = (step + idx * 2) % 6
            val bounceY = when (genre) {
                "DANGDUT" -> if (s % 2 == 0) -20 * dp else 2 * dp
                "ROCK"    -> if (s == 2 || s == 5) -26 * dp else 0f
                "REGGAE"  -> sin(phase * 0.28 + idx).toFloat() * 9 * dp - 6 * dp
                "POP"     -> if (s % 2 == 1) -15 * dp else 0f
                "LAWAS"   -> sin(phase * 0.25 + idx).toFloat() * 6 * dp - 3 * dp
                else      -> if (s % 2 == 0) -3 * dp else 0f
            }
            val swayX = when (genre) {
                "DANGDUT" -> sin(phase * 0.8 + idx).toFloat() * 16 * dp
                "REGGAE"  -> sin(phase * 0.32 + idx).toFloat() * 14 * dp
                "LAWAS"   -> sin(phase * 0.25 + idx).toFloat() * 12 * dp
                "POP"     -> if (s < 3) -10 * dp else 10 * dp
                "ROCK"    -> if (s % 2 == 0) -8 * dp else 8 * dp
                else      -> 0f
            }
            val tilt = when (genre) {
                "DANGDUT" -> sin(phase * 0.8 + idx).toFloat() * 20f
                "ROCK"    -> if (s % 2 == 0) -22f else 22f
                "REGGAE"  -> sin(phase * 0.35 + idx).toFloat() * 14f
                "POP"     -> if (s % 2 == 0) -16f else 16f
                "LAWAS"   -> sin(phase * 0.25 + idx).toFloat() * 10f
                else      -> 0f
            }
            val mirrorX = when (genre) {
                "DANGDUT", "POP", "ROCK" -> if ((phase / tempoDiv + idx) % 2 == 0) 1f else -1f
                "REGGAE", "LAWAS" -> if ((phase / (tempoDiv * 2) + idx) % 2 == 0) 1f else -1f
                else -> 1f
            }

            val drawX = dancerX[idx] + swayX
            val drawY = floorY - 14 * dp + bounceY

            paint.color = rainbow[(idx * 2 + phase) % rainbow.size]
            paint.alpha = if (genre == "IDLE") 50 else 120
            canvas.drawOval(RectF(drawX - 30 * dp, floorY - 6 * dp, drawX + 30 * dp, floorY + 2 * dp), paint)
            paint.alpha = 255

            canvas.save()
            canvas.translate(drawX, drawY)
            canvas.rotate(tilt, 0f, -34 * dp)
            canvas.scale(mirrorX, 1f)
            canvas.drawText(dancerEmojis[idx], 0f, 0f, emojiPaint)
            canvas.restore()

            if (genre != "IDLE" && (phase + idx) % 2 == 0) {
                textPaint.textSize = 18 * dp
                textPaint.color = rainbow[(phase + idx) % rainbow.size]
                val note = if ((phase + idx) % 3 == 0) "🎵" else if ((phase + idx) % 3 == 1) "🎶" else "✨"
                canvas.drawText(note, drawX + (if (idx % 2 == 0) -30 * dp else 30 * dp), drawY - 76 * dp, textPaint)
            }
        }
    }
}
