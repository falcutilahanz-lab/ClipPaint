package com.clippaint.studio.engine

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.clippaint.studio.audio.AudioEngine
import com.clippaint.studio.data.ProjectRepository
import com.clippaint.studio.export.ExportManager
import com.clippaint.studio.models.AidsConfig
import com.clippaint.studio.models.AudioTrackData
import com.clippaint.studio.models.BlendModeType
import com.clippaint.studio.models.BrushConfig
import com.clippaint.studio.models.BrushVariant
import com.clippaint.studio.models.ClipboardItem
import com.clippaint.studio.models.FrameData
import com.clippaint.studio.models.GridMode
import com.clippaint.studio.models.GuideConfig
import com.clippaint.studio.models.KeyframeData
import com.clippaint.studio.models.LOOP_RANGE_COLORS
import com.clippaint.studio.models.LayerData
import com.clippaint.studio.models.LayerSnapshot
import com.clippaint.studio.models.LoopRange
import com.clippaint.studio.models.MAX_AUTO_FRAMES
import com.clippaint.studio.models.MAX_UNDO_STEPS
import com.clippaint.studio.models.OnionConfig
import com.clippaint.studio.models.PaperConfig
import com.clippaint.studio.models.PaperTexture
import com.clippaint.studio.models.ProjectFolder
import com.clippaint.studio.models.ProjectSummary
import com.clippaint.studio.models.RefConfig
import com.clippaint.studio.models.ResolvedLoopRange
import com.clippaint.studio.models.STUDIO_PAD
import com.clippaint.studio.models.SelectionState
import com.clippaint.studio.models.ShapeType
import com.clippaint.studio.models.SpriteLayout
import com.clippaint.studio.models.ToolType
import com.clippaint.studio.models.TransformState
import com.clippaint.studio.models.AUDIO_MAX_LANES
import com.clippaint.studio.models.WobbleConfig
import com.clippaint.studio.models.newUid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

data class DeletedFrameUndo(
    val frame: FrameData,
    val index: Int,
    val oldRanges: List<LoopRange>,
    val projectId: String?
)

