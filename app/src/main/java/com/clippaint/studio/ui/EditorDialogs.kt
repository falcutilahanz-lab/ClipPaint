package com.clippaint.studio.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CenterFocusWeak
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PanTool
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.Waves
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clippaint.studio.engine.StudioViewModel
import com.clippaint.studio.models.BRUSH_SIZE_PRESETS
import com.clippaint.studio.models.BrushVariant
import com.clippaint.studio.models.CANVAS_PRESETS
import com.clippaint.studio.models.DEFAULT_SWATCHES
import com.clippaint.studio.models.GRID_PRESETS
import com.clippaint.studio.models.GridMode
import com.clippaint.studio.models.GuideType
import com.clippaint.studio.models.PAPER_BG_PRESETS
import com.clippaint.studio.models.PaperTexture
import com.clippaint.studio.models.ShapeType
import com.clippaint.studio.models.SpriteLayout
import com.clippaint.studio.models.ToolType
import com.clippaint.studio.theme.LocalStudioPalette
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverflowMenuBottomSheet(
    vm: StudioViewModel,
    onDismiss: () -> Unit,
    onChooseBgImage: () -> Unit
) {
    val palette = LocalStudioPalette.current
    var showBgColorPicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.bgPanel,
        contentColor = palette.textMain
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SectionLabel("PROJECT")
            MenuRowItem(Icons.Outlined.Save, "Save Project", "Local", false) {
                onDismiss()
                vm.saveCurrentProject(notify = true)
            }
            MenuRowItem(Icons.Outlined.CropSquare, "Canvas Size", "${vm.canvasWidth}×${vm.canvasHeight}", false) {
                onDismiss()
                vm.showPresetModal = true
            }

            // Frame Rate Slider
            SubPanel {
                LabeledSliderRow(
                    label = "Frame Rate",
                    value = vm.fps.toFloat(),
                    range = 1f..60f,
                    badge = "${vm.fps} fps",
                    onChange = { vm.setFps(it.roundToInt()) }
                )
            }

            // Canvas Background Panel
            SubPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Canvas BG", color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PAPER_BG_PRESETS.forEach { (argb, _) ->
                            val selected = vm.paper.color == argb
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(if (selected) 2.dp else 1.dp, if (selected) palette.accent else palette.border, CircleShape)
                                    .clickable { vm.setPaperColor(argb) }
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(vm.paper.color))
                                .border(2.dp, palette.accent, CircleShape)
                                .clickable { showBgColorPicker = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("+", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.accent)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Texture", color = palette.textMuted, fontSize = 11.sp, modifier = Modifier.width(56.dp))
                    PaperTexture.entries.forEach { tex ->
                        val active = vm.paper.texture == tex
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) palette.accent else palette.bgPanel)
                                .border(1.dp, if (active) palette.accent else palette.border, RoundedCornerShape(6.dp))
                                .clickable { vm.setPaperTexture(tex) }
                                .padding(vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                tex.label.substringBefore(" "),
                                color = if (active) Color.White else palette.textMain,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("BG Image", color = palette.textMuted, fontSize = 11.sp, modifier = Modifier.width(56.dp))
                    OutlinedButton(
                        onClick = onChooseBgImage,
                        modifier = Modifier.weight(1f).height(32.dp),
                        contentPadding = PaddingValues(0.dp)
                    ) { Text("Choose", fontSize = 11.sp, color = palette.textMain) }
                    OutlinedButton(
                        onClick = { vm.removeBackgroundImage() },
                        enabled = vm.paper.bgImageBitmap != null,
                        modifier = Modifier.weight(1f).height(32.dp),
                        contentPadding = PaddingValues(0.dp)
                    ) { Text("Remove", fontSize = 11.sp, color = palette.danger) }
                }
            }

            SectionLabel("VIEW & GUIDES")

            // Onion Skin
            MenuRowItem(
                Icons.Outlined.CenterFocusWeak,
                "Onion Skin",
                if (vm.onion.enabled) "ON" else "OFF",
                vm.onion.enabled
            ) {
                vm.onion = vm.onion.copy(enabled = !vm.onion.enabled)
                vm.bumpCanvas()
            }
            if (vm.onion.enabled) {
                SubPanel {
                    LabeledSliderRow("Range", vm.onion.range.toFloat(), 1f..3f, "±${vm.onion.range}") {
                        vm.onion = vm.onion.copy(range = it.roundToInt())
                        vm.bumpCanvas()
                    }
                    LabeledSliderRow("Opacity", vm.onion.opacity * 100f, 5f..80f, "${(vm.onion.opacity * 100).roundToInt()}%") {
                        vm.onion = vm.onion.copy(opacity = it / 100f)
                        vm.bumpCanvas()
                    }
                }
            }

            // Grid Overlay
            val gridStatus = when (vm.aids.grid) {
                GridMode.OFF -> "Off"
                GridMode.CUSTOM -> "${vm.aids.gridDivs}×${vm.aids.gridDivs}"
                GridMode.PIXEL -> "Pixel"
            }
            MenuRowItem(Icons.Outlined.GridOn, "Grid Overlay", gridStatus, vm.aids.grid != GridMode.OFF) {
                vm.aids = vm.aids.copy(grid = vm.aids.grid.next())
                vm.bumpCanvas()
            }
            if (vm.aids.grid == GridMode.CUSTOM) {
                SubPanel {
                    LabeledSliderRow("Grid Lines", vm.aids.gridDivs.toFloat(), 2f..32f, "${vm.aids.gridDivs}×${vm.aids.gridDivs}") {
                        vm.aids = vm.aids.copy(gridDivs = it.roundToInt(), grid = GridMode.CUSTOM)
                        vm.bumpCanvas()
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        GRID_PRESETS.forEach { g ->
                            OutlinedButton(
                                onClick = {
                                    vm.aids = vm.aids.copy(gridDivs = g, grid = GridMode.CUSTOM)
                                    vm.bumpCanvas()
                                },
                                modifier = Modifier.weight(1f).height(28.dp),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("${g}×${g}", fontSize = 10.sp, color = palette.textMain)
                            }
                        }
                    }
                }
            }

            // Wobble Effect
            MenuRowItem(Icons.Outlined.Waves, "Wobble Effect", if (vm.wobble.enabled) "ON" else "OFF", vm.wobble.enabled) {
                vm.toggleWobble()
            }
            if (vm.wobble.enabled) {
                SubPanel {
                    LabeledSliderRow("Strength", vm.wobble.intensity.toFloat(), 1f..16f, "${vm.wobble.intensity}") {
                        vm.updateWobbleIntensity(it.roundToInt())
                    }
                    LabeledSliderRow("Speed", vm.wobble.speed.toFloat(), 1f..12f, "${vm.wobble.speed} fps") {
                        vm.updateWobbleSpeed(it.roundToInt())
                    }
                }
            }

            // Pin Sketch Ref
            MenuRowItem(Icons.Outlined.PushPin, "Pin Sketch Ref", if (vm.pinnedRef.enabled) "ON" else "OFF", vm.pinnedRef.enabled) {
                vm.pinnedRef = vm.pinnedRef.copy(enabled = !vm.pinnedRef.enabled)
                vm.compositor.invalidateRefCache()
                vm.bumpCanvas()
            }
            if (vm.pinnedRef.enabled) {
                SubPanel {
                    LabeledSliderRow("Ref Frames", vm.pinnedRef.count.toFloat(), 1f..5f, "${vm.pinnedRef.count}") {
                        vm.pinnedRef = vm.pinnedRef.copy(count = it.roundToInt())
                        vm.compositor.invalidateRefCache()
                        vm.bumpCanvas()
                    }
                    LabeledSliderRow("Ref Opacity", vm.pinnedRef.opacity * 100f, 5f..80f, "${(vm.pinnedRef.opacity * 100).roundToInt()}%") {
                        vm.pinnedRef = vm.pinnedRef.copy(opacity = it / 100f)
                        vm.bumpCanvas()
                    }
                }
            }

            // Theme toggle
            MenuRowItem(Icons.Outlined.DarkMode, "Theme", if (vm.isLightTheme) "Light" else "Night", false) {
                vm.toggleTheme()
            }

            SectionLabel("CANVAS ZOOM")
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = { vm.updateZoom(vm.viewZoom / 1.2f) }, modifier = Modifier.size(38.dp), contentPadding = PaddingValues(0.dp)) {
                    Text("−", fontSize = 18.sp, color = palette.textMain)
                }
                Text(
                    "${(vm.viewZoom * 100).roundToInt()}%",
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    color = palette.textMain,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(onClick = { vm.updateZoom(vm.viewZoom * 1.2f) }, modifier = Modifier.size(38.dp), contentPadding = PaddingValues(0.dp)) {
                    Text("+", fontSize = 18.sp, color = palette.textMain)
                }
                OutlinedButton(onClick = { vm.requestFitToViewport(); onDismiss() }, modifier = Modifier.height(38.dp)) {
                    Text("Fit", fontSize = 12.sp, color = palette.textMain)
                }
            }
        }
    }

    if (showBgColorPicker) {
        ColorPickerDialog(
            initialColor = vm.paper.color,
            onDismiss = { showBgColorPicker = false },
            onSelect = { vm.setPaperColor(it); showBgColorPicker = false }
        )
    }
}

