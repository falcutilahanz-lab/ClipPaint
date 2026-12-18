package com.clippaint.studio.engine

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import com.clippaint.studio.models.BlendModeType
import com.clippaint.studio.models.FrameData
import com.clippaint.studio.models.KeyframeData
import com.clippaint.studio.models.PaperConfig
import com.clippaint.studio.models.PaperTexture
import com.clippaint.studio.models.STUDIO_PAD
import com.clippaint.studio.models.WobbleConfig
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

class Compositor {
    private var compBitmap: Bitmap? = null
    private var clipBitmap: Bitmap? = null
    private var onionBitmap: Bitmap? = null
    private var refBitmap: Bitmap? = null
    private var refCacheKey: String? = null

    private val layerPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val texPaint = Paint()
    private val srcAtopXfer = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)

    private fun ensureOffscreen(fullW: Int, fullH: Int) {
        if (compBitmap?.width != fullW || compBitmap?.height != fullH) {
            compBitmap?.recycle()
            clipBitmap?.recycle()
            onionBitmap?.recycle()
            compBitmap = Bitmap.createBitmap(fullW, fullH, Bitmap.Config.ARGB_8888)
            clipBitmap = Bitmap.createBitmap(fullW, fullH, Bitmap.Config.ARGB_8888)
            onionBitmap = Bitmap.createBitmap(fullW, fullH, Bitmap.Config.ARGB_8888)
            refCacheKey = null
        }
    }

    fun invalidateRefCache() {
        refCacheKey = null
    }

    fun getLayerKeyframeTransform(
        frames: List<FrameData>,
        frameIdx: Int,
        layerIdx: Int
    ): Pair<KeyframeData, Bitmap>? {
        if (frameIdx < 0 || frames.isEmpty()) return null
        var prevIdx = -1
        var prevKf: KeyframeData? = null
        var prevBitmap: Bitmap? = null
        for (k in frameIdx downTo 0) {
            val l = frames[k].layers.getOrNull(layerIdx)
            if (l?.keyframe != null) {
                prevIdx = k
                prevKf = l.keyframe
                prevBitmap = l.bitmap
                break
            }
        }
        var nextIdx = -1
        var nextKf: KeyframeData? = null
        var nextBitmap: Bitmap? = null
        for (k in frameIdx until frames.size) {
            val l = frames[k].layers.getOrNull(layerIdx)
            if (l?.keyframe != null) {
                nextIdx = k
                nextKf = l.keyframe
                nextBitmap = l.bitmap
                break
            }
        }
        if (prevKf == null && nextKf == null) return null
        val curHasKf = prevIdx == frameIdx
        if (!curHasKf && !(prevKf != null && nextKf != null && prevIdx < frameIdx && frameIdx < nextIdx)) {
            return null
        }
        val baseIdx = if (prevKf != null) prevIdx else nextIdx
        val baseKf = prevKf ?: nextKf!!
        var sourceBmp = (if (prevKf != null) prevBitmap else nextBitmap)!!
        if (frames[baseIdx].layers.getOrNull(layerIdx)?.isBlank == true) {
            for (k in baseIdx downTo 0) {
                val l = frames[k].layers.getOrNull(layerIdx)
                if (l != null && !l.isBlank) {
                    sourceBmp = l.bitmap
                    break
                }
            }
        }
        if (prevKf != null && nextKf != null && prevIdx != nextIdx) {
            var t = (frameIdx - prevIdx).toFloat() / (nextIdx - prevIdx).toFloat()
            t = t * t * (3f - 2f * t) // smoothstep
            val interp = KeyframeData(
                tx = prevKf.tx + (nextKf.tx - prevKf.tx) * t,
                ty = prevKf.ty + (nextKf.ty - prevKf.ty) * t,
                scale = prevKf.scale + (nextKf.scale - prevKf.scale) * t,
                rotation = prevKf.rotation + (nextKf.rotation - prevKf.rotation) * t
            )
            return interp to sourceBmp
        }
        return baseKf to sourceBmp
    }

    private fun applyBlendMode(paint: Paint, mode: BlendModeType) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            paint.xfermode = null
            paint.blendMode = when (mode) {
                BlendModeType.NORMAL -> BlendMode.SRC_OVER
                BlendModeType.MULTIPLY -> BlendMode.MULTIPLY
                BlendModeType.SCREEN -> BlendMode.SCREEN
                BlendModeType.OVERLAY -> BlendMode.OVERLAY
            }
        } else {
            paint.xfermode = when (mode) {
                BlendModeType.NORMAL -> null
                BlendModeType.MULTIPLY -> PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
                BlendModeType.SCREEN -> PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                BlendModeType.OVERLAY -> PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
            }
        }
    }

    private fun clearBlendMode(paint: Paint) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            paint.blendMode = BlendMode.SRC_OVER
        }
        paint.xfermode = null
    }

    fun compositeFrame(
        frames: List<FrameData>,
        frameIndex: Int,
        canvasWidth: Int,
        canvasHeight: Int,
        paper: PaperConfig,
        includeBg: Boolean = true,
        includeScratchpad: Boolean = true
    ): Bitmap {
        val fullW = canvasWidth + STUDIO_PAD * 2
        val fullH = canvasHeight + STUDIO_PAD * 2
        ensureOffscreen(fullW, fullH)
        val out = compBitmap!!
        out.eraseColor(Color.TRANSPARENT)
        val frame = frames.getOrNull(frameIndex) ?: return out
        val target = Canvas(out)

        val clipBmp = clipBitmap!!
        val clipCanvas = Canvas(clipBmp)

        var i = 0
        while (i < frame.layers.size) {
            val layer = frame.layers[i]
            if (!layer.visible) {
                i++
                continue
            }
            if (!includeBg && i == 0 && layer.name.equals("background", ignoreCase = true)) {
                i++
                continue
            }
            if (layer.clippingMask) {
                i++
                continue
            }

            var hasClips = false
            var j = i + 1
            while (j < frame.layers.size && frame.layers[j].clippingMask) {
                if (frame.layers[j].visible) hasClips = true
                j++
            }

            if (!hasClips) {
                val kfPair = getLayerKeyframeTransform(frames, frameIndex, i)
                val srcBmp = if (layer.isBlank && kfPair != null) kfPair.second else layer.bitmap
                target.save()
                if (!includeScratchpad) {
                    target.clipRect(STUDIO_PAD, STUDIO_PAD, STUDIO_PAD + canvasWidth, STUDIO_PAD + canvasHeight)
                }
                if (kfPair != null) {
                    val kf = kfPair.first
                    val cx = STUDIO_PAD + canvasWidth / 2f + kf.tx
                    val cy = STUDIO_PAD + canvasHeight / 2f + kf.ty
                    target.translate(cx, cy)
                    target.rotate(kf.rotation)
                    target.scale(kf.scale, kf.scale)
                    target.translate(-(STUDIO_PAD + canvasWidth / 2f), -(STUDIO_PAD + canvasHeight / 2f))
                }
                applyBlendMode(layerPaint, layer.blendMode)
                layerPaint.alpha = (layer.opacity.coerceIn(0f, 1f) * 255f).roundToInt()
                target.drawBitmap(srcBmp, 0f, 0f, layerPaint)
                clearBlendMode(layerPaint)
                target.restore()

                if (includeBg && i == 0 && layer.name.equals("background", ignoreCase = true)) {
                    drawPaperOverlays(target, canvasWidth, canvasHeight, paper)
                }
            } else {
                clipBmp.eraseColor(Color.TRANSPARENT)
                layerPaint.alpha = 255
                clearBlendMode(layerPaint)
                clipCanvas.drawBitmap(layer.bitmap, 0f, 0f, layerPaint)

                var cIdx = i + 1
                while (cIdx < frame.layers.size && frame.layers[cIdx].clippingMask) {
                    val clipLayer = frame.layers[cIdx]
                    if (clipLayer.visible) {
                        layerPaint.xfermode = srcAtopXfer
                        layerPaint.alpha = (clipLayer.opacity.coerceIn(0f, 1f) * 255f).roundToInt()
                        clipCanvas.drawBitmap(clipLayer.bitmap, 0f, 0f, layerPaint)
                    }
                    cIdx++
                }
                clearBlendMode(layerPaint)
                target.save()
                applyBlendMode(layerPaint, layer.blendMode)
                layerPaint.alpha = (layer.opacity.coerceIn(0f, 1f) * 255f).roundToInt()
                if (includeScratchpad) {
                    target.drawBitmap(clipBmp, 0f, 0f, layerPaint)
                } else {
                    val srcRect = Rect(STUDIO_PAD, STUDIO_PAD, STUDIO_PAD + canvasWidth, STUDIO_PAD + canvasHeight)
                    target.drawBitmap(clipBmp, srcRect, srcRect, layerPaint)
                }
                clearBlendMode(layerPaint)
                target.restore()
            }
            i++
        }
        return out
    }

    private fun drawPaperOverlays(
        target: Canvas,
        canvasWidth: Int,
        canvasHeight: Int,
        paper: PaperConfig
    ) {
        val left = STUDIO_PAD.toFloat()
        val top = STUDIO_PAD.toFloat()
        val right = left + canvasWidth
        val bottom = top + canvasHeight

        val bg = paper.bgImageBitmap
        if (bg != null && !bg.isRecycled) {
            val k = maxOf(canvasWidth.toFloat() / bg.width, canvasHeight.toFloat() / bg.height)
            val dw = bg.width * k
            val dh = bg.height * k
            val dx = left + (canvasWidth - dw) / 2f
            val dy = top + (canvasHeight - dh) / 2f
            target.save()
            target.clipRect(left, top, right, bottom)
            layerPaint.alpha = 255
            target.drawBitmap(bg, null, RectF(dx, dy, dx + dw, dy + dh), layerPaint)
            target.restore()
        }

        when (paper.texture) {
            PaperTexture.NONE -> Unit
            PaperTexture.PAPER -> {
                texPaint.style = Paint.Style.FILL
                texPaint.color = Color.argb(20, 110, 90, 60)
                var py = STUDIO_PAD
                while (py < STUDIO_PAD + canvasHeight) {
                    var px = STUDIO_PAD + ((py * 7) % 13)
                    while (px < STUDIO_PAD + canvasWidth) {
                        target.drawRect(px.toFloat(), py.toFloat(), (px + 2).toFloat(), (py + 2).toFloat(), texPaint)
                        px += 17
                    }
                    py += 6
                }
            }
            PaperTexture.BLUEPRINT -> {
                texPaint.style = Paint.Style.STROKE
                texPaint.strokeWidth = 1f
                texPaint.color = Color.argb(72, 56, 189, 248)
                var bx = STUDIO_PAD
                while (bx <= STUDIO_PAD + canvasWidth) {
                    target.drawLine(bx.toFloat(), top, bx.toFloat(), bottom, texPaint)
                    bx += 32
                }
                var by = STUDIO_PAD
                while (by <= STUDIO_PAD + canvasHeight) {
                    target.drawLine(left, by.toFloat(), right, by.toFloat(), texPaint)
                    by += 32
                }
            }
        }
    }

    /**
     * Multi-frame Reference overlay tinted blue (#38BDF8) with progressive fade,
     * cached offscreen and invalidated only when active frame, ref count, size, or frame list changes.
     */
    fun getCachedRefOverlay(
        frames: List<FrameData>,
        activeFrameIndex: Int,
        refCount: Int,
        canvasWidth: Int,
        canvasHeight: Int,
        paper: PaperConfig
    ): Bitmap {
        val fullW = canvasWidth + STUDIO_PAD * 2
        val fullH = canvasHeight + STUDIO_PAD * 2
        ensureOffscreen(fullW, fullH)

        val activeId = frames.getOrNull(activeFrameIndex)?.id ?: ""
        val key = buildString {
            append(activeId).append('|').append(refCount).append('|')
            append(canvasWidth).append('x').append(canvasHeight)
            for (f in frames) append('|').append(f.id)
        }
        val existing = refBitmap
        if (existing != null && existing.width == fullW && existing.height == fullH && key == refCacheKey) {
            return existing
        }

        existing?.recycle()
        val cache = Bitmap.createBitmap(fullW, fullH, Bitmap.Config.ARGB_8888)
        val c = Canvas(cache)
        val n = refCount.coerceIn(1, 5)
        val blue = Color.rgb(0x38, 0xBD, 0xF8)
        val startDist = minOf(n, activeFrameIndex)
        for (d in startDist downTo 1) {
            val prevIdx = activeFrameIndex - d
            if (prevIdx >= 0) {
                val frameBmp = compositeFrame(frames, prevIdx, canvasWidth, canvasHeight, paper, includeBg = false, includeScratchpad = false)
                tintPaint.colorFilter = PorterDuffColorFilter(blue, PorterDuff.Mode.SRC_IN)
                tintPaint.alpha = (((n - d + 1).toFloat() / n.toFloat()) * 255f).roundToInt()
                c.drawBitmap(frameBmp, 0f, 0f, tintPaint)
            }
        }
        tintPaint.colorFilter = null
        tintPaint.alpha = 255
        refBitmap = cache
        refCacheKey = key
        return cache
    }

    fun renderTintedOnionFrame(
        frames: List<FrameData>,
        frameIndex: Int,
        tintColor: Int,
        canvasWidth: Int,
        canvasHeight: Int,
        paper: PaperConfig
    ): Bitmap {
        val fullW = canvasWidth + STUDIO_PAD * 2
        val fullH = canvasHeight + STUDIO_PAD * 2
        ensureOffscreen(fullW, fullH)
        val frameBmp = compositeFrame(frames, frameIndex, canvasWidth, canvasHeight, paper, includeBg = false, includeScratchpad = false)
        val out = onionBitmap!!
        out.eraseColor(Color.TRANSPARENT)
        val c = Canvas(out)
        tintPaint.colorFilter = PorterDuffColorFilter(tintColor, PorterDuff.Mode.SRC_IN)
        tintPaint.alpha = 255
        c.drawBitmap(frameBmp, 0f, 0f, tintPaint)
        tintPaint.colorFilter = null
        return out
    }

    /**
     * Hand-drawn boiling-line displacement effect using Android's hardware-accelerated drawBitmapMesh.
     * Used live in the viewport and identically in GIF / MP4 exports.
     */
    fun drawWithWobble(
        target: Canvas,
        source: Bitmap,
        wobble: WobbleConfig,
        seedOverride: Int? = null,
        paint: Paint? = null
    ) {
        if (!wobble.enabled || wobble.intensity <= 0) {
            target.drawBitmap(source, 0f, 0f, paint)
            return
        }
        val cols = 48
        val rows = 27
        val verts = FloatArray((cols + 1) * (rows + 1) * 2)
        val w = source.width.toFloat()
        val h = source.height.toFloat()
        val amp = wobble.intensity * 0.25f // 0.25 - 4 px: small hand-drawn shake
        val seed = seedOverride ?: wobble.seed

        // Smooth value-noise on a coarse grid, re-rolled every tick by the seed.
        // Deterministic per seed so live preview, GIF and MP4 match.
        val gx = 16
        val gy = 9
        fun hash(ix: Int, iy: Int, ch: Int): Float {
            var n = ix * 374761393 + iy * 668265263 + seed * 1274126177.toInt() + ch * 144665
            n = (n xor (n ushr 13)) * 1274126177
            n = n xor (n ushr 16)
            return ((n and 0xFFFF) / 65535f) * 2f - 1f
        }
        fun noise(fx: Float, fy: Float, ch: Int): Float {
            val x = fx * gx
            val y = fy * gy
            val x0 = x.toInt()
            val y0 = y.toInt()
            val tx = x - x0
            val ty = y - y0
            val sx = tx * tx * (3f - 2f * tx)
            val sy = ty * ty * (3f - 2f * ty)
            val a = hash(x0, y0, ch)
            val b = hash(x0 + 1, y0, ch)
            val c = hash(x0, y0 + 1, ch)
            val d = hash(x0 + 1, y0 + 1, ch)
            val top = a + (b - a) * sx
            val bottom = c + (d - c) * sx
            return top + (bottom - top) * sy
        }

        var idx = 0
        for (y in 0..rows) {
            val fy = y.toFloat() / rows
            for (x in 0..cols) {
                val fx = x.toFloat() / cols
                // fade displacement to 0 near the edges so borders don't stretch
                val edge = minOf(minOf(fx, 1f - fx), minOf(fy, 1f - fy))
                val k = (edge / 0.03f).coerceIn(0f, 1f)
                verts[idx++] = fx * w + noise(fx, fy, 0) * amp * k
                verts[idx++] = fy * h + noise(fx, fy, 1) * amp * k
            }
        }
        target.drawBitmapMesh(source, cols, rows, verts, 0, null, 0, paint)
    }

    fun cropCanvasBitmap(
        frames: List<FrameData>,
        frameIndex: Int,
        canvasWidth: Int,
        canvasHeight: Int,
        paper: PaperConfig,
        includeBg: Boolean = true,
        wobble: WobbleConfig? = null,
        wobbleSeed: Int? = null
    ): Bitmap {
        val full = compositeFrame(frames, frameIndex, canvasWidth, canvasHeight, paper, includeBg, includeScratchpad = false)
        val out = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        if (includeBg) c.drawColor(paper.color)
        val src = Bitmap.createBitmap(full, STUDIO_PAD, STUDIO_PAD, canvasWidth, canvasHeight)
        if (wobble != null && wobble.enabled) {
            drawWithWobble(c, src, wobble, wobbleSeed)
        } else {
            c.drawBitmap(src, 0f, 0f, null)
        }
        src.recycle()
        return out
    }

    fun createFrameThumbnail(
        frames: List<FrameData>,
        frameIndex: Int,
        canvasWidth: Int,
        canvasHeight: Int,
        paper: PaperConfig,
        thumbWidth: Int = 180
    ): Bitmap {
        val thumbHeight = maxOf(60, (thumbWidth.toFloat() * canvasHeight / canvasWidth).roundToInt())
        val full = compositeFrame(frames, frameIndex, canvasWidth, canvasHeight, paper, includeBg = true, includeScratchpad = false)
        val out = Bitmap.createBitmap(thumbWidth, thumbHeight, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(paper.color)
        val srcRect = Rect(STUDIO_PAD, STUDIO_PAD, STUDIO_PAD + canvasWidth, STUDIO_PAD + canvasHeight)
        val dstRect = Rect(0, 0, thumbWidth, thumbHeight)
        c.drawBitmap(full, srcRect, dstRect, layerPaint)
        return out
    }

    fun createLayerThumbnail(layerBitmap: Bitmap, canvasWidth: Int, canvasHeight: Int, size: Int = 48): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val srcRect = Rect(STUDIO_PAD, STUDIO_PAD, STUDIO_PAD + canvasWidth, STUDIO_PAD + canvasHeight)
        val dstRect = Rect(0, 0, size, size)
        c.drawBitmap(layerBitmap, srcRect, dstRect, layerPaint)
        return out
    }
}
