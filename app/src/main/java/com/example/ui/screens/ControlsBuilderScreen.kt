package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import kotlin.math.abs
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.ControlButtonSpec
import com.example.data.local.ControlLayoutEntity
import com.example.data.local.ControlLayoutSerializer
import com.example.data.local.ControlWidgetType
import com.example.ui.components.ControlWidgetVisual
import com.example.ui.components.LandscapeImmersiveEffect
import com.example.ui.theme.JetBrainsMonoFamily
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Full-screen landscape immersive PojavLauncher-style Control Layout Editor.
 * Supports Drag-to-move, Snap Grid, Multi-Key Combos, Dynamic Joystick, Sub-Button Drawers,
 * Hotbar 1-9, Mouse Toggle, Toggle/Swipeable/Pass-Thru flags, Color/Stroke customization,
 * Live Test Mode, and real PojavLauncher `controlmap` JSON Import/Export.
 */
@Composable
fun ControlsBuilderScreen(
    layouts: List<ControlLayoutEntity>,
    activeLayout: ControlLayoutEntity?,
    lowLatencyInput: Boolean = true,
    onBack: () -> Unit,
    onSelectLayout: (ControlLayoutEntity) -> Unit,
    onSaveLayout: (id: String?, name: String, buttons: List<ControlButtonSpec>) -> Unit,
    onDeleteLayout: (ControlLayoutEntity) -> Unit,
    onImportPojavJson: (android.net.Uri) -> Unit,
    onExportPojavJson: (android.net.Uri, List<ControlButtonSpec>) -> Unit,
) {
    // Automatically rotate screen to sensor-landscape immersive fullscreen just like entering the game!
    LandscapeImmersiveEffect()

    val initialButtons = remember(activeLayout?.id, activeLayout?.buttonsJson) {
        activeLayout?.let { ControlLayoutSerializer.decode(it.buttonsJson) } ?: ControlLayoutSerializer.defaultButtons()
    }
    var buttons by remember(activeLayout?.id) { mutableStateOf(initialButtons) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var showGrid by remember { mutableStateOf(true) }
    var testMode by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showSaveAsDialog by remember { mutableStateOf(false) }
    var showPresetsDialog by remember { mutableStateOf(false) }
    var showInspector by remember { mutableStateOf(false) }

    // Live Test Mode runtime states
    var toggledKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var expandedDrawers by remember { mutableStateOf<Set<String>>(emptySet()) }
    var activeHotbarSlot by remember { mutableIntStateOf(1) }
    var lastTestEvent by remember { mutableStateOf("Tap/drag controls to test") }

    val jsonImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportPojavJson(uri)
    }
    val jsonExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) onExportPojavJson(uri, buttons)
    }

    val selectedBtn = buttons.firstOrNull { it.id == selectedId }
    val primary = MaterialTheme.colorScheme.primary
    val haptics = LocalHapticFeedback.current

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // Real landscape Minecraft shader world backdrop so placement feels 1:1 like in-game!
        AsyncImage(
            model = R.drawable.img_game_world_bg_1798146001364,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (testMode) 0.16f else 0.34f)))

        // Interactive Canvas Arena
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val arenaW = with(density) { maxWidth.toPx() }
            val arenaH = with(density) { maxHeight.toPx() }

            if (showGrid && !testMode) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val step = 12
                    val dx = size.width / step
                    val dy = size.height / 8
                    for (i in 1 until step) {
                        val isCenter = i == step / 2
                        drawLine(
                            color = if (isCenter) primary.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.14f),
                            start = Offset(dx * i, 0f),
                            end = Offset(dx * i, size.height),
                            strokeWidth = if (isCenter) 2f else 1f,
                        )
                    }
                    for (j in 1 until 8) {
                        val isCenter = j == 4
                        drawLine(
                            color = if (isCenter) primary.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.14f),
                            start = Offset(0f, dy * j),
                            end = Offset(size.width, dy * j),
                            strokeWidth = if (isCenter) 2f else 1f,
                        )
                    }
                }
            }

            // Render all Pojav-style widgets
            buttons.forEach { spec ->
                val isSelected = spec.id == selectedId && !testMode
                val halfW = with(density) { (spec.widthDp / 2f).dp.toPx() }
                val halfH = with(density) { (spec.heightDp / 2f).dp.toPx() }
                val px = (spec.xFrac * arenaW - halfW).roundToInt()
                val py = (spec.yFrac * arenaH - halfH).roundToInt()

                ControlWidgetVisual(
                    spec = spec,
                    isSelected = isSelected,
                    isPlayMode = testMode,
                    isToggledOn = toggledKeys.contains(spec.keyCode),
                    drawerExpanded = expandedDrawers.contains(spec.id),
                    selectedHotbarSlot = activeHotbarSlot,
                    lowLatency = lowLatencyInput,
                    onSelectHotbar = { slot ->
                        activeHotbarSlot = slot
                        lastTestEvent = "Hotbar Slot $slot"
                    },
                    onToggleDrawer = {
                        expandedDrawers = if (expandedDrawers.contains(spec.id)) {
                            expandedDrawers - spec.id
                        } else {
                            expandedDrawers + spec.id
                        }
                    },
                    onKeyPress = { key, down ->
                        if (down && lowLatencyInput) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        if (spec.isToggle || key == "MOUSE_TOGGLE") {
                            toggledKeys = if (down) toggledKeys + key else toggledKeys - key
                            lastTestEvent = "$key ${if (down) "ON" else "OFF"}"
                        } else {
                            lastTestEvent = "${spec.allKeys.joinToString("+")} ${if (down) "▼" else "▲"}"
                        }
                    },
                    onJoystickVector = { dx, dy ->
                        lastTestEvent = if (dx == 0f && dy == 0f) "Joystick Neutral"
                        else "Move (${"%.1f".format(dx)}, ${"%.1f".format(-dy)})"
                    },
                    modifier = Modifier
                        .offset { IntOffset(px, py) }
                        .then(
                            if (!testMode) {
                                Modifier
                                    .pointerInput(spec.id) {
                                        detectTapGestures {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedId = spec.id
                                            showInspector = true
                                        }
                                    }
                                    .pointerInput(spec.id, showGrid, spec.isLocked) {
                                        detectDragGestures(
                                            onDragStart = {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                selectedId = spec.id
                                            },
                                            onDrag = { change, dragAmount ->
                                                if (spec.isLocked) return@detectDragGestures
                                                change.consume()
                                                buttons = buttons.map { b ->
                                                    if (b.id != spec.id) b else {
                                                        var nx = (b.xFrac + dragAmount.x / arenaW).coerceIn(0.05f, 0.95f)
                                                        var ny = (b.yFrac + dragAmount.y / arenaH).coerceIn(0.08f, 0.94f)
                                                        if (showGrid) {
                                                            nx = (nx * 48f).roundToInt() / 48f
                                                            ny = (ny * 32f).roundToInt() / 32f
                                                        }
                                                        if (abs(nx - 0.5f) < 0.015f) nx = 0.5f
                                                        if (abs(ny - 0.5f) < 0.015f) ny = 0.5f
                                                        b.copy(xFrac = nx, yFrac = ny)
                                                    }
                                                }
                                            },
                                        )
                                    }
                            } else Modifier
                        ),
                )
            }
        }

        // Ultra-compact Floating Top Toolbar
        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp)
                .testTag("controls_toolbar"),
            shape = RoundedCornerShape(99.dp),
            color = Color(0xCC11101C),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back), tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Text(
                    text = if (testMode) lastTestEvent else "${activeLayout?.name ?: "Controls"} (${buttons.size})",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = if (testMode) JetBrainsMonoFamily else MaterialTheme.typography.labelMedium.fontFamily,
                    color = if (testMode) Color(0xFF34D399) else Color.White,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
                IconButton(
                    onClick = {
                        testMode = !testMode
                        if (testMode) showInspector = false
                    },
                    modifier = Modifier.size(40.dp).testTag("toggle_test_controls"),
                ) {
                    Icon(
                        imageVector = if (testMode) Icons.Rounded.Tune else Icons.Rounded.PlayArrow,
                        contentDescription = if (testMode) "Edit mode" else "Test controls",
                        tint = if (testMode) Color(0xFF34D399) else primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (!testMode) {
                    IconButton(onClick = { showAddDialog = true }, modifier = Modifier.size(40.dp).testTag("add_control_button")) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add widget", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = { onSaveLayout(activeLayout?.id, activeLayout?.name ?: "Royal Default", buttons) },
                        modifier = Modifier.size(40.dp).testTag("save_controls_button"),
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = "Save layout", tint = primary, modifier = Modifier.size(20.dp))
                    }
                }
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(40.dp).testTag("controls_more_menu")) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Options", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Switch Preset (${layouts.size})") },
                            leadingIcon = { Icon(Icons.Rounded.Check, contentDescription = null) },
                            onClick = { menuOpen = false; showPresetsDialog = true },
                        )
                        DropdownMenuItem(
                            text = { Text("Save As New Preset") },
                            leadingIcon = { Icon(Icons.Rounded.Save, contentDescription = null) },
                            onClick = { menuOpen = false; showSaveAsDialog = true },
                        )
                        DropdownMenuItem(
                            text = { Text(if (showGrid) "Hide Snap Grid" else "Show Snap Grid") },
                            leadingIcon = { Icon(Icons.Rounded.GridOn, contentDescription = null) },
                            onClick = { menuOpen = false; showGrid = !showGrid },
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Import Pojav JSON") },
                            leadingIcon = { Icon(Icons.Rounded.FileUpload, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                jsonImporter.launch(arrayOf("application/json", "text/*", "*/*"))
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Export Pojav JSON") },
                            leadingIcon = { Icon(Icons.Rounded.FileDownload, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                val safe = (activeLayout?.name ?: "royal_controls").lowercase().replace(Regex("[^a-z0-9]+"), "_")
                                jsonExporter.launch("$safe.json")
                            },
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Reset Pojav Classic") },
                            leadingIcon = { Icon(Icons.Rounded.Restore, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                buttons = ControlLayoutSerializer.pojavClassicButtons()
                                selectedId = null
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Reset Royal Default") },
                            leadingIcon = { Icon(Icons.Rounded.Restore, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                buttons = ControlLayoutSerializer.defaultButtons()
                                selectedId = null
                            },
                        )
                    }
                }
            }
        }

        // Slide-over Side Inspector (Landscape-friendly right panel — zero bottom obstruction!)
        if (showInspector && selectedBtn != null && !testMode) {
            Surface(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(top = 56.dp, bottom = 12.dp, end = 12.dp)
                    .widthIn(max = 280.dp)
                    .fillMaxWidth(0.42f),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xEC141320),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
            ) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("${selectedBtn.widgetType.label}: ${selectedBtn.label}", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                            Text(selectedBtn.allKeys.joinToString(" + "), fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = primary)
                        }
                        Row {
                            IconButton(
                                onClick = {
                                    buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(isLocked = !it.isLocked) else it }
                                },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = if (selectedBtn.isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                    contentDescription = "Lock position",
                                    tint = if (selectedBtn.isLocked) Color(0xFFFBBF24) else Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    val copy = selectedBtn.copy(
                                        id = UUID.randomUUID().toString().take(8),
                                        xFrac = (selectedBtn.xFrac + 0.06f).coerceAtMost(0.92f),
                                        yFrac = (selectedBtn.yFrac + 0.06f).coerceAtMost(0.90f),
                                        isLocked = false,
                                    )
                                    buttons = buttons + copy
                                    selectedId = copy.id
                                },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = {
                                    buttons = buttons.filterNot { it.id == selectedBtn.id }
                                    selectedId = null
                                    showInspector = false
                                },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Color(0xFFFB7185), modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { showInspector = false }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    // Label Edit
                    OutlinedTextField(
                        value = selectedBtn.label,
                        onValueChange = { txt ->
                            buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(label = txt.take(8)) else it }
                        },
                        label = { Text("Label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Width / Height / Opacity / Corner Radius / Border
                    InspectorSlider("Width", "${selectedBtn.widthDp.roundToInt()}dp", selectedBtn.widthDp, 38f..260f) { v ->
                        buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(widthDp = v) else it }
                    }
                    InspectorSlider("Height", "${selectedBtn.heightDp.roundToInt()}dp", selectedBtn.heightDp, 36f..150f) { v ->
                        buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(heightDp = v) else it }
                    }
                    InspectorSlider("Opacity", "${(selectedBtn.opacity * 100).roundToInt()}%", selectedBtn.opacity, 0.2f..1f) { v ->
                        buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(opacity = v) else it }
                    }
                    InspectorSlider("Corners", if (selectedBtn.isCircle) "Circle" else "${selectedBtn.cornerRadiusDp.roundToInt()}dp", selectedBtn.cornerRadiusDp, 0f..50f) { v ->
                        buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(cornerRadiusDp = if (v >= 46f) 99f else v) else it }
                    }
                    InspectorSlider("Border", "${"%.1f".format(selectedBtn.strokeWidthDp)}dp", selectedBtn.strokeWidthDp, 0f..4f) { v ->
                        buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(strokeWidthDp = v) else it }
                    }

                    // Pojav Behavior Flags
                    if (selectedBtn.widgetType == ControlWidgetType.BUTTON) {
                        InspectorToggle("Toggle Mode", selectedBtn.isToggle) { checked ->
                            buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(isToggle = checked) else it }
                        }
                        InspectorToggle("Swipeable", selectedBtn.isSwipeable) { checked ->
                            buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(isSwipeable = checked) else it }
                        }
                        InspectorToggle("Pass-Through", selectedBtn.passThru) { checked ->
                            buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(passThru = checked) else it }
                        }
                        InspectorToggle("Show in Game", selectedBtn.displayInGame) { checked ->
                            buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(displayInGame = checked) else it }
                        }
                        InspectorToggle("Show in Menus", selectedBtn.displayInMenu) { checked ->
                            buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(displayInMenu = checked) else it }
                        }

                        // Multi-Key Combo Picker (up to 4 keys like PojavLauncher)
                        Text("Combo Keys (tap to toggle, max 4)", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ControlLayoutSerializer.availableKeys.forEach { (code, title) ->
                                val active = selectedBtn.allKeys.contains(code)
                                FilterChip(
                                    selected = active,
                                    onClick = {
                                        val nextExtras = if (code == selectedBtn.keyCode) {
                                            selectedBtn.extraKeyCodes
                                        } else if (selectedBtn.extraKeyCodes.contains(code)) {
                                            selectedBtn.extraKeyCodes - code
                                        } else {
                                            (selectedBtn.extraKeyCodes + code).take(3)
                                        }
                                        buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(extraKeyCodes = nextExtras) else it }
                                    },
                                    label = { Text(title.substringBefore(" "), fontSize = 10.sp) },
                                )
                            }
                        }
                    }

                    // Fill Color Swatches
                    Text("Fill Color", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ControlLayoutSerializer.buttonSwatches.forEach { (hex, _) ->
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex))
                                    .clickable {
                                        buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(bgColorHex = hex) else it }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selectedBtn.bgColorHex == hex) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            }
                        }
                    }

                    // Stroke Color Swatches
                    Text("Border Glow", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ControlLayoutSerializer.strokeSwatches.forEach { (hex, _) ->
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex))
                                    .clickable {
                                        buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(strokeColorHex = hex) else it }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selectedBtn.strokeColorHex == hex) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var newLabel by remember { mutableStateOf("F5") }
        var selectedKey by remember { mutableStateOf("KEY_F5") }
        var selectedWidgetType by remember { mutableStateOf(ControlWidgetType.BUTTON) }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Control Widget") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ControlWidgetType.entries.forEach { wType ->
                            FilterChip(
                                selected = selectedWidgetType == wType,
                                onClick = {
                                    selectedWidgetType = wType
                                    newLabel = when (wType) {
                                        ControlWidgetType.JOYSTICK -> "MOVE"
                                        ControlWidgetType.DRAWER -> "EXTRA"
                                        ControlWidgetType.HOTBAR -> "HOTBAR"
                                        ControlWidgetType.MOUSE_PAD -> "MOUSE"
                                        ControlWidgetType.BUTTON -> "F5"
                                    }
                                },
                                label = { Text(wType.label, fontSize = 11.sp) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = newLabel,
                        onValueChange = { newLabel = it.take(8) },
                        label = { Text("Label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (selectedWidgetType == ControlWidgetType.BUTTON) {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ControlLayoutSerializer.availableKeys.forEach { (code, title) ->
                                FilterChip(
                                    selected = selectedKey == code,
                                    onClick = { selectedKey = code },
                                    label = { Text(title, fontSize = 11.sp) },
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val created = ControlButtonSpec(
                        id = UUID.randomUUID().toString().take(8),
                        label = newLabel.ifBlank { "KEY" },
                        keyCode = when (selectedWidgetType) {
                            ControlWidgetType.JOYSTICK -> "JOY_WASD"
                            ControlWidgetType.DRAWER -> "DRAWER_TOGGLE"
                            ControlWidgetType.HOTBAR -> "HOTBAR_1_9"
                            ControlWidgetType.MOUSE_PAD -> "MOUSE_TOGGLE"
                            ControlWidgetType.BUTTON -> selectedKey
                        },
                        widgetType = selectedWidgetType,
                        xFrac = 0.50f,
                        yFrac = 0.48f,
                        widthDp = when (selectedWidgetType) {
                            ControlWidgetType.JOYSTICK -> 128f
                            ControlWidgetType.HOTBAR -> 240f
                            ControlWidgetType.MOUSE_PAD -> 68f
                            else -> 56f
                        },
                        heightDp = when (selectedWidgetType) {
                            ControlWidgetType.JOYSTICK -> 128f
                            ControlWidgetType.HOTBAR -> 38f
                            ControlWidgetType.MOUSE_PAD -> 40f
                            else -> 56f
                        },
                        drawerItems = if (selectedWidgetType == ControlWidgetType.DRAWER) {
                            listOf("KEY_F5", "KEY_F3", "KEY_T", "KEY_TAB")
                        } else emptyList(),
                    )
                    buttons = buttons + created
                    selectedId = created.id
                    showInspector = true
                    showAddDialog = false
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } },
        )
    }

    if (showSaveAsDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveAsDialog = false },
            title = { Text("Save New Preset") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Preset name") }, singleLine = true)
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onSaveLayout(null, name.trim(), buttons)
                        showSaveAsDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showSaveAsDialog = false }) { Text("Cancel") } },
        )
    }

    if (showPresetsDialog) {
        AlertDialog(
            onDismissRequest = { showPresetsDialog = false },
            title = { Text("Control Presets") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    layouts.forEach { layout ->
                        Surface(
                            onClick = { onSelectLayout(layout); showPresetsDialog = false },
                            shape = RoundedCornerShape(14.dp),
                            color = if (layout.id == activeLayout?.id) primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (layout.id == activeLayout?.id) primary else Color.Transparent),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(layout.name, style = MaterialTheme.typography.titleSmall)
                                if (layouts.size > 1) {
                                    IconButton(onClick = { onDeleteLayout(layout) }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Color(0xFFFB7185), modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPresetsDialog = false }) { Text("Done") } },
        )
    }
}

@Composable
private fun InspectorSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.78f))
            Text(valueText, fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range, modifier = Modifier.height(28.dp))
    }
}

@Composable
private fun InspectorToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
