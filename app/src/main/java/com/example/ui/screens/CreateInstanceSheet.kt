package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.FpsPreset
import com.example.data.local.LoaderType
import com.example.data.local.RendererBackend
import com.example.data.network.MojangVersionSummary
import com.example.ui.theme.InterFamily
import com.example.ui.theme.JetBrainsMonoFamily

data class CreateInstanceRequest(
    val name: String,
    val mcVersion: String,
    val loader: LoaderType,
    val loaderVersionOverride: String,
    val ramMb: Int,
    val preset: FpsPreset,
    val customJvmArgs: String,
    val iconKey: String,
    val categoryTag: String,
    val javaRuntime: String,
    val rendererBackend: RendererBackend,
    val resolutionScalePct: Int?,
    val autoInstallBoostPack: Boolean,
    val launchAfterCreate: Boolean,
    val notes: String,
)

fun resolveInstanceIcon(key: String?): ImageVector = Icons.Rounded.ViewInAr

fun loaderAccentColor(loader: LoaderType): Color = when (loader) {
    LoaderType.FABRIC -> Color(0xFFDEC196)
    LoaderType.FORGE -> Color(0xFF7CA4D9)
    LoaderType.NEOFORGE -> Color(0xFFEA8A47)
    LoaderType.QUILT -> Color(0xFFB39DFF)
    LoaderType.VANILLA -> Color(0xFF52C785)
}

fun recommendJavaVersion(mcVersion: String): String {
    val clean = mcVersion.trim()
    val parts = clean.split(".")
    val major = parts.getOrNull(0)?.toIntOrNull() ?: 1
    val minor = parts.getOrNull(1)?.toIntOrNull() ?: 21
    val patch = parts.getOrNull(2)?.takeWhile { it.isDigit() }?.toIntOrNull() ?: 0
    return when {
        major > 1 -> "Java 21"
        minor > 20 || (minor == 20 && patch >= 5) -> "Java 21"
        minor >= 17 -> "Java 17"
        clean.startsWith("25w") || clean.startsWith("24w") -> "Java 21"
        else -> "Java 8"
    }
}