data class PendingAudioDraft(
    val name: String,
    val samples: ShortArray,
    val sampleRate: Int,
    val durationSec: Float,
    val peaks: FloatArray
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences("clippaint_prefs", Context.MODE_PRIVATE)
    val brushEngine = BrushEngine()
    val compositor = Compositor()
    val audioEngine = AudioEngine()
    val repository = ProjectRepository(application, audioEngine)
    val exportManager = ExportManager(application, compositor, audioEngine)

    // Theme & UI Navigation
    var isLightTheme by mutableStateOf(prefs.getBoolean("light_theme", false))
        private set
    var isHomeOpen by mutableStateOf(true)
        private set
    var showQuickSize by mutableStateOf(prefs.getBoolean("quick_size", false))
        private set
    var quickSizeMinimized by mutableStateOf(prefs.getBoolean("quick_size_min", false))
        private set

    // Library & Folders
    val folders = mutableStateListOf<ProjectFolder>()
    val projectSummaries = mutableStateListOf<ProjectSummary>()
    var currentFolderId by mutableStateOf("")
    var currentProjectId by mutableStateOf<String?>(null)
    var currentProjectName by mutableStateOf("Untitled")

    // Canvas & Timeline State
    var canvasWidth by mutableIntStateOf(1280)
    var canvasHeight by mutableIntStateOf(720)
    var fps by mutableIntStateOf(12)
        private set
    var loopPlayback by mutableStateOf(true)
    var isPlaying by mutableStateOf(false)
    var playBeat by mutableIntStateOf(0)

    val frames = mutableStateListOf<FrameData>()
    val ranges = mutableStateListOf<LoopRange>()
    val audioTracks = mutableStateListOf<AudioTrackData>()

    var activeFrameIndex by mutableIntStateOf(0)
    var activeLayerIndex by mutableIntStateOf(2)

    // Tool & Aid State
    var activeTool by mutableStateOf(ToolType.PEN)
    var brush by mutableStateOf(BrushConfig())
    var paper by mutableStateOf(PaperConfig())
    var wobble by mutableStateOf(WobbleConfig())
    var onion by mutableStateOf(OnionConfig())
    var pinnedRef by mutableStateOf(RefConfig())
    var aids by mutableStateOf(AidsConfig())
    var guide by mutableStateOf(GuideConfig())

    // Viewport Camera
    var viewZoom by mutableFloatStateOf(0.55f)
    var viewRotation by mutableFloatStateOf(0f) // canvas view rotation in degrees (clockwise)
    var viewPanX by mutableFloatStateOf(0f)
    var viewPanY by mutableFloatStateOf(0f)
    var fitRequestTick by mutableIntStateOf(0)

    // Render invalidation ticks (dual-layer canvas watches ONLY these)
    var canvasRenderTick by mutableIntStateOf(0)
    var wobbleTick by mutableIntStateOf(0) // wobble-only redraw: does NOT recomposite layers/onion
    var uiSyncTick by mutableIntStateOf(0)
    var canUndo by mutableStateOf(false)
    var canRedo by mutableStateOf(false)

    // Overlays, Selection, Transform, Drawers
    var selection by mutableStateOf<SelectionState?>(null)
    var transform by mutableStateOf<TransformState?>(null)
    var transformTick by mutableIntStateOf(0)
    var clipboard by mutableStateOf<ClipboardItem?>(null)
    var copiedFrame by mutableStateOf<Pair<FrameData, String>?>(null)
    var frameMenuOpen by mutableStateOf(false)
    var layersDrawerOpen by mutableStateOf(false)

    // Range Picking
    var isPickingRange by mutableStateOf(false)
    var pickRangeStartId by mutableStateOf<String?>(null)

    // Dialogs & Popovers
    var showOverflowSheet by mutableStateOf(false)
    var showMoreToolsSheet by mutableStateOf(false)
    var showBrushPicker by mutableStateOf(false)
    var showColorPicker by mutableStateOf(false)
    var showPresetModal by mutableStateOf(false)
    var showExportModal by mutableStateOf(false)
    var showShapeTextModal by mutableStateOf(false)
    var shapeModalInitialType by mutableStateOf(ShapeType.RECT)
    var showAudioMenuSheet by mutableStateOf(false)
    var selectedAudioTrackId by mutableStateOf<String?>(null)
    var showAudioRecorderScreen by mutableStateOf(false)
    var showAudioTrimScreen by mutableStateOf(false)
    var pendingAudioDraft by mutableStateOf<PendingAudioDraft?>(null)
    var editingLaneTrimTrack by mutableStateOf<AudioTrackData?>(null)
    var pendingAutoFillPrompt by mutableStateOf<Triple<Int, Int, Int>?>(null) // add, needed, startBeat
    var pendingRangeLengthPrompt by mutableStateOf<Pair<String, String>?>(null) // startId, endId

    // Export status
    var exportProgress by mutableStateOf<Int?>(null)
    var exportStatus by mutableStateOf("")

    // Toast / Snackbar
    var toastMessage by mutableStateOf<String?>(null)
    var undoDeletedFrame by mutableStateOf<DeletedFrameUndo?>(null)

    // Jobs
    private var playJob: Job? = null
    private var wobbleJob: Job? = null

    val fullWidth: Int get() = canvasWidth + STUDIO_PAD * 2
    val fullHeight: Int get() = canvasHeight + STUDIO_PAD * 2

    val brushPreviewCache = HashMap<BrushVariant, Bitmap>()

    init {
        folders.addAll(repository.loadFolders())
        currentFolderId = folders.firstOrNull()?.id ?: ""
        projectSummaries.addAll(repository.loadSummaries())
        initBlankProject(1280, 720, saveToLibrary = false)
    }

    fun getBrushPreview(variant: BrushVariant): Bitmap {
        return brushPreviewCache.getOrPut(variant) {
            brushEngine.renderBrushPreview(variant)
        }
    }

    fun showToast(msg: String) {
        toastMessage = msg
    }

    fun clearToast() {
        toastMessage = null
    }

    fun bumpCanvas() {
        canvasRenderTick++
    }

    fun bumpUi() {
        uiSyncTick++
        updateHistoryFlags()
    }

    fun toggleTheme() {
        isLightTheme = !isLightTheme
        prefs.edit().putBoolean("light_theme", isLightTheme).apply()
        bumpCanvas()
    }

    fun setQuickSizeEnabled(enabled: Boolean) {
        showQuickSize = enabled
        prefs.edit().putBoolean("quick_size", enabled).apply()
    }

    fun toggleQuickSizeMin() {
        quickSizeMinimized = !quickSizeMinimized
        prefs.edit().putBoolean("quick_size_min", quickSizeMinimized).apply()
    }

    fun requestFitToViewport() {
        fitRequestTick++
    }

    fun updateZoom(newZoom: Float) {
        viewZoom = newZoom.coerceIn(0.1f, 8f)
        bumpCanvas()
    }

    fun activeFrame(): FrameData? = frames.getOrNull(activeFrameIndex)

    fun activeLayer(): LayerData? {
        val f = activeFrame() ?: return null
        return f.layers.getOrNull(activeLayerIndex) ?: f.layers.lastOrNull()
    }

    private fun createLayer(name: String, fillColor: Int? = null): LayerData {
        val bmp = Bitmap.createBitmap(fullWidth, fullHeight, Bitmap.Config.ARGB_8888)
        if (fillColor != null) {
            val c = Canvas(bmp)
            val p = Paint().apply { color = fillColor }
            c.drawRect(
                STUDIO_PAD.toFloat(),
                STUDIO_PAD.toFloat(),
                (STUDIO_PAD + canvasWidth).toFloat(),
                (STUDIO_PAD + canvasHeight).toFloat(),
                p
            )
        }
        return LayerData(name = name, isBlank = fillColor == null, bitmap = bmp)
    }

    private fun createFrame(): FrameData = FrameData(
        layers = mutableListOf(
            createLayer("Background", paper.color),
            createLayer("Ink", null),
            createLayer("Draw", null)
        )
    )

    fun initBlankProject(w: Int, h: Int, name: String = "Untitled", saveToLibrary: Boolean = true) {
        stopPlayback()
        audioEngine.stopPlayback()
        canvasWidth = w.coerceIn(64, 3840)
        canvasHeight = h.coerceIn(64, 3840)
        currentProjectName = name
        fps = 12
        ranges.clear()
        audioTracks.clear()
        selectedAudioTrackId = null
        paper = PaperConfig(color = Color.WHITE, texture = PaperTexture.NONE)
        wobble = WobbleConfig(enabled = false, intensity = 4, speed = 8)
        stopWobbleLoop()
        pinnedRef = RefConfig(enabled = false, count = 2, opacity = 0.28f)
        selection = null
        transform = null
        frameMenuOpen = false
        frames.clear()
        frames.add(createFrame())
        activeFrameIndex = 0
        activeLayerIndex = 2
        compositor.invalidateRefCache()
        updateFrameThumbnail(0)
        if (saveToLibrary) {
            currentProjectId = newUid()
            isHomeOpen = false
            rememberOpenProject(currentProjectId)
            saveCurrentProject(notify = false)
        }
        requestFitToViewport()
        bumpUi()
        bumpCanvas()
    }

    // ==================== LIBRARY & FOLDERS ====================

    fun createFolder(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val folder = ProjectFolder(name = clean)
        folders.add(folder)
        currentFolderId = folder.id
        repository.saveFolders(folders)
    }

    fun renameCurrentFolder(newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        val idx = folders.indexOfFirst { it.id == currentFolderId }
        if (idx >= 0) {
            folders[idx] = folders[idx].copy(name = clean)
            repository.saveFolders(folders)
        }
    }

    fun deleteCurrentFolder() {
        if (folders.size <= 1) {
            showToast("At least one folder is required")
            return
        }
        val toDelete = projectSummaries.filter { it.folderId == currentFolderId }
        toDelete.forEach { repository.deleteProjectLocal(it.id) }
        projectSummaries.removeAll { it.folderId == currentFolderId }
        repository.saveSummaries(projectSummaries)
        folders.removeAll { it.id == currentFolderId }
        currentFolderId = folders.first().id
        repository.saveFolders(folders)
    }

    // ---- Remember which project is open so the app returns to it after the system kills the process
    // (e.g. while the file picker for music/sound is open) instead of dropping back to the Homepage.
    private var restoreTried = false

    private fun rememberOpenProject(id: String?) {
        prefs.edit().apply {
            if (id == null) remove("last_open_project") else putString("last_open_project", id)
        }.apply()
    }

    fun restoreLastProjectIfAny() {
        if (restoreTried) return
        restoreTried = true
        if (!isHomeOpen) return
        val lastId = prefs.getString("last_open_project", null) ?: return
        val summary = projectSummaries.firstOrNull { it.id == lastId } ?: return
        openProject(summary)
    }

    fun openProject(summary: ProjectSummary) {
        stopPlayback()
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                repository.loadProjectLocal(summary.id, summary.name)
            }
            if (loaded == null) {
                showToast("Could not open project")
                return@launch
            }
            applyLoadedPayload(loaded)
            isHomeOpen = false
            rememberOpenProject(loaded.id)
            requestFitToViewport()
        }
    }

    private fun applyLoadedPayload(loaded: com.clippaint.studio.data.LoadedProjectPayload) {
        currentProjectId = loaded.id
        currentProjectName = loaded.name
        canvasWidth = loaded.width
        canvasHeight = loaded.height
        fps = loaded.fps
        ranges.clear()
        ranges.addAll(loaded.ranges)
        paper = loaded.paper
        wobble = loaded.wobble
        aids = aids.copy(gridDivs = loaded.gridDivs)
        audioTracks.clear()
        selectedAudioTrackId = null
        audioTracks.addAll(loaded.audioTracks)
        frames.clear()
        frames.addAll(loaded.frames)
        activeFrameIndex = 0
        activeLayerIndex = (frames.firstOrNull()?.layers?.size ?: 1) - 1
        selection = null
        transform = null
        frameMenuOpen = false
        compositor.invalidateRefCache()
        frames.indices.forEach { updateFrameThumbnail(it) }
        syncWobbleLoop()
        bumpUi()
        bumpCanvas()
    }

    fun renameProject(summary: ProjectSummary, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        val idx = projectSummaries.indexOfFirst { it.id == summary.id }
        if (idx >= 0) {
            projectSummaries[idx] = projectSummaries[idx].copy(name = clean)
            if (currentProjectId == summary.id) currentProjectName = clean
            repository.saveSummaries(projectSummaries)
        }
    }

    fun deleteProject(summary: ProjectSummary) {
        repository.deleteProjectLocal(summary.id)
        projectSummaries.removeAll { it.id == summary.id }
        repository.saveSummaries(projectSummaries)
    }

    fun saveCurrentProject(notify: Boolean = true) {
        if (transform != null) {
            if (!notify) return
            applyTransform()
        }
        val pid = currentProjectId ?: newUid().also { currentProjectId = it }
        val pName = currentProjectName
        val folderId = currentFolderId.ifBlank { folders.firstOrNull()?.id ?: "" }
        val w = canvasWidth
        val h = canvasHeight
        val currentFps = fps
        val frameList = frames.toList()
        val rangeList = ranges.toList()
        val currentPaper = paper
        val currentWobble = wobble
        val gDivs = aids.gridDivs
        val tracks = audioTracks.toList()
        val totalBeats = frameList.sumOf { it.hold }

        viewModelScope.launch {
            val savedSummary = withContext(Dispatchers.IO) {
              try {
                val thumb = if (frameList.isNotEmpty()) {
                    compositor.createFrameThumbnail(frameList, 0, w, h, currentPaper, 360)
                } else null
                val json = repository.buildProjectJson(
                    w, h, currentFps, rangeList, currentPaper, currentWobble, gDivs, tracks, frameList
                )
                val base = ProjectSummary(
                    id = pid,
                    folderId = folderId,
                    name = pName,
                    width = w,
                    height = h,
                    frameCount = frameList.size,
                    totalBeats = totalBeats,
                    fps = currentFps,
                    updatedAt = System.currentTimeMillis(),
                    thumbPath = null
                )
                val res = repository.saveProjectLocal(base, thumb, json)
                thumb?.recycle()
                res
              } catch (e: Exception) {
                null
              } catch (e: OutOfMemoryError) {
                null
              }
            }
            if (savedSummary == null) {
                if (notify) showToast("Could not save project (not enough memory)")
                return@launch
            }
            val existingIdx = projectSummaries.indexOfFirst { it.id == pid }
            if (existingIdx >= 0) projectSummaries[existingIdx] = savedSummary
            else projectSummaries.add(0, savedSummary)
            repository.saveSummaries(projectSummaries)
            if (notify) showToast("Project saved!")
        }
    }

    fun rotateView(deltaDeg: Float) {
        viewRotation = normalizeDeg(viewRotation + deltaDeg)
    }

    fun resetViewRotation() {
        viewRotation = 0f
    }

    private fun normalizeDeg(d: Float): Float {
        var v = d % 360f
        if (v > 180f) v -= 360f
        if (v <= -180f) v += 360f
        return v
    }

    fun returnHome() {
        stopPlayback()
        audioEngine.stopPlayback()
        if (transform != null) applyTransform()
        saveCurrentProject(notify = false)
        showOverflowSheet = false
        showMoreToolsSheet = false
        showBrushPicker = false
        layersDrawerOpen = false
        frameMenuOpen = false
        isHomeOpen = true
        undoDeletedFrame = null
        rememberOpenProject(null)
    }

    // ==================== UNDO / REDO ====================

    fun pushUndo(frame: FrameData? = activeFrame()) {
        val f = frame ?: return
        val snap = LayerSnapshot(
            layers = f.layers.map { it.deepCopy(newId = false) },
            activeLayerIndex = activeLayerIndex
        )
        f.undoStack.addLast(snap)
        while (f.undoStack.size > MAX_UNDO_STEPS) f.undoStack.removeFirst()
        f.redoStack.clear()
        updateHistoryFlags()
    }

    // Debounced thumbnail refresh so undo/redo repaint the canvas immediately
    private var thumbJob: Job? = null
    private fun scheduleThumbnailUpdate(idx: Int) {
        thumbJob?.cancel()
        thumbJob = viewModelScope.launch {
            delay(250)
            updateFrameThumbnail(idx)
        }
    }

    fun undo() {
        val f = activeFrame() ?: return
        if (f.undoStack.isEmpty()) return
        // Reuse the current layer objects for redo: they are discarded by the swap anyway, so no bitmap copies
        f.redoStack.addLast(LayerSnapshot(layers = f.layers.toList(), activeLayerIndex = activeLayerIndex))
        val prev = f.undoStack.removeLast()
        f.layers.clear()
        f.layers.addAll(prev.layers)
        activeLayerIndex = prev.activeLayerIndex.coerceIn(0, max(0, f.layers.size - 1))
        compositor.invalidateRefCache()
        updateHistoryFlags()
        scheduleThumbnailUpdate(activeFrameIndex)
        bumpUi()
        bumpCanvas()
    }

    fun redo() {
        val f = activeFrame() ?: return
        if (f.redoStack.isEmpty()) return
        f.undoStack.addLast(LayerSnapshot(layers = f.layers.toList(), activeLayerIndex = activeLayerIndex))
        val next = f.redoStack.removeLast()
        f.layers.clear()
        f.layers.addAll(next.layers)
        activeLayerIndex = next.activeLayerIndex.coerceIn(0, max(0, f.layers.size - 1))
        compositor.invalidateRefCache()
        updateHistoryFlags()
        scheduleThumbnailUpdate(activeFrameIndex)
        bumpUi()
        bumpCanvas()
    }

    private fun updateHistoryFlags() {
        val f = activeFrame()
        canUndo = f != null && f.undoStack.isNotEmpty()
        canRedo = f != null && f.redoStack.isNotEmpty()
    }

    // ==================== TOOLS & BRUSH ====================

    fun selectTool(tool: ToolType) {
        if (transform != null && tool != ToolType.TRANSFORM) {
            applyTransform()
        }
        activeTool = tool
        if (tool == ToolType.TRANSFORM && transform == null) {
            startTransform()
        }
        bumpUi()
    }

    fun selectBrushVariant(variant: BrushVariant) {
        activeTool = variant.baseTool
        brush = brush.copy(variant = variant)
        bumpUi()
    }

    fun updateBrushSize(size: Int) {
        brush = brush.copy(size = size.coerceIn(1, 120))
    }

    fun updateBrushOpacity(opacity: Float) {
        brush = brush.copy(opacity = opacity.coerceIn(0.01f, 1f))
    }

    fun updateBrushStabilizer(stab: Int) {
        brush = brush.copy(stabilizer = stab.coerceIn(0, 10))
    }

    fun updateBrushColor(color: Int) {
        brush = brush.copy(color = color)
    }

    fun setPaperColor(color: Int) {
        paper = paper.copy(color = color)
        val f = activeFrame()
        if (f != null && f.layers.isNotEmpty() && f.layers[0].name.equals("background", ignoreCase = true)) {
            val c = Canvas(f.layers[0].bitmap)
            val p = Paint().apply { this.color = color }
            c.drawRect(
                STUDIO_PAD.toFloat(),
                STUDIO_PAD.toFloat(),
                (STUDIO_PAD + canvasWidth).toFloat(),
                (STUDIO_PAD + canvasHeight).toFloat(),
                p
            )
            updateFrameThumbnail(activeFrameIndex)
        }
        compositor.invalidateRefCache()
        bumpUi()
        bumpCanvas()
    }

    fun setPaperTexture(texture: PaperTexture) {
        paper = paper.copy(texture = texture)
        compositor.invalidateRefCache()
        bumpCanvas()
    }

    fun setBackgroundImageFromUri(uri: Uri) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                try {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                } catch (_: Exception) {
                    null
                }
            }
            if (bmp == null) {
                showToast("Could not read that image")
                return@launch
            }
            paper = paper.copy(bgImageBitmap = bmp)
            refreshAllFrameThumbnails()
            showToast("Background set across all frames")
        }
    }

    fun removeBackgroundImage() {
        paper = paper.copy(bgImageBitmap = null, bgImagePath = null)
        refreshAllFrameThumbnails()
    }

    fun refreshAllFrameThumbnails() {
        compositor.invalidateRefCache()
        frames.indices.forEach { updateFrameThumbnail(it) }
        bumpUi()
        bumpCanvas()
    }

    fun updateFrameThumbnail(idx: Int) {
        val f = frames.getOrNull(idx) ?: return
        compositor.invalidateRefCache()
        f.thumbnail = compositor.createFrameThumbnail(frames, idx, canvasWidth, canvasHeight, paper, 160)
    }

    // ==================== WOBBLE ====================

    fun toggleWobble() {
        wobble = wobble.copy(enabled = !wobble.enabled)
        syncWobbleLoop()
        bumpCanvas()
        showToast(if (wobble.enabled) "Wobble effect ON" else "Wobble effect OFF")
    }

    fun updateWobbleIntensity(value: Int) {
        wobble = wobble.copy(intensity = value.coerceIn(1, 16))
        bumpCanvas()
    }

    fun updateWobbleSpeed(value: Int) {
        wobble = wobble.copy(speed = value.coerceIn(1, 12))
        syncWobbleLoop()
    }

    private fun syncWobbleLoop() {
        wobbleJob?.cancel()
        wobbleJob = null
        if (!wobble.enabled) return
        val intervalMs = (1000L / max(1, wobble.speed))
        wobbleJob = viewModelScope.launch {
            while (isActive && wobble.enabled) {
                delay(intervalMs)
                wobble = wobble.copy(seed = ((wobble.seed * 1103515245 + 12345) and 0x7FFFFFFF) % 9973 + 1)
                wobbleTick++
            }
        }
    }

    private fun stopWobbleLoop() {
        wobbleJob?.cancel()
        wobbleJob = null
    }

    // ==================== LAYERS ====================

    fun addLayer() {
        val f = activeFrame() ?: return
        pushUndo(f)
        val insertAt = (activeLayerIndex + 1).coerceIn(0, f.layers.size)
        f.layers.add(insertAt, createLayer("Layer ${f.layers.size + 1}", null))
        activeLayerIndex = insertAt
        bumpUi()
        bumpCanvas()
    }

    fun duplicateLayer() {
        val f = activeFrame() ?: return
        val cur = activeLayer() ?: return
        pushUndo(f)
        val copy = cur.deepCopy(newId = true).apply { name = "${cur.name} Copy" }
        val insertAt = (activeLayerIndex + 1).coerceIn(0, f.layers.size)
        f.layers.add(insertAt, copy)
        activeLayerIndex = insertAt
        bumpUi()
        bumpCanvas()
    }

    fun deleteLayer() {
        val f = activeFrame() ?: return
        if (f.layers.size <= 1) {
            showToast("At least one layer is required")
            return
        }
        pushUndo(f)
        f.layers.removeAt(activeLayerIndex)
        activeLayerIndex = (activeLayerIndex - 1).coerceIn(0, f.layers.size - 1)
        updateFrameThumbnail(activeFrameIndex)
        bumpUi()
        bumpCanvas()
    }

    fun moveLayerUp() {
        val f = activeFrame() ?: return
        val i = activeLayerIndex
        if (i >= f.layers.size - 1) return
        pushUndo(f)
        val tmp = f.layers[i]
        f.layers[i] = f.layers[i + 1]
        f.layers[i + 1] = tmp
        activeLayerIndex = i + 1
        updateFrameThumbnail(activeFrameIndex)
        bumpUi()
        bumpCanvas()
    }

    fun moveLayerDown() {
        val f = activeFrame() ?: return
        val i = activeLayerIndex
        if (i <= 0) return
        pushUndo(f)
        val tmp = f.layers[i]
        f.layers[i] = f.layers[i - 1]
        f.layers[i - 1] = tmp
        activeLayerIndex = i - 1
        updateFrameThumbnail(activeFrameIndex)
        bumpUi()
        bumpCanvas()
    }

    fun mergeLayerDown() {
        val f = activeFrame() ?: return
        val i = activeLayerIndex
        if (i <= 0) {
            showToast("No layer below to merge into")
            return
        }
        pushUndo(f)
        val upper = f.layers[i]
        val lower = f.layers[i - 1]
        val c = Canvas(lower.bitmap)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            alpha = (upper.opacity * 255).toInt()
        }
        c.drawBitmap(upper.bitmap, 0f, 0f, p)
        lower.isBlank = lower.isBlank && upper.isBlank
        f.layers.removeAt(i)
        activeLayerIndex = i - 1
        updateFrameThumbnail(activeFrameIndex)
        bumpUi()
        bumpCanvas()
        showToast("Merged \"${upper.name}\" into \"${lower.name}\"")
    }

    fun renameLayer(index: Int, newName: String) {
        val l = activeFrame()?.layers?.getOrNull(index) ?: return
        val clean = newName.trim()
        if (clean.isEmpty()) return
        l.name = clean
        bumpUi()
    }

    fun toggleLayerVisibility(index: Int) {
        val l = activeFrame()?.layers?.getOrNull(index) ?: return
        l.visible = !l.visible
        updateFrameThumbnail(activeFrameIndex)
        bumpUi()
        bumpCanvas()
    }

    fun setActiveLayerOpacity(opacity: Float) {
        val l = activeLayer() ?: return
        l.opacity = opacity.coerceIn(0f, 1f)
        bumpUi()
        bumpCanvas()
    }

    fun setActiveLayerBlendMode(mode: BlendModeType) {
        val l = activeLayer() ?: return
        l.blendMode = mode
        updateFrameThumbnail(activeFrameIndex)
        bumpUi()
        bumpCanvas()
    }

    fun toggleActiveLayerAlphaLock() {
        val l = activeLayer() ?: return
        l.alphaLock = !l.alphaLock
        bumpUi()
    }

    fun toggleActiveLayerClipMask() {
        val l = activeLayer() ?: return
        if (activeLayerIndex == 0) {
            showToast("Bottom layer cannot be a clipping mask")
            return
        }
        l.clippingMask = !l.clippingMask
        updateFrameThumbnail(activeFrameIndex)
        bumpUi()
        bumpCanvas()
    }

    // ==================== TIMELINE & FRAMES ====================

    fun selectFrame(index: Int, openMenu: Boolean = false) {
        if (isPlaying) stopPlayback()
        if (isPickingRange) {
            pickRangeFrame(index)
            return
        }
        transform?.let { t ->
            if (t.isAutoKey) {
                if (t.tx == t.prevTx && t.ty == t.prevTy && t.scale == t.prevScale && t.rotation == t.prevRot) {
                    cancelTransform()
                } else {
                    applyTransform()
                }
            }
        }
        activeFrameIndex = index.coerceIn(0, max(0, frames.size - 1))
        val f = activeFrame()
        if (f != null) {
            activeLayerIndex = activeLayerIndex.coerceIn(0, max(0, f.layers.size - 1))
        }
        if (openMenu) {
            frameMenuOpen = selection == null && transform == null
        }
        // NOTE: keyframes are only created when the user taps Keyframe (no auto-key on frame select)
        bumpUi()
        bumpCanvas()
    }

    fun addFrameAfter() {
        if (isPlaying) stopPlayback()
        val nf = createFrame()
        val insertAt = (activeFrameIndex + 1).coerceIn(0, frames.size)
        frames.add(insertAt, nf)
        activeFrameIndex = insertAt
        activeLayerIndex = nf.layers.size - 1
        updateFrameThumbnail(activeFrameIndex)
        bumpUi()
        bumpCanvas()
    }

    fun addFrameBefore() {
        if (isPlaying) stopPlayback()
        val nf = createFrame()
        val insertAt = activeFrameIndex.coerceIn(0, frames.size)
        frames.add(insertAt, nf)
        activeFrameIndex = insertAt
        activeLayerIndex = nf.layers.size - 1
        updateFrameThumbnail(activeFrameIndex)
        bumpUi()
        bumpCanvas()
    }

    fun duplicateFrame() {
        if (isPlaying) stopPlayback()
        val cur = activeFrame() ?: return
        val copy = FrameData(
            hold = cur.hold,
            layers = cur.layers.map { it.deepCopy(newId = true) }.toMutableList(),
            thumbnail = cur.thumbnail?.copy(Bitmap.Config.ARGB_8888, false)
        )
        val insertAt = (activeFrameIndex + 1).coerceIn(0, frames.size)
        frames.add(insertAt, copy)
        activeFrameIndex = insertAt
        compositor.invalidateRefCache()
        bumpUi()
        bumpCanvas()
    }

    fun copyActiveFrame() {
        val cur = activeFrame() ?: return
        val clone = FrameData(
            hold = cur.hold,
            layers = cur.layers.map { it.deepCopy(newId = true) }.toMutableList()
        )
        copiedFrame = clone to "${canvasWidth}x${canvasHeight}"
        showToast("Frame copied")
    }

    fun pasteCopiedFrame() {
        val (src, sizeKey) = copiedFrame ?: return
        if (sizeKey != "${canvasWidth}x${canvasHeight}") {
            showToast("Different canvas size, cannot paste")
            return
        }
        val clone = FrameData(
            hold = src.hold,
            layers = src.layers.map { it.deepCopy(newId = true) }.toMutableList()
        )
        val insertAt = (activeFrameIndex + 1).coerceIn(0, frames.size)
        frames.add(insertAt, clone)
        activeFrameIndex = insertAt
        updateFrameThumbnail(insertAt)
        bumpUi()
        bumpCanvas()
    }

    fun deleteActiveFrame() {
        if (frames.size <= 1) {
            showToast("At least one frame is required")
            return
        }
        if (isPlaying) stopPlayback()
        val at = activeFrameIndex
        val oldRanges = ranges.map { it.copy() }
        val removedId = frames[at].id

        val updatedRanges = ranges.mapNotNull { r ->
            if (r.startFrameId != removedId && r.endFrameId != removedId) r
            else if (r.startFrameId == r.endFrameId) null
            else {
                val otherId = if (r.startFrameId == removedId) r.endFrameId else r.startFrameId
                val otherIdx = frames.indexOfFirst { it.id == otherId }
                val step = if (otherIdx > at) 1 else -1
                val nextId = frames[(at + step).coerceIn(0, frames.size - 1)].id
                if (r.startFrameId == removedId) r.copy(startFrameId = nextId) else r.copy(endFrameId = nextId)
            }
        }
        ranges.clear()
        ranges.addAll(updatedRanges)

        val removed = frames.removeAt(at)
        activeFrameIndex = at.coerceIn(0, frames.size - 1)
        compositor.invalidateRefCache()
        undoDeletedFrame = DeletedFrameUndo(removed, at, oldRanges, currentProjectId)
        bumpUi()
        bumpCanvas()
    }

    fun restoreDeletedFrame() {
        val undo = undoDeletedFrame ?: return
        if (undo.projectId != currentProjectId) {
            undoDeletedFrame = null
            return
        }
        if (isPlaying) stopPlayback()
        val at = undo.index.coerceIn(0, frames.size)
        frames.add(at, undo.frame)
        ranges.clear()
        ranges.addAll(undo.oldRanges)
        activeFrameIndex = at
        undoDeletedFrame = null
        compositor.invalidateRefCache()
        bumpUi()
        bumpCanvas()
    }

    fun clearActiveFrame() {
        if (isPlaying) stopPlayback()
        if (transform != null) applyTransform()
        val f = activeFrame() ?: return
        pushUndo(f)
        for (l in f.layers) {
            if (l.name.equals("background", ignoreCase = true)) continue
            l.bitmap.eraseColor(Color.TRANSPARENT)
            l.isBlank = true
            l.keyframe = null
        }
        selection = null
        updateFrameThumbnail(activeFrameIndex)
        bumpUi()
        bumpCanvas()
        showToast("Frame cleared")
    }

    fun adjustActiveHold(delta: Int) {
        val f = activeFrame() ?: return
        f.hold = (f.hold + delta).coerceIn(1, 24)
        bumpUi()
    }

