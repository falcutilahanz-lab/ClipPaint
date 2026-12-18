package com.clippaint.studio

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clippaint.studio.engine.StudioViewModel
import com.clippaint.studio.theme.ClipPaintTheme
import com.clippaint.studio.theme.LocalStudioPalette
import com.clippaint.studio.ui.EditorScreen
import com.clippaint.studio.ui.HomeScreen
import com.clippaint.studio.ui.NewCanvasPresetDialog
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val vm: StudioViewModel by viewModels()

    private val pickLayerImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) vm.importLayerImageFromUri(uri)
    }

    private val pickBgImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) vm.setBackgroundImageFromUri(uri)
    }

    private val pickAudioLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val name = resolveDisplayName(uri) ?: "Sound"
            vm.importAudioFromUri(uri, name)
        }
    }

    private val importJsonLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) vm.importProjectJsonUri(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        vm.restoreLastProjectIfAny()

        setContent {
            ClipPaintTheme(isLightTheme = vm.isLightTheme) {
                val palette = LocalStudioPalette.current

                Box(modifier = Modifier.fillMaxSize()) {
                    if (vm.isHomeOpen) {
                        HomeScreen(
                            vm = vm,
                            onImportJson = {
                                importJsonLauncher.launch(arrayOf("application/json", "*/*"))
                            }
                        )
                    } else {
                        EditorScreen(
                            vm = vm,
                            onPickLayerImage = { pickLayerImageLauncher.launch("image/*") },
                            onPickBgImage = { pickBgImageLauncher.launch("image/*") },
                            onPickAudioFile = { pickAudioLauncher.launch("audio/*") },
                            onImportJson = {
                                importJsonLauncher.launch(arrayOf("application/json", "*/*"))
                            }
                        )
                    }

                    if (vm.showPresetModal) {
                        NewCanvasPresetDialog(
                            onDismiss = { vm.showPresetModal = false },
                            onCreate = { w, h, name ->
                                vm.showPresetModal = false
                                vm.initBlankProject(w, h, name, saveToLibrary = true)
                            }
                        )
                    }

                    // Toast Overlay
                    vm.toastMessage?.let { msg ->
                        LaunchedEffect(msg) {
                            delay(2400L)
                            if (vm.toastMessage == msg) vm.clearToast()
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 148.dp, start = 16.dp, end = 16.dp)
                                .shadow(12.dp, RoundedCornerShape(10.dp))
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.bgElevated)
                                .border(1.dp, palette.accent, RoundedCornerShape(10.dp))
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(msg, color = palette.textMain, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (!vm.isHomeOpen) {
            vm.saveCurrentProject(notify = false)
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