private val CLASSIC_FALLBACK_VERSIONS = listOf(
    MojangVersionSummary("1.21.4", "release"),
    MojangVersionSummary("1.21.1", "release"),
    MojangVersionSummary("1.20.6", "release"),
    MojangVersionSummary("1.20.4", "release"),
    MojangVersionSummary("1.20.1", "release"),
    MojangVersionSummary("1.19.4", "release"),
    MojangVersionSummary("1.19.2", "release"),
    MojangVersionSummary("1.18.2", "release"),
    MojangVersionSummary("1.17.1", "release"),
    MojangVersionSummary("1.16.5", "release"),
    MojangVersionSummary("1.12.2", "release"),
    MojangVersionSummary("1.8.9", "release"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateInstanceBottomSheet(
    versions: List<MojangVersionSummary>,
    isLoadingVersions: Boolean,
    showSnapshots: Boolean,
    deviceMaxRamMb: Int,
    currentRendererName: String,
    currentResScalePct: Int,
    onToggleSnapshots: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onCreate: (CreateInstanceRequest) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val safeMaxRam = deviceMaxRamMb.coerceAtLeast(2048)
    val latestRelease = remember(versions) {
        versions.firstOrNull { it.type == "release" }?.id ?: "1.21.4"
    }

    var name by remember { mutableStateOf("") }
    var selectedLoader by remember { mutableStateOf(LoaderType.FABRIC) }
    var selectedVersion by remember(latestRelease) { mutableStateOf(latestRelease) }
    var ramMb by remember { mutableFloatStateOf(2048f.coerceAtMost(safeMaxRam.toFloat())) }
    var selectedPreset by remember { mutableStateOf(FpsPreset.BALANCED) }
    var javaRuntime by remember { mutableStateOf("Auto") }
    var selectedRenderer by remember(currentRendererName) {
        mutableStateOf(
            runCatching { RendererBackend.valueOf(currentRendererName) }
                .getOrDefault(RendererBackend.ANGLE_VULKAN)
        )
    }
    var loaderVersionOverride by remember { mutableStateOf("") }
    var customJvmArgs by remember { mutableStateOf(FpsPreset.BALANCED.defaultArgs) }
    var autoInstallBoostPack by remember { mutableStateOf(false) }
    var launchAfterCreate by remember { mutableStateOf(false) }

    var showAdvanced by remember { mutableStateOf(false) }
    var showVersionPicker by remember { mutableStateOf(false) }

    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val outline = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    val fieldBg = MaterialTheme.colorScheme.background.copy(alpha = 0.6f)
    val recommendedJava = remember(selectedVersion) { recommendJavaVersion(selectedVersion) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(onSurfaceVariant.copy(alpha = 0.35f)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .imePadding()
                .navigationBarsPadding(),
        ) {
            // Simple clean header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "New Instance",
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = onSurface,
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider(color = outline.copy(alpha = 0.4f))

            // Form body — scrollable with weight(1f) so footer never disappears
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // 1. Name
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FieldLabel("Name")
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(40) },
                        placeholder = { Text("${selectedLoader.label} $selectedVersion") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = primary,
                            unfocusedBorderColor = outline,
                            focusedContainerColor = fieldBg,
                            unfocusedContainerColor = fieldBg,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_instance_name_input"),
                    )
                }

                // 2. Loader selector (simple clean row)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FieldLabel("Mod Loader")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LoaderType.entries.forEach { loader ->
                            val selected = selectedLoader == loader
                            SimpleChoiceChip(
                                text = loader.label,
                                selected = selected,
                                onClick = {
                                    selectedLoader = loader
                                    if (loader == LoaderType.VANILLA) {
                                        autoInstallBoostPack = false
                                    }
                                },
                                testTag = "loader_chip_${loader.name.lowercase()}",
                            )
                        }
                    }
                }

                // 3. Minecraft Version + Snapshots toggle
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        FieldLabel("Version")
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Snapshots",
                                fontFamily = InterFamily,
                                fontSize = 12.sp,
                                color = onSurfaceVariant,
                            )
                            Switch(
                                checked = showSnapshots,
                                onCheckedChange = onToggleSnapshots,
                            )
                        }
                    }
                    Surface(
                        onClick = { showVersionPicker = true },
                        shape = RoundedCornerShape(10.dp),
                        color = fieldBg,
                        border = BorderStroke(1.dp, outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("open_version_picker_button"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 14.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = selectedVersion,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    color = onSurface,
                                )
                                Text(
                                    text = recommendedJava,
                                    fontFamily = InterFamily,
                                    fontSize = 12.sp,
                                    color = onSurfaceVariant,
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isLoadingVersions) {
                                    CircularProgressIndicator(
                                        modifier = Modifier
                                            .padding(end = 8.dp)
                                            .size(16.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    IconButton(onClick = { onToggleSnapshots(showSnapshots) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "Refresh versions",
                                            tint = onSurfaceVariant,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Select version",
                                    tint = onSurfaceVariant,
                                    modifier = Modifier.padding(end = 10.dp),
                                )
                            }
                        }
                    }
                }

                // 4. Memory (clean slider)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        FieldLabel("Memory")
                        Text(
                            text = "${ramMb.toInt()} MB",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = onSurface,
                        )
                    }
                    Slider(
                        value = ramMb,
                        onValueChange = { ramMb = ((it / 256f).toInt() * 256f).coerceIn(1024f, safeMaxRam.toFloat()) },
                        valueRange = 1024f..safeMaxRam.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = primary,
                            activeTrackColor = primary,
                            inactiveTrackColor = outline.copy(alpha = 0.5f),
                        ),
                    )
                }

                // 5. Performance Preset
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FieldLabel("Performance")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FpsPreset.entries.forEach { preset ->
                            val shortLabel = when (preset) {
                                FpsPreset.BALANCED -> "Balanced"
                                FpsPreset.ULTRA_FPS -> "Ultra FPS"
                                FpsPreset.BATTERY_SAVER -> "Battery Saver"
                                FpsPreset.HEAVY_MODPACK -> "Modpack"
                            }
                            SimpleChoiceChip(
                                text = shortLabel,
                                selected = selectedPreset == preset,
                                onClick = {
                                    selectedPreset = preset
                                    customJvmArgs = preset.defaultArgs
                                    ramMb = preset.recommendedRamMb.coerceIn(1024, safeMaxRam).toFloat()
                                },
                                testTag = "preset_chip_${preset.name.lowercase()}",
                            )
                        }
                    }
                }

                // 6. Simple collapsible Advanced section
                HorizontalDivider(color = outline.copy(alpha = 0.35f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable { showAdvanced = !showAdvanced }
                        .testTag("toggle_advanced_settings"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Advanced settings",
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = onSurface,
                    )
                    Icon(
                        imageVector = if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (showAdvanced) "Hide advanced" else "Show advanced",
                        tint = onSurfaceVariant,
                    )
                }

                AnimatedVisibility(visible = showAdvanced) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        // Java Runtime
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            FieldLabel("Java Runtime (recommended: $recommendedJava)")
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf("Auto", "Java 21", "Java 17", "Java 8").forEach { jv ->
                                    SimpleChoiceChip(
                                        text = jv,
                                        selected = javaRuntime == jv,
                                        onClick = { javaRuntime = jv },
                                    )
                                }
                            }
                        }

                        // Renderer Backend
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            FieldLabel("Renderer")
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                RendererBackend.entries.forEach { rb ->
                                    SimpleChoiceChip(
                                        text = rb.label,
                                        selected = selectedRenderer == rb,
                                        onClick = { selectedRenderer = rb },
                                    )
                                }
                            }
                        }

                        // Loader Build Override
                        if (selectedLoader != LoaderType.VANILLA) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                FieldLabel("${selectedLoader.label} Version (optional)")
                                OutlinedTextField(
                                    value = loaderVersionOverride,
                                    onValueChange = { loaderVersionOverride = it.take(32) },
                                    placeholder = { Text("Latest stable") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        // JVM Args
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                FieldLabel("JVM Arguments")
                                TextButton(onClick = { customJvmArgs = selectedPreset.defaultArgs }) {
                                    Text("Reset", fontSize = 12.sp)
                                }
                            }
                            OutlinedTextField(
                                value = customJvmArgs,
                                onValueChange = { customJvmArgs = it },
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.5.sp,
                                ),
                                minLines = 2,
                                maxLines = 4,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        // Auto FPS Boost Pack switch
                        if (selectedLoader != LoaderType.VANILLA) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { autoInstallBoostPack = !autoInstallBoostPack }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Install FPS mods automatically",
                                        fontFamily = InterFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 13.5.sp,
                                        color = onSurface,
                                    )
                                    Text(
                                        text = "Sodium, Lithium, FerriteCore & EntityCulling",
                                        fontFamily = InterFamily,
                                        fontSize = 11.5.sp,
                                        color = onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = autoInstallBoostPack,
                                    onCheckedChange = { autoInstallBoostPack = it },
                                )
                            }
                        }

                        // Launch immediately switch
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { launchAfterCreate = !launchAfterCreate }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Launch after creating",
                                fontFamily = InterFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.5.sp,
                                color = onSurface,
                            )
                            Switch(
                                checked = launchAfterCreate,
                                onCheckedChange = { launchAfterCreate = it },
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = outline.copy(alpha = 0.4f))

            // Clean bottom buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, outline),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Text(
                        text = "Cancel",
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = onSurface,
                    )
                }
                Button(
                    onClick = {
                        val finalName = name.trim().ifBlank { "${selectedLoader.label} $selectedVersion" }
                        onCreate(
                            CreateInstanceRequest(
                                name = finalName,
                                mcVersion = selectedVersion,
                                loader = selectedLoader,
                                loaderVersionOverride = loaderVersionOverride.trim(),
                                ramMb = ramMb.toInt(),
                                preset = selectedPreset,
                                customJvmArgs = customJvmArgs.trim().ifBlank { selectedPreset.defaultArgs },
                                iconKey = "cube",
                                categoryTag = "",
                                javaRuntime = javaRuntime,
                                rendererBackend = selectedRenderer,
                                resolutionScalePct = null,
                                autoInstallBoostPack = autoInstallBoostPack && selectedLoader != LoaderType.VANILLA,
                                launchAfterCreate = launchAfterCreate,
                                notes = "",
                            )
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("confirm_create_instance_button"),
                ) {
                    Text(
                        text = if (launchAfterCreate) "Create & Play" else "Create",
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    )
                }
            }
        }
    }

    if (showVersionPicker) {
        SimpleVersionPickerDialog(
            versions = versions,
            selectedVersion = selectedVersion,
            showSnapshots = showSnapshots,
            onToggleSnapshots = onToggleSnapshots,
            onSelect = { ver ->
                selectedVersion = ver
                showVersionPicker = false
            },
            onDismiss = { showVersionPicker = false },
        )
    }
}

