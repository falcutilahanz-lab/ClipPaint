package com.clippaint.studio.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.clippaint.studio.engine.StudioViewModel
import com.clippaint.studio.models.AudioTrackData
import com.clippaint.studio.theme.LocalStudioPalette
import kotlinx.coroutines.launch
import kotlin.math.max

private fun formatMillis(sec: Float): String {
    val safe = max(0f, sec)
    val mins = (safe / 60f).toInt()
    val rem = safe - mins * 60f
    return "%02d:%06.3f".format(mins, rem)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioMenuBottomSheet(
    onDismiss: () -> Unit,
    onOpenRecorder: () -> Unit,
    onPickAudioFile: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF202024),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF2A2A32))
                    .clickable {
                        onDismiss()
                        onOpenRecorder()
                    }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Outlined.Mic, contentDescription = null, tint = Color(0xFF6366F1))
                Text("Audio Recorder", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF2A2A32))
                    .clickable {
                        onDismiss()
                        onPickAudioFile()
                    }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Outlined.AudioFile, contentDescription = null, tint = Color(0xFF6366F1))
                Text("Add Audio", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun AudioRecorderFullScreen(
    vm: StudioViewModel,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isRecording by remember { mutableStateOf(false) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var levels by remember { mutableStateOf(FloatArray(100)) }

    val startRec = {
        val ok = vm.audioEngine.startRecording(
            scope = scope,
            onLevels = { lv, ms ->
                levels = lv
                elapsedMs = ms
            },
            onError = { msg ->
                isRecording = false
                vm.showToast(msg)
            }
        )
        isRecording = ok
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startRec() else vm.showToast("Microphone permission denied")
    }

    val pulseTransition = rememberInfiniteTransition(label = "recPulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "alpha"
    )

    DisposableEffect(Unit) {
        onDispose {
            if (vm.audioEngine.isRecording) {
                vm.audioEngine.cancelRecording()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF202024))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                vm.audioEngine.cancelRecording()
                onClose()
            }) {
                Icon(Icons.Outlined.ChevronLeft, contentDescription = "Back", tint = Color.White)
            }
            Text("Audio Recorder", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.weight(1f))

        WaveformBarsCanvas(
            levels = levels,
            barColor = if (isRecording) Color(0xFFEF4444) else Color(0xFF6366F1),
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF16161B))
                .padding(horizontal = 12.dp, vertical = 18.dp)
        )

        Spacer(Modifier.height(24.dp))

        Text(
            text = formatMillis(elapsedMs / 1000f),
            color = Color.White,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )

        Spacer(Modifier.height(32.dp))

        Box(
            modifier = Modifier
                .size(78.dp)
                .alpha(if (isRecording) pulseAlpha else 1f)
                .clip(CircleShape)
                .background(if (isRecording) Color(0xFFE11D48) else Color(0xFF6366F1))
                .clickable {
                    if (isRecording) {
                        isRecording = false
                        scope.launch {
                            val samples = vm.audioEngine.stopRecording()
                            vm.setRecordedAudioDraft(samples)
                        }
                    } else {
                        val granted = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) startRec()
                        else permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isRecording) Icons.Outlined.Stop else Icons.Outlined.Mic,
                contentDescription = if (isRecording) "Stop" else "Record",
                tint = Color.White,
                modifier = Modifier.size(34.dp)
            )
        }

        Spacer(Modifier.weight(1.2f))
    }
}

