package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.InstanceEntity
import com.example.data.repository.LauncherRepository
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.AmethystContainer
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CrystalLavender
import com.example.ui.theme.StatusRose
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.VoidObsidian
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val managedFolders = listOf("mods", "resourcepacks", "shaderpacks", "modpacks", "datapacks", "skins")

@Composable
fun FileManagerScreen(
    activeInstance: InstanceEntity?,
    refreshTick: Int,
    getFolderFiles: (String) -> List<File>,
    onBack: () -> Unit,
    onImportFile: (folder: String, uri: android.net.Uri) -> Unit,
    onDeleteFile: (File) -> Unit,
    onClearCache: () -> Unit,
) {
    var selectedFolder by remember { mutableStateOf("mods") }
    var topMenuOpen by remember { mutableStateOf(false) }

    val files = remember(activeInstance?.id, selectedFolder, refreshTick) {
        getFolderFiles(selectedFolder)
    }
    val dateFormat = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportFile(selectedFolder, uri)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidObsidian),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
        ) {
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                    Column {
                        Text("Files", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                        Text(
                            text = "${activeInstance?.name ?: "Launcher"} / $selectedFolder",
                            style = MaterialTheme.typography.bodySmall,
                            color = CrystalLavender,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    IconButton(
                        onClick = {
                            com.example.data.files.SystemFilesLauncher.openInSystemFiles(context)
                        },
                        modifier = Modifier.testTag("open_system_files_button"),
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = "Open in Android Files", tint = CrystalLavender)
                    }
                    Box {
                        IconButton(onClick = { topMenuOpen = true }, modifier = Modifier.testTag("files_more_menu")) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "File actions")
                        }
                        DropdownMenu(expanded = topMenuOpen, onDismissRequest = { topMenuOpen = false }, containerColor = SurfaceElevated) {
                            DropdownMenuItem(
                                text = { Text("Open in Android System Files") },
                                leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                                onClick = {
                                    topMenuOpen = false
                                    com.example.data.files.SystemFilesLauncher.openInSystemFiles(context)
                                },
                            )
                            if (selectedFolder != "skins") {
                                DropdownMenuItem(
                                    text = { Text("Import File into /$selectedFolder") },
                                    leadingIcon = { Icon(Icons.Rounded.FileUpload, contentDescription = null) },
                                    onClick = {
                                        topMenuOpen = false
                                        filePicker.launch(arrayOf("*/*"))
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Clear Launcher Cache") },
                                leadingIcon = { Icon(Icons.Rounded.CleaningServices, contentDescription = null) },
                                onClick = {
                                    topMenuOpen = false
                                    onClearCache()
                                },
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                managedFolders.forEach { folder ->
                    FilterChip(
                        selected = selectedFolder == folder,
                        onClick = { selectedFolder = folder },
                        label = { Text(folder) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AmethystContainer,
                            selectedLabelColor = CrystalLavender,
                        ),
                    )
                }
            }

            if (files.isEmpty()) {
                Box(Modifier.padding(20.dp)) {
                    EmptyStateCard(
                        icon = Icons.Rounded.FolderOpen,
                        title = "Folder is empty",
                        description = "Files downloaded from Discover or imported from your phone appear inside /$selectedFolder.",
                        actionLabel = if (selectedFolder != "skins") "Import File" else null,
                        onAction = if (selectedFolder != "skins") ({ filePicker.launch(arrayOf("*/*")) }) else null,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
                ) {
                    items(files, key = { it.absolutePath }) { file ->
                        var rowMenuOpen by remember { mutableStateOf(false) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)).background(SurfaceCard),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.InsertDriveFile, contentDescription = null, tint = CrystalLavender)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = file.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${LauncherRepository.formatBytes(file.length())} • ${dateFormat.format(Date(file.lastModified()))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Box {
                                IconButton(onClick = { rowMenuOpen = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "File options")
                                }
                                DropdownMenu(expanded = rowMenuOpen, onDismissRequest = { rowMenuOpen = false }, containerColor = SurfaceElevated) {
                                    DropdownMenuItem(
                                        text = { Text("Delete", color = StatusRose) },
                                        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = StatusRose) },
                                        onClick = {
                                            rowMenuOpen = false
                                            onDeleteFile(file)
                                        },
                                    )
                                }
                            }
                        }
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp), color = BorderHairline.copy(alpha = 0.35f))
                    }
                }
            }
        }
    }
}