@Composable
internal fun FieldLabel(text: String) {
    Text(
        text = text,
        fontFamily = InterFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun SimpleChoiceChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String? = null,
) {
    val primary = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = if (selected) primary else MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, if (selected) primary else outline),
        modifier = Modifier
            .height(48.dp)
            .padding(vertical = 4.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                fontFamily = InterFamily,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 13.sp,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun SimpleVersionPickerDialog(
    versions: List<MojangVersionSummary>,
    selectedVersion: String,
    showSnapshots: Boolean,
    onToggleSnapshots: (Boolean) -> Unit,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var filterTab by remember { mutableStateOf("releases") }

    val sourceList = remember(versions) {
        if (versions.isNotEmpty()) versions else CLASSIC_FALLBACK_VERSIONS
    }
    val filtered = remember(sourceList, query, filterTab) {
        val base = when (filterTab) {
            "snapshots" -> sourceList.filter { it.type != "release" }
            "classics" -> CLASSIC_FALLBACK_VERSIONS
            else -> sourceList.filter { it.type == "release" }
        }
        if (query.isBlank()) base
        else (sourceList + CLASSIC_FALLBACK_VERSIONS)
            .distinctBy { it.id }
            .filter { it.id.contains(query.trim(), ignoreCase = true) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.72f)
                .padding(horizontal = 20.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Select Version",
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search version (e.g. 1.20.1)") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SimpleChoiceChip(
                        text = "Releases",
                        selected = filterTab == "releases",
                        onClick = { filterTab = "releases" },
                    )
                    SimpleChoiceChip(
                        text = "Snapshots",
                        selected = filterTab == "snapshots",
                        onClick = {
                            filterTab = "snapshots"
                            if (!showSnapshots) onToggleSnapshots(true)
                        },
                    )
                    SimpleChoiceChip(
                        text = "Classics",
                        selected = filterTab == "classics",
                        onClick = { filterTab = "classics" },
                    )
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(filtered, key = { "${it.id}_${it.type}" }) { ver ->
                        val isSelected = ver.id == selectedVersion
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    else Color.Transparent
                                )
                                .clickable { onSelect(ver.id) }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = ver.id,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = ver.type,
                                    fontFamily = InterFamily,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                    if (filtered.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "No versions found",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
