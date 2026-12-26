package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.FpsPreset
import com.example.data.local.InstanceEntity
import com.example.data.local.LoaderType
import com.example.data.network.MojangVersionSummary
import com.example.ui.theme.InterFamily
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StatusRose

data class EditInstanceRequest(
    val instance: InstanceEntity,
    val name: String,
    val mcVersion: String,
    val loader: LoaderType,
    val loaderVersionOverride: String,
    val ramMb: Int,
    val preset: FpsPreset,
    val customJvmArgs: String,
    val javaRuntime: String,
    val notes: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditInstanceBottomSheet(
    instance: InstanceEntity,
    versions: List<MojangVersionSummary>,
    showSnapshots: Boolean,
    deviceMaxRamMb: Int,
    initialJavaRuntime: String,
    initialNotes: String,
    onToggleSnapshots: (Boolean) -> Unit,
    onSave: (EditInstanceRequest) -> Unit,
    onDuplicate: (InstanceEntity) -> Unit,
    onRequestDelete: (InstanceEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val safeMaxRam = deviceMaxRamMb.coerceAtLeast(2048)

    var name by remember(instance.id) { mutableStateOf(instance.name) }
    var selectedLoader by remember(instance.id) {
        mutableStateOf(LoaderType.entries.firstOrNull { it.name == instance.loaderType } ?: LoaderType.FABRIC)
    }
    var selectedVersion by remember(instance.id) { mutableStateOf(instance.mcVersion) }
    var loaderVersion by remember(instance.id) {
        mutableStateOf(
            instance.loaderVersion.takeIf { it != "vanilla" && it != "latest" && it != "recommended" }.orEmpty()
        )
    }
    var ramMb by remember(instance.id) { mutableFloatStateOf(instance.ramMb.coerceIn(1024, safeMaxRam).toFloat()) }
    var selectedPreset by remember(instance.id) {
        mutableStateOf(FpsPreset.entries.firstOrNull { it.name == instance.fpsPreset } ?: FpsPreset.BALANCED)
    }
    var jvmArgs by remember(instance.id) { mutableStateOf(instance.jvmArgs) }
    var javaRuntime by remember(instance.id, initialJavaRuntime) {
        mutableStateOf(initialJavaRuntime.ifBlank { "Auto" })
    }
    var notes by remember(instance.id, initialNotes) { mutableStateOf(initialNotes) }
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Edit Instance",
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = onSurface,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = onSurfaceVariant)
                }
            }

            HorizontalDivider(color = outline.copy(alpha = 0.4f))

            // Scrollable form body with weight(1f) so Save/Cancel stay pinned
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FieldLabel("Name")
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(40) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = primary,
                            unfocusedBorderColor = outline,
                            focusedContainerColor = fieldBg,
                            unfocusedContainerColor = fieldBg,
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("edit_instance_name_input"),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FieldLabel("Mod Loader")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LoaderType.entries.forEach { loader ->
                            SimpleChoiceChip(
                                text = loader.label,
                                selected = selectedLoader == loader,
                                onClick = { selectedLoader = loader },
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FieldLabel("Version")
                    Surface(
                        onClick = { showVersionPicker = true },
                        shape = RoundedCornerShape(10.dp),
                        color = fieldBg,
                        border = BorderStroke(1.dp, outline),
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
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
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Change version", tint = onSurfaceVariant)
                        }
                    }
                }

                if (selectedLoader != LoaderType.VANILLA) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FieldLabel("${selectedLoader.label} Version (optional)")
                        OutlinedTextField(
                            value = loaderVersion,
                            onValueChange = { loaderVersion = it.take(32) },
                            placeholder = { Text("Latest stable") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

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
                                    jvmArgs = preset.defaultArgs
                                    ramMb = preset.recommendedRamMb.coerceIn(1024, safeMaxRam).toFloat()
                                },
                            )
                        }
                    }
                }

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

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        FieldLabel("JVM Arguments")
                        TextButton(onClick = { jvmArgs = selectedPreset.defaultArgs }) {
                            Text("Reset", fontSize = 12.sp)
                        }
                    }
                    OutlinedTextField(
                        value = jvmArgs,
                        onValueChange = { jvmArgs = it },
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

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FieldLabel("Notes / World Coords")
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it.take(600) },
                        placeholder = { Text("Server IP, base coords, or reminders") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                HorizontalDivider(color = outline.copy(alpha = 0.35f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            onDuplicate(instance)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, outline),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Duplicate", fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = { onRequestDelete(instance) },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, StatusRose.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusRose),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Delete", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            HorizontalDivider(color = outline.copy(alpha = 0.4f))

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
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Text("Cancel", fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, color = onSurface)
                }
                Button(
                    onClick = {
                        onSave(
                            EditInstanceRequest(
                                instance = instance,
                                name = name.trim().ifBlank { "${selectedLoader.label} $selectedVersion" },
                                mcVersion = selectedVersion,
                                loader = selectedLoader,
                                loaderVersionOverride = loaderVersion.trim(),
                                ramMb = ramMb.toInt(),
                                preset = selectedPreset,
                                customJvmArgs = jvmArgs.trim().ifBlank { selectedPreset.defaultArgs },
                                javaRuntime = javaRuntime,
                                notes = notes.trim(),
                            )
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.weight(1.4f).height(48.dp).testTag("save_edit_instance_button"),
                ) {
                    Text("Save Changes", fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp)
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
fun ConfirmDeleteInstanceDialog(
    instance: InstanceEntity,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = "Delete Instance?",
                fontFamily = InterFamily,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Text(
                text = "This will permanently delete \"${instance.name}\" along with all its mods, files, notes, and playtime from your device. This cannot be undone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = StatusRose,
                    contentColor = Color.Black,
                ),
                modifier = Modifier.testTag("confirm_delete_instance_button"),
            ) {
                Text("Confirm Delete", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
