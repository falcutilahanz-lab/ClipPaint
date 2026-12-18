package com.clippaint.studio.models

import android.graphics.Bitmap
import android.graphics.PointF
import android.graphics.RectF
import java.util.UUID

const val STUDIO_PAD = 180
const val MAX_UNDO_STEPS = 25
const val MAX_AUTO_FRAMES = 120
const val AUDIO_BEAT_PX = 68f
const val AUDIO_AREA_BEAT_DP = 64f // dp per beat in the audio area (matches a hold-1 frame card + spacing)
const val AUDIO_MAX_LANES = 4

fun newUid(): String = UUID.randomUUID().toString().replace("-", "").take(8)

val DEFAULT_SWATCHES = listOf(
    0xFF1E1E2E.toInt(), 0xFFFFFFFF.toInt(), 0xFFEF4444.toInt(), 0xFFF97316.toInt(),
    0xFFF59E0B.toInt(), 0xFFEAB308.toInt(), 0xFF84CC16.toInt(), 0xFF22C55E.toInt(),
    0xFF10B981.toInt(), 0xFF14B8A6.toInt(), 0xFF06B6D4.toInt(), 0xFF0EA5E9.toInt(),
    0xFF3B82F6.toInt(), 0xFF6366F1.toInt(), 0xFF8B5CF6.toInt(), 0xFFEC4899.toInt()
)

val AUDIO_TRACK_COLORS = listOf(
    0xFF6366F1.toInt(), 0xFFEC4899.toInt(), 0xFF10B981.toInt(),
    0xFFF59E0B.toInt(), 0xFF06B6D4.toInt(), 0xFF8B5CF6.toInt()
)

val LOOP_RANGE_COLORS = listOf(
    0xFF6366F1.toInt(), 0xFF0F766E.toInt(), 0xFFBE185D.toInt(), 0xFFB45309.toInt()
)

val PAPER_BG_PRESETS = listOf(
    0xFFFFFFFF.toInt() to "White",
    0xFFFDF6E3.toInt() to "Cream Paper",
    0xFFE5E7EB.toInt() to "Warm Gray",
    0xFF1E222E.toInt() to "Dark Slate"
)

val BRUSH_SIZE_PRESETS = listOf(2, 4, 8, 16, 32, 64)
val GRID_PRESETS = listOf(3, 6, 12, 24)

data class CanvasPreset(
    val width: Int,
    val height: Int,
    val label: String,
    val subtitle: String
)

val CANVAS_PRESETS = listOf(
    CanvasPreset(1920, 1080, "1920 × 1080", "Full HD, YouTube"),
    CanvasPreset(1280, 720, "1280 × 720", "HD landscape"),
    CanvasPreset(854, 480, "854 × 480", "Lightweight, fast"),
    CanvasPreset(1080, 1920, "1080 × 1920", "TikTok, Reels"),
    CanvasPreset(1080, 1080, "1080 × 1080", "Square"),
    CanvasPreset(1080, 1350, "1080 × 1350", "Portrait 4:5"),
    CanvasPreset(512, 512, "512 × 512", "Sprite, icon")
)

enum class ToolType(val label: String) {
    PEN("Pen"),
    PENCIL("Pencil"),
    AIRBRUSH("Airbrush"),
    MARKER("Marker"),
    ERASER("Eraser"),
    TRANSFORM("Transform"),
    LASSO("Lasso"),
    RECT_SELECT("Select Box"),
    FILL("Fill"),
    TEXT("Text"),
    EYEDROPPER("Eyedropper"),
    PAN("Pan");

    val isDrawTool: Boolean
        get() = this == PEN || this == PENCIL || this == AIRBRUSH || this == MARKER || this == ERASER
}

enum class BrushVariant(val displayName: String, val baseTool: ToolType) {
    BALLPEN("Ballpen", ToolType.PEN),
    PENCIL_HB("Pencil HB", ToolType.PENCIL),
    PENCIL_6B("Pencil 6B", ToolType.PENCIL),
    CHARCOAL("Charcoal", ToolType.PENCIL),
    PIXEL("Pixel", ToolType.PEN),
    PIXEL_DITHER("Pixel dither", ToolType.PEN),
    CALLIGRAPHY("Calligraphy", ToolType.PEN),
    MARKER("Marker", ToolType.MARKER),
    AIRBRUSH("Airbrush", ToolType.AIRBRUSH),
    SPRAY("Spray", ToolType.AIRBRUSH)
}

