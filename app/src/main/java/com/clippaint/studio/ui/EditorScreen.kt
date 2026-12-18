package com.clippaint.studio.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Diamond
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FormatColorFill
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Loop
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Redo
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.sp
import com.clippaint.studio.engine.StudioViewModel
import com.clippaint.studio.models.AUDIO_BEAT_PX
import com.clippaint.studio.models.AUDIO_MAX_LANES
import com.clippaint.studio.models.AUDIO_AREA_BEAT_DP
import com.clippaint.studio.models.AudioTrackData
import com.clippaint.studio.models.BlendModeType
import com.clippaint.studio.models.GuideType
import com.clippaint.studio.models.LayerData
import com.clippaint.studio.models.ShapeType
import com.clippaint.studio.models.ToolType
import com.clippaint.studio.theme.LocalStudioPalette
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun EditorScreen(
    vm: StudioViewModel,
    onPickLayerImage: () -> Unit,
    onPickBgImage: () -> Unit,
    onPickAudioFile: () -> Unit,
    onImportJson: () -> Unit
) {
    val palette = LocalStudioPalette.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val isWide = screenWidthDp >= 700
    // Observe UI tick so imperative mutations (layers, holds, keyframes, audio) always refresh
    val _sync = vm.uiSyncTick

    var renamingLayerIdx by remember { mutableStateOf<Int?>(null) }
    var renamingAudioTrack by remember { mutableStateOf<AudioTrackData?>(null) }
    var editingRangeId by remember { mutableStateOf<String?>(null) }
    var editingRangeInitial by remember { mutableStateOf("3x") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgApp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ==================== SINGLE-ROW TOPBAR ====================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.bgPanel)
                    .statusBarsPadding()
                    .height(50.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(onClick = { vm.returnHome() }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Outlined.ArrowBack, contentDescription = "Back", tint = palette.textMain)
                    }
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Brush.linearGradient(listOf(Color(0xFF6366F1), Color(0xFF8B5CF6)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("CP", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp)
                    }
                    if (isWide) {
                        Text(
                            vm.currentProjectName,
                            color = palette.textMuted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.undo() }, enabled = vm.canUndo, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Outlined.Undo,
                            contentDescription = "Undo",
                            tint = if (vm.canUndo) palette.textMain else palette.textMuted.copy(alpha = 0.35f)
                        )
                    }
                    IconButton(onClick = { vm.redo() }, enabled = vm.canRedo, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Outlined.Redo,
                            contentDescription = "Redo",
                            tint = if (vm.canRedo) palette.textMain else palette.textMuted.copy(alpha = 0.35f)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Button(
                        onClick = { vm.showExportModal = true },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("Export", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = { vm.showOverflowSheet = true }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = "Menu", tint = palette.textMain)
                    }
                }
            }
            HorizontalDivider(color = palette.border, thickness = 1.dp)

            // ==================== MAIN VIEWPORT ====================
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                CanvasViewport(vm = vm, modifier = Modifier.fillMaxSize())

                // Subtle HUD pill on wide screens
                if (isWide) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.hudBg)
                            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(vm.activeTool.label, color = palette.textMain, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("·", color = palette.textMuted, fontSize = 11.sp)
                        Text("${vm.activeFrameIndex + 1} / ${vm.frames.size}", color = palette.textMuted, fontSize = 11.sp)
                        Text("·", color = palette.textMuted, fontSize = 11.sp)
                        Text(vm.activeLayer()?.name ?: "-", color = palette.textMuted, fontSize = 11.sp)
                    }
                }

                // Single Horizontal Floating Toolbar
                FloatingToolbar(
                    vm = vm,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 10.dp)
                )

                // Optional side quick-size slider
                if (vm.showQuickSize && vm.transform == null) {
                    SideQuickSizeSlider(
                        vm = vm,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 6.dp)
                    )
                }

                // Guide Control Bar
                if (vm.guide.barVisible && vm.transform == null) {
                    GuideControlBar(
                        vm = vm,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 10.dp, end = 10.dp, bottom = 64.dp)
                    )
                }

                // SMART SINGLE-PANEL BOTTOM CONTROLS (no overlapping bars!)
                val showTransform = vm.transform != null
                val showSelection = !showTransform && vm.selection != null
                val showFrameMenu = !showTransform && !showSelection && vm.frameMenuOpen
                val showBrushBar = !showTransform && !showSelection && !showFrameMenu && vm.activeTool.isDrawTool

                when {
                    showTransform -> TransformBar(
                        vm = vm,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                    )
                    showSelection -> SelectionBar(
                        vm = vm,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                    )
                    showFrameMenu -> FrameContextMenuBar(
                        vm = vm,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                    )
                    showBrushBar -> BrushSliderBar(
                        vm = vm,
                        hideSize = vm.showQuickSize,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }

                // Undo Delete Frame Snackbar
                vm.undoDeletedFrame?.let { undo ->
                    LaunchedEffect(undo) {
                        delay(6000)
                        if (vm.undoDeletedFrame === undo) vm.undoDeletedFrame = null
                    }
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 66.dp)
                            .shadow(10.dp, RoundedCornerShape(10.dp))
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.bgElevated)
                            .border(1.dp, palette.accent, RoundedCornerShape(10.dp))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Frame deleted", color = palette.textMain, fontSize = 12.sp)
                        Text(
                            "Undo",
                            color = palette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { vm.restoreDeletedFrame() }
                        )
                        Text(
                            "✕",
                            color = palette.textMuted,
                            fontSize = 13.sp,
                            modifier = Modifier.clickable { vm.undoDeletedFrame = null }
                        )
                    }
                }
            }

            // ==================== 2-ROW TIMELINE DOCK ====================
            TimelineDock(
                vm = vm,
                isWide = isWide,
                onPickLayerImage = onPickLayerImage,
                onEditRange = { id, curVal ->
                    editingRangeId = id
                    editingRangeInitial = curVal
                },
                onRenameAudio = { renamingAudioTrack = it }
            )
        }

        // ==================== LAYERS SLIDE-OVER DRAWER ====================
        AnimatedVisibility(
            visible = vm.layersDrawerOpen,
            enter = slideInHorizontally(initialOffsetX = { it }),
            exit = slideOutHorizontally(targetOffsetX = { it }),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .padding(top = 50.dp, bottom = 128.dp)
        ) {
            LayersDrawer(
                vm = vm,
                onClose = { vm.layersDrawerOpen = false },
                onRenameLayer = { renamingLayerIdx = it }
            )
        }

        // Full-screen Audio Recorder / Trim modals
        if (vm.showAudioRecorderScreen) {
            AudioRecorderFullScreen(
                vm = vm,
                onClose = { vm.showAudioRecorderScreen = false }
            )
        } else if (vm.showAudioTrimScreen) {
            AudioTrimFullScreen(
                vm = vm,
                onClose = { vm.showAudioTrimScreen = false }
            )
        }
    }

    // Bottom Sheets & Dialogs
    if (vm.showOverflowSheet) {
        OverflowMenuBottomSheet(
            vm = vm,
            onDismiss = { vm.showOverflowSheet = false },
            onChooseBgImage = onPickBgImage
        )
    }
    if (vm.showMoreToolsSheet) {
        MoreToolsBottomSheet(
            vm = vm,
            onDismiss = { vm.showMoreToolsSheet = false },
            onPickImage = onPickLayerImage
        )
    }
    if (vm.showBrushPicker) {
        BrushPickerBottomSheet(
            vm = vm,
            onDismiss = { vm.showBrushPicker = false }
        )
    }
    if (vm.showColorPicker) {
        ColorPickerDialog(
            initialColor = vm.brush.color,
            onDismiss = { vm.showColorPicker = false },
            onSelect = { vm.updateBrushColor(it); vm.showColorPicker = false }
        )
    }
    if (vm.showExportModal) {
        ExportModalDialog(
            vm = vm,
            onDismiss = { vm.showExportModal = false },
            onImportJson = onImportJson
        )
    }
    if (vm.showShapeTextModal) {
        InsertShapeTextDialog(
            initialType = vm.shapeModalInitialType,
            initialColor = vm.brush.color,
            onDismiss = { vm.showShapeTextModal = false },
            onInsert = { type, w, h, color, text, font ->
                vm.showShapeTextModal = false
                vm.insertShapeOrText(type, w, h, color, text, font)
            }
        )
    }
    if (vm.showAudioMenuSheet) {
        AudioMenuBottomSheet(
            onDismiss = { vm.showAudioMenuSheet = false },
            onOpenRecorder = { vm.showAudioRecorderScreen = true },
            onPickAudioFile = onPickAudioFile
        )
    }
    vm.editingLaneTrimTrack?.let { tr ->
        LaneTrimDialog(
            track = tr,
            onDismiss = { vm.editingLaneTrimTrack = null },
            onApply = { s, e -> vm.applyAudioLaneTrim(tr, s, e) }
        )
    }
    renamingLayerIdx?.let { idx ->
        val layerName = vm.activeFrame()?.layers?.getOrNull(idx)?.name ?: ""
        TextPromptDialog(
            title = "Rename layer",
            initialValue = layerName,
            onDismiss = { renamingLayerIdx = null },
            onConfirm = { vm.renameLayer(idx, it); renamingLayerIdx = null }
        )
    }
    renamingAudioTrack?.let { tr ->
        TextPromptDialog(
            title = "Rename sound track",
            initialValue = tr.name,
            onDismiss = { renamingAudioTrack = null },
            onConfirm = { vm.renameAudioTrack(tr, it); renamingAudioTrack = null }
        )
    }
    vm.pendingRangeLengthPrompt?.let { (startId, endId) ->
        TextPromptDialog(
            title = "Loop how long? e.g. 3x or 5s",
            initialValue = "3x",
            onDismiss = { vm.pendingRangeLengthPrompt = null },
            onConfirm = { vm.commitRange(startId, endId, it) }
        )
    }
    editingRangeId?.let { rid ->
        TextPromptDialog(
            title = "Loop how long? e.g. 3x or 5s",
            initialValue = editingRangeInitial,
            onDismiss = { editingRangeId = null },
            onConfirm = { vm.updateRangeLength(rid, it); editingRangeId = null }
        )
    }
    vm.pendingAutoFillPrompt?.let { (add, needed, _) ->
        val palette = LocalStudioPalette.current
        val extraNote = if (add < needed) " (${needed - add} more needed; cap is 120 frames)" else ""
        AlertDialog(
            onDismissRequest = { vm.pendingAutoFillPrompt = null },
            containerColor = palette.bgPanel,
            title = { Text("Auto-add Blank Frames?", color = palette.textMain, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
            text = { Text("Add $add blank frames to match the audio duration?$extraNote", color = palette.textMuted, fontSize = 13.sp) },
            dismissButton = {
                TextButton(onClick = { vm.pendingAutoFillPrompt = null }) { Text("No", color = palette.textMuted) }
            },
            confirmButton = {
                Button(
                    onClick = { vm.confirmAutoFillFrames(add) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                ) { Text("Add $add", color = Color.White) }
            }
        )
    }
}

@Composable
private fun FloatingToolbar(vm: StudioViewModel, modifier: Modifier = Modifier) {
    val palette = LocalStudioPalette.current
    val brushActive = vm.activeTool.isDrawTool && vm.activeTool != ToolType.ERASER

    Row(
        modifier = modifier
            .shadow(12.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(palette.hudBg)
            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
            .padding(horizontal = 5.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        DockToolButton(Icons.Outlined.Brush, "Brush", brushActive) {
            if (brushActive) vm.showBrushPicker = true
            else vm.selectTool(vm.brush.variant.baseTool)
        }
        DockToolButton(Icons.Outlined.OpenWith, "Transform", vm.activeTool == ToolType.TRANSFORM) {
            vm.selectTool(ToolType.TRANSFORM)
        }
        DockToolButton(Icons.Outlined.AutoFixHigh, "Eraser", vm.activeTool == ToolType.ERASER) {
            vm.selectTool(ToolType.ERASER)
        }
        DockToolButton(Icons.Outlined.Gesture, "Lasso", vm.activeTool == ToolType.LASSO) {
            vm.selectTool(ToolType.LASSO)
        }
        DockToolButton(Icons.Outlined.FormatColorFill, "Fill", vm.activeTool == ToolType.FILL) {
            vm.selectTool(ToolType.FILL)
        }
        DockToolButton(Icons.Outlined.Title, "Text", false) {
            vm.shapeModalInitialType = ShapeType.TEXT
            vm.showShapeTextModal = true
        }
        DockToolButton(Icons.Outlined.MoreHoriz, "More Tools", false) {
            vm.showMoreToolsSheet = true
        }

        Box(
            modifier = Modifier
                .padding(horizontal = 3.dp)
                .width(1.dp)
                .height(22.dp)
                .background(palette.border)
        )

        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Color(vm.brush.color))
                .border(2.dp, palette.border, CircleShape)
                .clickable { vm.showColorPicker = true }
        )
    }
}

@Composable
private fun DockToolButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalStudioPalette.current
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) palette.accent else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) Color.White else palette.textMain,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun BrushSliderBar(
    vm: StudioViewModel,
    hideSize: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val previewSize = (vm.brush.size / 3f).roundToInt().coerceIn(4, 20).dp

    Row(
        modifier = modifier
            .shadow(12.dp, RoundedCornerShape(999.dp))
            .clip(RoundedCornerShape(999.dp))
            .background(palette.hudBg)
            .border(1.dp, palette.border, RoundedCornerShape(999.dp))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!hideSize) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(palette.bgApp)
                    .border(1.dp, palette.border, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(previewSize)
                        .alpha(vm.brush.opacity)
                        .clip(CircleShape)
                        .background(if (vm.activeTool == ToolType.ERASER) Color.Transparent else Color(vm.brush.color))
                        .then(
                            if (vm.activeTool == ToolType.ERASER) Modifier.border(1.dp, palette.textMain, CircleShape)
                            else Modifier
                        )
                )
            }
            Text("SIZE", color = palette.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Slider(
                value = vm.brush.size.toFloat(),
                onValueChange = { vm.updateBrushSize(it.roundToInt()) },
                valueRange = 1f..120f,
                modifier = Modifier.width(86.dp),
                colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
            )
            Text("${vm.brush.size}", color = palette.textMain, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(24.dp))
            Box(modifier = Modifier.width(1.dp).height(18.dp).background(palette.border))
        }
        Text("OP", color = palette.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Slider(
            value = vm.brush.opacity * 100f,
            onValueChange = { vm.updateBrushOpacity(it / 100f) },
            valueRange = 1f..100f,
            modifier = Modifier.width(86.dp),
            colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
        )
        Text("${(vm.brush.opacity * 100).roundToInt()}%", color = palette.textMain, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(34.dp))
    }
}

