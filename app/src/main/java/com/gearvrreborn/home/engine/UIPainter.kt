package com.gearvrreborn.home.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils

/** Icon glyphs drawn procedurally, so the app ships no image assets. */
enum class Glyph { GALLERY, SETTINGS, GAMES, VIDEO, BROWSER, APPS, BACK, THEME, RECENTER, INFO, RESET, NONE }

/**
 * Draws every VR surface into a Bitmap with the platform Canvas. Panels then
 * upload those bitmaps as textures, which keeps text crisp in VR without a
 * font atlas or any third party UI library.
 */
object UIPainter {

    const val CARD_W = 512
    const val CARD_H = 620
    const val ROW_W = 900
    const val ROW_H = 128

    private val light: Typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    private val regular: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    private val bold: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    private fun fill(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        this.color = color
    }

    private fun stroke(color: Int, width: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        this.color = color
        strokeWidth = width
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    fun newBitmap(w: Int, h: Int): Bitmap =
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)

    private fun panelPaint(top: Int, bottom: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 0f, 0f, CARD_H.toFloat(), top, bottom, Shader.TileMode.CLAMP)
    }

    fun drawTextCentered(
        c: Canvas,
        text: String,
        cx: Float,
        cy: Float,
        sizePx: Float,
        color: Int,
        typeface: Typeface = regular,
        maxWidth: Float = 0f
    ) {
        val p = fill(color)
        p.textSize = sizePx
        p.typeface = typeface
        p.textAlign = Paint.Align.CENTER
        var t = text
        if (maxWidth > 0f) {
            t = TextUtils.ellipsize(text, TextPaint(p), maxWidth, TextUtils.TruncateAt.END).toString()
        }
        val metrics = p.fontMetrics
        val baseline = cy - (metrics.ascent + metrics.descent) / 2f
        c.drawText(t, cx, baseline, p)
    }

    fun drawText(
        c: Canvas,
        text: String,
        x: Float,
        baseline: Float,
        sizePx: Float,
        color: Int,
        typeface: Typeface = regular,
        align: Paint.Align = Paint.Align.LEFT
    ) {
        val p = fill(color)
        p.textSize = sizePx
        p.typeface = typeface
        p.textAlign = align
        c.drawText(text, x, baseline, p)
    }

    /** Wrapped paragraph block. Returns the height used. */
    fun drawParagraph(
        c: Canvas,
        text: String,
        x: Int,
        y: Int,
        width: Int,
        sizePx: Float,
        color: Int,
        typeface: Typeface = regular
    ): Int {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
        tp.color = color
        tp.textSize = sizePx
        tp.typeface = typeface
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.18f)
            .build()
        val save = c.save()
        c.translate(x.toFloat(), y.toFloat())
        layout.draw(c)
        c.restoreToCount(save)
        return layout.height
    }

    private fun drawGlyph(c: Canvas, glyph: Glyph, cx: Float, cy: Float, size: Float, color: Int) {
        val s = size
        val p = stroke(color, s * 0.07f)
        val f = fill(color)
        when (glyph) {
            Glyph.GALLERY -> {
                c.drawRoundRect(RectF(cx - s * 0.42f, cy - s * 0.34f, cx + s * 0.42f, cy + s * 0.34f), s * 0.08f, s * 0.08f, p)
                c.drawCircle(cx + s * 0.22f, cy - s * 0.16f, s * 0.07f, f)
                val path = Path()
                path.moveTo(cx - s * 0.34f, cy + s * 0.30f)
                path.lineTo(cx - s * 0.10f, cy - s * 0.02f)
                path.lineTo(cx + s * 0.06f, cy + s * 0.16f)
                path.lineTo(cx + s * 0.18f, cy + s * 0.04f)
                path.lineTo(cx + s * 0.36f, cy + s * 0.30f)
                c.drawPath(path, stroke(color, s * 0.07f))
            }
            Glyph.SETTINGS -> {
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    val x0 = cx + Math.cos(a).toFloat() * s * 0.30f
                    val y0 = cy + Math.sin(a).toFloat() * s * 0.30f
                    val x1 = cx + Math.cos(a).toFloat() * s * 0.44f
                    val y1 = cy + Math.sin(a).toFloat() * s * 0.44f
                    c.drawLine(x0, y0, x1, y1, p)
                }
                c.drawCircle(cx, cy, s * 0.26f, p)
                c.drawCircle(cx, cy, s * 0.10f, p)
            }
            Glyph.GAMES -> {
                c.drawRoundRect(RectF(cx - s * 0.46f, cy - s * 0.22f, cx + s * 0.46f, cy + s * 0.26f), s * 0.18f, s * 0.18f, p)
                c.drawCircle(cx - s * 0.26f, cy + s * 0.02f, s * 0.055f, f)
                c.drawCircle(cx - s * 0.26f, cy + s * 0.02f, s * 0.11f, stroke(color, s * 0.05f))
                c.drawCircle(cx + s * 0.24f, cy - s * 0.06f, s * 0.05f, f)
                c.drawCircle(cx + s * 0.33f, cy + s * 0.08f, s * 0.05f, f)
            }
            Glyph.VIDEO -> {
                c.drawRoundRect(RectF(cx - s * 0.44f, cy - s * 0.30f, cx + s * 0.44f, cy + s * 0.30f), s * 0.08f, s * 0.08f, p)
                val path = Path()
                path.moveTo(cx - s * 0.10f, cy - s * 0.14f)
                path.lineTo(cx + s * 0.18f, cy)
                path.lineTo(cx - s * 0.10f, cy + s * 0.14f)
                path.close()
                c.drawPath(path, f)
            }
            Glyph.BROWSER -> {
                c.drawCircle(cx, cy, s * 0.40f, p)
                c.drawLine(cx - s * 0.40f, cy, cx + s * 0.40f, cy, p)
                val oval = RectF(cx - s * 0.16f, cy - s * 0.40f, cx + s * 0.16f, cy + s * 0.40f)
                c.drawOval(oval, p)
            }
            Glyph.APPS -> {
                val d = s * 0.18f
                for (ix in -1..1 step 2) for (iy in -1..1 step 2) {
                    c.drawRoundRect(
                        RectF(cx + ix * d - s * 0.14f, cy + iy * d - s * 0.14f, cx + ix * d + s * 0.14f, cy + iy * d + s * 0.14f),
                        s * 0.04f, s * 0.04f, f
                    )
                }
            }
            Glyph.BACK -> {
                val path = Path()
                path.moveTo(cx + s * 0.14f, cy - s * 0.26f)
                path.lineTo(cx - s * 0.18f, cy)
                path.lineTo(cx + s * 0.14f, cy + s * 0.26f)
                c.drawPath(path, p)
            }
            Glyph.THEME -> {
                c.drawCircle(cx, cy, s * 0.38f, p)
                c.drawCircle(cx - s * 0.12f, cy - s * 0.10f, s * 0.08f, f)
                c.drawCircle(cx + s * 0.14f, cy - s * 0.06f, s * 0.08f, f)
                c.drawCircle(cx, cy + s * 0.18f, s * 0.08f, f)
            }
            Glyph.RECENTER -> {
                c.drawCircle(cx, cy, s * 0.36f, p)
                c.drawLine(cx, cy - s * 0.36f, cx, cy + s * 0.36f, p)
                c.drawLine(cx - s * 0.36f, cy, cx + s * 0.36f, cy, p)
            }
            Glyph.INFO -> {
                c.drawCircle(cx, cy, s * 0.38f, p)
                c.drawCircle(cx, cy - s * 0.18f, s * 0.05f, f)
                c.drawLine(cx, cy - s * 0.02f, cx, cy + s * 0.24f, p)
            }
            Glyph.RESET -> {
                val rect = RectF(cx - s * 0.34f, cy - s * 0.34f, cx + s * 0.34f, cy + s * 0.34f)
                c.drawArc(rect, 40f, 280f, false, p)
                val path = Path()
                path.moveTo(cx + s * 0.26f, cy - s * 0.36f)
                path.lineTo(cx + s * 0.38f, cy - s * 0.12f)
                path.lineTo(cx + s * 0.14f, cy - s * 0.08f)
                c.drawPath(path, p)
            }
            Glyph.NONE -> Unit
        }
    }

    /** Launcher card: glass background, accent glyph, label. */
    fun appCard(label: String, accent: Int, glyph: Glyph, highlighted: Boolean): Bitmap {
        val bmp = newBitmap(CARD_W, CARD_H)
        val c = Canvas(bmp)
        val w = CARD_W.toFloat()
        val h = CARD_H.toFloat()
        val rect = RectF(10f, 10f, w - 10f, h - 10f)

        val top = if (highlighted) 0xFF39496B.toInt() else 0xFF232B42.toInt()
        val bottom = if (highlighted) 0xFF1B2233.toInt() else 0xFF0E1220.toInt()
        c.drawRoundRect(rect, 58f, 58f, panelPaint(top, bottom))

        val border = stroke(if (highlighted) accent else 0x33FFFFFF, 5f)
        c.drawRoundRect(rect, 58f, 58f, border)

        // accent glow behind the glyph
        val glow = Paint(Paint.ANTI_ALIAS_FLAG)
        glow.color = accent
        glow.alpha = if (highlighted) 70 else 38
        glow.maskFilter = android.graphics.BlurMaskFilter(56f, android.graphics.BlurMaskFilter.Blur.NORMAL)
        c.drawCircle(w / 2f, h * 0.36f, 120f, glow)

        drawGlyph(c, glyph, w / 2f, h * 0.36f, 210f, accent)
        drawTextCentered(c, label, w / 2f, h * 0.74f, 54f, 0xFFF2F5FF.toInt(), bold, w - 60f)
        drawTextCentered(c, "OPEN", w / 2f, h * 0.88f, 30f, 0x99A8B8D8.toInt(), regular)
        return bmp
    }

    /** Small card used for theme previews and gallery tiles. */
    fun tile(image: Bitmap?, title: String, subtitle: String, accent: Int, highlighted: Boolean): Bitmap {
        val bmp = newBitmap(CARD_W, CARD_H)
        val c = Canvas(bmp)
        val w = CARD_W.toFloat()
        val h = CARD_H.toFloat()
        val rect = RectF(8f, 8f, w - 8f, h - 8f)
        c.drawRoundRect(rect, 40f, 40f, fill(if (highlighted) 0xFF2C3550.toInt() else 0xFF171C29.toInt()))
        if (image != null) {
            val save = c.save()
            val clip = Path().apply { addRoundRect(RectF(18f, 18f, w - 18f, h - 150f), 32f, 32f, Path.Direction.CW) }
            c.clipPath(clip)
            c.drawBitmap(image, null, RectF(18f, 18f, w - 18f, h - 150f), fill(0xFFFFFFFF.toInt()))
            c.restoreToCount(save)
        } else {
            c.drawRoundRect(RectF(18f, 18f, w - 18f, h - 150f), 32f, 32f, fill(0xFF0C1019.toInt()))
        }
        c.drawRoundRect(rect, 40f, 40f, stroke(if (highlighted) accent else 0x22FFFFFF, 4f))
        drawTextCentered(c, title, w / 2f, h - 96f, 40f, 0xFFEDF1FA.toInt(), bold, w - 50f)
        drawTextCentered(c, subtitle, w / 2f, h - 48f, 28f, 0x88AAB6CC.toInt(), regular, w - 50f)
        return bmp
    }

    /** Settings row: label, current value, chevron. */
    fun row(label: String, value: String, accent: Int, highlighted: Boolean, enabled: Boolean = true): Bitmap {
        val bmp = newBitmap(ROW_W, ROW_H)
        val c = Canvas(bmp)
        val w = ROW_W.toFloat()
        val h = ROW_H.toFloat()
        val rect = RectF(4f, 4f, w - 4f, h - 4f)
        c.drawRoundRect(rect, 34f, 34f, fill(if (highlighted) 0xFF2B3550.toInt() else 0xFF151A26.toInt()))
        c.drawRoundRect(rect, 34f, 34f, stroke(if (highlighted) accent else 0x1AFFFFFF, 4f))
        val textColor = if (enabled) 0xFFE8EDF8.toInt() else 0x77808CA0.toInt()
        drawText(c, label, 48f, h * 0.62f, 42f, textColor, regular)
        drawText(c, value, w - 84f, h * 0.62f, 40f, if (enabled) accent else 0x66808CA0.toInt(), bold, Paint.Align.RIGHT)
        return bmp
    }

    /** Header / hint / info text block with optional heading. */
    fun textBlock(
        title: String?,
        body: String,
        accent: Int,
        widthPx: Int = 1200,
        titleSize: Float = 64f,
        bodySize: Float = 36f
    ): Bitmap {
        val pad = 40
        val probe = newBitmap(widthPx, 64)
        val pc = Canvas(probe)
        var y = pad
        if (title != null) {
            drawParagraph(pc, title, pad, y, widthPx - pad * 2, titleSize, 0xFFFFFFFF.toInt(), bold)
            y += measure(title, widthPx - pad * 2, titleSize, bold) + 18
        }
        val bodyHeight = measure(body, widthPx - pad * 2, bodySize, regular)
        val total = y + bodyHeight + pad
        probe.recycle()

        val bmp = newBitmap(widthPx, total.coerceAtLeast(160))
        val c = Canvas(bmp)
        var cy = pad
        if (title != null) {
            cy += drawParagraph(c, title, pad, cy, widthPx - pad * 2, titleSize, 0xFFFFFFFF.toInt(), bold) + 18
        }
        drawParagraph(c, body, pad, cy, widthPx - pad * 2, bodySize, 0xC9D2E0F0.toInt(), regular)
        return bmp
    }

    private fun measure(text: String, width: Int, sizePx: Float, typeface: Typeface): Int {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
        tp.textSize = sizePx
        tp.typeface = typeface
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, width).build()
        return layout.height
    }

    /** Procedural wooden plank texture for the lodge environment's floor. */
    fun woodFloor(w: Int, h: Int): Bitmap {
        val bmp = newBitmap(w, h)
        val c = Canvas(bmp)
        c.drawColor(0xFF9A6C42.toInt())
        val rnd = java.util.Random(7L)
        val plank = h / 8
        for (row in 0 until 8) {
            val shade = 0.88f + rnd.nextFloat() * 0.24f
            val base = 0xFFB07C4C.toInt()
            val col = android.graphics.Color.rgb(
                ((android.graphics.Color.red(base) * shade).toInt()).coerceIn(0, 255),
                ((android.graphics.Color.green(base) * shade).toInt()).coerceIn(0, 255),
                ((android.graphics.Color.blue(base) * shade).toInt()).coerceIn(0, 255)
            )
            c.drawRect(0f, (row * plank).toFloat(), w.toFloat(), ((row + 1) * plank).toFloat(), fill(col))
            // grain
            val g = stroke(0x22603C22, 2f)
            for (line in 0 until 9) {
                val y = row * plank + rnd.nextFloat() * plank
                c.drawLine(0f, y, w.toFloat(), y + (rnd.nextFloat() - 0.5f) * 6f, g)
            }
            // gap between planks
            c.drawRect(0f, ((row + 1) * plank - 3).toFloat(), w.toFloat(), ((row + 1) * plank).toFloat(), fill(0x55321F10))
        }
        return bmp
    }

    /** Dark ceiling beams and boards. */
    fun woodCeiling(w: Int, h: Int): Bitmap {
        val bmp = newBitmap(w, h)
        val c = Canvas(bmp)
        c.drawColor(0xFF4A3322.toInt())
        val rnd = java.util.Random(11L)
        val board = h / 6
        for (row in 0 until 6) {
            val shade = 0.88f + rnd.nextFloat() * 0.22f
            val base = 0xFF5C4029.toInt()
            val col = android.graphics.Color.rgb(
                (android.graphics.Color.red(base) * shade).toInt().coerceIn(0, 255),
                (android.graphics.Color.green(base) * shade).toInt().coerceIn(0, 255),
                (android.graphics.Color.blue(base) * shade).toInt().coerceIn(0, 255)
            )
            c.drawRect(0f, (row * board).toFloat(), w.toFloat(), ((row + 1) * board).toFloat(), fill(col))
        }
        return bmp
    }

    /** Daylight seen through the lodge windows: sky, clouds, distant hills. */
    fun windowView(w: Int, h: Int): Bitmap {
        val bmp = newBitmap(w, h)
        val c = Canvas(bmp)
        val sky = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                0xFF4E8FD6.toInt(), 0xFFCFE8FA.toInt(), Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), sky)
        // sun glow
        val sun = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.RadialGradient(
                w * 0.72f, h * 0.28f, h * 0.42f,
                intArrayOf(0x88FFF6D8.toInt(), 0x00FFF6D8),
                null, Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), sun)
        // clouds
        val cloud = fill(0xCCFFFFFF.toInt())
        val rnd = java.util.Random(3L)
        for (i in 0 until 7) {
            val cx = rnd.nextFloat() * w
            val cy = h * (0.10f + rnd.nextFloat() * 0.42f)
            val rw = w * (0.10f + rnd.nextFloat() * 0.20f)
            c.drawOval(RectF(cx - rw, cy - rw * 0.22f, cx + rw, cy + rw * 0.22f), cloud)
            c.drawOval(RectF(cx - rw * 0.6f, cy - rw * 0.34f, cx + rw * 0.5f, cy + rw * 0.1f), cloud)
        }
        // hills / horizon band
        val hill = android.graphics.Path()
        hill.moveTo(0f, h * 0.86f)
        hill.lineTo(w * 0.18f, h * 0.72f)
        hill.lineTo(w * 0.34f, h * 0.80f)
        hill.lineTo(w * 0.52f, h * 0.66f)
        hill.lineTo(w * 0.70f, h * 0.78f)
        hill.lineTo(w * 0.86f, h * 0.70f)
        hill.lineTo(w.toFloat(), h * 0.80f)
        hill.lineTo(w.toFloat(), h.toFloat())
        hill.lineTo(0f, h.toFloat())
        hill.close()
        c.drawPath(hill, fill(0xFF3D5A63.toInt()))
        c.drawRect(0f, h * 0.93f, w.toFloat(), h.toFloat(), fill(0xFF2C4249.toInt()))
        return bmp
    }

    /** Address bar for the VR browser: URL on the left, status on the right. */
    fun browserBar(url: String, status: String, secure: Boolean): Bitmap {
        val w = 1600
        val h = 150
        val bmp = newBitmap(w, h)
        val c = Canvas(bmp)
        c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 46f, 46f, fill(0xF21B2430.toInt()))
        c.drawRoundRect(RectF(2f, 2f, w - 2f, h - 2f), 46f, 46f, stroke(0x664FC3F7, 3f))
        // Lock / globe dot
        c.drawCircle(70f, h / 2f, 18f, fill(if (secure) 0xFF4FC3F7.toInt() else 0xFF90A4AE.toInt()))
        drawText(c, url, 108f, h / 2f + 12f, 40f, 0xFFE8F1FF.toInt(), regular)
        val p = fill(0xFF9FB3C8.toInt())
        p.textSize = 30f
        p.typeface = regular
        p.textAlign = Paint.Align.RIGHT
        c.drawText(status, (w - 28).toFloat(), h / 2f + 11f, p)
        return bmp
    }

    /** Two-line status card used by the media players. */
    fun compactStatus(title: String, status: String, accent: Int): Bitmap {
        val w = 1200
        val h = 150
        val bmp = newBitmap(w, h)
        val c = Canvas(bmp)
        c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 40f, 40f, fill(0xE6151E28.toInt()))
        c.drawRoundRect(RectF(2f, 2f, w - 2f, h - 2f), 40f, 40f, stroke(accent and 0x55FFFFFF, 3f))
        drawText(c, title, 40f, 66f, 40f, 0xFFE8F1FF.toInt(), bold)
        drawText(c, status, 40f, 116f, 34f, 0xFF9FB3C8.toInt(), regular)
        return bmp
    }

    /** Small rounded action button used by the browser toolbar. */
    fun pill(label: String, accent: Int, highlighted: Boolean): Bitmap {
        val w = 320
        val h = 110
        val bmp = newBitmap(w, h)
        val c = Canvas(bmp)
        val bg = if (highlighted) 0xFF25414F.toInt() else 0xFF1A2530.toInt()
        c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 40f, 40f, fill(bg))
        c.drawRoundRect(RectF(2f, 2f, w - 2f, h - 2f), 40f, 40f, stroke(accent and 0x66FFFFFF, 3f))
        drawTextCentered(c, label, w / 2f, h / 2f, 40f, 0xFFE8F1FF.toInt(), bold, w - 40f)
        return bmp
    }

    /** Placeholder shown in the browser panel until the first page paint. */
    fun browserPlaceholder(message: String): Bitmap {
        val w = 1280
        val h = 760
        val bmp = newBitmap(w, h)
        val c = Canvas(bmp)
        c.drawColor(0xFF0E1620.toInt())
        c.drawRoundRect(RectF(60f, h / 2f - 110f, w - 60f, h / 2f + 110f), 30f, 30f, stroke(0x554FC3F7, 3f))
        drawTextCentered(c, message, w / 2f, h / 2f, 44f, 0xFFB8CCE0.toInt(), regular, w - 200f)
        return bmp
    }

    /** Gaze reticle, size and fill driven by dwell progress. */
    fun reticle(sizePx: Int, progress: Float, accent: Int): Bitmap {
        val bmp = newBitmap(sizePx, sizePx)
        val c = Canvas(bmp)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val r = sizePx * 0.32f
        c.drawCircle(cx, cy, r, stroke(0x66FFFFFF, sizePx * 0.035f))
        c.drawCircle(cx, cy, sizePx * 0.045f, fill(0xCCFFFFFF.toInt()))
        if (progress > 0f) {
            val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = accent
                strokeWidth = sizePx * 0.06f
                strokeCap = Paint.Cap.ROUND
            }
            c.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), -90f, 360f * progress.coerceIn(0f, 1f), false, arc)
        }
        return bmp
    }
}