enum class BlendModeType(val jsonValue: String, val label: String) {
    NORMAL("source-over", "Normal"),
    MULTIPLY("multiply", "Multiply"),
    SCREEN("screen", "Screen"),
    OVERLAY("overlay", "Overlay");

    companion object {
        fun fromJson(v: String?): BlendModeType = entries.firstOrNull { it.jsonValue == v } ?: NORMAL
    }
}

enum class SymmetryMode(val label: String) {
    OFF("Off"), VERTICAL("Vertical"), HORIZONTAL("Horizontal"), QUADRANT("Quadrant");
    fun next(): SymmetryMode = entries[(ordinal + 1) % entries.size]
}

enum class SnapMode(val label: String) {
    OFF("Off"), LINE("Line"), CIRCLE("Circle");
    fun next(): SnapMode = entries[(ordinal + 1) % entries.size]
}

enum class GridMode(val label: String) {
    OFF("Off"), CUSTOM("Custom"), PIXEL("Pixel");
    fun next(): GridMode = entries[(ordinal + 1) % entries.size]
}

enum class GuideType(val label: String) {
    OFF("Guide: Off"), LINE("Straight ruler"), OVAL("Oval / circle"), PERSPECTIVE("Perspective")
}

enum class PaperTexture(val jsonValue: String, val label: String) {
    NONE("none", "Plain"),
    PAPER("paper", "Paper Grain"),
    BLUEPRINT("blueprint", "Blueprint Grid");

    companion object {
        fun fromJson(v: String?): PaperTexture = entries.firstOrNull { it.jsonValue == v } ?: NONE
    }
}

enum class ShapeType(val label: String) {
    RECT("Rectangle"),
    ELLIPSE("Circle / Oval"),
    LINE("Line"),
    TRIANGLE("Triangle"),
    STAR("Star"),
    TEXT("Text")
}

enum class SpriteLayout(val label: String) {
    STRIP("Horizontal Strip"),
    GRID("Grid")
}

data class KeyframeData(
    val tx: Float = 0f,
    val ty: Float = 0f,
    val scale: Float = 1f,
    val rotation: Float = 0f
)

data class LoopRange(
    val id: String = newUid(),
    val startFrameId: String,
    val endFrameId: String,
    val value: Float = 3f,
    val unit: String = "x" // "x" or "s"
)

data class ResolvedLoopRange(
    val range: LoopRange,
    val lo: Int,
    val hi: Int,
    val times: Int,
    val color: Int,
    val name: String
)

data class BrushConfig(
    val size: Int = 8,
    val opacity: Float = 1f,
    val stabilizer: Int = 4,
    val color: Int = 0xFF1E1E2E.toInt(),
    val variant: BrushVariant = BrushVariant.BALLPEN
)

data class PaperConfig(
    val color: Int = 0xFFFFFFFF.toInt(),
    val texture: PaperTexture = PaperTexture.NONE,
    val bgImagePath: String? = null,
    val bgImageBitmap: Bitmap? = null
)

data class WobbleConfig(
    val enabled: Boolean = false,
    val intensity: Int = 4,
    val speed: Int = 8,
    val seed: Int = 1
)

data class OnionConfig(
    val enabled: Boolean = false,
    val range: Int = 1,
    val opacity: Float = 0.30f
)

data class RefConfig(
    val enabled: Boolean = false,
    val count: Int = 2,
    val opacity: Float = 0.28f
)

data class AidsConfig(
    val symmetry: SymmetryMode = SymmetryMode.OFF,
    val snap: SnapMode = SnapMode.OFF,
    val grid: GridMode = GridMode.OFF,
    val gridDivs: Int = 6
)

data class GuideConfig(
    val type: GuideType = GuideType.OFF,
    val x: Float = 0f,
    val y: Float = 0f,
    val angle: Float = 0f,
    val width: Float = 300f,
    val height: Float = 180f,
    val barVisible: Boolean = false
)

