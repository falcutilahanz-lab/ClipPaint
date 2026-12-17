package com.clippaint.studio.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clippaint.studio.engine.StudioViewModel
import com.clippaint.studio.models.ProjectSummary
import com.clippaint.studio.theme.LocalStudioPalette
import java.io.File

@Composable
fun HomeScreen(
    vm: StudioViewModel,
    onImportJson: () -> Unit
) {
    val palette = LocalStudioPalette.current
    val config = LocalConfiguration.current
    val columns = when {
        config.screenWidthDp >= 1100 -> 4
        config.screenWidthDp >= 760 -> 3
        else -> 2
    }

    val currentFolder = vm.folders.firstOrNull { it.id == vm.currentFolderId } ?: vm.folders.firstOrNull()
    val filteredProjects = vm.projectSummaries
        .filter { it.folderId == currentFolder?.id }
        .sortedByDescending { it.updatedAt }

    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showRenameFolderDialog by remember { mutableStateOf(false) }
    var showDeleteFolderDialog by remember { mutableStateOf(false) }
    var renamingProject by remember { mutableStateOf<ProjectSummary?>(null) }
    var deletingProject by remember { mutableStateOf<ProjectSummary?>(null) }
    val folderScroll = rememberScrollState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgApp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.bgPanel)
                    .statusBarsPadding()
                    .height(60.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Brush.linearGradient(listOf(Color(0xFF6366F1), Color(0xFF8B5CF6)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("CP", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                    }
                    Text("ClipPaint", color = palette.textMain, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { showNewFolderDialog = true },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("+ Folder", fontSize = 12.sp, color = palette.textMain)
                    }
                    IconButton(onClick = { vm.toggleTheme() }) {
                        Icon(
                            imageVector = if (vm.isLightTheme) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                            contentDescription = "Toggle Theme",
                            tint = palette.textMain
                        )
                    }
                }
            }
            HorizontalDivider(color = palette.border, thickness = 1.dp)

            // Folder chips bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(folderScroll)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                vm.folders.forEach { folder ->
                    val selected = folder.id == currentFolder?.id
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) palette.accent else palette.bgPanel)
                            .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(999.dp))
                            .clickable { vm.currentFolderId = folder.id }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = folder.name,
                            color = if (selected) Color.White else palette.textMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
            HorizontalDivider(color = palette.border, thickness = 1.dp)

            // Project cards grid
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 110.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = currentFolder?.name ?: "My Animations",
                            color = palette.textMain,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { showRenameFolderDialog = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("Rename", fontSize = 11.sp, color = palette.textMain)
                            }
                            OutlinedButton(
                                onClick = { showDeleteFolderDialog = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("Delete Folder", fontSize = 11.sp, color = palette.danger)
                            }
                        }
                    }
                }

                if (filteredProjects.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.bgPanel)
                                .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                                .padding(vertical = 48.dp, horizontal = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "No animations yet. Tap the big + button below to create your first project.",
                                color = palette.textMuted,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    items(filteredProjects, key = { it.id }) { proj ->
                        ProjectCard(
                            summary = proj,
                            onOpen = { vm.openProject(proj) },
                            onRename = { renamingProject = proj },
                            onDelete = { deletingProject = proj }
                        )
                    }
                }
            }
        }

        // Centered floating bottom bar with big + button
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 18.dp)
                .shadow(16.dp, RoundedCornerShape(999.dp)),
            shape = RoundedCornerShape(999.dp),
            color = palette.hudBg,
            tonalElevation = 6.dp
        ) {
            Row(
                modifier = Modifier
                    .border(1.dp, palette.border, RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(onClick = onImportJson) {
                    Text("Import .JSON", color = palette.textMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Color(0xFF6366F1), Color(0xFF8B5CF6))))
                        .clickable { vm.showPresetModal = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "New Animation",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
                TextButton(onClick = { showNewFolderDialog = true }) {
                    Icon(Icons.Outlined.Folder, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Folders", color = palette.textMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showNewFolderDialog) {
        TextPromptDialog(
            title = "Folder name",
            initialValue = "",
            onDismiss = { showNewFolderDialog = false },
            onConfirm = { vm.createFolder(it); showNewFolderDialog = false }
        )
    }
    if (showRenameFolderDialog && currentFolder != null) {
        TextPromptDialog(
            title = "New folder name",
            initialValue = currentFolder.name,
            onDismiss = { showRenameFolderDialog = false },
            onConfirm = { vm.renameCurrentFolder(it); showRenameFolderDialog = false }
        )
    }
    if (showDeleteFolderDialog && currentFolder != null) {
        ConfirmDialog(
            title = "Delete \"${currentFolder.name}\"?",
            message = "This will remove the folder and all animations inside it.",
            confirmLabel = "Delete",
            onDismiss = { showDeleteFolderDialog = false },
            onConfirm = { vm.deleteCurrentFolder(); showDeleteFolderDialog = false }
        )
    }
    renamingProject?.let { proj ->
        TextPromptDialog(
            title = "Rename animation",
            initialValue = proj.name,
            onDismiss = { renamingProject = null },
            onConfirm = { vm.renameProject(proj, it); renamingProject = null }
        )
    }
    deletingProject?.let { proj ->
        ConfirmDialog(
            title = "Delete \"${proj.name}\"?",
            message = "This project will be permanently deleted from local storage.",
            confirmLabel = "Delete",
            onDismiss = { deletingProject = null },
            onConfirm = { vm.deleteProject(proj); deletingProject = null }
        )
    }
}

@Composable
private fun ProjectCard(
    summary: ProjectSummary,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalStudioPalette.current
    val thumbBitmap = remember(summary.thumbPath, summary.updatedAt) {
        summary.thumbPath?.let { path ->
            val file = File(path)
            if (file.exists()) BitmapFactory.decodeFile(path)?.asImageBitmap() else null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.bgPanel)
            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .background(Color.White)
                .clickable(onClick = onOpen)
        ) {
            if (thumbBitmap != null) {
                Image(
                    bitmap = thumbBitmap,
                    contentDescription = summary.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                BadgeChip(summary.durationLabel)
                BadgeChip("${summary.fps} fps")
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    summary.name,
                    color = palette.textMain,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${summary.width}×${summary.height} · ${summary.frameCount}f",
                    color = palette.textMuted,
                    fontSize = 11.sp
                )
            }
            Row {
                IconButton(onClick = onRename, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Outlined.Edit, contentDescription = "Rename", tint = palette.textMuted, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = palette.danger, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun BadgeChip(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xD10F1117))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(text, color = Color(0xFFF8FAFC), fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun TextPromptDialog(
    title: String,
    initialValue: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(initialValue) { mutableStateOf(initialValue) }
    val palette = LocalStudioPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgPanel,
        title = { Text(title, color = palette.textMain, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= 40) text = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = palette.textMuted) }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(text.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
            ) {
                Text("OK", color = Color.White)
            }
        }
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String = "OK",
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val palette = LocalStudioPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgPanel,
        title = { Text(title, color = palette.textMain, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = { Text(message, color = palette.textMuted, fontSize = 13.sp) },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = palette.textMuted) }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = palette.danger)
            ) {
                Text(confirmLabel, color = Color.White)
            }
        }
    )
}
