package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CopyAll
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.ConsoleLogEntity
import com.example.data.local.FpsPreset
import com.example.data.local.InstalledModEntity
import com.example.data.local.InstanceEntity
import com.example.data.local.LauncherPrefs
import com.example.data.local.LogLevel
import com.example.data.local.RendererBackend
import com.example.ui.theme.AmethystContainer
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.ConsoleBackground
import com.example.ui.theme.CrystalLavender
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCyan
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusRose
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.VoidObsidian
import com.example.viewmodel.LauncherOverlay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ConsoleSettingsScreen(
    overlay: LauncherOverlay,
    logs: List<ConsoleLogEntity>,
    prefs: LauncherPrefs,
    activeInstance: InstanceEntity?,
    instances: List<InstanceEntity>,
    allMods: List<InstalledModEntity>,
    deviceMaxRamMb: Int,
    launchCommandBuilder: (InstanceEntity, String, String) -> String,
    onBack: () -> Unit,
    onClearLogs: () -> Unit,
    onApplyPreset: (FpsPreset) -> Unit,
    onSaveTuning: (ramMb: Int, jvmArgs: String, preset: FpsPreset) -> Unit,
    onSaveSmoothness: (renderer: String, resScale: Int, fpsCap: Int, hwAccel: Boolean, lowLatency: Boolean, preload: Boolean, autoClean: Boolean) -> Unit,
    onUpdateBackground: (live: Boolean, dimPct: Int) -> Unit,
    onClearCache: () -> Unit,
    onSelectInstance: (String) -> Unit,
    onDuplicateInstance: (InstanceEntity) -> Unit,
    onDeleteInstance: (InstanceEntity) -> Unit,
    onExportBackup: (android.net.Uri, InstanceEntity) -> Unit,
    onCopiedMessage: (String) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var pendingBackupInstance by remember { mutableStateOf<InstanceEntity?>(null) }
    var topMenuOpen by remember { mutableStateOf(false) }

    val zipSaver = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        val inst = pendingBackupInstance
        pendingBackupInstance = null
        if (uri != null && inst != null) onExportBackup(uri, inst)
    }

    Box(
        modifier = Modifier.fillMaxSize().background(VoidObsidian),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 680.dp)) {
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
                    Text(overlay.title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                }

                if (overlay == LauncherOverlay.CONSOLE) {
                    Box {
                        IconButton(onClick = { topMenuOpen = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Console options")
                        }
                        DropdownMenu(expanded = topMenuOpen, onDismissRequest = { topMenuOpen = false }, containerColor = SurfaceElevated) {
                            if (activeInstance != null) {
                                DropdownMenuItem(
                                    text = { Text("Copy Launch Command") },
                                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                                    onClick = {
                                        topMenuOpen = false
                                        val cmd = launchCommandBuilder(activeInstance, prefs.playerName, prefs.selectedServerAddress)
                                        clipboard.setText(AnnotatedString(cmd))
                                        onCopiedMessage("Copied JVM launch command")
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Copy All Logs") },
                                leadingIcon = { Icon(Icons.Rounded.CopyAll, contentDescription = null) },
                                onClick = {
                                    topMenuOpen = false
                                    val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
                                    val text = logs.joinToString("\n") {
                                        "[${fmt.format(Date(it.timestamp))}] [${it.level}/${it.tag}] ${it.message}"
                                    }
                                    clipboard.setText(AnnotatedString(text))
                                    onCopiedMessage("Copied ${logs.size} log lines")
                                },
                            )
                            HorizontalDivider(color = BorderHairline.copy(alpha = 0.6f))
                            DropdownMenuItem(
                                text = { Text("Clear Logs", color = StatusRose) },
                                leadingIcon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = StatusRose) },
                                onClick = { topMenuOpen = false; onClearLogs() },
                            )
                        }
                    }
                }
            }

            when (overlay) {
                LauncherOverlay.CONSOLE -> CleanConsoleViewer(logs = logs)
                LauncherOverlay.JVM -> SmoothnessAndJvmPanel(
                    prefs = prefs,
                    activeInstance = activeInstance,
                    deviceMaxRamMb = deviceMaxRamMb,
                    onApplyPreset = onApplyPreset,
                    onSaveTuning = onSaveTuning,
                    onSaveSmoothness = onSaveSmoothness,
                    onUpdateBackground = onUpdateBackground,
                    onClearCache = onClearCache,
                    onCopiedMessage = onCopiedMessage,
                )
                LauncherOverlay.BACKUPS -> CleanInstancesBackupPanel(
                    instances = instances,
                    activeInstanceId = activeInstance?.id,
                    allMods = allMods,
                    onSelectInstance = onSelectInstance,
                    onDuplicateInstance = onDuplicateInstance,
                    onDeleteInstance = onDeleteInstance,
                    onTriggerBackup = { inst ->
                        pendingBackupInstance = inst
                        val cleanName = inst.name.lowercase().replace(Regex("[^a-z0-9]+"), "_")
                        zipSaver.launch("royal_backup_${cleanName}.zip")
                    },
                )
                else -> {}
            }
        }
    }
}

