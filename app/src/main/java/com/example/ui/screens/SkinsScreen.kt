package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.PlayerSkinEntity
import com.example.data.local.SkinModelType
import com.example.ui.components.SkinCanvas3D
import com.example.ui.components.SkinHeadAvatar
import com.example.ui.theme.StatusRose

@Composable
fun SkinsScreen(
    skins: List<PlayerSkinEntity>,
    activeSkin: PlayerSkinEntity?,
    isFetchingOnline: Boolean,
    onSelectSkin: (PlayerSkinEntity) -> Unit,
    onImportSkin: (android.net.Uri, SkinModelType) -> Unit,
    onFetchOnlineSkin: (String) -> Unit,
    onUpdateModelType: (PlayerSkinEntity, SkinModelType) -> Unit,
    onDeleteSkin: (PlayerSkinEntity) -> Unit,
) {
    var targetYaw by remember { mutableFloatStateOf(-28f) }
    var targetPitch by remember { mutableFloatStateOf(10f) }
    var showOverlay by remember { mutableStateOf(true) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showOnlineDialog by remember { mutableStateOf(false) }

    val smoothYaw by animateFloatAsState(
        targetValue = targetYaw,
        animationSpec = spring(stiffness = Spring.StiffnessHigh, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "smooth_yaw",
    )
    val smoothPitch by animateFloatAsState(
        targetValue = targetPitch,
        animationSpec = spring(stiffness = Spring.StiffnessHigh, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "smooth_pitch",
    )

    val currentModel = remember(activeSkin) {
        SkinModelType.entries.firstOrNull { it.name == activeSkin?.modelType } ?: SkinModelType.CLASSIC
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) onImportSkin(uri, currentModel)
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
                .widthIn(max = 620.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(10.dp))

            // Minimal Top Bar: Title + Online Skin Fetch icon + 3-dot Menu
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Skins",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onBackground,
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isFetchingOnline) {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                        }
                    } else {
                        IconButton(
                            onClick = { showOnlineDialog = true },
                            modifier = Modifier.testTag("fetch_online_skin_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDownload,
                                contentDescription = "Download online skin by username",
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier.testTag("skins_more_menu"),
                        ) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Skin options")
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            DropdownMenuItem(
                                text = { Text("Get Online Skin (NameMC / Mojang)") },
                                leadingIcon = { Icon(Icons.Rounded.CloudDownload, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showOnlineDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Import PNG Skin") },
                                leadingIcon = { Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = stringResource(R.string.cd_import_skin)) },
                                onClick = {
                                    showOverflowMenu = false
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(if (currentModel == SkinModelType.CLASSIC) "Switch to Slim (3px)" else "Switch to Classic (4px)")
                                },
                                leadingIcon = { Icon(Icons.Rounded.AccessibilityNew, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    if (activeSkin != null) {
                                        val next = if (currentModel == SkinModelType.CLASSIC) SkinModelType.SLIM else SkinModelType.CLASSIC
                                        onUpdateModelType(activeSkin, next)
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(if (showOverlay) "Hide Outer Overlay" else "Show Outer Overlay") },
                                leadingIcon = { Icon(Icons.Rounded.Layers, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showOverlay = !showOverlay
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Reset View Angle") },
                                leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    targetYaw = -28f
                                    targetPitch = 10f
                                },
                            )
                            if (activeSkin != null && !activeSkin.isBuiltIn) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                                DropdownMenuItem(
                                    text = { Text("Delete Current Skin", color = StatusRose) },
                                    leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = StatusRose) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onDeleteSkin(activeSkin)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Silky-smooth 60fps 3D Stage
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(24.dp)),
            ) {
                SkinCanvas3D(
                    skinFilePath = activeSkin?.filePath,
                    isSlim = currentModel == SkinModelType.SLIM,
                    showOverlay = showOverlay,
                    yawDeg = smoothYaw,
                    pitchDeg = smoothPitch,
                    idleAnimate = true,
                    onRotate = { dx, dy ->
                        targetYaw += dx
                        targetPitch = (targetPitch + dy).coerceIn(-35f, 35f)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Text(
                text = activeSkin?.name ?: "No Skin",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "${currentModel.label}  •  Drag 360°",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(16.dp))

            // Minimal Skin Thumbnail Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                skins.forEach { skin ->
                    val isSelected = skin.id == activeSkin?.id
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(72.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectSkin(skin) }
                            .padding(vertical = 4.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            ),
                            modifier = Modifier.size(56.dp),
                        ) {
                            SkinHeadAvatar(
                                skinFilePath = skin.filePath,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = skin.name.substringBefore(" "),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }

    if (showOnlineDialog) {
        OnlineSkinDialog(
            onDismiss = { showOnlineDialog = false },
            onFetch = { username ->
                showOnlineDialog = false
                onFetchOnlineSkin(username)
            },
        )
    }
}

@Composable
private fun OnlineSkinDialog(
    onDismiss: () -> Unit,
    onFetch: (String) -> Unit,
) {
    var username by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("Download Online Skin", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter any Java Edition username to fetch their live Mojang / NameMC skin texture.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.take(16) },
                    label = { Text("Minecraft Username") },
                    placeholder = { Text("e.g., Notch, Technoblade, Dream") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("online_skin_username_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onFetch(username) },
                enabled = username.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                modifier = Modifier.testTag("confirm_fetch_online_skin"),
            ) {
                Text("Download & Equip", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