@Composable
private fun SideQuickSizeSlider(vm: StudioViewModel, modifier: Modifier = Modifier) {
    val palette = LocalStudioPalette.current
    if (vm.quickSizeMinimized) {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp))
                .background(palette.bgPanel)
                .border(1.dp, palette.border, RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp))
                .clickable { vm.toggleQuickSizeMin() }
                .padding(horizontal = 6.dp, vertical = 18.dp)
        ) {
            Icon(Icons.Outlined.ChevronLeft, contentDescription = "Expand size", tint = palette.textMain, modifier = Modifier.size(16.dp))
        }
        return
    }
    Column(
        modifier = modifier
            .shadow(10.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(palette.bgPanel)
            .border(1.dp, palette.border, RoundedCornerShape(22.dp))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        IconButton(onClick = { vm.toggleQuickSizeMin() }, modifier = Modifier.size(26.dp)) {
            Icon(Icons.Outlined.ChevronRight, contentDescription = "Minimize", tint = palette.textMuted, modifier = Modifier.size(16.dp))
        }
        Text("${vm.brush.size}", color = palette.textMain, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        IconButton(onClick = { vm.updateBrushSize(vm.brush.size + 1) }, modifier = Modifier.size(26.dp)) {
            Text("+", color = palette.textMain, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        IconButton(onClick = { vm.updateBrushSize(vm.brush.size + 4) }, modifier = Modifier.size(26.dp)) {
            Text("▲", color = palette.accent, fontSize = 10.sp)
        }
        IconButton(onClick = { vm.updateBrushSize(vm.brush.size - 4) }, modifier = Modifier.size(26.dp)) {
            Text("▼", color = palette.accent, fontSize = 10.sp)
        }
        IconButton(onClick = { vm.updateBrushSize(vm.brush.size - 1) }, modifier = Modifier.size(26.dp)) {
            Text("−", color = palette.textMain, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        IconButton(
            onClick = {
                if (vm.activeTool == ToolType.ERASER) vm.selectTool(vm.brush.variant.baseTool)
                else vm.selectTool(ToolType.ERASER)
            },
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(if (vm.activeTool == ToolType.ERASER) palette.accent else Color.Transparent)
        ) {
            Icon(
                Icons.Outlined.AutoFixHigh,
                contentDescription = "Eraser toggle",
                tint = if (vm.activeTool == ToolType.ERASER) Color.White else palette.textMain,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun TransformBar(vm: StudioViewModel, modifier: Modifier = Modifier) {
    val palette = LocalStudioPalette.current
    val tf = vm.transform ?: return
    val _tick = vm.transformTick
    val expanded = tf.expanded || tf.isKeyframe

    Column(
        modifier = modifier
            .shadow(12.dp, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(palette.hudBg)
            .border(1.dp, palette.accent, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (expanded) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.width(260.dp)) {
                Text("Scale", color = palette.textMuted, fontSize = 11.sp, modifier = Modifier.width(42.dp))
                Slider(
                    value = tf.scale,
                    onValueChange = { tf.scale = it; vm.previewTransform() },
                    valueRange = 0.1f..3f,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.width(260.dp)) {
                Text("Rot", color = palette.textMuted, fontSize = 11.sp, modifier = Modifier.width(42.dp))
                Slider(
                    value = tf.rotation,
                    onValueChange = { tf.rotation = it; vm.previewTransform() },
                    valueRange = -180f..180f,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!tf.isKeyframe) {
                OutlinedButton(
                    onClick = { tf.expanded = !tf.expanded; vm.transformTick++ },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Toggle options", tint = palette.textMain, modifier = Modifier.size(16.dp))
                }
            }
            if (expanded) {
                OutlinedButton(
                    onClick = { tf.flipH = !tf.flipH; vm.previewTransform() },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(34.dp)
                ) { Text("Flip H", fontSize = 11.sp, color = palette.textMain) }
                OutlinedButton(
                    onClick = { tf.flipV = !tf.flipV; vm.previewTransform() },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(34.dp)
                ) { Text("Flip V", fontSize = 11.sp, color = palette.textMain) }
            }
            Button(
                onClick = { vm.applyTransform() },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                modifier = Modifier.height(34.dp)
            ) { Text("Apply", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.SemiBold) }
            OutlinedButton(
                onClick = { vm.cancelTransform() },
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier.height(34.dp)
            ) { Text("Cancel", fontSize = 12.sp, color = palette.danger) }
        }
    }
}

@Composable
private fun SelectionBar(vm: StudioViewModel, modifier: Modifier = Modifier) {
    val palette = LocalStudioPalette.current
    Row(
        modifier = modifier
            .shadow(12.dp, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .background(palette.hudBg)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Button(
            onClick = { vm.startTransform() },
            colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            modifier = Modifier.height(30.dp)
        ) { Text("Move / Scale", fontSize = 11.sp, color = Color.White) }
        OutlinedButton(
            onClick = { vm.copySelection() },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            modifier = Modifier.height(30.dp)
        ) { Text("Copy", fontSize = 11.sp, color = palette.textMain) }
        if (vm.clipboard != null) {
            OutlinedButton(
                onClick = { vm.pasteClipboard() },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(30.dp)
            ) { Text("Paste", fontSize = 11.sp, color = palette.textMain) }
        }
        OutlinedButton(
            onClick = { vm.clearSelectionPixels() },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            modifier = Modifier.height(30.dp)
        ) { Text("Clear", fontSize = 11.sp, color = palette.textMain) }
        IconButton(onClick = { vm.deselect() }, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Outlined.Close, contentDescription = "Deselect", tint = palette.textMuted, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun FrameContextMenuBar(vm: StudioViewModel, modifier: Modifier = Modifier) {
    val palette = LocalStudioPalette.current
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .shadow(12.dp, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(palette.hudBg)
            .border(1.dp, palette.accent, RoundedCornerShape(14.dp))
            .padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ContextChip("Add Before") { vm.addFrameBefore() }
        ContextChip("Copy") { vm.copyActiveFrame() }
        if (vm.copiedFrame != null) {
            ContextChip("Paste") { vm.pasteCopiedFrame() }
        }
        ContextChip("Duplicate") { vm.duplicateFrame() }
        ContextChip("Save PNG") { vm.saveSingleFramePng() }
        ContextChip("Delete", isDanger = true) { vm.deleteActiveFrame() }
        ContextChip("Add After") { vm.addFrameAfter() }
    }
}

@Composable
private fun ContextChip(label: String, isDanger: Boolean = false, onClick: () -> Unit) {
    val palette = LocalStudioPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(palette.bgElevated)
            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp)
    ) {
        Text(
            label,
            color = if (isDanger) palette.danger else palette.textMain,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun GuideControlBar(vm: StudioViewModel, modifier: Modifier = Modifier) {
    val palette = LocalStudioPalette.current
    var showMenu by remember { mutableStateOf(false) }
    val g = vm.guide

    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .shadow(10.dp, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .background(palette.hudBg)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box {
            OutlinedButton(
                onClick = { showMenu = true },
                modifier = Modifier.height(30.dp),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Text(g.type.label, fontSize = 11.sp, color = palette.textMain)
            }
            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                GuideType.entries.forEach { t ->
                    DropdownMenuItem(text = { Text(t.label) }, onClick = {
                        vm.guide = vm.guide.copy(type = t)
                        showMenu = false
                        vm.bumpCanvas()
                    })
                }
            }
        }
        if (g.type == GuideType.LINE || g.type == GuideType.OVAL) {
            Text("Angle", color = palette.textMuted, fontSize = 10.sp)
            Slider(
                value = g.angle,
                onValueChange = { vm.guide = vm.guide.copy(angle = it); vm.bumpCanvas() },
                valueRange = -90f..90f,
                modifier = Modifier.width(72.dp)
            )
        }
        if (g.type == GuideType.OVAL) {
            Text("W", color = palette.textMuted, fontSize = 10.sp)
            Slider(
                value = g.width,
                onValueChange = { vm.guide = vm.guide.copy(width = it); vm.bumpCanvas() },
                valueRange = 40f..1200f,
                modifier = Modifier.width(64.dp)
            )
            Text("H", color = palette.textMuted, fontSize = 10.sp)
            Slider(
                value = g.height,
                onValueChange = { vm.guide = vm.guide.copy(height = it); vm.bumpCanvas() },
                valueRange = 40f..1200f,
                modifier = Modifier.width(64.dp)
            )
        }
        IconButton(onClick = { vm.guide = vm.guide.copy(barVisible = false) }, modifier = Modifier.size(26.dp)) {
            Icon(Icons.Outlined.Close, contentDescription = "Close", tint = palette.textMuted, modifier = Modifier.size(16.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LayersDrawer(
    vm: StudioViewModel,
    onClose: () -> Unit,
    onRenameLayer: (Int) -> Unit
) {
    val palette = LocalStudioPalette.current
    val frame = vm.activeFrame() ?: return
    val active = vm.activeLayer()
    var showBlendMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .width(292.dp)
            .fillMaxHeight()
            .shadow(16.dp, RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp))
            .clip(RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp))
            .background(palette.bgPanel)
            .border(1.dp, palette.border, RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Layers", color = palette.textMain, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Outlined.Close, contentDescription = "Close", tint = palette.textMuted, modifier = Modifier.size(18.dp))
            }
        }
        HorizontalDivider(color = palette.border)

        // Header action buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SmallLayerBtn(Icons.Outlined.Add, "Add", primary = true) { vm.addLayer() }
            SmallLayerBtn(Icons.Outlined.ContentCopy, "Dup") { vm.duplicateLayer() }
            SmallLayerBtn(Icons.Outlined.ArrowUpward, "Up") { vm.moveLayerUp() }
            SmallLayerBtn(Icons.Outlined.ArrowDownward, "Down") { vm.moveLayerDown() }
            SmallLayerBtn(Icons.Outlined.MergeType, "Merge") { vm.mergeLayerDown() }
            SmallLayerBtn(Icons.Outlined.Delete, "Delete", danger = true) { vm.deleteLayer() }
        }

        // Blend Mode + Alpha Lock + Clip
        if (active != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { showBlendMenu = true },
                        modifier = Modifier.fillMaxWidth().height(32.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) { Text(active.blendMode.label, fontSize = 11.sp, color = palette.textMain) }
                    DropdownMenu(expanded = showBlendMenu, onDismissRequest = { showBlendMenu = false }) {
                        BlendModeType.entries.forEach { mode ->
                            DropdownMenuItem(text = { Text(mode.label) }, onClick = {
                                vm.setActiveLayerBlendMode(mode)
                                showBlendMenu = false
                            })
                        }
                    }
                }
                ToggleMiniChip("α Lock", active.alphaLock) { vm.toggleActiveLayerAlphaLock() }
                ToggleMiniChip("Clip", active.clippingMask) { vm.toggleActiveLayerClipMask() }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Opacity", color = palette.textMuted, fontSize = 11.sp, modifier = Modifier.width(50.dp))
                Slider(
                    value = active.opacity * 100f,
                    onValueChange = { vm.setActiveLayerOpacity(it / 100f) },
                    valueRange = 0f..100f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
                )
                Text("${(active.opacity * 100).roundToInt()}%", color = palette.textMain, fontSize = 11.sp, modifier = Modifier.width(34.dp))
            }
        }
        HorizontalDivider(color = palette.border)

        LazyColumn(
            modifier = Modifier.weight(1f).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val reversedIndices = frame.layers.indices.reversed().toList()
            itemsIndexed(reversedIndices, key = { _, idx -> frame.layers[idx].id }) { _, realIdx ->
                val layer = frame.layers[realIdx]
                val isSelected = realIdx == vm.activeLayerIndex
                val thumb = remember(layer.id, vm.canvasRenderTick) {
                    vm.compositor.createLayerThumbnail(layer.bitmap, vm.canvasWidth, vm.canvasHeight, 44).asImageBitmap()
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) palette.accentSoft else palette.bgElevated)
                        .border(1.dp, if (isSelected) palette.accent else palette.border, RoundedCornerShape(10.dp))
                        .combinedClickable(
                            onClick = { vm.activeLayerIndex = realIdx; vm.bumpUi() },
                            onDoubleClick = { onRenameLayer(realIdx) }
                        )
                        .padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White)
                            .border(1.dp, palette.border, RoundedCornerShape(6.dp))
                    ) {
                        Image(bitmap = thumb, contentDescription = layer.name, modifier = Modifier.fillMaxSize())
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(layer.name, color = palette.textMain, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val badges = buildList {
                            if (layer.clippingMask) add("↳Clip")
                            if (layer.alphaLock) add("α")
                        }.joinToString(" ")
                        Text(
                            "${(layer.opacity * 100).roundToInt()}% · ${layer.blendMode.label} $badges",
                            color = palette.textMuted,
                            fontSize = 10.sp
                        )
                    }
                    IconButton(onClick = { onRenameLayer(realIdx) }, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Rename", tint = palette.textMuted, modifier = Modifier.size(15.dp))
                    }
                    IconButton(onClick = { vm.toggleLayerVisibility(realIdx) }, modifier = Modifier.size(26.dp)) {
                        Icon(
                            if (layer.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                            contentDescription = "Visibility",
                            tint = if (layer.visible) palette.accent else palette.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallLayerBtn(icon: ImageVector, desc: String, primary: Boolean = false, danger: Boolean = false, onClick: () -> Unit) {
    val palette = LocalStudioPalette.current
    Box(
        modifier = Modifier
            .size(width = 40.dp, height = 30.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (primary) palette.accent else palette.bgElevated)
            .border(1.dp, if (primary) palette.accent else palette.border, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = desc,
            tint = if (primary) Color.White else if (danger) palette.danger else palette.textMain,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun ToggleMiniChip(label: String, active: Boolean, onClick: () -> Unit) {
    val palette = LocalStudioPalette.current
    Box(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (active) palette.accentSoft else palette.bgElevated)
            .border(1.dp, if (active) palette.accent else palette.border, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (active) palette.accent else palette.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TimelineDock(
    vm: StudioViewModel,
    isWide: Boolean,
    onPickLayerImage: () -> Unit,
    onEditRange: (String, String) -> Unit,
    onRenameAudio: (AudioTrackData) -> Unit
) {
    val palette = LocalStudioPalette.current
    val resolvedRanges = vm.resolvedRanges()
    val keyIndices = vm.frames.indices.filter { vm.frames[it].layers.getOrNull(vm.activeLayerIndex)?.keyframe != null }
    val firstKey = keyIndices.firstOrNull() ?: -1
    val lastKey = keyIndices.lastOrNull() ?: -1
    var fpsText by remember(vm.fps) { mutableStateOf(vm.fps.toString()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.bgPanel)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(color = palette.border)

        // ROW 1: Layer | Scrollable Frames + Ranges + Audio Lanes | FPS + Play
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Layer button
            Column(
                modifier = Modifier
                    .width(56.dp)
                    .height(56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (vm.layersDrawerOpen) palette.accentSoft else palette.bgElevated)
                    .border(1.dp, if (vm.layersDrawerOpen) palette.accent else palette.border, RoundedCornerShape(10.dp))
                    .clickable { vm.layersDrawerOpen = !vm.layersDrawerOpen },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Outlined.Layers, contentDescription = "Layers", tint = if (vm.layersDrawerOpen) palette.accent else palette.textMain, modifier = Modifier.size(18.dp))
                Text("Layer", color = if (vm.layersDrawerOpen) palette.accent else palette.textMain, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }

            // Center scrollable timeline (frames + loop range bars + audio lanes)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val frameScroll = rememberScrollState()
                Column(modifier = Modifier.horizontalScroll(frameScroll)) {
                    if (resolvedRanges.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(bottom = 2.dp)
                        ) {
                            resolvedRanges.forEach { g ->
                                val label = "${g.name} ${g.range.value.let { if (it % 1f == 0f) it.toInt().toString() else it.toString() }}${if (g.range.unit == "s") "s" else "×"}"
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(g.color))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        label,
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable {
                                            val raw = "${g.range.value.let { if (it % 1f == 0f) it.toInt().toString() else it.toString() }}${g.range.unit}"
                                            onEditRange(g.range.id, raw)
                                        }
                                    )
                                    Text(
                                        "✕",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        modifier = Modifier.clickable { vm.deleteRange(g.range.id) }
                                    )
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        vm.frames.forEachIndexed { idx, frame ->
                            val isActive = idx == vm.activeFrameIndex
                            val isPickStart = vm.pickRangeStartId == frame.id
                            val hasKey = frame.layers.getOrNull(vm.activeLayerIndex)?.keyframe != null
                            val inKeySpan = firstKey >= 0 && idx in firstKey..lastKey
                            val cardWidth = (58 + (frame.hold - 1) * 18).dp

                            Box(
                                modifier = Modifier
                                    .width(cardWidth)
                                    .height(54.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.bgElevated)
                                    .border(
                                        width = if (isActive || isPickStart) 2.dp else 1.5.dp,
                                        color = when {
                                            isPickStart -> palette.warning
                                            isActive -> palette.accent
                                            else -> palette.border
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable { vm.selectFrame(idx, openMenu = true) }
                            ) {
                                frame.thumbnail?.let { bmp ->
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Frame ${idx + 1}",
                                        modifier = Modifier.fillMaxSize().padding(bottom = 14.dp),
                                        contentScale = ContentScale.Fit
                                    )
                                } ?: Box(modifier = Modifier.fillMaxSize().padding(bottom = 14.dp).background(Color.White))

                                if (hasKey) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(2.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color(0xFFD97706))
                                            .padding(horizontal = 3.dp, vertical = 1.dp)
                                    ) {
                                        Text("◆", color = Color.White, fontSize = 7.sp)
                                    }
                                }

                                if (inKeySpan) {
                                    val tag = when {
                                        firstKey == lastKey -> "START"
                                        idx == firstKey -> "START ▶"
                                        idx == lastKey -> "◀ END"
                                        hasKey -> "◆"
                                        else -> ""
                                    }
                                    if (tag.isNotEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .padding(bottom = 15.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(Color(0xFF0891B2))
                                                .padding(horizontal = 3.dp)
                                        ) {
                                            Text(tag, color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(15.dp)
                                        .background(palette.footerBg)
                                        .padding(horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${idx + 1}", color = palette.textMuted, fontSize = 8.sp, fontWeight = FontWeight.SemiBold)
                                    if (frame.hold > 1) {
                                        Text(
                                            "${frame.hold}×",
                                            color = palette.accent,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        // + Add Frame button
                        Box(
                            modifier = Modifier
                                .size(width = 50.dp, height = 54.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.5.dp, palette.border, RoundedCornerShape(10.dp))
                                .clickable { vm.addFrameAfter() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = "Add Frame", tint = palette.textMuted)
                        }
                    }
                }

                // Designated audio area: always visible, shares horizontal scroll with the frames
                AudioArea(vm = vm, scrollState = frameScroll, onRename = onRenameAudio)
            }

            // FPS chip (wide screens) + Play/Pause
            if (isWide) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("FPS", color = palette.textMuted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = fpsText,
                        onValueChange = {
                            fpsText = it.filter(Char::isDigit).take(2)
                            fpsText.toIntOrNull()?.let { v -> vm.setFps(v) }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(50.dp).height(38.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.accent)
                    .clickable { vm.togglePlayback() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (vm.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // ROW 2: Horizontally Scrollable Secondary Action Bar
        HorizontalDivider(color = palette.border)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .background(palette.bgElevated)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TimelineActionBtn(Icons.Outlined.ContentCopy, "Copy") { vm.copySelection() }
            TimelineActionBtn(Icons.Outlined.ContentPaste, "Paste") { vm.pasteClipboard() }
            TimelineActionBtn(Icons.Outlined.Image, "Image") { onPickLayerImage() }
            TimelineActionBtn(Icons.Outlined.MusicNote, "Audio") { vm.showAudioMenuSheet = true }

            Box(modifier = Modifier.width(1.dp).height(18.dp).background(palette.border))

            TimelineActionBtn(Icons.Outlined.AutoFixHigh, "Clear") { vm.clearActiveFrame() }
            TimelineActionBtn(Icons.Outlined.ContentCopy, "Dup") { vm.duplicateFrame() }
            TimelineActionBtn(Icons.Outlined.Repeat, "Range", active = vm.isPickingRange) { vm.toggleRangePicking() }
            val hasKf = vm.activeLayer()?.keyframe != null
            TimelineActionBtn(Icons.Outlined.Diamond, if (hasKf) "Keyed" else "Key", active = hasKf) { vm.toggleKeyframe() }

            // Hold − / +
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.bgPanel)
                    .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Hold", color = palette.textMuted, fontSize = 10.sp)
                Text("−", color = palette.textMain, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.adjustActiveHold(-1) }.padding(horizontal = 4.dp))
                Text("${vm.activeFrame()?.hold ?: 1}", color = palette.textMain, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("+", color = palette.textMain, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.adjustActiveHold(1) }.padding(horizontal = 4.dp))
            }

            Box(modifier = Modifier.width(1.dp).height(18.dp).background(palette.border))

            TimelineActionBtn(Icons.Outlined.ChevronLeft, "Prev") { vm.selectFrame(vm.activeFrameIndex - 1) }
            TimelineActionBtn(Icons.Outlined.ChevronRight, "Next") { vm.selectFrame(vm.activeFrameIndex + 1) }
            TimelineActionBtn(Icons.Outlined.Loop, "Loop", active = vm.loopPlayback) { vm.loopPlayback = !vm.loopPlayback }
            TimelineActionBtn(Icons.Outlined.Delete, "Delete", danger = true) { vm.deleteActiveFrame() }
        }
    }
}

@Composable
private fun AudioArea(
    vm: StudioViewModel,
    scrollState: ScrollState,
    onRename: (AudioTrackData) -> Unit
) {
    val palette = LocalStudioPalette.current
    val laneHeight = 24.dp
    val fps = max(1, vm.fps)
    val maxLane = vm.audioTracks.maxOfOrNull { it.lane } ?: -1
    val laneCount = (maxLane + 2).coerceIn(2, AUDIO_MAX_LANES)

    // width covers every frame and every clip end, plus slack so clips can be dragged further right
    var endBeat = vm.frames.sumOf { it.hold }.toFloat()
    vm.audioTracks.forEach { t ->
        endBeat = max(endBeat, t.startBeat + max(0.05f, t.trimEndSec - t.trimStartSec) * fps)
    }
    val areaWidth = ((endBeat + 6f) * AUDIO_AREA_BEAT_DP).dp
    val selected = vm.audioTracks.firstOrNull { it.id == vm.selectedAudioTrackId }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.bgApp)
            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // Header: label + selected clip controls + Add button
        Row(
            modifier = Modifier.fillMaxWidth().height(26.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Outlined.MusicNote, contentDescription = null, tint = palette.accent, modifier = Modifier.size(13.dp))
            if (selected == null) {
                Text(
                    if (vm.audioTracks.isEmpty()) "AUDIO  •  add music or sound, then drag it here"
                    else "AUDIO  •  drag clips to move, drop on another lane to overlay",
                    color = palette.textMuted,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Text(
                    selected.name,
                    color = palette.textMain,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).clickable { onRename(selected) }
                )
                Slider(
                    value = selected.volume,
                    onValueChange = { vm.updateAudioTrackVolume(selected, it) },
                    valueRange = 0f..1f,
                    modifier = Modifier.width(72.dp)
                )
                Icon(
                    Icons.Outlined.ContentCut,
                    contentDescription = "Trim",
                    tint = palette.textMuted,
                    modifier = Modifier.size(16.dp).clickable { vm.editingLaneTrimTrack = selected }
                )
                Icon(
                    if (selected.muted) Icons.Outlined.VolumeOff else Icons.Outlined.VolumeUp,
                    contentDescription = "Mute",
                    tint = if (selected.muted) palette.danger else palette.textMuted,
                    modifier = Modifier.size(16.dp).clickable { vm.toggleMuteAudioTrack(selected) }
                )
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = "Delete",
                    tint = palette.danger,
                    modifier = Modifier.size(16.dp).clickable {
                        val i = vm.audioTracks.indexOf(selected)
                        if (i >= 0) vm.deleteAudioTrack(i)
                    }
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.accentSoft)
                    .clickable { vm.showAudioMenuSheet = true }
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "Add sound", tint = palette.accent, modifier = Modifier.size(12.dp))
                Text("Add", color = palette.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Lanes: clips can be dragged left/right (time) and up/down (lane). Same lane = overlay.
        Box(modifier = Modifier.fillMaxWidth().horizontalScroll(scrollState)) {
            Box(modifier = Modifier.width(areaWidth).height(laneHeight * laneCount)) {
                Column {
                    repeat(laneCount) { i ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(laneHeight)
                                .padding(vertical = 1.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (i % 2 == 0) palette.bgElevated.copy(alpha = 0.55f) else palette.bgElevated.copy(alpha = 0.25f))
                                .clickable { vm.selectAudioTrack(null) }
                        )
                    }
                }
                vm.audioTracks.forEach { track ->
                    key(track.id) {
                        AudioClipChip(
                            vm = vm,
                            track = track,
                            laneHeight = laneHeight,
                            selected = track.id == vm.selectedAudioTrackId
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioClipChip(
    vm: StudioViewModel,
    track: AudioTrackData,
    laneHeight: Dp,
    selected: Boolean
) {
    val fps = max(1, vm.fps)
    val effDur = max(0.05f, track.trimEndSec - track.trimStartSec)
    val widthDp = max(30f, effDur * fps * AUDIO_AREA_BEAT_DP).dp
    val shape = RoundedCornerShape(5.dp)

    Box(
        modifier = Modifier
            .offset(x = (track.startBeat * AUDIO_AREA_BEAT_DP).dp, y = laneHeight * track.lane)
            .zIndex(if (selected) 2f else 1f)
            .width(widthDp)
            .height(laneHeight - 2.dp)
            .padding(vertical = 1.dp)
            .alpha(if (track.muted) 0.4f else 0.88f)
            .clip(shape)
            .background(Color(track.color))
            .border(if (selected) 2.dp else 1.dp, if (selected) Color.White else Color.White.copy(alpha = 0.35f), shape)
            .pointerInput(track.id) {
                var startBeat = 0f
                var startLane = 0
                var dx = 0f
                var dy = 0f
                detectDragGestures(
                    onDragStart = {
                        startBeat = track.startBeat
                        startLane = track.lane
                        dx = 0f
                        dy = 0f
                        vm.selectedAudioTrackId = track.id
                    }
                ) { change, drag ->
                    change.consume()
                    dx += drag.x
                    dy += drag.y
                    val beat = startBeat + dx / (density * AUDIO_AREA_BEAT_DP)
                    val lane = startLane + (dy / laneHeight.toPx()).roundToInt()
                    vm.moveAudioClip(track, beat, lane)
                }
            }
            .clickable { vm.selectAudioTrack(track) }
    ) {
        WaveformBarsCanvas(
            levels = track.waveformPeaks,
            barColor = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.fillMaxSize().padding(horizontal = 3.dp, vertical = 2.dp)
        )
        Text(
            track.name,
            color = Color.White,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp, end = 4.dp)
        )
    }
}

@Composable
private fun TimelineActionBtn(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val palette = LocalStudioPalette.current
    Row(
        modifier = Modifier
            .height(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) palette.accentSoft else Color.Transparent)
            .border(1.dp, if (active) palette.accent else Color.Transparent, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = when {
                danger -> palette.danger
                active -> palette.accent
                else -> palette.textMuted
            },
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            color = when {
                danger -> palette.danger
                active -> palette.accent
                else -> palette.textMuted
            },
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}
