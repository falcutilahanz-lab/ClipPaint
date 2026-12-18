package com.clippaint.studio.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.clippaint.studio.models.BrushConfig
import com.clippaint.studio.models.BrushVariant
import com.clippaint.studio.models.STUDIO_PAD
import com.clippaint.studio.models.SelectionState
import com.clippaint.studio.models.ShapeType
import com.clippaint.studio.models.SymmetryMode
import com.clippaint.studio.models.ToolType
import java.util.ArrayDeque
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

class BrushEngine {
    private val smoothQueue = ArrayDeque<PointF>()
    private val rng = Random(42)

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val eraserXfer = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    private val srcAtopXfer = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)

    // Low-pass filtered stroke width so speed jitter does not create a "beaded" / dotted line
    private var smoothedSize = -1f

    fun resetStabilizer() {
        smoothQueue.clear()
        smoothedSize = -1f
    }

    /** Opacity applied when the stroke overlay is shown/committed (BALLPEN/MARKER draw the overlay fully opaque). */
    fun overlayAlphaFor(brush: BrushConfig): Float = when (brush.variant) {
        BrushVariant.BALLPEN -> brush.opacity.coerceIn(0.01f, 1f)
        BrushVariant.MARKER -> brush.opacity.coerceIn(0.01f, 1f) * 0.65f
        else -> 1f
    }

    fun applyStabilizer(pt: PointF, stabilizer: Int): PointF {
        if (stabilizer <= 0) return PointF(pt.x, pt.y)
        smoothQueue.addLast(PointF(pt.x, pt.y))
        while (smoothQueue.size > stabilizer + 1) {
            smoothQueue.removeFirst()
        }
        var wx = 0f
        var wy = 0f
        var wSum = 0f
        var i = 1
        for (p in smoothQueue) {
            wx += p.x * i
            wy += p.y * i
            wSum += i
            i++
        }
        return PointF(wx / wSum, wy / wSum)
    }

    fun getSymmetryPoints(
        pt: PointF,
        canvasWidth: Int,
        canvasHeight: Int,
        symmetry: SymmetryMode
    ): List<PointF> {
        val cx = STUDIO_PAD + canvasWidth / 2f
        val cy = STUDIO_PAD + canvasHeight / 2f
        val result = ArrayList<PointF>(4)
        result.add(pt)
        if (symmetry == SymmetryMode.VERTICAL || symmetry == SymmetryMode.QUADRANT) {
            result.add(PointF(2f * cx - pt.x, pt.y))
        }
        if (symmetry == SymmetryMode.HORIZONTAL || symmetry == SymmetryMode.QUADRANT) {
            result.add(PointF(pt.x, 2f * cy - pt.y))
        }
        if (symmetry == SymmetryMode.QUADRANT) {
            result.add(PointF(2f * cx - pt.x, 2f * cy - pt.y))
        }
        return result
    }

    fun drawDabSegment(
        canvas: Canvas,
        p1: PointF,
        p2: PointF,
        pressure: Float,
        dtMs: Float,
        tool: ToolType,
        brush: BrushConfig,
        canvasWidth: Int,
        canvasHeight: Int,
        symmetry: SymmetryMode,
        alphaLock: Boolean,
        selection: SelectionState? = null,
        uniformAlpha: Boolean = false
    ) {
        val baseSize = brush.size.toFloat().coerceAtLeast(1f)
        val dist = hypot(p2.x - p1.x, p2.y - p1.y)
        val speed = if (dtMs > 0f) dist / dtMs else 0f
        val pFactor = if (pressure > 0.01f && abs(pressure - 0.5f) > 0.02f) {
            0.4f + pressure.coerceIn(0f, 1.5f) * 0.9f
        } else {
            (1.15f - speed * 0.15f).coerceIn(0.55f, 1.15f)
        }
        val rawSize = max(1f, baseSize * pFactor)
        val size = if (smoothedSize < 0f) rawSize else smoothedSize + (rawSize - smoothedSize) * 0.25f
        smoothedSize = size
        val alphaInt = (brush.opacity.coerceIn(0.01f, 1f) * 255f).roundToInt()
        // Ballpen/Marker overlay strokes are drawn fully opaque and faded as a whole, so overlapping round caps never stack into dots
        val strokeAlpha = if (uniformAlpha && (brush.variant == BrushVariant.BALLPEN || brush.variant == BrushVariant.MARKER)) 255 else alphaInt

        canvas.save()
        if (selection != null) {
            clipToSelection(canvas, selection)
        }

        val pts1 = getSymmetryPoints(p1, canvasWidth, canvasHeight, symmetry)
        val pts2 = getSymmetryPoints(p2, canvasWidth, canvasHeight, symmetry)

        if (tool == ToolType.ERASER) {
            strokePaint.xfermode = eraserXfer
            strokePaint.color = Color.BLACK
            strokePaint.alpha = alphaInt
            strokePaint.strokeWidth = size
            strokePaint.strokeCap = Paint.Cap.ROUND
            strokePaint.strokeJoin = Paint.Join.ROUND
            for (i in pts1.indices) {
                canvas.drawLine(pts1[i].x, pts1[i].y, pts2[i].x, pts2[i].y, strokePaint)
            }
            strokePaint.xfermode = null
            canvas.restore()
            return
        }

        val xfer = if (alphaLock) srcAtopXfer else null
        val r = Color.red(brush.color)
        val g = Color.green(brush.color)
        val b = Color.blue(brush.color)

        when (brush.variant) {
            BrushVariant.BALLPEN -> {
                strokePaint.xfermode = xfer
                strokePaint.color = brush.color
                strokePaint.alpha = strokeAlpha
                strokePaint.strokeWidth = size
                strokePaint.strokeCap = Paint.Cap.ROUND
                strokePaint.strokeJoin = Paint.Join.ROUND
                for (i in pts1.indices) {
                    canvas.drawLine(pts1[i].x, pts1[i].y, pts2[i].x, pts2[i].y, strokePaint)
                }
                strokePaint.xfermode = null
            }

            BrushVariant.MARKER -> {
                strokePaint.xfermode = xfer
                strokePaint.color = brush.color
                strokePaint.alpha = if (uniformAlpha) 255 else (alphaInt * 0.65f).roundToInt()
                strokePaint.strokeWidth = baseSize * 1.15f
                strokePaint.strokeCap = Paint.Cap.SQUARE
                strokePaint.strokeJoin = Paint.Join.ROUND
                for (i in pts1.indices) {
                    canvas.drawLine(pts1[i].x, pts1[i].y, pts2[i].x, pts2[i].y, strokePaint)
                }
                strokePaint.xfermode = null
            }

            BrushVariant.PIXEL, BrushVariant.PIXEL_DITHER -> {
                fillPaint.xfermode = xfer
                fillPaint.color = brush.color
                fillPaint.alpha = alphaInt
                val px = max(1, (baseSize / 4f).roundToInt())
                val steps = max(1, ceil(dist / max(1f, px / 2f)).toInt())
                val isDither = brush.variant == BrushVariant.PIXEL_DITHER
                for (k in 0..steps) {
                    val t = k.toFloat() / steps
                    val q = PointF(p1.x + (p2.x - p1.x) * t, p1.y + (p2.y - p1.y) * t)
                    for (sp in getSymmetryPoints(q, canvasWidth, canvasHeight, symmetry)) {
                        val gx = floor(sp.x / px).toInt()
                        val gy = floor(sp.y / px).toInt()
                        if (!isDither || (gx + gy) % 2 == 0) {
                            canvas.drawRect(
                                (gx * px).toFloat(),
                                (gy * px).toFloat(),
                                ((gx + 1) * px).toFloat(),
                                ((gy + 1) * px).toFloat(),
                                fillPaint
                            )
                        }
                    }
                }
                fillPaint.xfermode = null
            }

            BrushVariant.CALLIGRAPHY -> {
                strokePaint.xfermode = xfer
                strokePaint.color = brush.color
                strokePaint.alpha = alphaInt
                strokePaint.strokeWidth = max(1.5f, size / 6f)
                strokePaint.strokeCap = Paint.Cap.BUTT
                val steps = max(1, ceil(dist / 1.5f).toInt())
                for (k in 0..steps) {
                    val t = k.toFloat() / steps
                    val q = PointF(p1.x + (p2.x - p1.x) * t, p1.y + (p2.y - p1.y) * t)
                    for (sp in getSymmetryPoints(q, canvasWidth, canvasHeight, symmetry)) {
                        canvas.drawLine(
                            sp.x - size / 2f, sp.y + size / 2f,
                            sp.x + size / 2f, sp.y - size / 2f,
                            strokePaint
                        )
                    }
                }
                strokePaint.xfermode = null
            }

            BrushVariant.PENCIL_HB -> {
                fillPaint.xfermode = xfer
                fillPaint.color = brush.color
                val steps = max(1, ceil(dist / 2f).toInt())
                for (s in 0..steps) {
                    val t = s.toFloat() / steps
                    val q = PointF(p1.x + (p2.x - p1.x) * t, p1.y + (p2.y - p1.y) * t)
                    for (sp in getSymmetryPoints(q, canvasWidth, canvasHeight, symmetry)) {
                        val gc = max(3, ceil(size * 0.8f).toInt())
                        for (j in 0 until gc) {
                            val ang = rng.nextFloat() * 2f * PI.toFloat()
                            val rad = rng.nextFloat() * (size * 0.5f)
                            fillPaint.alpha = (alphaInt * (0.15f + rng.nextFloat() * 0.45f)).roundToInt()
                            val dx = sp.x + cos(ang) * rad
                            val dy = sp.y + sin(ang) * rad
                            canvas.drawRect(dx, dy, dx + 1.8f, dy + 1.8f, fillPaint)
                        }
                    }
                }
                fillPaint.xfermode = null
            }

            BrushVariant.PENCIL_6B, BrushVariant.CHARCOAL, BrushVariant.SPRAY -> {
                fillPaint.xfermode = xfer
                fillPaint.color = brush.color
                val v = brush.variant
                val steps = max(1, ceil(dist / 1.5f).toInt())
                for (k in 0..steps) {
                    val t = k.toFloat() / steps
                    val q = PointF(p1.x + (p2.x - p1.x) * t, p1.y + (p2.y - p1.y) * t)
                    for (sp in getSymmetryPoints(q, canvasWidth, canvasHeight, symmetry)) {
                        val n = when (v) {
                            BrushVariant.SPRAY -> 3
                            BrushVariant.PENCIL_6B -> ceil(size * 1.6f).toInt().coerceAtMost(28)
                            else -> ceil(size * 1.2f).toInt().coerceAtMost(24)
                        }
                        for (j in 0 until n) {
                            val ang = rng.nextFloat() * 2f * PI.toFloat()
                            val spread = when (v) {
                                BrushVariant.SPRAY -> 1.5f
                                BrushVariant.CHARCOAL -> 0.9f
                                else -> 0.5f
                            }
                            val rad = rng.nextFloat() * size * spread
                            val dot = when (v) {
                                BrushVariant.CHARCOAL -> 1.2f + rng.nextFloat() * 2.8f
                                BrushVariant.SPRAY -> 2.2f
                                else -> 1.6f
                            }
                            val aFactor = when (v) {
                                BrushVariant.PENCIL_6B -> 0.45f
                                BrushVariant.SPRAY -> 0.85f
                                else -> 0.2f + rng.nextFloat() * 0.3f
                            }
                            fillPaint.alpha = (alphaInt * aFactor).roundToInt()
                            val dx = sp.x + cos(ang) * rad
                            val dy = sp.y + sin(ang) * rad
                            canvas.drawRect(dx, dy, dx + dot, dy + dot, fillPaint)
                        }
                    }
                }
                fillPaint.xfermode = null
            }

            BrushVariant.AIRBRUSH -> {
                fillPaint.xfermode = xfer
                val rad = size * 1.3f
                val steps = max(1, ceil(dist / max(2f, size * 0.2f)).toInt())
                val centerColor = Color.argb((alphaInt * 0.22f).roundToInt(), r, g, b)
                val edgeColor = Color.argb(0, r, g, b)
                for (s in 0..steps) {
                    val t = s.toFloat() / steps
                    val q = PointF(p1.x + (p2.x - p1.x) * t, p1.y + (p2.y - p1.y) * t)
                    for (sp in getSymmetryPoints(q, canvasWidth, canvasHeight, symmetry)) {
                        fillPaint.shader = RadialGradient(
                            sp.x, sp.y, rad,
                            centerColor, edgeColor, Shader.TileMode.CLAMP
                        )
                        canvas.drawCircle(sp.x, sp.y, rad, fillPaint)
                    }
                }
                fillPaint.shader = null
                fillPaint.xfermode = null
            }
        }
        canvas.restore()
    }

    fun renderBrushPreview(variant: BrushVariant, width: Int = 220, height: Int = 64): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        val previewBrush = BrushConfig(
            size = 12,
            opacity = 1f,
            stabilizer = 0,
            color = 0xFF1E1E2E.toInt(),
            variant = variant
        )
        smoothedSize = -1f
        val steps = 28
        var prev = PointF(20f, height / 2f)
        for (i in 1..steps) {
            val t = i.toFloat() / steps
            val curr = PointF(
                20f + t * (width - 40f),
                height / 2f + sin(t * 2f * PI.toFloat()) * (height * 0.26f)
            )
            drawDabSegment(
                canvas = c,
                p1 = prev,
                p2 = curr,
                pressure = 0.5f,
                dtMs = 16f,
                tool = variant.baseTool,
                brush = previewBrush,
                canvasWidth = width,
                canvasHeight = height,
                symmetry = SymmetryMode.OFF,
                alphaLock = false
            )
            prev = curr
        }
        smoothedSize = -1f
        return bmp
    }

    fun floodFill(
        bitmap: Bitmap,
        startX: Int,
        startY: Int,
        fillColor: Int,
        opacity: Float,
        canvasWidth: Int,
        canvasHeight: Int,
        alphaLock: Boolean
    ) {
        val w = bitmap.width
        val h = bitmap.height
        val minX = STUDIO_PAD
        val maxX = min(w - 1, STUDIO_PAD + canvasWidth - 1)
        val minY = STUDIO_PAD
        val maxY = min(h - 1, STUDIO_PAD + canvasHeight - 1)
        if (startX !in minX..maxX || startY !in minY..maxY) return

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val target = pixels[startY * w + startX]
        val tr = Color.red(target)
        val tg = Color.green(target)
        val tb = Color.blue(target)
        val ta = Color.alpha(target)

        val fa = (opacity.coerceIn(0f, 1f) * 255f).roundToInt()
        val fr = Color.red(fillColor)
        val fg = Color.green(fillColor)
        val fb = Color.blue(fillColor)
        val replacement = Color.argb(fa, fr, fg, fb)
        if (target == replacement) return

        val tol = 32
        fun matches(c: Int): Boolean =
            abs(Color.red(c) - tr) <= tol &&
                abs(Color.green(c) - tg) <= tol &&
                abs(Color.blue(c) - tb) <= tol &&
                abs(Color.alpha(c) - ta) <= tol

        val visited = BooleanArray(w * h)
        val stackX = IntArray(w * h)
        val stackY = IntArray(w * h)
        var sp = 0
        stackX[sp] = startX
        stackY[sp] = startY
        sp++

        while (sp > 0) {
            sp--
            val x = stackX[sp]
            val y = stackY[sp]
            if (x < minX || x > maxX || y < minY || y > maxY) continue
            val idx = y * w + x
            if (visited[idx]) continue
            val c = pixels[idx]
            if (!matches(c)) continue
            visited[idx] = true
            if (!alphaLock || Color.alpha(c) > 0) {
                pixels[idx] = replacement
            }
            if (sp + 4 < stackX.size) {
                if (x + 1 <= maxX && !visited[idx + 1]) { stackX[sp] = x + 1; stackY[sp] = y; sp++ }
                if (x - 1 >= minX && !visited[idx - 1]) { stackX[sp] = x - 1; stackY[sp] = y; sp++ }
                if (y + 1 <= maxY && !visited[idx + w]) { stackX[sp] = x; stackY[sp] = y + 1; sp++ }
                if (y - 1 >= minY && !visited[idx - w]) { stackX[sp] = x; stackY[sp] = y - 1; sp++ }
            }
        }

        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    fun clipToSelection(canvas: Canvas, selection: SelectionState) {
        val path = Path()
        when (selection) {
            is SelectionState.Rect -> path.addRect(selection.rect, Path.Direction.CW)
            is SelectionState.Lasso -> {
                if (selection.points.size > 2) {
                    path.moveTo(selection.points[0].x, selection.points[0].y)
                    for (i in 1 until selection.points.size) {
                        path.lineTo(selection.points[i].x, selection.points[i].y)
                    }
                    path.close()
                }
            }
        }
        canvas.clipPath(path)
    }

    fun createShapeOrTextBitmap(
        fullWidth: Int,
        fullHeight: Int,
        type: ShapeType,
        w: Float,
        h: Float,
        color: Int,
        text: String,
        fontFamily: String
    ): Pair<Bitmap, PointF> {
        val bmp = Bitmap.createBitmap(fullWidth, fullHeight, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = fullWidth / 2f
        val cy = fullHeight / 2f

        if (type == ShapeType.TEXT) {
            val safeText = text.ifBlank { "Text" }
            val textSize = h.coerceIn(12f, 300f)
            val typeface = when (fontFamily) {
                "Georgia" -> Typeface.SERIF
                "Courier New" -> Typeface.MONOSPACE
                "Impact" -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                else -> Typeface.SANS_SERIF
            }
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                this.textSize = textSize
                this.typeface = typeface
                textAlign = Paint.Align.CENTER
            }
            val fm = p.fontMetrics
            val baseline = cy - (fm.ascent + fm.descent) / 2f
            c.drawText(safeText, cx, baseline, p)
        } else {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.STROKE
                strokeWidth = 6f
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
            }
            val left = cx - w / 2f
            val top = cy - h / 2f
            val rect = RectF(left, top, left + w, top + h)
            when (type) {
                ShapeType.RECT -> c.drawRect(rect, p)
                ShapeType.ELLIPSE -> c.drawOval(rect, p)
                ShapeType.LINE -> c.drawLine(left, cy, left + w, cy, p)
                ShapeType.TRIANGLE -> {
                    val path = Path().apply {
                        moveTo(cx, top)
                        lineTo(left + w, top + h)
                        lineTo(left, top + h)
                        close()
                    }
                    c.drawPath(path, p)
                }
                ShapeType.STAR -> {
                    val path = Path()
                    for (i in 0 until 10) {
                        val a = i * PI / 5.0 - PI / 2.0
                        val k = if (i % 2 == 1) 0.22f else 0.5f
                        val px = cx + (cos(a) * w * k).toFloat()
                        val py = cy + (sin(a) * h * k).toFloat()
                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    path.close()
                    c.drawPath(path, p)
                }
                ShapeType.TEXT -> Unit
            }
        }
        return bmp to PointF(cx, cy)
    }

    fun computeAlphaBounds(bitmap: Bitmap): RectF? {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        var x0 = w
        var y0 = h
        var x1 = -1
        var y1 = -1
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                if ((pixels[rowOffset + x] ushr 24) > 0) {
                    if (x < x0) x0 = x
                    if (x > x1) x1 = x
                    if (y < y0) y0 = y
                    if (y > y1) y1 = y
                }
            }
        }
        return if (x1 < 0) null else RectF(x0.toFloat(), y0.toFloat(), (x1 + 1).toFloat(), (y1 + 1).toFloat())
    }
}