class LayerData(
    val id: String = newUid(),
    var name: String,
    var visible: Boolean = true,
    var opacity: Float = 1f,
    var blendMode: BlendModeType = BlendModeType.NORMAL,
    var alphaLock: Boolean = false,
    var clippingMask: Boolean = false,
    var isBlank: Boolean = true,
    var keyframe: KeyframeData? = null,
    var bitmap: Bitmap
) {
    fun deepCopy(newId: Boolean = false): LayerData {
        val copy = bitmap.copy(Bitmap.Config.ARGB_8888, true)
        return LayerData(
            id = if (newId) newUid() else id,
            name = name,
            visible = visible,
            opacity = opacity,
            blendMode = blendMode,
            alphaLock = alphaLock,
            clippingMask = clippingMask,
            isBlank = isBlank,
            keyframe = keyframe?.copy(),
            bitmap = copy
        )
    }
}

data class LayerSnapshot(
    val layers: List<LayerData>,
    val activeLayerIndex: Int
)

class FrameData(
    val id: String = newUid(),
    var hold: Int = 1,
    val layers: MutableList<LayerData>,
    val undoStack: ArrayDeque<LayerSnapshot> = ArrayDeque(),
    val redoStack: ArrayDeque<LayerSnapshot> = ArrayDeque(),
    var thumbnail: Bitmap? = null
)

class AudioTrackData(
    val id: String = newUid(),
    var name: String,
    var color: Int,
    var startBeat: Float = 0f,
    var volume: Float = 1f,
    var muted: Boolean = false,
    var trimStartSec: Float = 0f,
    var trimEndSec: Float = 0f,
    val durationSec: Float,
    val sampleRate: Int = 44100,
    val pcmSamples: ShortArray,
    val waveformPeaks: FloatArray,
    var lane: Int = 0
)

sealed class SelectionState {
    data class Rect(val rect: RectF) : SelectionState()
    data class Lasso(val points: List<PointF>) : SelectionState()

    fun bounds(): RectF? = when (this) {
        is Rect -> if (rect.width() > 2f && rect.height() > 2f) RectF(rect) else null
        is Lasso -> {
            if (points.size < 3) null else {
                var minX = Float.MAX_VALUE
                var minY = Float.MAX_VALUE
                var maxX = -Float.MAX_VALUE
                var maxY = -Float.MAX_VALUE
                for (p in points) {
                    if (p.x < minX) minX = p.x
                    if (p.y < minY) minY = p.y
                    if (p.x > maxX) maxX = p.x
                    if (p.y > maxY) maxY = p.y
                }
                if (maxX - minX > 2f && maxY - minY > 2f) RectF(minX, minY, maxX, maxY) else null
            }
        }
    }
}

class TransformState(
    val isKeyframe: Boolean = false,
    var isAutoKey: Boolean = false,
    var scale: Float = 1f,
    var sx: Float = 1f,
    var sy: Float = 1f,
    var rotation: Float = 0f,
    var flipH: Boolean = false,
    var flipV: Boolean = false,
    var tx: Float = 0f,
    var ty: Float = 0f,
    val pivotX: Float = 0f,
    val pivotY: Float = 0f,
    val prevKeyframe: KeyframeData? = null,
    var prevTx: Float = 0f,
    var prevTy: Float = 0f,
    var prevScale: Float = 1f,
    var prevRot: Float = 0f,
    val snapshotBitmap: Bitmap? = null,
    val baseBitmap: Bitmap? = null,
    val fgBitmap: Bitmap? = null,
    var fgBounds: RectF? = null,
    var expanded: Boolean = false
)

data class ClipboardItem(
    val bitmap: Bitmap,
    val pivotX: Float,
    val pivotY: Float
)

data class ProjectFolder(
    val id: String = newUid(),
    var name: String
)

data class ProjectSummary(
    val id: String,
    val folderId: String,
    var name: String,
    val width: Int,
    val height: Int,
    val frameCount: Int,
    val totalBeats: Int,
    val fps: Int,
    val updatedAt: Long,
    val thumbPath: String?
) {
    val durationLabel: String
        get() {
            val totalSec = totalBeats / maxOf(1, fps)
            val m = totalSec / 60
            val s = totalSec % 60
            return "%d:%02d".format(m, s)
        }
}