@JvmName("updateFps")
    fun setFps(newFps: Int) {
        fps = newFps.coerceIn(1, 60)
        if (isPlaying) {
            stopPlayback()
            startPlayback()
        }
        bumpUi()
    }
    fun saveSingleFramePng() {
        val idx = activeFrameIndex
        val list = frames.toList()
        val w = canvasWidth; val h = canvasHeight
        val p = paper; val wb = wobble
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) {
                exportManager.exportSingleFramePng(list, idx, w, h, p, wb)
            }
            val saved = withContext(Dispatchers.IO) { exportManager.saveToGallery(file, "image/png") }
            if (saved) showToast("Frame saved to Gallery (Pictures/ClipPaint)")
            exportManager.shareFile(file, "image/png", "Save Frame ${idx + 1} PNG")
        }
    }

    // ==================== LOOP RANGES ====================

    fun resolvedRanges(): List<ResolvedLoopRange> {
        return ranges.mapNotNull { r ->
            val a = frames.indexOfFirst { it.id == r.startFrameId }
            val b = frames.indexOfFirst { it.id == r.endFrameId }
            if (a < 0 || b < 0) return@mapNotNull null
            val lo = min(a, b)
            val hi = max(a, b)
            val len = frames.subList(lo, hi + 1).sumOf { it.hold }
            val times = if (r.unit == "s") ceil(r.value * fps / max(1, len)).toInt() else r.value.toInt()
            ResolvedLoopRange(
                range = r,
                lo = lo,
                hi = hi,
                times = max(1, times),
                color = LOOP_RANGE_COLORS[0],
                name = "A"
            )
        }.sortedBy { it.lo }.mapIndexed { n, g ->
            g.copy(
                color = LOOP_RANGE_COLORS[n % LOOP_RANGE_COLORS.size],
                name = ('A' + (n % 26)).toString()
            )
        }
    }

    fun toggleRangePicking() {
        if (isPlaying) stopPlayback()
        isPickingRange = !isPickingRange
        pickRangeStartId = null
        showToast(if (isPickingRange) "Tap the START frame" else "Cancelled")
    }

    private fun pickRangeFrame(idx: Int) {
        val f = frames.getOrNull(idx) ?: return
        val startId = pickRangeStartId
        if (startId == null) {
            pickRangeStartId = f.id
            showToast("Now tap the END frame")
            bumpUi()
            return
        }
        val a = frames.indexOfFirst { it.id == startId }
        val endId = f.id
        isPickingRange = false
        pickRangeStartId = null
        if (a < 0) {
            bumpUi()
            return
        }
        val lo = min(a, idx)
        val hi = max(a, idx)
        if (resolvedRanges().any { lo <= it.hi && hi >= it.lo }) {
            showToast("Ranges cannot overlap")
            bumpUi()
            return
        }
        pendingRangeLengthPrompt = startId to endId
    }

    fun commitRange(startId: String, endId: String, text: String) {
        pendingRangeLengthPrompt = null
        val match = Regex("^\\s*(\\d+(?:\\.\\d+)?)\\s*([xXsS])?\\s*$").matchEntire(text)
        if (match == null) {
            showToast("Use a format like 3x or 5s")
            return
        }
        val rawVal = match.groupValues[1].toFloatOrNull() ?: return
        val unit = match.groupValues[2].lowercase().ifBlank { "x" }
        val clamped = if (unit == "x") rawVal.coerceIn(1f, 100f) else rawVal.coerceIn(0.5f, 600f)
        ranges.add(LoopRange(startFrameId = startId, endFrameId = endId, value = clamped, unit = unit))
        bumpUi()
    }

    fun updateRangeLength(rangeId: String, text: String) {
        val match = Regex("^\\s*(\\d+(?:\\.\\d+)?)\\s*([xXsS])?\\s*$").matchEntire(text) ?: return
        val rawVal = match.groupValues[1].toFloatOrNull() ?: return
        val unit = match.groupValues[2].lowercase().ifBlank { "x" }
        val clamped = if (unit == "x") rawVal.coerceIn(1f, 100f) else rawVal.coerceIn(0.5f, 600f)
        val idx = ranges.indexOfFirst { it.id == rangeId }
        if (idx >= 0) {
            ranges[idx] = ranges[idx].copy(value = clamped, unit = unit)
            bumpUi()
        }
    }

    fun deleteRange(rangeId: String) {
        ranges.removeAll { it.id == rangeId }
        bumpUi()
    }

    fun frameOrder(): List<Int> {
        val out = mutableListOf<Int>()
        val list = resolvedRanges()
        var i = 0
        while (i < frames.size) {
            val g = list.firstOrNull { it.lo == i }
            if (g == null) {
                out.add(i)
                i++
            } else {
                repeat(g.times) {
                    for (k in g.lo..g.hi) out.add(k)
                }
                i = g.hi + 1
            }
        }
        return out
    }

    fun beatList(): List<Int> {
        val out = mutableListOf<Int>()
        for (idx in frameOrder()) {
            val hold = frames.getOrNull(idx)?.hold ?: 1
            repeat(hold) { out.add(idx) }
        }
        return out
    }

    fun frameToStartBeat(frameIdx: Int): Int {
        var beat = 0
        for (i in 0 until min(frameIdx, frames.size)) {
            beat += frames[i].hold
        }
        return beat
    }

    // ==================== KEYFRAMES ====================

    fun toggleKeyframe() {
        val l = activeLayer() ?: return
        if (l.keyframe != null) {
            if (transform?.isKeyframe == true) transform = null
            l.keyframe = null
            showToast("Keyframe removed")
        } else {
            if (l.isBlank) {
                for (k in activeFrameIndex - 1 downTo 0) {
                    val earlier = frames[k].layers.getOrNull(activeLayerIndex)
                    if (earlier != null && !earlier.isBlank) {
                        if (earlier.keyframe == null) earlier.keyframe = KeyframeData()
                        break
                    }
                }
            }
            val inherited = compositor.getLayerKeyframeTransform(frames, activeFrameIndex, activeLayerIndex)?.first
                ?: run {
                    var found: KeyframeData? = null
                    for (k in activeFrameIndex - 1 downTo 0) {
                        val ek = frames[k].layers.getOrNull(activeLayerIndex)?.keyframe
                        if (ek != null) { found = ek; break }
                    }
                    found
                }
            l.keyframe = inherited?.copy() ?: KeyframeData()
            startTransform()
            showToast("Keyframe set! Move/Scale/Rotate, then Apply.")
        }
        updateFrameThumbnail(activeFrameIndex)
        bumpUi()
        bumpCanvas()
    }

    private fun autoKeyCheck(idx: Int) {
        val li = activeLayerIndex
        val layer = activeLayer() ?: return
        if (transform != null || layer.keyframe != null || !layer.isBlank) return
        val hasLater = (idx + 1 until frames.size).any { frames[it].layers.getOrNull(li)?.keyframe != null }
        if (hasLater) return
        val prevKf = (idx - 1 downTo 0).firstNotNullOfOrNull { frames[it].layers.getOrNull(li)?.keyframe } ?: return
        layer.keyframe = prevKf.copy()
        startTransform()
        transform?.let {
            it.isAutoKey = true
            it.prevTx = prevKf.tx
            it.prevTy = prevKf.ty
            it.prevScale = prevKf.scale
            it.prevRot = prevKf.rotation
        }
        showToast("Drag to set END position, then Apply")
    }

    // ==================== SELECTION & TRANSFORM ====================

    fun extractSelectedBitmap(layer: LayerData, sel: SelectionState): Bitmap {
        val fg = Bitmap.createBitmap(fullWidth, fullHeight, Bitmap.Config.ARGB_8888)
        val c = Canvas(fg)
        c.save()
        brushEngine.clipToSelection(c, sel)
        c.drawBitmap(layer.bitmap, 0f, 0f, null)
        c.restore()
        return fg
    }

    fun startTransform(pasted: ClipboardItem? = null) {
        val layer = activeLayer() ?: return
        if (pasted == null && selection == null && layer.keyframe != null) {
            val kf = layer.keyframe!!
            transform = TransformState(
                isKeyframe = true,
                scale = kf.scale,
                rotation = kf.rotation,
                tx = kf.tx,
                ty = kf.ty,
                prevKeyframe = kf.copy()
            )
            transformTick++
            bumpUi()
            return
        }
        pushUndo()
        val snap = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
        var baseBmp: Bitmap? = null
        var fgBmp: Bitmap = snap
        var pivotX = STUDIO_PAD + canvasWidth / 2f
        var pivotY = STUDIO_PAD + canvasHeight / 2f

        val sel = selection
        if (pasted != null) {
            baseBmp = snap
            fgBmp = pasted.bitmap
            pivotX = pasted.pivotX
            pivotY = pasted.pivotY
        } else if (sel != null) {
            val b = sel.bounds()
            if (b != null) {
                pivotX = b.centerX()
                pivotY = b.centerY()
                fgBmp = extractSelectedBitmap(layer, sel)
                baseBmp = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
                val bc = Canvas(baseBmp)
                bc.save()
                brushEngine.clipToSelection(bc, sel)
                val clearP = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
                bc.drawRect(0f, 0f, baseBmp.width.toFloat(), baseBmp.height.toFloat(), clearP)
                bc.restore()
            }
        }
        transform = TransformState(
            snapshotBitmap = snap,
            baseBitmap = baseBmp,
            fgBitmap = fgBmp,
            pivotX = pivotX,
            pivotY = pivotY,
            fgBounds = brushEngine.computeAlphaBounds(fgBmp)
        )
        previewTransform()
        bumpUi()
    }

    fun previewTransform() {
        val tf = transform ?: return
        val layer = activeLayer() ?: return
        if (tf.isKeyframe) {
            layer.keyframe = KeyframeData(tf.tx, tf.ty, tf.scale, tf.rotation)
            transformTick++
            bumpCanvas()
            return
        }
        val fg = tf.fgBitmap ?: return
        layer.bitmap.eraseColor(Color.TRANSPARENT)
        val c = Canvas(layer.bitmap)
        tf.baseBitmap?.let { c.drawBitmap(it, 0f, 0f, null) }
        c.save()
        c.translate(tf.pivotX + tf.tx, tf.pivotY + tf.ty)
        c.rotate(tf.rotation)
        val sx = tf.scale * tf.sx * (if (tf.flipH) -1f else 1f)
        val sy = tf.scale * tf.sy * (if (tf.flipV) -1f else 1f)
        c.scale(sx, sy)
        c.translate(-tf.pivotX, -tf.pivotY)
        c.drawBitmap(fg, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        c.restore()
        transformTick++
        bumpCanvas()
    }

    fun applyTransform() {
        if (transform == null) return
        transform = null
        selection = null
        updateFrameThumbnail(activeFrameIndex)
        bumpUi()
        bumpCanvas()
        showToast("Transform applied")
    }

    fun cancelTransform() {
        val tf = transform ?: return
        val layer = activeLayer()
        if (tf.isKeyframe) {
            if (layer != null) layer.keyframe = tf.prevKeyframe
            transform = null
            bumpUi()
            bumpCanvas()
            return
        }
        if (layer != null && tf.snapshotBitmap != null) {
            layer.bitmap.eraseColor(Color.TRANSPARENT)
            Canvas(layer.bitmap).drawBitmap(tf.snapshotBitmap, 0f, 0f, null)
        }
        transform = null
        activeFrame()?.undoStack?.let { if (it.isNotEmpty()) it.removeLast() }
        bumpUi()
        bumpCanvas()
    }

    fun copySelection() {
        val layer = activeLayer() ?: return
        val sel = selection ?: run {
            showToast("Select an area first using Lasso or Select Box")
            return
        }
        val b = sel.bounds() ?: return
        clipboard = ClipboardItem(extractSelectedBitmap(layer, sel), b.centerX(), b.centerY())
        showToast("Copied! Switch frame & tap Paste")
    }

    fun pasteClipboard() {
        val clip = clipboard ?: run {
            showToast("Nothing copied yet")
            return
        }
        if (transform != null) applyTransform()
        selection = null
        startTransform(clip)
        showToast("Drag to position, then Apply")
    }

    fun clearSelectionPixels() {
        val layer = activeLayer() ?: return
        val sel = selection ?: return
        pushUndo()
        val c = Canvas(layer.bitmap)
        c.save()
        brushEngine.clipToSelection(c, sel)
        val clearP = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        c.drawRect(0f, 0f, layer.bitmap.width.toFloat(), layer.bitmap.height.toFloat(), clearP)
        c.restore()
        updateFrameThumbnail(activeFrameIndex)
        bumpUi()
        bumpCanvas()
    }

    fun deselect() {
        if (transform != null) applyTransform()
        selection = null
        bumpUi()
        bumpCanvas()
    }

    fun extractSelectionToOwnLayer() {
        if (transform != null) {
            showToast("Apply or cancel the transform first")
            return
        }
        val i = activeLayerIndex
        val src = activeLayer() ?: return
        val sel = selection ?: return
        if (src.keyframe != null || src.name.equals("background", ignoreCase = true)) {
            showToast("Pick a drawing layer with no keyframe")
            return
        }
        val part = extractSelectedBitmap(src, sel)
        val c = Canvas(src.bitmap)
        c.save()
        brushEngine.clipToSelection(c, sel)
        val clearP = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        c.drawRect(0f, 0f, src.bitmap.width.toFloat(), src.bitmap.height.toFloat(), clearP)
        c.restore()

        val activeF = activeFrame() ?: return
        val name = "Part ${activeF.layers.size}"
        for (f in frames) {
            val layer = createLayer(name, null)
            if (f === activeF) {
                Canvas(layer.bitmap).drawBitmap(part, 0f, 0f, null)
                layer.isBlank = false
                layer.keyframe = KeyframeData()
            }
            f.layers.add((i + 1).coerceIn(0, f.layers.size), layer)
            f.undoStack.clear()
            f.redoStack.clear()
        }
        activeLayerIndex = i + 1
        selection = null
        refreshAllFrameThumbnails()
        showToast("Moved to own layer & keyed")
    }

    // ==================== SHAPES / TEXT / IMAGE ====================

    fun insertShapeOrText(type: ShapeType, w: Float, h: Float, color: Int, text: String, fontFamily: String) {
        if (isPlaying) stopPlayback()
        if (transform != null) applyTransform()
        val layer = activeLayer() ?: return
        if (layer.keyframe != null || layer.name.equals("background", ignoreCase = true)) {
            showToast("Pick a drawing layer with no keyframe")
            return
        }
        val (bmp, pivot) = brushEngine.createShapeOrTextBitmap(
            fullWidth, fullHeight, type,
            w.coerceIn(5f, canvasWidth.toFloat()),
            h.coerceIn(5f, canvasHeight.toFloat()),
            color, text, fontFamily
        )
        selection = null
        layer.isBlank = false
        startTransform(ClipboardItem(bmp, pivot.x, pivot.y))
    }

    fun importLayerImageFromUri(uri: Uri) {
        if (isPlaying) stopPlayback()
        if (transform != null) applyTransform()
        val layer = activeLayer() ?: return
        if (layer.keyframe != null || layer.name.equals("background", ignoreCase = true)) {
            showToast("Pick a drawing layer with no keyframe")
            return
        }
        viewModelScope.launch {
            val src = withContext(Dispatchers.IO) {
                try {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it)
                    }
                } catch (_: Exception) {
                    null
                }
            }
            if (src == null) {
                showToast("Could not read that image")
                return@launch
            }
            val k = min(1f, min(canvasWidth.toFloat() / src.width, canvasHeight.toFloat() / src.height))
            val dw = src.width * k
            val dh = src.height * k
            val bmp = Bitmap.createBitmap(fullWidth, fullHeight, Bitmap.Config.ARGB_8888)
            val cx = fullWidth / 2f
            val cy = fullHeight / 2f
            Canvas(bmp).drawBitmap(
                src,
                null,
                RectF(cx - dw / 2f, cy - dh / 2f, cx + dw / 2f, cy + dh / 2f),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
            src.recycle()
            selection = null
            layer.isBlank = false
            startTransform(ClipboardItem(bmp, cx, cy))
        }
    }

    // ==================== PLAYBACK ====================

    fun togglePlayback() {
        if (isPlaying) stopPlayback() else startPlayback()
    }

    fun startPlayback() {
        if (frames.isEmpty()) return
        val beats = beatList()
        if (beats.isEmpty()) return
        isPlaying = true
        frameMenuOpen = false
        playBeat = max(0, beats.indexOf(activeFrameIndex))
        if (audioTracks.isNotEmpty()) {
            audioEngine.playFromBeat(viewModelScope, audioTracks, fps, playBeat.toFloat())
        }
        playJob?.cancel()
        playJob = viewModelScope.launch {
            val beatMs = (1000L / max(1, fps)).coerceAtLeast(16L)
            while (isActive && isPlaying) {
                delay(beatMs)
                val curBeats = beatList()
                playBeat++
                if (playBeat >= curBeats.size) {
                    if (loopPlayback) {
                        playBeat = 0
                        if (audioTracks.isNotEmpty()) {
                            audioEngine.playFromBeat(viewModelScope, audioTracks, fps, 0f)
                        }
                    } else {
                        stopPlayback()
                        return@launch
                    }
                }
                val nextIdx = curBeats[playBeat.coerceIn(0, curBeats.size - 1)]
                if (nextIdx != activeFrameIndex) {
                    activeFrameIndex = nextIdx
                    bumpUi()
                    bumpCanvas()
                }
            }
        }
        bumpUi()
    }

    fun stopPlayback() {
        isPlaying = false
        playJob?.cancel()
        playJob = null
        audioEngine.stopPlayback()
        bumpUi()
        bumpCanvas()
    }

    // ==================== AUDIO TRACKS & AUTO-FILL ====================

    fun importAudioFromUri(uri: Uri, displayName: String) {
        viewModelScope.launch {
            val decoded = withContext(Dispatchers.IO) {
                audioEngine.decodeAudioUri(getApplication(), uri)
            }
            if (decoded == null || decoded.first.isEmpty()) {
                showToast("Could not read the audio")
                return@launch
            }
            val (samples, rate) = decoded
            val dur = samples.size.toFloat() / rate
            val peaks = audioEngine.buildWaveformPeaks(samples, 100)
            val cleanName = displayName.substringBeforeLast('.').take(18).ifBlank { "Sound" }
            pendingAudioDraft = PendingAudioDraft(cleanName, samples, rate, dur, peaks)
            showAudioTrimScreen = true
        }
    }

    fun setRecordedAudioDraft(samples: ShortArray) {
        if (samples.isEmpty()) {
            showToast("No audio recorded")
            return
        }
        val dur = samples.size.toFloat() / AudioEngine.SAMPLE_RATE
        val peaks = audioEngine.buildWaveformPeaks(samples, 100)
        pendingAudioDraft = PendingAudioDraft(
            name = "Recording ${audioTracks.size + 1}",
            samples = samples,
            sampleRate = AudioEngine.SAMPLE_RATE,
            durationSec = dur,
            peaks = peaks
        )
        showAudioRecorderScreen = false
        showAudioTrimScreen = true
    }

    fun commitAudioDraft(trimStart: Float, trimEnd: Float) {
        val draft = pendingAudioDraft ?: return
        val startBeat = frameToStartBeat(activeFrameIndex)
        val track = audioEngine.createTrackFromSamples(
            name = draft.name,
            samples = draft.samples,
            sampleRate = draft.sampleRate,
            startBeat = startBeat.toFloat(),
            trackCount = audioTracks.size,
            trimStartSec = trimStart,
            trimEndSec = trimEnd
        )
        track.lane = pickFreeAudioLane(track.startBeat, (trimEnd - trimStart).coerceAtLeast(0.05f) * fps)
        audioTracks.add(track)
        selectedAudioTrackId = track.id
        pendingAudioDraft = null
        showAudioTrimScreen = false
        audioEngine.stopPreview()
        bumpUi()

        val clipDur = (trimEnd - trimStart).coerceAtLeast(0.05f)
        val totalBeats = beatList().size
        val needed = startBeat + ceil(clipDur * fps).toInt() - totalBeats
        if (needed > 0) {
            val add = min(needed, max(0, MAX_AUTO_FRAMES - frames.size))
            if (add > 0) {
                pendingAutoFillPrompt = Triple(add, needed, startBeat)
            } else {
                showToast("Auto-add limit is $MAX_AUTO_FRAMES frames")
            }
        }
    }

    fun confirmAutoFillFrames(count: Int) {
        pendingAutoFillPrompt = null
        if (isPlaying) stopPlayback()
        repeat(count) {
            frames.add(createFrame())
            updateFrameThumbnail(frames.size - 1)
        }
        bumpUi()
        bumpCanvas()
    }

    fun moveAudioTrackUp(index: Int) {
        if (index <= 0 || index >= audioTracks.size) return
        val tmp = audioTracks[index]
        audioTracks[index] = audioTracks[index - 1]
        audioTracks[index - 1] = tmp
        bumpUi()
    }

    fun deleteAudioTrack(index: Int) {
        if (index !in audioTracks.indices) return
        if (audioTracks[index].id == selectedAudioTrackId) selectedAudioTrackId = null
        audioTracks.removeAt(index)
        bumpUi()
    }

    fun toggleMuteAudioTrack(track: AudioTrackData) {
        track.muted = !track.muted
        bumpUi()
    }

    fun updateAudioTrackVolume(track: AudioTrackData, volume: Float) {
        track.volume = volume.coerceIn(0f, 1f)
        bumpUi()
    }

    fun renameAudioTrack(track: AudioTrackData, name: String) {
        val clean = name.trim()
        if (clean.isNotEmpty()) {
            track.name = clean
            bumpUi()
        }
    }

    fun updateAudioTrackStartBeat(track: AudioTrackData, beat: Float) {
        track.startBeat = max(0f, (beat * 4f).toInt() / 4f)
        bumpUi()
    }

    /** First lane where a clip starting at [startBeat] with [lengthBeats] would not overlap another clip. */
    private fun pickFreeAudioLane(startBeat: Float, lengthBeats: Float): Int {
        for (lane in 0 until AUDIO_MAX_LANES) {
            val busy = audioTracks.any { t ->
                t.lane == lane && run {
                    val tLen = (t.trimEndSec - t.trimStartSec).coerceAtLeast(0.05f) * fps
                    startBeat < t.startBeat + tLen && t.startBeat < startBeat + lengthBeats
                }
            }
            if (!busy) return lane
        }
        return 0
    }

    fun selectAudioTrack(track: AudioTrackData?) {
        selectedAudioTrackId = track?.id
        bumpUi()
    }

    /** Drag a clip in the audio area: [beat] is the new (float) start, [lane] the lane it was dropped on. */
    fun moveAudioClip(track: AudioTrackData, beat: Float, lane: Int) {
        track.startBeat = max(0f, (beat * 4f).toInt() / 4f)
        track.lane = lane.coerceIn(0, AUDIO_MAX_LANES - 1)
        bumpUi()
    }

    fun applyAudioLaneTrim(track: AudioTrackData, startSec: Float, endSec: Float) {
        track.trimStartSec = startSec.coerceIn(0f, max(0f, track.durationSec - 0.05f))
        track.trimEndSec = endSec.coerceIn(track.trimStartSec + 0.05f, track.durationSec)
        editingLaneTrimTrack = null
        bumpUi()
        showToast("Trimmed \"${track.name}\"")
    }

    // ==================== EXPORTS & JSON IMPORT ====================

    fun exportGif() {
        val order = frameOrder()
        val fList = frames.toList()
        val w = canvasWidth; val h = canvasHeight
        val currentFps = fps; val p = paper; val wb = wobble
        viewModelScope.launch {
            exportProgress = 5
            exportStatus = "Encoding GIF..."
            val file = withContext(Dispatchers.IO) {
                exportManager.exportGif(fList, order, w, h, currentFps, p, wb) { pct, label ->
                    exportProgress = pct
                    exportStatus = label
                }
            }
            exportProgress = null
            exportStatus = ""
            val saved = withContext(Dispatchers.IO) { exportManager.saveToGallery(file, "image/gif") }
            showToast(if (saved) "GIF saved to Gallery (Pictures/ClipPaint)" else "Animated GIF exported!")
            exportManager.shareFile(file, "image/gif", "Share Animated GIF")
        }
    }

    fun exportMp4() {
        if (isPlaying) stopPlayback()
        val beats = beatList()
        val fList = frames.toList()
        val w = canvasWidth; val h = canvasHeight
        val currentFps = fps; val p = paper; val wb = wobble
        val tracks = audioTracks.toList()
        viewModelScope.launch {
            exportProgress = 5
            exportStatus = "Preparing MP4 encoder..."
            try {
                val file = withContext(Dispatchers.IO) {
                    exportManager.exportMp4(fList, beats, w, h, currentFps, p, wb, tracks) { pct, label ->
                        exportProgress = pct
                        exportStatus = label
                    }
                }
                exportProgress = null
                exportStatus = ""
                val saved = withContext(Dispatchers.IO) { exportManager.saveToGallery(file, "video/mp4") }
                showToast(if (saved) "Video saved to Gallery (Movies/ClipPaint)" else "Video (.MP4) exported!")
                exportManager.shareFile(file, "video/mp4", "Share MP4 Video")
            } catch (e: Exception) {
                exportProgress = null
                exportStatus = ""
                showToast("MP4 export failed: ${e.message}")
            }
        }
    }

    fun exportSpriteSheet(layout: SpriteLayout, transparentBg: Boolean) {
        val fList = frames.toList()
        val w = canvasWidth; val h = canvasHeight
        val currentFps = fps; val p = paper
        viewModelScope.launch {
            val (pngFile, _) = withContext(Dispatchers.IO) {
                exportManager.exportSpriteSheet(fList, w, h, currentFps, p, layout, transparentBg)
            }
            val saved = withContext(Dispatchers.IO) { exportManager.saveToGallery(pngFile, "image/png") }
            showToast(if (saved) "Sprite sheet saved to Gallery (Pictures/ClipPaint)" else "Sprite sheet PNG + JSON exported!")
            exportManager.shareFile(pngFile, "image/png", "Share Sprite Sheet")
        }
    }

    fun exportProjectJsonFile() {
        val w = canvasWidth; val h = canvasHeight
        val currentFps = fps; val rList = ranges.toList()
        val p = paper; val wb = wobble; val gDivs = aids.gridDivs
        val tracks = audioTracks.toList(); val fList = frames.toList()
        val pName = currentProjectName
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) {
                val json = repository.buildProjectJson(w, h, currentFps, rList, p, wb, gDivs, tracks, fList)
                exportManager.exportProjectJson(json, pName)
            }
            showToast("Project saved (.json)")
            exportManager.shareFile(file, "application/json", "Share Project JSON")
        }
    }

    fun importProjectJsonUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val payload = withContext(Dispatchers.IO) {
                    val text = getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
                        ?: throw IllegalArgumentException("Could not read file")
                    repository.parseProjectJson(newUid(), "Imported Animation", text)
                }
                applyLoadedPayload(payload)
                showExportModal = false
                isHomeOpen = false
                rememberOpenProject(currentProjectId)
                requestFitToViewport()
                saveCurrentProject(notify = false)
                showToast("Project loaded!")
            } catch (e: Exception) {
                showToast("Failed to load project: ${e.message}")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopPlayback()
        stopWobbleLoop()
        audioEngine.stopPlayback()
        audioEngine.stopPreview()
        audioEngine.cancelRecording()
    }
}
