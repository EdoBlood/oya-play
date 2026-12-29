package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

data class OyaVictoryCardData(
    val headline: String,
    val gameName: String,
    val scoreText: String,
    val scoreLabel: String = "SCORE",
    val subtitle: String = "",
    val badgeLabel: String = "",
    val prizeCoins: Long = 0L,
    val playerOyaId: String = "",
    val accentColorInt: Int = Color.parseColor("#C6FF00"),
    val topColorInt: Int = Color.parseColor("#3B1D8F"),
    val bottomColorInt: Int = Color.parseColor("#0B0F24"),
    val isTournamentCup: Boolean = false
)

object OyaVictoryCardSharer {
    private const val CARD_WIDTH = 1080
    private const val CARD_HEIGHT = 1350
    private const val CARDS_DIR = "victory_cards"

    /**
     * Generates a crisp shareable PNG victory card in cacheDir and opens the Android share sheet.
     * Falls back cleanly to a text-only share intent if image rendering/IO fails.
     */
    fun shareVictoryCard(context: Context, data: OyaVictoryCardData) {
        val caption = buildCaption(data)
        try {
            val file = renderCardToCache(context, data)
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, caption)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, "Share Victory Card").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (_: Exception) {
            shareTextFallback(context, caption)
        }
    }

    internal fun buildCaption(data: OyaVictoryCardData): String {
        val parts = mutableListOf<String>()
        if (data.isTournamentCup) {
            parts.add("${data.headline} in ${data.gameName} on OYA PLAY!")
        } else {
            parts.add("${data.headline} — ${data.scoreText} in ${data.gameName} on OYA PLAY!")
        }
        if (data.prizeCoins > 0L) {
            parts.add("Prize: +${String.format(Locale.US, "%,d", data.prizeCoins)} OYA Coins")
        }
        if (data.playerOyaId.isNotBlank()) {
            parts.add("@${data.playerOyaId.trimStart('@')}")
        }
        return parts.joinToString(" • ")
    }

    private fun shareTextFallback(context: Context, caption: String) {
        val fallback = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, caption)
        }
        val chooser = Intent.createChooser(fallback, "Share Victory").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun renderCardToCache(context: Context, data: OyaVictoryCardData): File {
        val dir = File(context.cacheDir, CARDS_DIR).apply { mkdirs() }
        // Keep cache tiny by pruning older generated cards
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(4)?.forEach { it.delete() }

        val file = File(dir, "oya_victory_${System.currentTimeMillis()}.png")
        val bitmap = renderVictoryCardBitmap(data)
        try {
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 94, out)
            }
        } finally {
            bitmap.recycle()
        }
        return file
    }

    internal fun renderVictoryCardBitmap(data: OyaVictoryCardData): Bitmap {
        val bitmap = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // 1. Background vertical gradient
        paint.shader = LinearGradient(
            0f,
            0f,
            0f,
            CARD_HEIGHT.toFloat(),
            intArrayOf(data.topColorInt, Color.parseColor("#1A1342"), data.bottomColorInt),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), paint)
        paint.shader = null

        // 2. Radial sunburst rays emanating from trophy center
        val cx = CARD_WIDTH / 2f
        val cy = 470f
        val rayCount = 16
        val rayRadius = 1100f
        paint.color = Color.argb(28, 255, 255, 255)
        for (i in 0 until rayCount) {
            val a1 = Math.toRadians((i * (360.0 / rayCount)))
            val a2 = Math.toRadians((i * (360.0 / rayCount)) + 10.5)
            val path = Path().apply {
                moveTo(cx, cy)
                lineTo(cx + (cos(a1) * rayRadius).toFloat(), cy + (sin(a1) * rayRadius).toFloat())
                lineTo(cx + (cos(a2) * rayRadius).toFloat(), cy + (sin(a2) * rayRadius).toFloat())
                close()
            }
            canvas.drawPath(path, paint)
        }

        // 3. Outer neon accent border frame
        val frameRect = RectF(44f, 44f, CARD_WIDTH - 44f, CARD_HEIGHT - 44f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 6f
        paint.color = data.accentColorInt
        paint.alpha = 185
        canvas.drawRoundRect(frameRect, 56f, 56f, paint)
        paint.style = Paint.Style.FILL
        paint.alpha = 255

        // 4. Top OYA PLAY brand pill
        val brandRect = RectF(cx - 190f, 108f, cx + 190f, 182f)
        paint.color = Color.argb(120, 0, 0, 0)
        canvas.drawRoundRect(brandRect, 38f, 38f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = data.accentColorInt
        canvas.drawRoundRect(brandRect, 38f, 38f, paint)
        paint.style = Paint.Style.FILL

        paint.color = data.accentColorInt
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 36f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("OYA PLAY", cx, 158f, paint)

        // 5. Optional top badge pill (e.g., "TOURNAMENT CHAMPION", "NEW BEST")
        if (data.badgeLabel.isNotBlank()) {
            val badgeRect = RectF(cx - 250f, 214f, cx + 250f, 272f)
            paint.color = Color.argb(48, Color.red(data.accentColorInt), Color.green(data.accentColorInt), Color.blue(data.accentColorInt))
            canvas.drawRoundRect(badgeRect, 30f, 30f, paint)
            paint.color = Color.WHITE
            paint.textSize = 26f
            paint.letterSpacing = 0.08f
            canvas.drawText(data.badgeLabel.uppercase(Locale.US), cx, 252f, paint)
            paint.letterSpacing = 0f
        }

        // 6. Glowing medallion & trophy / crown vector
        paint.color = Color.argb(50, Color.red(data.accentColorInt), Color.green(data.accentColorInt), Color.blue(data.accentColorInt))
        canvas.drawCircle(cx, cy, 168f, paint)
        paint.color = Color.parseColor("#FFD54F")
        canvas.drawCircle(cx, cy, 126f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 10f
        paint.color = Color.WHITE
        canvas.drawCircle(cx, cy, 126f, paint)
        paint.style = Paint.Style.FILL

        drawTrophyIcon(canvas, cx, cy, Color.parseColor("#1A1342"))

        // 7. Headline ("VICTORY!", "1ST PLACE", "NEW BEST!")
        paint.color = Color.WHITE
        paint.textSize = 86f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText(data.headline.uppercase(Locale.US), cx, 712f, paint)

        // Game / tournament name
        paint.color = Color.parseColor("#D6DCF5")
        paint.textSize = 38f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText(truncateText(data.gameName, 30), cx, 774f, paint)

        // 8. Central score showcase card
        val scoreBox = RectF(108f, 830f, CARD_WIDTH - 108f, 1068f)
        paint.color = Color.argb(145, 11, 15, 36)
        canvas.drawRoundRect(scoreBox, 42f, 42f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.color = Color.argb(95, 255, 255, 255)
        canvas.drawRoundRect(scoreBox, 42f, 42f, paint)
        paint.style = Paint.Style.FILL

        paint.color = Color.parseColor("#A7B2D9")
        paint.textSize = 28f
        paint.letterSpacing = 0.14f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText(data.scoreLabel.uppercase(Locale.US), cx, 892f, paint)
        paint.letterSpacing = 0f

        paint.color = data.accentColorInt
        paint.textSize = if (data.scoreText.length > 9) 82f else 104f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText(data.scoreText, cx, 1002f, paint)

        if (data.subtitle.isNotBlank()) {
            paint.color = Color.parseColor("#E3E8FF")
            paint.textSize = 28f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            canvas.drawText(truncateText(data.subtitle, 40), cx, 1046f, paint)
        }

        // 9. Optional Prize Coins pill
        if (data.prizeCoins > 0L) {
            val prizeRect = RectF(cx - 245f, 1106f, cx + 245f, 1184f)
            paint.color = Color.parseColor("#FFD54F")
            canvas.drawRoundRect(prizeRect, 40f, 40f, paint)
            paint.color = Color.parseColor("#14172B")
            paint.textSize = 36f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText(
                "+${String.format(Locale.US, "%,d", data.prizeCoins)} OYA COINS",
                cx,
                1158f,
                paint
            )
        }

        // 10. Footer handle & tagline
        val footerY = 1252f
        paint.color = Color.WHITE
        paint.textSize = 34f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val handleText = if (data.playerOyaId.isNotBlank()) {
            "@${data.playerOyaId.trimStart('@')}"
        } else {
            "OYA ARENA"
        }
        canvas.drawText(handleText, cx, footerY, paint)

        paint.color = Color.parseColor("#9BA6CC")
        paint.textSize = 24f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText("Play & compete in OYA PLAY", cx, footerY + 38f, paint)

        return bitmap
    }

    private fun drawTrophyIcon(canvas: Canvas, cx: Float, cy: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }
        // Cup bowl
        val cup = Path().apply {
            moveTo(cx - 56f, cy - 52f)
            lineTo(cx + 56f, cy - 52f)
            lineTo(cx + 42f, cy + 4f)
            quadTo(cx, cy + 42f, cx - 42f, cy + 4f)
            close()
        }
        canvas.drawPath(cup, paint)
        // Handles
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 12f
        canvas.drawArc(RectF(cx - 82f, cy - 42f, cx - 40f, cy + 4f), 90f, 180f, false, paint)
        canvas.drawArc(RectF(cx + 40f, cy - 42f, cx + 82f, cy + 4f), 270f, 180f, false, paint)
        // Stem & base
        paint.style = Paint.Style.FILL
        canvas.drawRect(cx - 12f, cy + 20f, cx + 12f, cy + 56f, paint)
        canvas.drawRoundRect(RectF(cx - 42f, cy + 50f, cx + 42f, cy + 72f), 10f, 10f, paint)
    }

    private fun truncateText(text: String, maxChars: Int): String =
        if (text.length <= maxChars) text else text.take(maxChars - 1) + "…"
}