@Composable
fun AudioTrimFullScreen(
    vm: StudioViewModel,
    onClose: () -> Unit
) {
    val draft = vm.pendingAudioDraft ?: return
    val scope = rememberCoroutineScope()
    var trimStart by remember(draft) { mutableFloatStateOf(0f) }
    var trimEnd by remember(draft) { mutableFloatStateOf(draft.durationSec.coerceAtLeast(0.1f)) }

    DisposableEffect(Unit) {
        onDispose { vm.audioEngine.stopPreview() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF202024))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                vm.audioEngine.stopPreview()
                vm.pendingAudioDraft = null
                onClose()
            }) {
                Icon(Icons.Outlined.ChevronLeft, contentDescription = "Back", tint = Color.White)
            }
            Text(draft.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(20.dp))

        WaveformBarsCanvas(
            levels = draft.peaks,
            barColor = Color(0xFF6366F1),
            highlightStartFrac = (trimStart / draft.durationSec).coerceIn(0f, 1f),
            highlightEndFrac = (trimEnd / draft.durationSec).coerceIn(0f, 1f),
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF16161B))
                .padding(horizontal = 12.dp, vertical = 18.dp)
        )

        Spacer(Modifier.height(14.dp))

        Text(
            text = "${formatMillis(trimStart)} - ${formatMillis(trimEnd)}",
            color = Color.White,
            fontSize = 16.sp,
            fontFamily = FontFamily.Monospace
        )

        Spacer(Modifier.height(20.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Start", color = Color(0xFFCBD5E1), fontSize = 12.sp, modifier = Modifier.width(44.dp))
                Slider(
                    value = trimStart,
                    onValueChange = {
                        vm.audioEngine.stopPreview()
                        trimStart = it.coerceIn(0f, max(0f, trimEnd - 0.05f))
                    },
                    valueRange = 0f..draft.durationSec.coerceAtLeast(0.1f),
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(thumbColor = Color(0xFF6366F1), activeTrackColor = Color(0xFF6366F1))
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("End", color = Color(0xFFCBD5E1), fontSize = 12.sp, modifier = Modifier.width(44.dp))
                Slider(
                    value = trimEnd,
                    onValueChange = {
                        vm.audioEngine.stopPreview()
                        trimEnd = it.coerceIn(trimStart + 0.05f, draft.durationSec.coerceAtLeast(0.1f))
                    },
                    valueRange = 0f..draft.durationSec.coerceAtLeast(0.1f),
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(thumbColor = Color(0xFF6366F1), activeTrackColor = Color(0xFF6366F1))
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        OutlinedButton(
            onClick = {
                vm.audioEngine.previewSlice(scope, draft.samples, draft.sampleRate, trimStart, trimEnd)
            },
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Play", color = Color.White)
        }

        Spacer(Modifier.weight(1f))

        Button(
            onClick = { vm.commitAudioDraft(trimStart, trimEnd) },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1))
        ) {
            Text("Add to timeline", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}

@Composable
fun LaneTrimDialog(
    track: AudioTrackData,
    onDismiss: () -> Unit,
    onApply: (Float, Float) -> Unit
) {
    val palette = LocalStudioPalette.current
    var s by remember(track.id) { mutableFloatStateOf(track.trimStartSec) }
    var e by remember(track.id) { mutableFloatStateOf(track.trimEndSec) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgPanel,
        title = { Text("Trim: ${track.name}", color = palette.textMain, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Start", color = palette.textMuted, fontSize = 11.sp, modifier = Modifier.width(40.dp))
                    Slider(
                        value = s,
                        onValueChange = { s = it.coerceIn(0f, max(0f, e - 0.05f)) },
                        valueRange = 0f..track.durationSec.coerceAtLeast(0.1f),
                        modifier = Modifier.weight(1f)
                    )
                    Text("%.2fs".format(s), color = palette.textMain, fontSize = 11.sp, modifier = Modifier.width(42.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("End", color = palette.textMuted, fontSize = 11.sp, modifier = Modifier.width(40.dp))
                    Slider(
                        value = e,
                        onValueChange = { e = it.coerceIn(s + 0.05f, track.durationSec.coerceAtLeast(0.1f)) },
                        valueRange = 0f..track.durationSec.coerceAtLeast(0.1f),
                        modifier = Modifier.weight(1f)
                    )
                    Text("%.2fs".format(e), color = palette.textMain, fontSize = 11.sp, modifier = Modifier.width(42.dp))
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { s = 0f; e = track.durationSec }) {
                    Text("Reset", color = palette.textMuted)
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = palette.textMuted)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(s, e) },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
            ) {
                Text("Apply Trim", color = Color.White)
            }
        }
    )
}

@Composable
fun WaveformBarsCanvas(
    levels: FloatArray,
    barColor: Color,
    modifier: Modifier = Modifier,
    highlightStartFrac: Float = 0f,
    highlightEndFrac: Float = 1f
) {
    Canvas(modifier = modifier) {
        if (levels.isEmpty()) return@Canvas
        val barW = size.width / levels.size
        val midY = size.height / 2f
        for (i in levels.indices) {
            val frac = i.toFloat() / levels.size
            val inRange = frac in highlightStartFrac..highlightEndFrac
            val v = levels[i].coerceIn(0f, 1f)
            val h = max(4f, v * size.height * 0.9f)
            drawRoundRect(
                color = if (inRange) barColor else barColor.copy(alpha = 0.25f),
                topLeft = Offset(i * barW + barW * 0.15f, midY - h / 2f),
                size = Size(barW * 0.65f, h),
                cornerRadius = CornerRadius(3f, 3f)
            )
        }
    }
}