private data class ToolTile(
    val icon: ImageVector,
    val label: String,
    val active: Boolean,
    val action: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreToolsBottomSheet(
    vm: StudioViewModel,
    onDismiss: () -> Unit,
    onPickImage: () -> Unit
) {
    val palette = LocalStudioPalette.current
val tiles = listOf(
        ToolTile(Icons.Outlined.CropSquare, "Shapes", false) {
            onDismiss()
            vm.shapeModalInitialType = ShapeType.RECT
            vm.showShapeTextModal = true
        },
        ToolTile(Icons.Outlined.Straighten, "Ruler Guide", vm.guide.barVisible) {
            onDismiss()
            vm.guide = vm.guide.copy(
                barVisible = !vm.guide.barVisible,
                x = if (vm.guide.x == 0f) 180f + vm.canvasWidth / 2f else vm.guide.x,
                y = if (vm.guide.y == 0f) 180f + vm.canvasHeight / 2f else vm.guide.y
            )
            vm.bumpCanvas()
        },
        ToolTile(Icons.Outlined.SelectAll, "Select Box", vm.activeTool == ToolType.RECT_SELECT) {
            onDismiss(); vm.selectTool(ToolType.RECT_SELECT); vm.showToast("Drag on canvas to select box")
        },
        ToolTile(Icons.Outlined.Colorize, "Eyedropper", vm.activeTool == ToolType.EYEDROPPER) {
            onDismiss(); vm.selectTool(ToolType.EYEDROPPER)
        },
        ToolTile(Icons.Outlined.Flip, "Sym: ${vm.aids.symmetry.label}", vm.aids.symmetry != com.clippaint.studio.models.SymmetryMode.OFF) {
            vm.aids = vm.aids.copy(symmetry = vm.aids.symmetry.next())
            vm.bumpCanvas()
        },
        ToolTile(Icons.Outlined.Straighten, "Snap: ${vm.aids.snap.label}", vm.aids.snap != com.clippaint.studio.models.SnapMode.OFF) {
            vm.aids = vm.aids.copy(snap = vm.aids.snap.next())
            vm.bumpCanvas()
        },
        ToolTile(Icons.Outlined.PanTool, "Pan Canvas", vm.activeTool == ToolType.PAN) {
            onDismiss(); vm.selectTool(ToolType.PAN)
        },
        ToolTile(Icons.Outlined.Image, "Image", false) {
            onDismiss(); onPickImage()
        },
        ToolTile(Icons.Outlined.Brush, "Brushes", false) {
            onDismiss(); vm.showBrushPicker = true
        }
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.bgPanel,
        contentColor = palette.textMain
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("MORE TOOLS", color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(vm.brush.variant.displayName.uppercase(), color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxWidth().height(276.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tiles) { (icon, label, active, action) ->
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) palette.accentSoft else palette.bgElevated)
                            .border(1.dp, if (active) palette.accent else palette.border, RoundedCornerShape(12.dp))
                            .clickable(onClick = action)
                            .padding(vertical = 14.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(icon, contentDescription = label, tint = if (active) palette.accent else palette.textMain, modifier = Modifier.size(22.dp))
                        Text(label, color = if (active) palette.accent else palette.textMain, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrushPickerBottomSheet(
    vm: StudioViewModel,
    onDismiss: () -> Unit
) {
    val palette = LocalStudioPalette.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.bgPanel,
        contentColor = palette.textMain
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("BRUSHES", color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)

            // 2-column grid of all 10 brushes with live stroke previews
            BrushVariant.entries.chunked(2).forEach { pair ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { variant ->
                        val active = vm.brush.variant == variant && vm.activeTool != ToolType.ERASER
                        val preview = remember(variant) { vm.getBrushPreview(variant).asImageBitmap() }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) palette.accent else palette.bgElevated)
                                .border(1.dp, if (active) palette.accent else palette.border, RoundedCornerShape(10.dp))
                                .clickable { vm.selectBrushVariant(variant) }
                                .padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Image(
                                bitmap = preview,
                                contentDescription = variant.displayName,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(6.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                variant.displayName,
                                color = if (active) Color.White else palette.textMain,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            LabeledSliderRow("Size", vm.brush.size.toFloat(), 1f..120f, "${vm.brush.size}px") {
                vm.updateBrushSize(it.roundToInt())
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                BRUSH_SIZE_PRESETS.forEach { sz ->
                    OutlinedButton(
                        onClick = { vm.updateBrushSize(sz) },
                        modifier = Modifier.weight(1f).height(30.dp),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text("$sz", fontSize = 11.sp, color = palette.textMain)
                    }
                }
            }

            LabeledSliderRow("Stabilizer", vm.brush.stabilizer.toFloat(), 0f..10f, "${vm.brush.stabilizer}") {
                vm.updateBrushStabilizer(it.roundToInt())
            }

            // 16 Color Swatches
            DEFAULT_SWATCHES.chunked(8).forEach { rowColors ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    rowColors.forEach { argb ->
                        val active = vm.brush.color == argb
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(argb))
                                .border(if (active) 2.dp else 1.dp, if (active) palette.accent else palette.border, RoundedCornerShape(6.dp))
                                .clickable { vm.updateBrushColor(argb) }
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { vm.setQuickSizeEnabled(!vm.showQuickSize) }
                    .padding(vertical = 4.dp)
            ) {
                Checkbox(checked = vm.showQuickSize, onCheckedChange = { vm.setQuickSizeEnabled(it) })
                Text("Show side quick size slider", color = palette.textMuted, fontSize = 12.sp)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun NewCanvasPresetDialog(
    onDismiss: () -> Unit,
    onCreate: (Int, Int, String) -> Unit
) {
    val palette = LocalStudioPalette.current
    var cw by remember { mutableStateOf("800") }
    var ch by remember { mutableStateOf("600") }
    var projName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgPanel,
        title = {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("New Canvas / Presets", color = palette.textMain, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close", tint = palette.textMuted)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = projName,
                    onValueChange = { if (it.length <= 40) projName = it },
                    label = { Text("Animation name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                CANVAS_PRESETS.chunked(2).forEach { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { preset ->
                            val maxDim = max(preset.width, preset.height).toFloat()
                            val pw = (preset.width / maxDim * 42f).dp
                            val ph = (preset.height / maxDim * 42f).dp
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.bgElevated)
                                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                                    .clickable {
                                        onCreate(preset.width, preset.height, projName.ifBlank { "Animation" })
                                    }
                                    .padding(10.dp)
                            ) {
                                Box(modifier = Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                                    Box(
                                        modifier = Modifier
                                            .size(pw, ph)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(Color.White)
                                            .border(2.dp, palette.accent, RoundedCornerShape(3.dp))
                                    )
                                }
                                Text(preset.label, color = palette.textMain, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text(preset.subtitle, color = palette.textMuted, fontSize = 10.sp)
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = cw,
                        onValueChange = { cw = it.filter(Char::isDigit) },
                        label = { Text("W") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    Text("×", color = palette.textMuted)
                    OutlinedTextField(
                        value = ch,
                        onValueChange = { ch = it.filter(Char::isDigit) },
                        label = { Text("H") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val w = (cw.toIntOrNull() ?: 800).coerceIn(64, 3840)
                            val h = (ch.toIntOrNull() ?: 600).coerceIn(64, 3840)
                            onCreate(w, h, projName.ifBlank { "Animation" })
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                    ) { Text("Create", color = Color.White, fontSize = 12.sp) }
                }
            }
        },
        confirmButton = {}
    )
}

@Composable
fun ExportModalDialog(
    vm: StudioViewModel,
    onDismiss: () -> Unit,
    onImportJson: () -> Unit
) {
    val palette = LocalStudioPalette.current
    var spriteLayout by remember { mutableStateOf(SpriteLayout.STRIP) }
    var transparentBg by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgPanel,
        title = {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Export & Project Save", color = palette.textMain, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close", tint = palette.textMuted)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                vm.exportProgress?.let { pct ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { (pct / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = palette.accent
                        )
                        Text(vm.exportStatus, color = palette.accent, fontSize = 11.sp)
                    }
                }

                ExportCard("1. Animated GIF (Offline LZW)", "Exports all frames with hold durations and Wobble effect.") {
                    Button(
                        onClick = { vm.exportGif() },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                    ) { Text("Export .GIF", color = Color.White, fontSize = 12.sp) }
                }

                ExportCard("2. Video (.MP4)", "Encodes H.264 video via MediaCodec + MediaMuxer with mixed unmuted audio tracks and Wobble effect.") {
                    Button(
                        onClick = { vm.exportMp4() },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                    ) { Text("Export .MP4", color = Color.White, fontSize = 12.sp) }
                }

                ExportCard("3. PNG Sprite Sheet + JSON Metadata", "Exports a sprite sheet along with frame coordinate metadata.") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SpriteLayout.entries.forEach { layout ->
                            OutlinedButton(
                                onClick = { spriteLayout = layout },
                                modifier = Modifier.height(30.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Text(layout.label, fontSize = 10.sp, color = if (spriteLayout == layout) palette.accent else palette.textMuted)
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = transparentBg, onCheckedChange = { transparentBg = it })
                            Text("Transparent", color = palette.textMuted, fontSize = 11.sp)
                        }
                        Button(
                            onClick = { vm.exportSpriteSheet(spriteLayout, transparentBg) },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                        ) { Text("Export PNG + JSON", color = Color.White, fontSize = 11.sp) }
                    }
                }

                ExportCard("4. Project Save / Load (.json)", "Save all frames, layers, audio, wobble, and settings or reload a project.") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { vm.exportProjectJsonFile() },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                        ) { Text("Save .JSON", color = Color.White, fontSize = 12.sp) }
                        OutlinedButton(onClick = onImportJson) {
                            Text("Load .JSON", color = palette.textMain, fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {}
    )
}

@Composable
fun InsertShapeTextDialog(
    initialType: ShapeType,
    initialColor: Int,
    onDismiss: () -> Unit,
    onInsert: (ShapeType, Float, Float, Int, String, String) -> Unit
) {
    val palette = LocalStudioPalette.current
    var type by remember(initialType) { mutableStateOf(initialType) }
    var w by remember { mutableStateOf("200") }
    var h by remember { mutableStateOf("100") }
    var text by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(initialColor) }
    var font by remember { mutableStateOf("Arial") }
    var showTypeMenu by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgPanel,
        title = { Text("Insert Shape or Text", color = palette.textMain, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    OutlinedButton(onClick = { showTypeMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(type.label, color = palette.textMain)
                    }
                    DropdownMenu(expanded = showTypeMenu, onDismissRequest = { showTypeMenu = false }) {
                        ShapeType.entries.forEach { t ->
                            DropdownMenuItem(text = { Text(t.label) }, onClick = { type = t; showTypeMenu = false })
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = w, onValueChange = { w = it.filter(Char::isDigit) },
                        label = { Text("Width") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = h, onValueChange = { h = it.filter(Char::isDigit) },
                        label = { Text(if (type == ShapeType.TEXT) "Size" else "Height") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                if (type == ShapeType.TEXT) {
                    OutlinedTextField(
                        value = text, onValueChange = { text = it },
                        label = { Text("Text") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Arial", "Georgia", "Courier New", "Impact").forEach { f ->
                            OutlinedButton(
                                onClick = { font = f },
                                modifier = Modifier.weight(1f).height(30.dp),
                                contentPadding = PaddingValues(0.dp)
                            ) { Text(f.take(6), fontSize = 9.sp, color = if (font == f) palette.accent else palette.textMuted) }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DEFAULT_SWATCHES.take(8).forEach { c ->
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(c))
                                .border(if (color == c) 2.dp else 1.dp, if (color == c) palette.accent else palette.border, CircleShape)
                                .clickable { color = c }
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = palette.textMuted) }
        },
        confirmButton = {
            Button(
                onClick = { onInsert(type, w.toFloatOrNull() ?: 200f, h.toFloatOrNull() ?: 100f, color, text, font) },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
            ) { Text("Insert", color = Color.White) }
        }
    )
}

@Composable
fun ColorPickerDialog(
    initialColor: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    val palette = LocalStudioPalette.current
    var r by remember { mutableStateOf(android.graphics.Color.red(initialColor).toFloat()) }
    var g by remember { mutableStateOf(android.graphics.Color.green(initialColor).toFloat()) }
    var b by remember { mutableStateOf(android.graphics.Color.blue(initialColor).toFloat()) }
    val preview = android.graphics.Color.rgb(r.toInt(), g.toInt(), b.toInt())

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgPanel,
        title = { Text("Color Picker", color = palette.textMain, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(preview))
                        .border(1.dp, palette.border, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        String.format("#%06X", 0xFFFFFF and preview),
                        color = if ((r + g + b) / 3f > 140) Color.Black else Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
                LabeledSliderRow("R", r, 0f..255f, "${r.toInt()}") { r = it }
                LabeledSliderRow("G", g, 0f..255f, "${g.toInt()}") { g = it }
                LabeledSliderRow("B", b, 0f..255f, "${b.toInt()}") { b = it }
                DEFAULT_SWATCHES.chunked(8).forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { argb ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(argb))
                                    .border(1.dp, palette.border, RoundedCornerShape(6.dp))
                                    .clickable {
                                        r = android.graphics.Color.red(argb).toFloat()
                                        g = android.graphics.Color.green(argb).toFloat()
                                        b = android.graphics.Color.blue(argb).toFloat()
                                    }
                            )
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = palette.textMuted) } },
        confirmButton = {
            Button(
                onClick = { onSelect(preview) },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
            ) { Text("Select", color = Color.White) }
        }
    )
}

@Composable
private fun SectionLabel(text: String) {
    val palette = LocalStudioPalette.current
    Text(
        text = text,
        color = palette.textMuted,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
    )
}

@Composable
private fun MenuRowItem(
    icon: ImageVector,
    label: String,
    pill: String,
    isOn: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalStudioPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, contentDescription = null, tint = if (isOn) palette.accent else palette.textMuted, modifier = Modifier.size(18.dp))
            Text(label, color = palette.textMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (isOn) palette.accentSoft else palette.bgElevated)
                .border(1.dp, if (isOn) palette.accent else palette.border, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text(pill, color = if (isOn) palette.accent else palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SubPanel(content: @Composable () -> Unit) {
    val palette = LocalStudioPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.bgElevated)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        content()
    }
}

@Composable
private fun LabeledSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    badge: String,
    onChange: (Float) -> Unit
) {
    val palette = LocalStudioPalette.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, color = palette.textMuted, fontSize = 11.sp, modifier = Modifier.width(68.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
        )
        Text(badge, color = palette.textMain, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(44.dp), textAlign = TextAlign.End)
    }
}

@Composable
private fun ExportCard(title: String, desc: String, content: @Composable () -> Unit) {
    val palette = LocalStudioPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.bgElevated)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, color = palette.textMain, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(desc, color = palette.textMuted, fontSize = 11.sp)
        content()
    }
}
