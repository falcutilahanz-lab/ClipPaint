package com.clippaint.studio.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.clippaint.studio.engine.StudioViewModel
import com.clippaint.studio.models.GridMode
import com.clippaint.studio.models.GuideType
import com.clippaint.studio.models.STUDIO_PAD
import com.clippaint.studio.models.SelectionState
import com.clippaint.studio.models.SnapMode
import com.clippaint.studio.models.SymmetryMode
import com.clippaint.studio.models.ToolType
import com.clippaint.studio.theme.LocalStudioPalette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun CanvasViewport(
    vm: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val tick = vm.canvasRenderTick
    val wobbleTick = vm.wobbleTick
    val viewRotation = vm.viewRotation
    val fitTick = vm.fitRequestTick
    val transformTick = vm.transformTick
    val sel = vm.selection
    val tf = vm.transform
    val isPlaying = vm.isPlaying

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                ClipPaintCanvasView(ctx, vm).also { view ->
                    view.post { view.fitToViewport() }
                }
            },
            update = { view ->
                if (view.lastRotation != viewRotation) {
                    view.lastRotation = viewRotation
                    view.invalidate()
                }
                // Trigger baked cache recomposition ONLY when state ticks advance
                if (view.lastFitTick != fitTick) {
                    view.lastFitTick = fitTick
                    view.fitToViewport()
                }
                if (view.lastCanvasTick != tick || view.lastTransformTick != transformTick) {
                    view.lastCanvasTick = tick
                    view.lastTransformTick = transformTick
                    view.lastWobbleTick = wobbleTick
                    view.rebuildBakedLayer()
                    view.invalidate()
                } else if (view.lastWobbleTick != wobbleTick) {
                    // Wobble tick only: re-warp the cached composite, no layer/onion recomposite
                    view.lastWobbleTick = wobbleTick
                    view.rebuildWobbleOnly()
                    view.invalidate()
                }
            }
        )

        // Rotate-canvas controls (two-finger twist also rotates the view)
        androidx.compose.foundation.layout.Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 8.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.hudBg)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "⟲",
                color = palette.textMain,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { vm.rotateView(-90f) }
            )
            Text(
                "⟳",
                color = palette.textMain,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { vm.rotateView(90f) }
            )
            if (abs(viewRotation) > 0.5f) {
                Text(
                    "${viewRotation.roundToInt()}°",
                    color = palette.accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { vm.resetViewRotation() }
                )
            }
        }

        // Subtle floating Flip/Own-layer pill when a selection bounding box is active
        if (sel != null && tf == null && !isPlaying) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 112.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.hudBg)
                    .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            vm.startTransform()
                            vm.transform?.let { it.flipH = !it.flipH; vm.previewTransform() }
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("Flip H", color = palette.textMain, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            vm.startTransform()
                            vm.transform?.let { it.flipV = !it.flipV; vm.previewTransform() }
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("Flip V", color = palette.textMain, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.accentSoft)
                        .clickable { vm.extractSelectionToOwnLayer() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("Own layer", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    LaunchedEffect(vm.canvasWidth, vm.canvasHeight) {
        vm.requestFitToViewport()
    }
}

/**
 * Dual-layer hardware-accelerated Canvas View:
 * 1) [bakedBitmap]: offscreen composited frame (updated only when stroke finishes, layer changes, frame switches, or wobble ticks)
 * 2) [activeOverlayBitmap]: holds ONLY the currently dragged stroke so dragging runs at 60-120fps without recompositing background layers, onion skins, or reference overlays.
 */
@SuppressLint("ViewConstructor")
class ClipPaintCanvasView(
    context: Context,
    private val vm: StudioViewModel
) : View(context) {

    var lastCanvasTick: Int = -1
    var lastFitTick: Int = -1
    var lastTransformTick: Int = -1
    var lastWobbleTick: Int = -1
    var lastRotation: Float = 0f
    private var lastPinchAngle = 0f
    private var twistAccum = 0f
    private var twisting = false
    private var undoPushedAtStart = false
    private var lastRawPt: PointF? = null
    private var strokeTool: ToolType = ToolType.PEN
    private val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private var bakedBitmap: Bitmap? = null
    // Wobble caches: un-warped composite + (reference/onion) overlay, only kept while wobble is ON
    private var cleanComp: Bitmap? = null
    private var wobbleOverlay: Bitmap? = null
    private var activeOverlayBitmap: Bitmap? = null
    private var activeOverlayCanvas: Canvas? = null

    private val bgDotPaint = Paint().apply { style = Paint.Style.FILL }
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val scrimPaint = Paint().apply { style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val gridPaint = Paint().apply { style = Paint.Style.STROKE }
    private val symPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(190, 236, 72, 153)
    }
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.rgb(6, 182, 212)
        strokeWidth = 2.5f
    }
    private val guideFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(44, 6, 182, 212)
    }
    private val guideKnobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.rgb(6, 182, 212)
    }
    private val selWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
    }
    private val selDarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.BLACK
    }
    private val selBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.rgb(99, 102, 241)
        strokeWidth = 3f
    }
    private val handleFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val handleTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(17, 17, 27)
        textAlign = Paint.Align.CENTER
        textSize = 26f
        isFakeBoldText = true
    }

    // Gesture & input state
    private var isDrawingStroke = false
    private var isPanning = false
    private var isDraggingGuide = false
    private var isRotatingBox = false
    private var resizeHandle: String? = null
    private var rotateStartAngle = 0f
    private var rotateOrigDeg = 0f
    private var resizeStartX = 0f
    private var resizeStartY = 0f
    private var resizeOrigSx = 1f
    private var resizeOrigSy = 1f
    private var resizeOrigTx = 0f
    private var resizeOrigTy = 0f

    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var lastStrokePt: PointF? = null
    private var strokeStartPt: PointF? = null
    private var strokeCurrPt: PointF? = null
    private var lastStrokeTimeMs = 0L
    private val lassoPts = ArrayList<PointF>()
    private var guideStartPt: PointF? = null

    // Multi-touch pinch + 2-finger tap Undo / 3-finger tap Redo
    private var maxPointerCount = 0
    private var multiDownTime = 0L
    private var multiMoved = false
    private var lastPinchDist = 0f
    private var lastPinchMidX = 0f
    private var lastPinchMidY = 0f
    private val startPointerPos = HashMap<Int, PointF>()

    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)
        isFocusable = true
        isClickable = true
    }

    fun fitToViewport() {
        if (width <= 0 || height <= 0) return
        val padTop = 76f * resources.displayMetrics.density
        val padBottom = 64f * resources.displayMetrics.density
        val scaleX = (width - 40f * resources.displayMetrics.density) / vm.canvasWidth
        val scaleY = (height - padTop - padBottom) / vm.canvasHeight
        vm.viewZoom = min(scaleX, scaleY).coerceIn(0.1f, 4f)
        vm.viewPanX = 0f
        vm.viewPanY = (padTop - padBottom) / 2f
        rebuildBakedLayer()
        invalidate()
    }

    /** Cheap path for wobble ticks: re-warp the cached composite instead of recompositing every layer. */
    fun rebuildWobbleOnly() {
        val baked = bakedBitmap
        val clean = cleanComp
        if (baked == null || clean == null || !vm.wobble.enabled ||
            clean.width != baked.width || clean.height != baked.height
        ) {
            rebuildBakedLayer()
            return
        }
        baked.eraseColor(Color.TRANSPARENT)
        val c = Canvas(baked)
        val bgPaint = Paint().apply { color = Color.rgb(212, 212, 216) }
        c.drawRect(
            STUDIO_PAD.toFloat(),
            STUDIO_PAD.toFloat(),
            (STUDIO_PAD + vm.canvasWidth).toFloat(),
            (STUDIO_PAD + vm.canvasHeight).toFloat(),
            bgPaint
        )
        vm.compositor.drawWithWobble(c, clean, vm.wobble, paint = bitmapPaint)
        wobbleOverlay?.let { c.drawBitmap(it, 0f, 0f, null) }
    }

    fun rebuildBakedLayer() {
        val fullW = vm.fullWidth
        val fullH = vm.fullHeight
        if (fullW <= 0 || fullH <= 0) return

        val baked = bakedBitmap?.takeIf { it.width == fullW && it.height == fullH }
            ?: Bitmap.createBitmap(fullW, fullH, Bitmap.Config.ARGB_8888).also {
                bakedBitmap?.recycle()
                bakedBitmap = it
            }
        baked.eraseColor(Color.TRANSPARENT)
        val c = Canvas(baked)

        // Canvas backdrop color
        val bgPaint = Paint().apply { color = Color.rgb(212, 212, 216) }
        c.drawRect(
            STUDIO_PAD.toFloat(),
            STUDIO_PAD.toFloat(),
            (STUDIO_PAD + vm.canvasWidth).toFloat(),
            (STUDIO_PAD + vm.canvasHeight).toFloat(),
            bgPaint
        )

        val comp = vm.compositor.compositeFrame(
            frames = vm.frames,
            frameIndex = vm.activeFrameIndex,
            canvasWidth = vm.canvasWidth,
            canvasHeight = vm.canvasHeight,
            paper = vm.paper,
            includeBg = true,
            includeScratchpad = true
        )
        var oc: Canvas = c
        if (vm.wobble.enabled) {
            // keep our own copy of the clean composite (the compositor's buffer is shared and gets overwritten)
            val clean = cleanComp?.takeIf { it.width == fullW && it.height == fullH }
                ?: Bitmap.createBitmap(fullW, fullH, Bitmap.Config.ARGB_8888).also {
                    cleanComp?.recycle()
                    cleanComp = it
                }
            clean.eraseColor(Color.TRANSPARENT)
            Canvas(clean).drawBitmap(comp, 0f, 0f, null)
            val ov = wobbleOverlay?.takeIf { it.width == fullW && it.height == fullH }
                ?: Bitmap.createBitmap(fullW, fullH, Bitmap.Config.ARGB_8888).also {
                    wobbleOverlay?.recycle()
                    wobbleOverlay = it
                }
            ov.eraseColor(Color.TRANSPARENT)
            oc = Canvas(ov)
            vm.compositor.drawWithWobble(c, clean, vm.wobble, paint = bitmapPaint)
        } else {
            cleanComp?.recycle(); cleanComp = null
            wobbleOverlay?.recycle(); wobbleOverlay = null
            c.drawBitmap(comp, 0f, 0f, bitmapPaint)
        }

        // Cached blue reference overlay (#38BDF8)
        if (vm.pinnedRef.enabled && !vm.isPlaying && vm.frames.size > 1) {
            val ref = vm.compositor.getCachedRefOverlay(
                frames = vm.frames,
                activeFrameIndex = vm.activeFrameIndex,
                refCount = vm.pinnedRef.count,
                canvasWidth = vm.canvasWidth,
                canvasHeight = vm.canvasHeight,
                paper = vm.paper
            )
            bitmapPaint.alpha = (vm.pinnedRef.opacity * 255f).roundToInt()
            oc.drawBitmap(ref, 0f, 0f, bitmapPaint)
            bitmapPaint.alpha = 255
        }

        // Onion skin
        if (vm.onion.enabled && !vm.isPlaying && vm.frames.size > 1) {
            val range = vm.onion.range.coerceIn(1, 3)
            val baseOp = vm.onion.opacity
            for (d in 1..range) {
                val factor = (range - d + 1).toFloat() / range
                val prevIdx = vm.activeFrameIndex - d
                if (prevIdx >= 0) {
                    val prevBmp = vm.compositor.renderTintedOnionFrame(
                        vm.frames, prevIdx, Color.rgb(0xEF, 0x44, 0x44),
                        vm.canvasWidth, vm.canvasHeight, vm.paper
                    )
                    bitmapPaint.alpha = (baseOp * factor * 255f).roundToInt()
                    oc.drawBitmap(prevBmp, 0f, 0f, bitmapPaint)
                }
                val nextIdx = vm.activeFrameIndex + d
                if (nextIdx < vm.frames.size) {
                    val nextBmp = vm.compositor.renderTintedOnionFrame(
                        vm.frames, nextIdx, Color.rgb(0x22, 0xC5, 0x5E),
                        vm.canvasWidth, vm.canvasHeight, vm.paper
                    )
                    bitmapPaint.alpha = (baseOp * factor * 255f).roundToInt()
                    oc.drawBitmap(nextBmp, 0f, 0f, bitmapPaint)
                }
            }
            bitmapPaint.alpha = 255
        }
        if (oc !== c) wobbleOverlay?.let { c.drawBitmap(it, 0f, 0f, null) }

        // Ensure active stroke overlay bitmap matches canvas size
        if (activeOverlayBitmap?.width != fullW || activeOverlayBitmap?.height != fullH) {
            activeOverlayBitmap?.recycle()
            val ov = Bitmap.createBitmap(fullW, fullH, Bitmap.Config.ARGB_8888)
            activeOverlayBitmap = ov
            activeOverlayCanvas = Canvas(ov)
        }
    }

    private fun screenToCanvas(sx: Float, sy: Float): PointF {
        val cx = width / 2f + vm.viewPanX
        val cy = height / 2f + vm.viewPanY
        val a = Math.toRadians(-vm.viewRotation.toDouble())
        val ca = cos(a).toFloat()
        val sa = sin(a).toFloat()
        val dx = sx - cx
        val dy = sy - cy
        val rx = dx * ca - dy * sa
        val ry = dx * sa + dy * ca
        return PointF(
            rx / vm.viewZoom + vm.canvasWidth / 2f + STUDIO_PAD,
            ry / vm.viewZoom + vm.canvasHeight / 2f + STUDIO_PAD
        )
    }

    private fun canvasToScreen(px: Float, py: Float): PointF {
        val cx = width / 2f + vm.viewPanX
        val cy = height / 2f + vm.viewPanY
        val a = Math.toRadians(vm.viewRotation.toDouble())
        val ca = cos(a).toFloat()
        val sa = sin(a).toFloat()
        val lx = (px - STUDIO_PAD - vm.canvasWidth / 2f) * vm.viewZoom
        val ly = (py - STUDIO_PAD - vm.canvasHeight / 2f) * vm.viewZoom
        return PointF(cx + lx * ca - ly * sa, cy + lx * sa + ly * ca)
    }

    /** Screen-space finger movement -> canvas-space movement (accounts for zoom and view rotation). */
    private fun screenDeltaToCanvas(dx: Float, dy: Float): PointF {
        val a = Math.toRadians(-vm.viewRotation.toDouble())
        val ca = cos(a).toFloat()
        val sa = sin(a).toFloat()
        return PointF((dx * ca - dy * sa) / vm.viewZoom, (dx * sa + dy * ca) / vm.viewZoom)
    }

    private fun isInsideCanvas(pt: PointF): Boolean =
        pt.x in STUDIO_PAD.toFloat()..(STUDIO_PAD + vm.canvasWidth).toFloat() &&
            pt.y in STUDIO_PAD.toFloat()..(STUDIO_PAD + vm.canvasHeight).toFloat()

    private fun snapGuide(pt: PointF, isDown: Boolean): PointF {
        val g = vm.guide
        if (g.type == GuideType.OFF || vm.transform != null ||
            vm.activeTool in setOf(ToolType.FILL, ToolType.EYEDROPPER, ToolType.LASSO, ToolType.RECT_SELECT, ToolType.PAN, ToolType.TRANSFORM)
        ) {
            return pt
        }
        if (isDown) guideStartPt = pt
        val s = guideStartPt ?: pt
        val rad = Math.toRadians(g.angle.toDouble())
        var ux = cos(rad).toFloat()
        var uy = sin(rad).toFloat()

        if (g.type == GuideType.OVAL) {
            val dx = pt.x - g.x
            val dy = pt.y - g.y
            val lx = dx * ux + dy * uy
            val ly = -dx * uy + dy * ux
            val k = hypot(lx / (g.width / 2f), ly / (g.height / 2f)).coerceAtLeast(0.001f)
            return PointF(
                g.x + (lx * ux - ly * uy) / k,
                g.y + (lx * uy + ly * ux) / k
            )
        }
        if (g.type == GuideType.PERSPECTIVE) {
            val d = hypot(s.x - g.x, s.y - g.y).coerceAtLeast(0.001f)
            ux = (s.x - g.x) / d
            uy = (s.y - g.y) / d
        }
        val t = (pt.x - s.x) * ux + (pt.y - s.y) * uy
        return PointF(s.x + t * ux, s.y + t * uy)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val isLight = vm.isLightTheme
        canvas.drawColor(if (isLight) Color.rgb(0xE2, 0xE8, 0xF0) else Color.rgb(0x0B, 0x0D, 0x13))

        // Subtle viewport dot grid
        bgDotPaint.color = if (isLight) Color.rgb(0xCB, 0xD5, 0xE1) else Color.rgb(0x1F, 0x24, 0x33)
        val spacing = (22f * resources.displayMetrics.density).roundToInt().coerceAtLeast(24)
        var gy = spacing / 2
        while (gy < height) {
            var gx = spacing / 2
            while (gx < width) {
                canvas.drawCircle(gx.toFloat(), gy.toFloat(), 1.5f, bgDotPaint)
                gx += spacing
            }
            gy += spacing
        }

        val cx = width / 2f + vm.viewPanX
        val cy = height / 2f + vm.viewPanY
        val z = vm.viewZoom
        val cw = vm.canvasWidth.toFloat()
        val ch = vm.canvasHeight.toFloat()
        val pad = STUDIO_PAD.toFloat()

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(vm.viewRotation)
        canvas.scale(z, z)
        canvas.translate(-cw / 2f - pad, -ch / 2f - pad)

        // 1) Baked Canvas Layer
        bakedBitmap?.let { canvas.drawBitmap(it, 0f, 0f, bitmapPaint) }

        // 2) Active Stroke Overlay (ONLY during finger/stylus drag!)
        if (isDrawingStroke && vm.aids.snap == SnapMode.OFF) {
            overlayPaint.alpha = (vm.brushEngine.overlayAlphaFor(vm.brush) * 255f).roundToInt()
            activeOverlayBitmap?.let { canvas.drawBitmap(it, 0f, 0f, overlayPaint) }
        }

        // Scratchpad dimming outside canvas boundaries
        scrimPaint.color = if (isLight) Color.argb(38, 15, 23, 42) else Color.argb(180, 8, 10, 15)
        canvas.drawRect(0f, 0f, cw + pad * 2f, pad, scrimPaint)
        canvas.drawRect(0f, pad + ch, cw + pad * 2f, ch + pad * 2f, scrimPaint)
        canvas.drawRect(0f, pad, pad, pad + ch, scrimPaint)
        canvas.drawRect(pad + cw, pad, cw + pad * 2f, pad + ch, scrimPaint)

        // Canvas border
        borderPaint.color = if (isLight) Color.argb(85, 15, 23, 42) else Color.argb(72, 255, 255, 255)
        borderPaint.strokeWidth = 1.5f / z
        canvas.drawRect(pad, pad, pad + cw, pad + ch, borderPaint)

        // Grid Overlay (Custom 2..32 or Pixel)
        if (vm.aids.grid == GridMode.CUSTOM) {
            val divs = vm.aids.gridDivs.coerceIn(2, 32)
            gridPaint.color = Color.argb(115, 99, 102, 241)
            gridPaint.strokeWidth = 1f / z
            for (i in 1 until divs) {
                val x = pad + (cw * i) / divs
                val y = pad + (ch * i) / divs
                canvas.drawLine(x, pad, x, pad + ch, gridPaint)
                canvas.drawLine(pad, y, pad + cw, y, gridPaint)
            }
        } else if (vm.aids.grid == GridMode.PIXEL && z >= 2f) {
            gridPaint.color = Color.argb(42, 255, 255, 255)
            gridPaint.strokeWidth = 1f / z
            var x = 0
            while (x <= vm.canvasWidth) {
                canvas.drawLine(pad + x, pad, pad + x, pad + ch, gridPaint)
                x++
            }
            var y = 0
            while (y <= vm.canvasHeight) {
                canvas.drawLine(pad, pad + y, pad + cw, pad + y, gridPaint)
                y++
            }
        }

        // Symmetry axes
        if (vm.aids.symmetry != SymmetryMode.OFF) {
            symPaint.strokeWidth = 1.5f / z
            symPaint.pathEffect = DashPathEffect(floatArrayOf(8f / z, 6f / z), 0f)
            if (vm.aids.symmetry == SymmetryMode.VERTICAL || vm.aids.symmetry == SymmetryMode.QUADRANT) {
                val mx = pad + cw / 2f
                canvas.drawLine(mx, pad, mx, pad + ch, symPaint)
            }
            if (vm.aids.symmetry == SymmetryMode.HORIZONTAL || vm.aids.symmetry == SymmetryMode.QUADRANT) {
                val my = pad + ch / 2f
                canvas.drawLine(pad, my, pad + cw, my, symPaint)
            }
            symPaint.pathEffect = null
        }

        // Snap line / circle preview
        if (isDrawingStroke && vm.aids.snap != SnapMode.OFF && strokeStartPt != null && strokeCurrPt != null) {
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = vm.brush.color
                alpha = (vm.brush.opacity * 215).roundToInt()
                style = Paint.Style.STROKE
                strokeWidth = vm.brush.size.toFloat()
                strokeCap = Paint.Cap.ROUND
            }
            val s = strokeStartPt!!
            val e = strokeCurrPt!!
            if (vm.aids.snap == SnapMode.LINE) {
                canvas.drawLine(s.x, s.y, e.x, e.y, sp)
            } else {
                val r = hypot(e.x - s.x, e.y - s.y)
                canvas.drawCircle(s.x, s.y, r, sp)
            }
        }

        // Selection marching dashes
        val sel = vm.selection
        if (sel != null && vm.transform == null && !vm.isPlaying) {
            val dash = DashPathEffect(floatArrayOf(7f / z, 6f / z), 0f)
            val dashOff = DashPathEffect(floatArrayOf(7f / z, 6f / z), 6f / z)
            selWhitePaint.strokeWidth = 1.6f / z
            selDarkPaint.strokeWidth = 1.6f / z
            selWhitePaint.pathEffect = dash
            selDarkPaint.pathEffect = dashOff
            val path = Path()
            when (sel) {
                is SelectionState.Rect -> path.addRect(sel.rect, Path.Direction.CW)
                is SelectionState.Lasso -> if (sel.points.size > 1) {
                    path.moveTo(sel.points[0].x, sel.points[0].y)
                    for (i in 1 until sel.points.size) path.lineTo(sel.points[i].x, sel.points[i].y)
                    path.close()
                }
            }
            canvas.drawPath(path, selWhitePaint)
            canvas.drawPath(path, selDarkPaint)
        }

        canvas.restore()

        // Screen-space Ruler Guide overlay
        drawRulerGuide(canvas)

        // Screen-space Transform / Selection Bounding Box with corner handles + rotate knob (↻)
        drawTransformBox(canvas)
    }

    private fun drawRulerGuide(canvas: Canvas) {
        val g = vm.guide
        if (g.type == GuideType.OFF) return
        val sc = canvasToScreen(g.x, g.y)
        canvas.save()
        when (g.type) {
            GuideType.LINE -> {
                canvas.rotate(g.angle + vm.viewRotation, sc.x, sc.y)
                canvas.drawRect(sc.x - 2500f, sc.y, sc.x + 2500f, sc.y + 32f, guideFillPaint)
                canvas.drawLine(sc.x - 2500f, sc.y, sc.x + 2500f, sc.y, guidePaint)
            }
            GuideType.OVAL -> {
                canvas.rotate(g.angle + vm.viewRotation, sc.x, sc.y)
                val rx = g.width * vm.viewZoom / 2f
                val ry = g.height * vm.viewZoom / 2f
                canvas.drawOval(RectF(sc.x - rx, sc.y - ry, sc.x + rx, sc.y + ry), guidePaint)
            }
            GuideType.PERSPECTIVE -> {
                val p = Paint(guidePaint).apply { alpha = 120 }
                for (i in 0 until 24) {
                    val a = i * PI / 12.0
                    canvas.drawLine(
                        sc.x, sc.y,
                        sc.x + (cos(a) * 3000.0).toFloat(),
                        sc.y + (sin(a) * 3000.0).toFloat(),
                        p
                    )
                }
                canvas.drawLine(0f, sc.y, width.toFloat(), sc.y, guidePaint)
            }
            GuideType.OFF -> Unit
        }
        canvas.restore()

        // Draggable center knob
        canvas.drawCircle(sc.x, sc.y, 18f, guideKnobPaint)
        borderPaint.color = Color.WHITE
        borderPaint.strokeWidth = 3f
        canvas.drawCircle(sc.x, sc.y, 18f, borderPaint)
    }

    private fun getActiveBoxScreenRect(): Triple<RectF, PointF, Float>? {
        val tf = vm.transform
        val b = when {
            tf != null && !tf.isKeyframe -> tf.fgBounds
            tf == null && vm.selection != null -> vm.selection?.bounds()
            else -> null
        } ?: return null
        if (b.width() < 3f || b.height() < 3f || vm.isPlaying) return null

        val k = tf?.scale ?: 1f
        val kx = k * (tf?.sx ?: 1f)
        val ky = k * (tf?.sy ?: 1f)
        val rot = tf?.rotation ?: 0f
        val a = Math.toRadians(rot.toDouble())
        val px = tf?.pivotX ?: 0f
        val py = tf?.pivotY ?: 0f
        val flipH = if (tf?.flipH == true) -1f else 1f
        val flipV = if (tf?.flipV == true) -1f else 1f
        val dx = (b.centerX() - px) * kx * flipH
        val dy = (b.centerY() - py) * ky * flipV
        val worldX = px + (tf?.tx ?: 0f) + (dx * cos(a) - dy * sin(a)).toFloat()
        val worldY = py + (tf?.ty ?: 0f) + (dx * sin(a) + dy * cos(a)).toFloat()
        val sc = canvasToScreen(worldX, worldY)
        val sw = b.width() * kx * vm.viewZoom
        val sh = b.height() * ky * vm.viewZoom
        return Triple(RectF(sc.x - sw / 2f, sc.y - sh / 2f, sc.x + sw / 2f, sc.y + sh / 2f), sc, rot + vm.viewRotation)
    }

    private fun drawTransformBox(canvas: Canvas) {
        val (rect, center, rot) = getActiveBoxScreenRect() ?: return
        canvas.save()
        canvas.rotate(rot, center.x, center.y)
        selBoxPaint.pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        canvas.drawRect(rect, selBoxPaint)
        selBoxPaint.pathEffect = null

        val hr = 11f
        val handles = listOf(
            rect.left to rect.top,
            rect.right to rect.top,
            rect.right to rect.bottom,
            rect.left to rect.bottom
        )
        for ((hx, hy) in handles) {
            canvas.drawRoundRect(RectF(hx - hr, hy - hr, hx + hr, hy + hr), 4f, 4f, handleFillPaint)
            canvas.drawRoundRect(RectF(hx - hr, hy - hr, hx + hr, hy + hr), 4f, 4f, selBoxPaint)
        }

        // Rotate knob (↻) above bounding box
        val rx = center.x
        val ry = rect.top - 48f
        canvas.drawLine(center.x, rect.top, rx, ry + 20f, selBoxPaint)
        canvas.drawCircle(rx, ry, 20f, handleFillPaint)
        canvas.drawCircle(rx, ry, 20f, selBoxPaint)
        canvas.drawText("↻", rx, ry + 9f, handleTextPaint)
        canvas.restore()
    }

    private fun hitTestTransformControls(sx: Float, sy: Float): String? {
        val (rect, center, rot) = getActiveBoxScreenRect() ?: return null
        val rad = -Math.toRadians(rot.toDouble())
        val dx = sx - center.x
        val dy = sy - center.y
        val lx = center.x + (dx * cos(rad) - dy * sin(rad)).toFloat()
        val ly = center.y + (dx * sin(rad) + dy * cos(rad)).toFloat()

        // Rotate knob
        if (hypot(lx - center.x, ly - (rect.top - 48f)) <= 36f) return "rot"
        // Corners
        val tol = 34f
        if (hypot(lx - rect.left, ly - rect.top) <= tol) return "nw"
        if (hypot(lx - rect.right, ly - rect.top) <= tol) return "ne"
        if (hypot(lx - rect.right, ly - rect.bottom) <= tol) return "se"
        if (hypot(lx - rect.left, ly - rect.bottom) <= tol) return "sw"
        return null
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val count = event.pointerCount

        if (action == MotionEvent.ACTION_DOWN) {
            vm.showOverflowSheet = false
            vm.showMoreToolsSheet = false
            vm.showBrushPicker = false
            vm.frameMenuOpen = false
            maxPointerCount = 1
            multiDownTime = event.eventTime
            multiMoved = false
            startPointerPos.clear()
            startPointerPos[event.getPointerId(0)] = PointF(event.x, event.y)
        }

        if (action == MotionEvent.ACTION_POINTER_DOWN) {
            val idx = event.actionIndex
            val id = event.getPointerId(idx)
            startPointerPos[id] = PointF(event.getX(idx), event.getY(idx))
            maxPointerCount = max(maxPointerCount, count)
            if (count == 2) {
                isDrawingStroke = false
                isPanning = false
                activeOverlayBitmap?.eraseColor(Color.TRANSPARENT)
                lastPinchDist = hypot(event.getX(1) - event.getX(0), event.getY(1) - event.getY(0))
                lastPinchMidX = (event.getX(0) + event.getX(1)) / 2f
                lastPinchMidY = (event.getY(0) + event.getY(1)) / 2f
                lastPinchAngle = Math.toDegrees(
                    atan2((event.getY(1) - event.getY(0)).toDouble(), (event.getX(1) - event.getX(0)).toDouble())
                ).toFloat()
                twistAccum = 0f
                twisting = false
            }
            return true
        }

        if (action == MotionEvent.ACTION_MOVE && count >= 2) {
            val p0x = event.getX(0); val p0y = event.getY(0)
            val p1x = event.getX(1); val p1y = event.getY(1)
            val dist = hypot(p1x - p0x, p1y - p0y)
            val midX = (p0x + p1x) / 2f
            val midY = (p0y + p1y) / 2f

            startPointerPos[event.getPointerId(0)]?.let {
                if (hypot(p0x - it.x, p0y - it.y) > 16f) multiMoved = true
            }
            startPointerPos[event.getPointerId(1)]?.let {
                if (hypot(p1x - it.x, p1y - it.y) > 16f) multiMoved = true
            }

            if (lastPinchDist > 10f && dist > 10f) {
                vm.viewZoom = (vm.viewZoom * (dist / lastPinchDist)).coerceIn(0.1f, 8f)
            }
            // Two-finger twist rotates the canvas view (after a small dead-zone so pinch-zoom doesn't wobble it)
            val ang = Math.toDegrees(atan2((p1y - p0y).toDouble(), (p1x - p0x).toDouble())).toFloat()
            var dAng = ang - lastPinchAngle
            if (dAng > 180f) dAng -= 360f
            if (dAng < -180f) dAng += 360f
            lastPinchAngle = ang
            if (!twisting) {
                twistAccum += dAng
                if (abs(twistAccum) > 7f) {
                    twisting = true
                    multiMoved = true
                    vm.rotateView(twistAccum)
                }
            } else {
                vm.rotateView(dAng)
            }
            vm.viewPanX += midX - lastPinchMidX
            vm.viewPanY += midY - lastPinchMidY
            lastPinchDist = dist
            lastPinchMidX = midX
            lastPinchMidY = midY
            invalidate()
            return true
        }

        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (twisting) {
                val r = vm.viewRotation
                val nearest = (Math.round(r / 90f) * 90f)
                if (abs(r - nearest) <= 5f) vm.viewRotation = if (nearest >= 180f) nearest - 360f else nearest
                twisting = false
                invalidate()
            }
            if (maxPointerCount >= 2 && !multiMoved && (event.eventTime - multiDownTime) < 280L) {
                if (maxPointerCount == 2) {
                    vm.undo()
                    vm.showToast("Undo (2-finger tap)")
                } else {
                    vm.redo()
                    vm.showToast("Redo (3-finger tap)")
                }
                maxPointerCount = 0
                return true
            }
            maxPointerCount = 0
            lastPinchDist = 0f

            if (isDraggingGuide || isRotatingBox || resizeHandle != null) {
                isDraggingGuide = false
                isRotatingBox = false
                resizeHandle = null
                return true
            }
            if (isPanning) {
                isPanning = false
                return true
            }
            if (isDrawingStroke) {
                finishStroke()
            }
            return true
        }

        // Single-finger / stylus input
        when (action) {
            MotionEvent.ACTION_DOWN -> {
                val sx = event.x
                val sy = event.y

                // Guide center knob drag
                if (vm.guide.type != GuideType.OFF) {
                    val gs = canvasToScreen(vm.guide.x, vm.guide.y)
                    if (hypot(sx - gs.x, sy - gs.y) <= 34f) {
                        isDraggingGuide = true
                        lastTouchX = sx
                        lastTouchY = sy
                        return true
                    }
                }

                // Transform box rotate / corner resize handles
                val hit = hitTestTransformControls(sx, sy)
                if (hit != null) {
                    if (vm.transform == null) vm.startTransform()
                    val tf = vm.transform ?: return true
                    if (hit == "rot") {
                        isRotatingBox = true
                        val (_, center, _) = getActiveBoxScreenRect() ?: return true
                        rotateStartAngle = Math.toDegrees(atan2((sy - center.y).toDouble(), (sx - center.x).toDouble())).toFloat()
                        rotateOrigDeg = tf.rotation
                    } else {
                        resizeHandle = hit
                        resizeStartX = sx
                        resizeStartY = sy
                        resizeOrigSx = tf.sx
                        resizeOrigSy = tf.sy
                        resizeOrigTx = tf.tx
                        resizeOrigTy = tf.ty
                    }
                    return true
                }

                val pt = snapGuide(screenToCanvas(sx, sy), isDown = true)

                if (vm.activeTool == ToolType.PAN || (vm.transform == null && !isInsideCanvas(pt))) {
                    isPanning = true
                    lastTouchX = sx
                    lastTouchY = sy
                    return true
                }

                if (vm.activeTool == ToolType.TRANSFORM || vm.transform != null) {
                    if (vm.transform == null) vm.startTransform()
                    isDrawingStroke = true
                    lastTouchX = sx
                    lastTouchY = sy
                    return true
                }

                if (vm.activeTool == ToolType.EYEDROPPER) {
                    val comp = vm.compositor.compositeFrame(vm.frames, vm.activeFrameIndex, vm.canvasWidth, vm.canvasHeight, vm.paper)
                    val px = pt.x.toInt().coerceIn(0, comp.width - 1)
                    val py = pt.y.toInt().coerceIn(0, comp.height - 1)
                    val c = comp.getPixel(px, py)
                    if (Color.alpha(c) > 0) {
                        vm.updateBrushColor(c)
                        vm.showToast(String.format("Picked #%06X", 0xFFFFFF and c))
                    }
                    return true
                }

                val layer = vm.activeLayer()
                if (layer == null || !layer.visible) {
                    vm.showToast("Active layer is hidden")
                    return true
                }

                if (vm.activeTool == ToolType.FILL) {
                    vm.pushUndo()
                    vm.brushEngine.floodFill(
                        bitmap = layer.bitmap,
                        startX = pt.x.toInt(),
                        startY = pt.y.toInt(),
                        fillColor = vm.brush.color,
                        opacity = vm.brush.opacity,
                        canvasWidth = vm.canvasWidth,
                        canvasHeight = vm.canvasHeight,
                        alphaLock = layer.alphaLock
                    )
                    layer.isBlank = false
                    vm.updateFrameThumbnail(vm.activeFrameIndex)
                    vm.bumpUi()
                    vm.bumpCanvas()
                    return true
                }

                if (vm.activeTool == ToolType.RECT_SELECT || vm.activeTool == ToolType.LASSO) {
                    isDrawingStroke = true
                    strokeStartPt = pt
                    strokeCurrPt = pt
                    lassoPts.clear()
                    lassoPts.add(pt)
                    vm.selection = if (vm.activeTool == ToolType.RECT_SELECT) {
                        SelectionState.Rect(RectF(pt.x, pt.y, pt.x, pt.y))
                    } else {
                        SelectionState.Lasso(lassoPts.toList())
                    }
                    invalidate()
                    return true
                }

                // Start fast dual-layer stroke.
                // Eraser edits the layer live, so snapshot now; other strokes snapshot right before commit (no lag on touch-down).
                val eraserStroke = vm.activeTool == ToolType.ERASER ||
                    event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER
                undoPushedAtStart = eraserStroke
                if (eraserStroke) vm.pushUndo()
                vm.brushEngine.resetStabilizer()
                activeOverlayBitmap?.eraseColor(Color.TRANSPARENT)
                val sPt = vm.brushEngine.applyStabilizer(pt, vm.brush.stabilizer)
                isDrawingStroke = true
                strokeStartPt = sPt
                strokeCurrPt = sPt
                lastStrokePt = sPt
                lastStrokeTimeMs = event.eventTime

                val pressure = if (event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS) event.pressure else 0.5f
                val tilt = event.getAxisValue(MotionEvent.AXIS_TILT)
                val effectivePressure = if (tilt > 0.1f) (pressure * (1f + tilt * 0.15f)) else pressure
                val effectiveTool = if (event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER) ToolType.ERASER else vm.activeTool
                strokeTool = effectiveTool
                lastRawPt = pt

                if (vm.aids.snap == SnapMode.OFF) {
                    activeOverlayCanvas?.let { oc ->
                        vm.brushEngine.drawDabSegment(
                            canvas = oc,
                            p1 = sPt,
                            p2 = PointF(sPt.x + 0.01f, sPt.y + 0.01f),
                            pressure = effectivePressure,
                            dtMs = 16f,
                            tool = effectiveTool,
                            brush = vm.brush,
                            canvasWidth = vm.canvasWidth,
                            canvasHeight = vm.canvasHeight,
                            symmetry = vm.aids.symmetry,
                            alphaLock = false,
                            selection = vm.selection,
                            uniformAlpha = true
                        )
                    }
                    // For eraser, erase live on the layer bitmap so background reveals immediately
                    if (effectiveTool == ToolType.ERASER) {
                        vm.brushEngine.drawDabSegment(
                            canvas = Canvas(layer.bitmap),
                            p1 = sPt,
                            p2 = PointF(sPt.x + 0.01f, sPt.y + 0.01f),
                            pressure = effectivePressure,
                            dtMs = 16f,
                            tool = ToolType.ERASER,
                            brush = vm.brush,
                            canvasWidth = vm.canvasWidth,
                            canvasHeight = vm.canvasHeight,
                            symmetry = vm.aids.symmetry,
                            alphaLock = layer.alphaLock,
                            selection = vm.selection
                        )
                        rebuildBakedLayer()
                    }
                }
                layer.isBlank = false
                invalidate()
            }

            MotionEvent.ACTION_MOVE -> {
                if (isDraggingGuide) {
                    val d = screenDeltaToCanvas(event.x - lastTouchX, event.y - lastTouchY)
                    vm.guide = vm.guide.copy(x = vm.guide.x + d.x, y = vm.guide.y + d.y)
                    lastTouchX = event.x
                    lastTouchY = event.y
                    invalidate()
                    return true
                }

                if (isRotatingBox) {
                    val tf = vm.transform ?: return true
                    val (_, center, _) = getActiveBoxScreenRect() ?: return true
                    val ang = Math.toDegrees(atan2((event.y - center.y).toDouble(), (event.x - center.x).toDouble())).toFloat()
                    tf.rotation = (((rotateOrigDeg + ang - rotateStartAngle) + 540f) % 360f) - 180f
                    vm.previewTransform()
                    return true
                }

                val rh = resizeHandle
                if (rh != null) {
                    val tf = vm.transform ?: return true
                    val b = tf.fgBounds ?: return true
                    val z = (vm.viewZoom * tf.scale).coerceAtLeast(0.01f)
                    val mx = event.x - resizeStartX
                    val my = event.y - resizeStartY
                    val a = Math.toRadians(tf.rotation.toDouble())
                    val aScreen = Math.toRadians((tf.rotation + vm.viewRotation).toDouble())
                    val lx = (mx * cos(aScreen) + my * sin(aScreen)).toFloat()
                    val ly = (-mx * sin(aScreen) + my * cos(aScreen)).toFloat()
                    val hx = if (rh.contains('e')) 1f else -1f
                    val hy = if (rh.contains('s')) 1f else -1f
                    tf.sx = (resizeOrigSx + hx * lx / max(1f, b.width() * z)).coerceAtLeast(0.05f)
                    tf.sy = (resizeOrigSy + hy * ly / max(1f, b.height() * z)).coerceAtLeast(0.05f)
                    val gx = hx * b.width() * (tf.sx - resizeOrigSx) * tf.scale / 2f
                    val gy = hy * b.height() * (tf.sy - resizeOrigSy) * tf.scale / 2f
                    tf.tx = resizeOrigTx + (gx * cos(a) - gy * sin(a)).toFloat()
                    tf.ty = resizeOrigTy + (gx * sin(a) + gy * cos(a)).toFloat()
                    vm.previewTransform()
                    return true
                }

                if (isPanning) {
                    vm.viewPanX += event.x - lastTouchX
                    vm.viewPanY += event.y - lastTouchY
                    lastTouchX = event.x
                    lastTouchY = event.y
                    invalidate()
                    return true
                }

                if (!isDrawingStroke) return true

                val tf = vm.transform
                if (tf != null) {
                    val d = screenDeltaToCanvas(event.x - lastTouchX, event.y - lastTouchY)
                    tf.tx += d.x
                    tf.ty += d.y
                    lastTouchX = event.x
                    lastTouchY = event.y
                    vm.previewTransform()
                    return true
                }

                if (vm.activeTool == ToolType.RECT_SELECT) {
                    val s = strokeStartPt ?: return true
                    val p = snapGuide(screenToCanvas(event.x, event.y), false)
                    vm.selection = SelectionState.Rect(
                        RectF(min(s.x, p.x), min(s.y, p.y), max(s.x, p.x), max(s.y, p.y))
                    )
                    invalidate()
                    return true
                }

                if (vm.activeTool == ToolType.LASSO) {
                    val p = snapGuide(screenToCanvas(event.x, event.y), false)
                    lassoPts.add(p)
                    vm.selection = SelectionState.Lasso(lassoPts.toList())
                    invalidate()
                    return true
                }

                if (vm.aids.snap != SnapMode.OFF) {
                    strokeCurrPt = snapGuide(screenToCanvas(event.x, event.y), false)
                    invalidate()
                    return true
                }

                val layer = vm.activeLayer() ?: return true
                val oc = activeOverlayCanvas ?: return true
                val effectiveTool = if (event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER) ToolType.ERASER else vm.activeTool
                val targetCanvas = if (effectiveTool == ToolType.ERASER) Canvas(layer.bitmap) else oc

                // Consume ALL historical points so fast stylus/finger sketches never skip points
                val histSize = event.historySize
                for (h in 0 until histSize) {
                    val hp = snapGuide(screenToCanvas(event.getHistoricalX(0, h), event.getHistoricalY(0, h)), false)
                    val sPt = vm.brushEngine.applyStabilizer(hp, vm.brush.stabilizer)
                    val hTime = event.getHistoricalEventTime(h)
                    val dt = max(1f, (hTime - lastStrokeTimeMs).toFloat())
                    val pres = if (event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS) event.getHistoricalPressure(0, h) else 0.5f
                    val prev = lastStrokePt ?: sPt
                    vm.brushEngine.drawDabSegment(
                        canvas = targetCanvas,
                        p1 = prev,
                        p2 = sPt,
                        pressure = pres,
                        dtMs = dt,
                        tool = effectiveTool,
                        brush = vm.brush,
                        canvasWidth = vm.canvasWidth,
                        canvasHeight = vm.canvasHeight,
                        symmetry = vm.aids.symmetry,
                        alphaLock = if (effectiveTool == ToolType.ERASER) layer.alphaLock else false,
                        selection = vm.selection,
                        uniformAlpha = effectiveTool != ToolType.ERASER
                    )
                    lastStrokePt = sPt
                    lastStrokeTimeMs = hTime
                }

                // Current event point
                val cp = snapGuide(screenToCanvas(event.x, event.y), false)
                lastRawPt = cp
                val sPt = vm.brushEngine.applyStabilizer(cp, vm.brush.stabilizer)
                val dt = max(1f, (event.eventTime - lastStrokeTimeMs).toFloat())
                val pres = if (event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS) event.pressure else 0.5f
                val prev = lastStrokePt ?: sPt
                vm.brushEngine.drawDabSegment(
                    canvas = targetCanvas,
                    p1 = prev,
                    p2 = sPt,
                    pressure = pres,
                    dtMs = dt,
                    tool = effectiveTool,
                    brush = vm.brush,
                    canvasWidth = vm.canvasWidth,
                    canvasHeight = vm.canvasHeight,
                    symmetry = vm.aids.symmetry,
                    alphaLock = if (effectiveTool == ToolType.ERASER) layer.alphaLock else false,
                    selection = vm.selection,
                    uniformAlpha = effectiveTool != ToolType.ERASER
                )
                lastStrokePt = sPt
                lastStrokeTimeMs = event.eventTime

                if (effectiveTool == ToolType.ERASER) {
                    rebuildBakedLayer()
                }
                invalidate()
            }
        }
        return true
    }

    /**
     * The stabilizer averages the last N points, so the drawn line always trails the finger.
     * On release, feed the final finger position until the smoothed point catches up,
     * so the stroke ends exactly where the finger lifted instead of stopping short.
     */
    private fun flushStabilizerTail() {
        val stab = vm.brush.stabilizer
        if (stab <= 0) return
        val raw = lastRawPt ?: return
        var prev = lastStrokePt ?: return
        val layer = vm.activeLayer() ?: return
        val tool = strokeTool
        val target = if (tool == ToolType.ERASER) Canvas(layer.bitmap) else (activeOverlayCanvas ?: return)
        repeat(stab + 1) {
            val sPt = vm.brushEngine.applyStabilizer(raw, stab)
            vm.brushEngine.drawDabSegment(
                canvas = target,
                p1 = prev,
                p2 = sPt,
                pressure = 0.5f,
                dtMs = 8f,
                tool = tool,
                brush = vm.brush,
                canvasWidth = vm.canvasWidth,
                canvasHeight = vm.canvasHeight,
                symmetry = vm.aids.symmetry,
                alphaLock = if (tool == ToolType.ERASER) layer.alphaLock else false,
                selection = vm.selection,
                uniformAlpha = tool != ToolType.ERASER
            )
            prev = sPt
        }
        lastStrokePt = prev
    }

    private fun finishStroke() {
        isDrawingStroke = false
        if (vm.activeTool == ToolType.RECT_SELECT || vm.activeTool == ToolType.LASSO) {
            if (vm.selection?.bounds() == null) {
                vm.selection = null
            }
            vm.bumpUi()
            invalidate()
            return
        }
        if (vm.transform != null) return
        if (vm.aids.snap == SnapMode.OFF) flushStabilizerTail()

        val layer = vm.activeLayer()
        if (layer != null) {
            if (vm.aids.snap != SnapMode.OFF && strokeStartPt != null && strokeCurrPt != null) {
                if (!undoPushedAtStart) vm.pushUndo()
                undoPushedAtStart = true
                val c = Canvas(layer.bitmap)
                c.save()
                vm.selection?.let { vm.brushEngine.clipToSelection(c, it) }
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = vm.brush.color
                    alpha = (vm.brush.opacity * 255f).roundToInt()
                    style = Paint.Style.STROKE
                    strokeWidth = vm.brush.size.toFloat()
                    strokeCap = Paint.Cap.ROUND
                }
                val p1s = vm.brushEngine.getSymmetryPoints(strokeStartPt!!, vm.canvasWidth, vm.canvasHeight, vm.aids.symmetry)
                val p2s = vm.brushEngine.getSymmetryPoints(strokeCurrPt!!, vm.canvasWidth, vm.canvasHeight, vm.aids.symmetry)
                for (i in p1s.indices) {
                    if (vm.aids.snap == SnapMode.LINE) {
                        c.drawLine(p1s[i].x, p1s[i].y, p2s[i].x, p2s[i].y, p)
                    } else {
                        val r = hypot(p2s[i].x - p1s[i].x, p2s[i].y - p1s[i].y)
                        c.drawCircle(p1s[i].x, p1s[i].y, r, p)
                    }
                }
                c.restore()
                layer.isBlank = false
            } else if (vm.activeTool != ToolType.ERASER) {
                // Commit active stroke overlay into the active layer ONCE
                activeOverlayBitmap?.let { ov ->
                    if (!undoPushedAtStart) vm.pushUndo()
                    undoPushedAtStart = true
                    val commitAlpha = (vm.brushEngine.overlayAlphaFor(vm.brush) * 255f).roundToInt()
                    val lc = Canvas(layer.bitmap)
                    lc.save()
                    if (layer.alphaLock) {
                        val p = Paint().apply {
                            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_ATOP)
                            alpha = commitAlpha
                        }
                        lc.drawBitmap(ov, 0f, 0f, p)
                    } else {
                        overlayPaint.alpha = commitAlpha
                        lc.drawBitmap(ov, 0f, 0f, overlayPaint)
                    }
                    lc.restore()
                    ov.eraseColor(Color.TRANSPARENT)
                }
            }
        }
        vm.updateFrameThumbnail(vm.activeFrameIndex)
        rebuildBakedLayer()
        vm.bumpUi()
        vm.bumpCanvas()
        invalidate()
    }
}