@Composable
private fun CleanConsoleViewer(logs: List<ConsoleLogEntity>) {
    val listState = rememberLazyListState()
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) listState.animateScrollToItem(logs.lastIndex)
    }

    Surface(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        shape = RoundedCornerShape(20.dp),
        color = ConsoleBackground,
        border = BorderStroke(1.dp, BorderHairline.copy(alpha = 0.55f)),
    ) {
        LazyColumn(state = listState, contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(logs, key = { it.id }) { entry ->
                val lvlColor = when (entry.level) {
                    LogLevel.PREFLIGHT.name -> CrystalLavender
                    LogLevel.WARN.name -> StatusAmber
                    LogLevel.ERROR.name -> StatusRose
                    else -> StatusCyan
                }
                Text(
                    text = "[${timeFormatter.format(Date(entry.timestamp))}] [${entry.tag}] ${entry.message}",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    color = if (entry.level == LogLevel.INFO.name) Color(0xFFDAD6EE) else lvlColor,
                )
            }
        }
    }
}

@Composable
private fun SmoothnessAndJvmPanel(
    prefs: LauncherPrefs,
    activeInstance: InstanceEntity?,
    deviceMaxRamMb: Int,
    onApplyPreset: (FpsPreset) -> Unit,
    onSaveTuning: (ramMb: Int, jvmArgs: String, preset: FpsPreset) -> Unit,
    onSaveSmoothness: (renderer: String, resScale: Int, fpsCap: Int, hwAccel: Boolean, lowLatency: Boolean, preload: Boolean, autoClean: Boolean) -> Unit,
    onUpdateBackground: (live: Boolean, dimPct: Int) -> Unit,
    onClearCache: () -> Unit,
    onCopiedMessage: (String) -> Unit,
) {
    var renderer by remember(prefs.renderer) { mutableStateOf(prefs.renderer) }
    var resScale by remember(prefs.resolutionScalePct) { mutableFloatStateOf(prefs.resolutionScalePct.toFloat()) }
    var fpsCap by remember(prefs.fpsCap) { mutableIntStateOf(prefs.fpsCap) }
    var hwAccel by remember(prefs.hardwareAccel) { mutableStateOf(prefs.hardwareAccel) }
    var lowLatency by remember(prefs.lowLatencyInput) { mutableStateOf(prefs.lowLatencyInput) }
    var preloadAssets by remember(prefs.preloadAssets) { mutableStateOf(prefs.preloadAssets) }
    var autoClean by remember(prefs.autoCleanCache) { mutableStateOf(prefs.autoCleanCache) }

    var ramSlider by remember(activeInstance?.id, activeInstance?.ramMb) {
        mutableFloatStateOf((activeInstance?.ramMb ?: 2048).toFloat().coerceIn(1024f, deviceMaxRamMb.toFloat()))
    }
    var jvmArgsInput by remember(activeInstance?.id, activeInstance?.jvmArgs) {
        mutableStateOf(activeInstance?.jvmArgs ?: FpsPreset.BALANCED.defaultArgs)
    }
    var selectedPreset by remember(activeInstance?.id, activeInstance?.fpsPreset) {
        mutableStateOf(FpsPreset.entries.firstOrNull { it.name == activeInstance?.fpsPreset } ?: FpsPreset.BALANCED)
    }
    var liveBg by remember(prefs.liveBackground) { mutableStateOf(prefs.liveBackground) }
    var bgDim by remember(prefs.backgroundDim) { mutableFloatStateOf(prefs.backgroundDim.toFloat()) }
    var presetMenuOpen by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Live Shader Backdrop & Theme Quick Controls
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Display & Theme", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                ToggleRow("Live Shader Background", "Gentle nature animation (turn off for low-end phones)", liveBg) {
                    liveBg = it
                    onUpdateBackground(it, bgDim.toInt())
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Background Dimmer", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${bgDim.toInt()}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = bgDim,
                    onValueChange = {
                        bgDim = it
                        onUpdateBackground(liveBg, it.toInt())
                    },
                    valueRange = 20f..85f,
                )
            }
        }

        // Graphics Renderer
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Graphics Renderer", style = MaterialTheme.typography.labelMedium, color = CrystalLavender)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RendererBackend.entries.forEach { r ->
                        FilterChip(
                            selected = renderer == r.name,
                            onClick = { renderer = r.name },
                            label = { Text(r.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AmethystContainer,
                                selectedLabelColor = CrystalLavender,
                            ),
                        )
                    }
                }
                Text(
                    text = RendererBackend.entries.firstOrNull { it.name == renderer }?.hint.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Resolution Scale
        item {
            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Resolution Scale", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${resScale.toInt()}%", style = MaterialTheme.typography.labelSmall, color = CrystalLavender)
                }
                Slider(
                    value = resScale,
                    onValueChange = { resScale = (it / 5f).toInt() * 5f },
                    valueRange = 50f..100f,
                    colors = SliderDefaults.colors(thumbColor = RoyalViolet, activeTrackColor = RoyalViolet),
                )
            }
        }

        // Target FPS Cap
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Target FPS Cap", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(30 to "30", 60 to "60", 90 to "90", 120 to "120", 0 to "Unlimited").forEach { (value, label) ->
                        FilterChip(
                            selected = fpsCap == value,
                            onClick = { fpsCap = value },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AmethystContainer,
                                selectedLabelColor = CrystalLavender,
                            ),
                        )
                    }
                }
            }
        }

        // Smoothness Toggles
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Smoothness Boosts", style = MaterialTheme.typography.labelMedium, color = CrystalLavender)
                ToggleRow("Force Hardware Acceleration", "Use GPU compositing for steadier frames", hwAccel) { hwAccel = it }
                ToggleRow("Low-Latency Touch Input", "Reduce camera drag response delay", lowLatency) { lowLatency = it }
                ToggleRow("Preload Assets in Background", "Faster instance startup & chunk loading", preloadAssets) { preloadAssets = it }
                ToggleRow("Auto-Clean Temp Cache", "Keep storage lean on every launch", autoClean) { autoClean = it }
            }
        }

        if (activeInstance != null) {
            item { HorizontalDivider(color = BorderHairline.copy(alpha = 0.45f)) }

            item {
                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("JVM Heap Memory", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${ramSlider.toInt()} MB / $deviceMaxRamMb MB", style = MaterialTheme.typography.labelSmall, color = CrystalLavender)
                    }
                    Slider(
                        value = ramSlider,
                        onValueChange = { ramSlider = (it / 256f).toInt() * 256f },
                        valueRange = 1024f..deviceMaxRamMb.toFloat(),
                        colors = SliderDefaults.colors(thumbColor = RoyalViolet, activeTrackColor = RoyalViolet),
                        modifier = Modifier.testTag("ram_slider"),
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("GC / FPS Preset", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(selectedPreset.label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Box {
                        Surface(
                            onClick = { presetMenuOpen = true },
                            shape = RoundedCornerShape(10.dp),
                            color = AmethystContainer,
                        ) {
                            Text("Change", style = MaterialTheme.typography.labelMedium, color = CrystalLavender, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                        }
                        DropdownMenu(expanded = presetMenuOpen, onDismissRequest = { presetMenuOpen = false }, containerColor = SurfaceElevated) {
                            FpsPreset.entries.forEach { preset ->
                                DropdownMenuItem(
                                    text = { Text(preset.label) },
                                    onClick = {
                                        presetMenuOpen = false
                                        selectedPreset = preset
                                        ramSlider = preset.recommendedRamMb.coerceAtMost(deviceMaxRamMb).toFloat()
                                        jvmArgsInput = preset.defaultArgs
                                        onApplyPreset(preset)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Custom JVM Arguments", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        IconButton(onClick = { jvmArgsInput = selectedPreset.defaultArgs }) {
                            Icon(Icons.Rounded.Restore, contentDescription = "Reset flags", tint = CrystalLavender)
                        }
                    }
                    OutlinedTextField(
                        value = jvmArgsInput,
                        onValueChange = { jvmArgsInput = it },
                        textStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface),
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("jvm_args_input"),
                    )
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onClearCache,
                    modifier = Modifier.weight(1f).height(50.dp),
                    border = BorderStroke(1.dp, BorderHairline),
                ) {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Clear Cache")
                }
                Button(
                    onClick = {
                        onSaveSmoothness(renderer, resScale.toInt(), fpsCap, hwAccel, lowLatency, preloadAssets, autoClean)
                        onSaveTuning(ramSlider.toInt(), jvmArgsInput.trim(), selectedPreset)
                        onCopiedMessage("Performance settings saved")
                    },
                    modifier = Modifier.weight(1f).height(50.dp).testTag("save_jvm_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalViolet, contentColor = VoidObsidian),
                ) { Text("Save", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, colors = SwitchDefaults.colors(checkedTrackColor = RoyalViolet))
    }
}

@Composable
private fun CleanInstancesBackupPanel(
    instances: List<InstanceEntity>,
    activeInstanceId: String?,
    allMods: List<InstalledModEntity>,
    onSelectInstance: (String) -> Unit,
    onDuplicateInstance: (InstanceEntity) -> Unit,
    onDeleteInstance: (InstanceEntity) -> Unit,
    onTriggerBackup: (InstanceEntity) -> Unit,
) {
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)) {
        items(instances, key = { it.id }) { inst ->
            val modCount = allMods.count { it.instanceId == inst.id }
            val isActive = inst.id == activeInstanceId
            var menuOpen by remember { mutableStateOf(false) }

            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(inst.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        if (isActive) Icon(Icons.Rounded.CheckCircle, contentDescription = "Active", tint = StatusEmerald, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        text = "${inst.loaderType.lowercase().replaceFirstChar { it.uppercase() }} ${inst.mcVersion} • $modCount items • ${inst.ramMb} MB",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Instance actions")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = SurfaceElevated) {
                        if (!isActive) {
                            DropdownMenuItem(
                                text = { Text("Set Active") },
                                leadingIcon = { Icon(Icons.Rounded.CheckCircle, contentDescription = null) },
                                onClick = { menuOpen = false; onSelectInstance(inst.id) },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Export ZIP Backup") },
                            leadingIcon = { Icon(Icons.Rounded.Archive, contentDescription = null) },
                            onClick = { menuOpen = false; onTriggerBackup(inst) },
                        )
                        DropdownMenuItem(
                            text = { Text("Duplicate") },
                            leadingIcon = { Icon(Icons.Rounded.CopyAll, contentDescription = null) },
                            onClick = { menuOpen = false; onDuplicateInstance(inst) },
                        )
                        HorizontalDivider(color = BorderHairline.copy(alpha = 0.6f))
                        DropdownMenuItem(
                            text = { Text("Delete", color = StatusRose) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = StatusRose) },
                            onClick = { menuOpen = false; onDeleteInstance(inst) },
                        )
                    }
                }
            }
            HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp), color = BorderHairline.copy(alpha = 0.35f))
        }
    }
}
