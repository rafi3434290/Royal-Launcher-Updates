package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.InstalledModEntity
import com.example.data.local.InstanceEntity
import com.example.data.local.LoaderType
import com.example.data.local.ModrinthContentType
import com.example.data.network.ModrinthProjectHit
import com.example.data.repository.LauncherRepository
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusRose
import com.example.viewmodel.FallbackModDialogState
import com.example.viewmodel.ModSortOption

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModsHubScreen(
    activeInstance: InstanceEntity?,
    installedMods: List<InstalledModEntity>,
    contentType: ModrinthContentType,
    searchQuery: String,
    sortOption: ModSortOption,
    loaderFilter: LoaderType?,
    matchActiveVersionOnly: Boolean,
    searchResults: List<ModrinthProjectHit>,
    isSearching: Boolean,
    searchError: String?,
    downloadProgress: Map<String, Float>,
    fallbackDialog: FallbackModDialogState?,
    onContentTypeChange: (ModrinthContentType) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSortChange: (ModSortOption) -> Unit,
    onLoaderFilterChange: (LoaderType?) -> Unit,
    onToggleMatchVersion: (Boolean) -> Unit,
    onRetrySearch: () -> Unit,
    onDownloadMod: (ModrinthProjectHit) -> Unit,
    onConfirmFallback: () -> Unit,
    onDismissFallback: () -> Unit,
    onImportLocalJar: (android.net.Uri) -> Unit,
    onOpenFiles: () -> Unit,
    onInstallBoostPack: () -> Unit,
    onToggleModEnabled: (InstalledModEntity, Boolean) -> Unit,
    onDeleteMod: (InstalledModEntity) -> Unit,
) {
    var selectedSegment by remember { mutableIntStateOf(0) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var detailProject by remember { mutableStateOf<ModrinthProjectHit?>(null) }

    val jarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) onImportLocalJar(uri) }

    val installedProjectIds = remember(installedMods) {
        installedMods.mapNotNull { it.projectId }.toSet()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
        ) {
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Discover",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    if (activeInstance != null) {
                        Text(
                            text = "${activeInstance.name} • ${activeInstance.mcVersion}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (selectedSegment == 0) {
                        IconButton(onClick = { showFilterSheet = true }, modifier = Modifier.testTag("mods_filter_button")) {
                            Icon(Icons.Rounded.Tune, contentDescription = "Filter and sort", tint = MaterialTheme.colorScheme.secondary)
                        }
                    }

                    Box {
                        IconButton(onClick = { showOverflowMenu = true }, modifier = Modifier.testTag("mods_more_menu")) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            DropdownMenuItem(
                                text = { Text("1-Tap FPS Boost Pack") },
                                leadingIcon = { Icon(Icons.Rounded.RocketLaunch, contentDescription = null, tint = StatusEmerald) },
                                onClick = {
                                    showOverflowMenu = false
                                    onInstallBoostPack()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Import Local .JAR") },
                                leadingIcon = { Icon(Icons.Rounded.FileUpload, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    jarPicker.launch(arrayOf("application/java-archive", "application/x-java-archive", "application/octet-stream", "*/*"))
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Open Files") },
                                leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenFiles()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Filter & Sort") },
                                leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showFilterSheet = true
                                },
                            )
                        }
                    }
                }
            }

            TabRow(
                selectedTabIndex = selectedSegment,
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.secondary,
                divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)) },
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedSegment]),
                        color = MaterialTheme.colorScheme.primary,
                    )
                },
                modifier = Modifier.padding(horizontal = 20.dp),
            ) {
                Tab(selected = selectedSegment == 0, onClick = { selectedSegment = 0 }, text = { Text("Explore", fontWeight = FontWeight.Bold) })
                Tab(selected = selectedSegment == 1, onClick = { selectedSegment = 1 }, text = { Text("Installed (${installedMods.size})", fontWeight = FontWeight.Bold) })
            }

            if (selectedSegment == 0) {
                Column(modifier = Modifier.fillMaxSize()) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("Search ${contentType.label.lowercase()}...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = Color.Transparent,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp)
                            .testTag("modrinth_search_input"),
                    )

                    // Category filter pills: FPS Boost + Mods, Resources, Shaders, Modpacks, Data Packs
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = false,
                            onClick = onInstallBoostPack,
                            leadingIcon = { Icon(Icons.Rounded.RocketLaunch, contentDescription = null, tint = StatusEmerald, modifier = Modifier.size(16.dp)) },
                            label = { Text("FPS Boost", fontWeight = FontWeight.Bold, color = StatusEmerald) },
                            modifier = Modifier.testTag("boost_pack_chip"),
                        )
                        ModrinthContentType.entries.forEach { type ->
                            FilterChip(
                                selected = contentType == type,
                                onClick = { onContentTypeChange(type) },
                                label = { Text(type.label, fontWeight = if (contentType == type) FontWeight.Bold else FontWeight.Medium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.secondary,
                                ),
                                modifier = Modifier.testTag("content_type_${type.apiType}"),
                            )
                        }
                    }

                    if (isSearching) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                    }

                    if (searchError != null && searchResults.isEmpty()) {
                        Box(Modifier.padding(20.dp)) {
                            EmptyStateCard(
                                icon = Icons.Rounded.CloudOff,
                                title = "Modrinth Unreachable",
                                description = searchError,
                                actionLabel = "Retry",
                                onAction = onRetrySearch,
                            )
                        }
                    } else if (!isSearching && searchResults.isEmpty()) {
                        Box(Modifier.padding(20.dp)) {
                            EmptyStateCard(
                                icon = Icons.Rounded.Extension,
                                title = "No ${contentType.label.lowercase()} found",
                                description = "Try clearing filters or another keyword.",
                                actionLabel = "Reset Filters",
                                onAction = {
                                    onSearchQueryChange("")
                                    onToggleMatchVersion(false)
                                    onLoaderFilterChange(null)
                                },
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
                        ) {
                            items(searchResults, key = { it.projectId }) { project ->
                                val isInstalled = installedProjectIds.contains(project.projectId)
                                val progress = downloadProgress[project.projectId]
                                CleanModRow(
                                    iconUrl = project.iconUrl,
                                    title = project.title,
                                    subtitle = "${project.author.ifBlank { "Community" }} • ${formatDownloads(project.downloads)}",
                                    onClick = { detailProject = project },
                                    trailing = {
                                        when {
                                            progress != null -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                                CircularProgressIndicator(progress = { progress }, modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp, color = MaterialTheme.colorScheme.primary)
                                            }
                                            isInstalled -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Installed", tint = StatusEmerald, modifier = Modifier.size(22.dp))
                                            }
                                            else -> IconButton(
                                                onClick = { onDownloadMod(project) },
                                                modifier = Modifier.testTag("download_mod_${project.projectId}"),
                                            ) {
                                                Icon(Icons.Rounded.Download, contentDescription = stringResource(R.string.cd_download_mod), tint = MaterialTheme.colorScheme.secondary)
                                            }
                                        }
                                    },
                                )
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                            }
                        }
                    }
                }
            } else {
                if (installedMods.isEmpty()) {
                    Box(Modifier.padding(20.dp)) {
                        EmptyStateCard(
                            icon = Icons.Rounded.Extension,
                            title = "Nothing installed yet",
                            description = "Download mods, shaders, or resource packs in one tap from Explore.",
                            actionLabel = "Explore",
                            onAction = { selectedSegment = 0 },
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
                    ) {
                        items(installedMods, key = { it.id }) { mod ->
                            var rowMenuOpen by remember { mutableStateOf(false) }
                            val typeLabel = ModrinthContentType.entries.firstOrNull { it.apiType == mod.projectType }?.label ?: "Mod"
                            CleanModRow(
                                iconUrl = mod.iconUrl,
                                title = mod.title,
                                subtitle = "$typeLabel • ${mod.versionNumber} • ${LauncherRepository.formatBytes(mod.fileSizeBytes)}",
                                dimmed = !mod.isEnabled,
                                onClick = {},
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Switch(
                                            checked = mod.isEnabled,
                                            onCheckedChange = { onToggleModEnabled(mod, it) },
                                            colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary),
                                        )
                                        Box {
                                            IconButton(onClick = { rowMenuOpen = true }) {
                                                Icon(Icons.Rounded.MoreVert, contentDescription = "Item options")
                                            }
                                            DropdownMenu(
                                                expanded = rowMenuOpen,
                                                onDismissRequest = { rowMenuOpen = false },
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("Remove", color = StatusRose) },
                                                    leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = StatusRose) },
                                                    onClick = {
                                                        rowMenuOpen = false
                                                        onDeleteMod(mod)
                                                    },
                                                )
                                            }
                                        }
                                    }
                                },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        }
                    }
                }
            }
        }
    }

    if (detailProject != null) {
        val proj = detailProject!!
        ProjectDetailsSheet(
            project = proj,
            contentType = contentType,
            isInstalled = installedProjectIds.contains(proj.projectId),
            downloadProgress = downloadProgress[proj.projectId],
            onDownload = { onDownloadMod(proj) },
            onDismiss = { detailProject = null },
        )
    }

    if (showFilterSheet) {
        ModFilterSheet(
            activeInstance = activeInstance,
            contentType = contentType,
            loaderFilter = loaderFilter,
            sortOption = sortOption,
            matchActiveVersionOnly = matchActiveVersionOnly,
            onLoaderFilterChange = onLoaderFilterChange,
            onSortChange = onSortChange,
            onToggleMatchVersion = onToggleMatchVersion,
            onDismiss = { showFilterSheet = false },
        )
    }

    if (fallbackDialog != null) {
        AlertDialog(
            onDismissRequest = onDismissFallback,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Install Nearest Build?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "No exact match for ${activeInstance?.loaderType} MC ${activeInstance?.mcVersion}. " +
                        "Install '${fallbackDialog.fallbackVersion.versionNumber}' " +
                        "(${fallbackDialog.fallbackVersion.gameVersions.take(2).joinToString(", ")})?"
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmFallback,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                ) { Text("Install", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = onDismissFallback) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProjectDetailsSheet(
    project: ModrinthProjectHit,
    contentType: ModrinthContentType,
    isInstalled: Boolean,
    downloadProgress: Float?,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    modifier = Modifier.size(60.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!project.iconUrl.isNullOrBlank()) {
                        AsyncImage(model = project.iconUrl, contentDescription = project.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else {
                        Icon(Icons.Rounded.Extension, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(project.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        text = "by ${project.author.ifBlank { "Community" }} • Saves to ${contentType.folderName}/",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusBadge("${formatDownloads(project.downloads)} DL", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.secondary)
                StatusBadge("${formatDownloads(project.follows)} Followers", MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Text(
                text = project.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (project.versions.isNotEmpty()) {
                Text(
                    text = "Versions: ${project.versions.takeLast(5).reversed().joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.85f),
                )
            }

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = {
                    onDownload()
                    onDismiss()
                },
                enabled = !isInstalled && downloadProgress == null,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
            ) {
                Icon(if (isInstalled) Icons.Rounded.CheckCircle else Icons.Rounded.Download, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (isInstalled) "Installed" else "Download to ${contentType.folderName}/", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun CleanModRow(
    iconUrl: String?,
    title: String,
    subtitle: String,
    dimmed: Boolean = false,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            if (!iconUrl.isNullOrBlank()) {
                AsyncImage(model = iconUrl, contentDescription = "$title icon", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(Icons.Rounded.Extension, contentDescription = null, tint = MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (dimmed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModFilterSheet(
    activeInstance: InstanceEntity?,
    contentType: ModrinthContentType,
    loaderFilter: LoaderType?,
    sortOption: ModSortOption,
    matchActiveVersionOnly: Boolean,
    onLoaderFilterChange: (LoaderType?) -> Unit,
    onSortChange: (ModSortOption) -> Unit,
    onToggleMatchVersion: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Filter & Sort", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)

            if (contentType == ModrinthContentType.MOD || contentType == ModrinthContentType.MODPACK) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Loader", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(null to "All", LoaderType.FABRIC to "Fabric", LoaderType.FORGE to "Forge", LoaderType.NEOFORGE to "NeoForge", LoaderType.QUILT to "Quilt")
                            .forEach { (loader, label) ->
                                FilterChip(
                                    selected = loaderFilter == loader,
                                    onClick = { onLoaderFilterChange(loader) },
                                    label = { Text(label, fontWeight = FontWeight.SemiBold) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.secondary,
                                    ),
                                )
                            }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Sort By", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModSortOption.entries.forEach { option ->
                        FilterChip(selected = sortOption == option, onClick = { onSortChange(option) }, label = { Text(option.label, fontWeight = FontWeight.SemiBold) })
                    }
                }
            }

            if (activeInstance != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Only MC ${activeInstance.mcVersion}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    Switch(checked = matchActiveVersionOnly, onCheckedChange = onToggleMatchVersion, colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary))
                }
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
            ) { Text("Done", fontWeight = FontWeight.Bold) }
        }
    }
}

private fun formatDownloads(count: Long): String = when {
    count >= 1_000_000L -> "%.1fM".format(count / 1_000_000.0)
    count >= 1_000L -> "%.1fK".format(count / 1_000.0)
    else -> count.toString()
}
