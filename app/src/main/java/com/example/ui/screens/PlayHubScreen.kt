package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Terminal
import coil.compose.AsyncImage
import java.io.File
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.files.SystemFilesLauncher
import com.example.data.local.AccountEntity
import com.example.data.local.AccountType
import com.example.data.local.FpsPreset
import com.example.data.local.InstalledModEntity
import com.example.data.local.InstanceEntity
import com.example.data.local.LauncherPrefs
import com.example.data.local.LauncherThemePreset
import com.example.data.local.LauncherWallpaperPreset
import com.example.data.local.LoaderType
import com.example.data.local.PlayerSkinEntity
import com.example.data.network.MojangVersionSummary
import com.example.data.runtime.RuntimeEngineManager
import com.example.data.runtime.RuntimeInstallProgress
import com.example.ui.components.LiveShaderBackdrop
import com.example.ui.components.MicrosoftLogoIcon
import com.example.ui.components.SkinHeadAvatar
import com.example.ui.theme.InterFamily
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StatusEmerald
import com.example.viewmodel.LauncherOverlay
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayHubScreen(
    activeAccount: AccountEntity?,
    accounts: List<AccountEntity>,
    activeInstance: InstanceEntity?,
    instances: List<InstanceEntity>,
    activeMods: List<InstalledModEntity>,
    activeSkin: PlayerSkinEntity?,
    prefs: LauncherPrefs,
    isLaunching: Boolean,
    runtimeProgress: RuntimeInstallProgress?,
    isInstallingRuntime: Boolean,
    mojangVersions: List<MojangVersionSummary>,
    isLoadingVersions: Boolean,
    showSnapshots: Boolean,
    deviceMaxRamMb: Int,
    onSelectAccount: (AccountEntity) -> Unit,
    onCreateLocalAccount: (String) -> Unit,
    onDeleteAccount: (AccountEntity) -> Unit,
    onSelectTheme: (LauncherThemePreset) -> Unit,
    onSelectWallpaper: (LauncherWallpaperPreset) -> Unit,
    onUploadCustomWallpaper: (Uri) -> Unit,
    onClearCustomWallpaper: () -> Unit,
    onUpdateBackground: (live: Boolean, dimPct: Int) -> Unit,
    onSelectInstance: (String) -> Unit,
    onLaunchClick: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenOverlay: (LauncherOverlay) -> Unit,
    onToggleSnapshots: (Boolean) -> Unit,
    onCreateInstance: (CreateInstanceRequest) -> Unit,
    onUpdateInstance: (EditInstanceRequest) -> Unit,
    onDuplicateInstance: (InstanceEntity) -> Unit,
    onDeleteInstance: (InstanceEntity) -> Unit,
    onCheckForUpdate: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showAccountDropdown by remember { mutableStateOf(false) }
    var showAccountTypeDialog by remember { mutableStateOf(false) }
    var showLocalDialog by remember { mutableStateOf(false) }
    var showThemesSheet by remember { mutableStateOf(false) }
    var showInstanceSheet by remember { mutableStateOf(false) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var editingInstance by remember { mutableStateOf<InstanceEntity?>(null) }
    var pendingDeleteInstance by remember { mutableStateOf<InstanceEntity?>(null) }
    val enabledModCount = remember(activeMods) { activeMods.count { it.isEnabled } }
    val primary = MaterialTheme.colorScheme.primary

    val activeWallpaperPreset = remember(prefs.wallpaperPreset) {
        runCatching { LauncherWallpaperPreset.valueOf(prefs.wallpaperPreset) }
            .getOrDefault(LauncherWallpaperPreset.MIDNIGHT_CITADEL)
    }
    val activeWallpaperDrawable = remember(activeWallpaperPreset) {
        wallpaperDrawableFor(activeWallpaperPreset)
    }
    val activeCustomPath = if (activeWallpaperPreset == LauncherWallpaperPreset.CUSTOM) {
        prefs.customBackgroundPath
    } else {
        null
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        // Atmospheric voxel shader landscape or user-uploaded custom photo (smooth 60fps or static)
        LiveShaderBackdrop(
            drawableRes = activeWallpaperDrawable,
            liveEnabled = prefs.liveBackground,
            dimPercent = prefs.backgroundDim,
            customFilePath = activeCustomPath,
        )

        // Subtle natural top/bottom edge scrims for razor-sharp foreground readability
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.42f),
                        0.28f to Color.Transparent,
                        0.68f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.62f),
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(12.dp))

            // Very Top Bar: Large Matte Charcoal-Gray "+ Login Account" / Account Switcher Bar (SS1 & SS2) + 3-Dot Menu
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    Surface(
                        onClick = { showAccountDropdown = true },
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF2B2B2B).copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, Color(0xFF454545)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .testTag("account_login_pill"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (activeAccount == null) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Add account",
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp),
                                )
                                Text(
                                    text = "Add account",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFFD6D6D6),
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                SkinHeadAvatar(
                                    skinFilePath = activeAccount.skinFilePath,
                                    fallbackUrl = activeAccount.skinHeadUrl
                                        ?: "https://minotar.net/helm/${activeAccount.username}/64.png",
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(6.dp)),
                                )
                                Text(
                                    text = activeAccount.username,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFFE0E0E0),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (activeAccount.accountType == AccountType.MICROSOFT.name) {
                                    MicrosoftLogoIcon(size = 24.dp)
                                }
                            }
                        }
                    }

                    // SS2-Matched Dark-Gray Account Dropdown Menu
                    DropdownMenu(
                        expanded = showAccountDropdown,
                        onDismissRequest = { showAccountDropdown = false },
                        containerColor = Color(0xFF2B2B2B),
                        modifier = Modifier
                            .widthIn(min = 280.dp, max = 380.dp)
                            .background(Color(0xFF2B2B2B)),
                    ) {
                        // Top Row: "+ Add account"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .clickable {
                                    showAccountDropdown = false
                                    showAccountTypeDialog = true
                                }
                                .padding(horizontal = 16.dp)
                                .testTag("dropdown_login_account"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(28.dp),
                            )
                            Text(
                                text = "Add account",
                                fontSize = 17.sp,
                                color = Color(0xFFD6D6D6),
                                fontWeight = FontWeight.Medium,
                            )
                        }

                        if (accounts.isNotEmpty()) {
                            HorizontalDivider(color = Color(0xFF3E3E3E))
                        }

                        accounts.forEach { acc ->
                            val isSelected = acc.id == activeAccount?.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                                    .background(if (isSelected) Color(0xFF363636) else Color.Transparent)
                                    .clickable {
                                        showAccountDropdown = false
                                        onSelectAccount(acc)
                                    }
                                    .padding(start = 14.dp, end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                SkinHeadAvatar(
                                    skinFilePath = acc.skinFilePath,
                                    fallbackUrl = acc.skinHeadUrl
                                        ?: "https://minotar.net/helm/${acc.username}/64.png",
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(5.dp)),
                                )
                                Text(
                                    text = acc.username,
                                    fontSize = 17.sp,
                                    color = if (isSelected) Color.White else Color(0xFFCFCFCF),
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (acc.accountType == AccountType.MICROSOFT.name) {
                                    MicrosoftLogoIcon(size = 24.dp)
                                } else {
                                    Spacer(Modifier.size(4.dp))
                                }
                                IconButton(
                                    onClick = { onDeleteAccount(acc) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete account",
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                Box {
                    Surface(
                        onClick = { showOverflowMenu = true },
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF2B2B2B).copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, Color(0xFF454545)),
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("play_more_menu"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "More options",
                                tint = Color.White,
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        DropdownMenuItem(
                            text = { Text("Health Doctor") },
                            leadingIcon = { Icon(Icons.Rounded.Healing, contentDescription = null, tint = StatusEmerald) },
                            onClick = {
                                showOverflowMenu = false
                                onOpenOverlay(LauncherOverlay.DOCTOR)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Themes") },
                            leadingIcon = { Icon(Icons.Rounded.Palette, contentDescription = null, tint = primary) },
                            onClick = {
                                showOverflowMenu = false
                                showThemesSheet = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Controls Builder") },
                            leadingIcon = { Icon(Icons.Rounded.Gamepad, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                onOpenOverlay(LauncherOverlay.CONTROLS)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Open Files (System)") },
                            leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                val opened = SystemFilesLauncher.openInSystemFiles(context)
                                if (!opened) {
                                    onMessage("Opening in-app File Manager")
                                    onOpenOverlay(LauncherOverlay.FILES)
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("In-App File Browser") },
                            leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                onOpenOverlay(LauncherOverlay.FILES)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Servers") },
                            leadingIcon = { Icon(Icons.Rounded.Dns, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                onOpenOverlay(LauncherOverlay.SERVERS)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Settings & Smoothness") },
                            leadingIcon = { Icon(Icons.Rounded.Speed, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                onOpenOverlay(LauncherOverlay.JVM)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Console Logs") },
                            leadingIcon = { Icon(Icons.Rounded.Terminal, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                onOpenOverlay(LauncherOverlay.CONSOLE)
                            },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        DropdownMenuItem(
                            text = { Text("Instances & Backups") },
                            leadingIcon = { Icon(Icons.Rounded.Archive, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                onOpenOverlay(LauncherOverlay.BACKUPS)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Check for Updates") },
                            leadingIcon = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = StatusEmerald) },
                            onClick = {
                                showOverflowMenu = false
                                onCheckForUpdate()
                            },
                        )
                    }
                }
            }

            // Clean Handcrafted Centerpiece: Crisp Floating Crown Emblem + Big Ultra-Bold White Title
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        painter = painterResource(id = R.drawable.royal_crown_logo),
                        contentDescription = stringResource(R.string.cd_royal_logo),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(134.dp)
                            .shadow(
                                elevation = 24.dp,
                                shape = RoundedCornerShape(30.dp),
                                ambientColor = Color.Black.copy(alpha = 0.65f),
                                spotColor = Color.Black.copy(alpha = 0.7f),
                            )
                            .clip(RoundedCornerShape(30.dp)),
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "Royal Launcher",
                        style = TextStyle(
                            fontFamily = InterFamily,
                            fontWeight = FontWeight.Black,
                            fontSize = 40.sp,
                            lineHeight = 44.sp,
                            letterSpacing = (-1.2).sp,
                            color = Color.White,
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.88f),
                                offset = Offset(0f, 5f),
                                blurRadius = 22f,
                            ),
                        ),
                    )
                }
            }

            // Lower Launch Dock: Sleek Frosted Instance Pill + Bold Tactile PLAY + New Instance (+)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    onClick = { showInstanceSheet = true },
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xCC16161C),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.testTag("switch_instance_pill"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(StatusEmerald)
                        )
                        Column(horizontalAlignment = Alignment.Start) {
                            Text(
                                text = activeInstance?.name ?: "Select Instance",
                                fontFamily = InterFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (activeInstance != null) {
                                val loaderLabel = LoaderType.entries.firstOrNull { it.name == activeInstance.loaderType }?.label ?: activeInstance.loaderType
                                Text(
                                    text = "$loaderLabel ${activeInstance.mcVersion}  •  ${activeInstance.ramMb} MB  •  $enabledModCount mods",
                                    fontFamily = InterFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.5.sp,
                                    color = Color(0xFFC2C2CC),
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Switch instance",
                            tint = Color(0xFFC2C2CC),
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                val playInteraction = remember { MutableInteractionSource() }
                val playPressed by playInteraction.collectIsPressedAsState()
                val playScale by animateFloatAsState(
                    targetValue = if (playPressed) 0.96f else 1f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "play_btn_scale",
                )

                val addInteraction = remember { MutableInteractionSource() }
                val addPressed by addInteraction.collectIsPressedAsState()
                val addScale by animateFloatAsState(
                    targetValue = if (addPressed) 0.93f else 1f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "add_inst_scale",
                )

                // PLAY button + square New Instance (+) button right beside it
                val smoothProgress by animateFloatAsState(
                    targetValue = runtimeProgress?.fraction ?: 0f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
                    label = "play_download_progress",
                )
                val progressPct = (smoothProgress * 100f).toInt().coerceIn(0, 100)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = onLaunchClick,
                        enabled = !isLaunching && !isInstallingRuntime && activeInstance != null,
                        interactionSource = playInteraction,
                        elevation = ButtonDefaults.buttonElevation(
                            defaultElevation = 10.dp,
                            pressedElevation = 2.dp,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp)
                            .graphicsLayer {
                                scaleX = playScale
                                scaleY = playScale
                            }
                            .testTag("launch_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = primary.copy(alpha = 0.72f),
                            disabledContentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        if (isLaunching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 3.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "CHECKING",
                                fontFamily = InterFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 18.sp,
                                letterSpacing = 1.1.sp,
                            )
                        } else if (isInstallingRuntime) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.8.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "LOADING $progressPct%",
                                fontFamily = InterFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 17.sp,
                                letterSpacing = 0.9.sp,
                                maxLines = 1,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.cd_launch_game),
                                modifier = Modifier.size(32.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "PLAY",
                                fontFamily = InterFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 21.sp,
                                letterSpacing = 1.6.sp,
                            )
                        }
                    }

                    Surface(
                        onClick = { showCreateSheet = true },
                        interactionSource = addInteraction,
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xD91A1A22),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                        modifier = Modifier
                            .size(64.dp)
                            .graphicsLayer {
                                scaleX = addScale
                                scaleY = addScale
                            }
                            .testTag("new_instance_side_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.cd_create_instance),
                                tint = Color.White,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                }

                // Inline Download Progress Bar directly below the PLAY button (stays on Home screen!)
                AnimatedVisibility(
                    visible = isInstallingRuntime || runtimeProgress != null,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    val prog = runtimeProgress
                    val isDone = !isInstallingRuntime && (prog?.fraction ?: 0f) >= 0.99f
                    val barColor = if (isDone) StatusEmerald else primary
                    val speedStr = prog?.let { RuntimeEngineManager.formatSpeed(it.speedBytesPerSec) }.orEmpty()

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xE014141D),
                        border = BorderStroke(1.dp, barColor.copy(alpha = 0.42f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .testTag("home_play_download_bar"),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${prog?.stage ?: "Preparing"}  •  $progressPct%",
                                    fontFamily = InterFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (prog != null) {
                                        Text(
                                            text = buildString {
                                                append(RuntimeEngineManager.formatBytes(prog.bytesDownloaded))
                                                if (speedStr.isNotBlank() && isInstallingRuntime) append(" • $speedStr")
                                            },
                                            fontFamily = JetBrainsMonoFamily,
                                            fontSize = 10.sp,
                                            color = barColor,
                                        )
                                    }
                                    if (isInstallingRuntime) {
                                        IconButton(
                                            onClick = onCancelDownload,
                                            modifier = Modifier.testTag("home_cancel_download_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Cancel download",
                                                tint = Color(0xFFFB7185),
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    } else {
                                        TextButton(
                                            onClick = { onOpenOverlay(LauncherOverlay.GAME) },
                                            modifier = Modifier.testTag("home_runtime_details_button"),
                                        ) {
                                            Text(
                                                text = "Details",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = barColor,
                                            )
                                        }
                                    }
                                }
                            }

                            LinearProgressIndicator(
                                progress = { smoothProgress },
                                color = barColor,
                                trackColor = Color.White.copy(alpha = 0.14f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(99.dp)),
                            )

                            if (!prog?.currentItem.isNullOrBlank()) {
                                Text(
                                    text = prog?.currentItem.orEmpty(),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 10.sp,
                                    color = Color(0xFFB5B5C3),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAccountTypeDialog) {
        AccountTypeSelectorDialog(
            onSelectMicrosoft = {
                showAccountTypeDialog = false
                onOpenOverlay(LauncherOverlay.MS_LOGIN)
            },
            onSelectLocal = {
                showAccountTypeDialog = false
                showLocalDialog = true
            },
            onDismiss = { showAccountTypeDialog = false },
        )
    }

    if (showLocalDialog) {
        UsernameAccountDialog(
            title = "Local Offline Account",
            subtitle = "Creates an offline profile and auto-loads matching skin & head avatar.",
            buttonLabel = "Create Local Account",
            accentColor = Color(0xFF2799B5),
            onConfirm = { name ->
                onCreateLocalAccount(name)
                showLocalDialog = false
            },
            onDismiss = { showLocalDialog = false },
        )
    }

    if (showThemesSheet) {
        ThemesBottomSheet(
            currentThemeName = prefs.themePreset,
            currentWallpaperName = prefs.wallpaperPreset,
            customBackgroundPath = prefs.customBackgroundPath,
            liveBackground = prefs.liveBackground,
            backgroundDim = prefs.backgroundDim,
            onSelectTheme = onSelectTheme,
            onSelectWallpaper = onSelectWallpaper,
            onUploadCustomWallpaper = onUploadCustomWallpaper,
            onClearCustomWallpaper = onClearCustomWallpaper,
            onUpdateBackground = onUpdateBackground,
            onDismiss = { showThemesSheet = false },
        )
    }

    if (showInstanceSheet) {
        InstanceSwitcherSheet(
            instances = instances,
            activeInstanceId = activeInstance?.id,
            playtimeJson = prefs.playtimeJson,
            instanceMetaJson = prefs.instanceMetaJson,
            onSelect = {
                onSelectInstance(it)
                showInstanceSheet = false
            },
            onEdit = { inst ->
                showInstanceSheet = false
                editingInstance = inst
            },
            onRequestDelete = { inst ->
                pendingDeleteInstance = inst
            },
            onCreateNew = {
                showInstanceSheet = false
                showCreateSheet = true
            },
            onManageAll = {
                showInstanceSheet = false
                onOpenOverlay(LauncherOverlay.BACKUPS)
            },
            onDismiss = { showInstanceSheet = false },
        )
    }

    if (showCreateSheet) {
        CreateInstanceBottomSheet(
            versions = mojangVersions,
            isLoadingVersions = isLoadingVersions,
            showSnapshots = showSnapshots,
            deviceMaxRamMb = deviceMaxRamMb,
            currentRendererName = prefs.renderer,
            currentResScalePct = prefs.resolutionScalePct,
            onToggleSnapshots = onToggleSnapshots,
            onDismiss = { showCreateSheet = false },
            onCreate = { request ->
                onCreateInstance(request)
                showCreateSheet = false
            },
        )
    }

    val toEdit = editingInstance
    if (toEdit != null) {
        val initialJava = remember(toEdit.id, prefs.instanceMetaJson) {
            runCatching {
                JSONObject(prefs.instanceMetaJson).optJSONObject(toEdit.id)?.optString("java", "Auto") ?: "Auto"
            }.getOrDefault("Auto")
        }
        val initialNotes = remember(toEdit.id, prefs.worldNotesJson) {
            runCatching { JSONObject(prefs.worldNotesJson).optString(toEdit.id, "") }.getOrDefault("")
        }
        EditInstanceBottomSheet(
            instance = toEdit,
            versions = mojangVersions,
            showSnapshots = showSnapshots,
            deviceMaxRamMb = deviceMaxRamMb,
            initialJavaRuntime = initialJava,
            initialNotes = initialNotes,
            onToggleSnapshots = onToggleSnapshots,
            onSave = { req ->
                onUpdateInstance(req)
                editingInstance = null
            },
            onDuplicate = { inst ->
                onDuplicateInstance(inst)
            },
            onRequestDelete = { inst ->
                editingInstance = null
                pendingDeleteInstance = inst
            },
            onDismiss = { editingInstance = null },
        )
    }

    val toDelete = pendingDeleteInstance
    if (toDelete != null) {
        ConfirmDeleteInstanceDialog(
            instance = toDelete,
            onConfirm = {
                onDeleteInstance(toDelete)
                pendingDeleteInstance = null
            },
            onDismiss = { pendingDeleteInstance = null },
        )
    }
}

/**
 * Centered dark-gray Account Type Selector Box modeled after Screenshot 4,
 * featuring chunky beveled cyan-blue buttons for Microsoft and Local accounts.
 */
@Composable
private fun AccountTypeSelectorDialog(
    onSelectMicrosoft: () -> Unit,
    onSelectLocal: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF262626),
            border = BorderStroke(1.dp, Color(0xFF3A3A3A)),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BeveledCyanAccountButton(
                    label = "MICROSOFT ACCOUNT",
                    onClick = onSelectMicrosoft,
                    testTag = "select_microsoft_account_btn",
                )
                BeveledCyanAccountButton(
                    label = "LOCAL ACCOUNT",
                    onClick = onSelectLocal,
                    testTag = "select_local_account_btn",
                )
            }
        }
    }
}

@Composable
private fun BeveledCyanAccountButton(
    label: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFF145E73)) // bottom dark bevel shadow
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        // Top highlight bevel + cyan-blue face matching Screenshot 4
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 3.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF42BCD6), Color(0xFF2799B5), Color(0xFF1E849F))
                    )
                )
                .padding(top = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp,
            )
        }
    }
}

@Composable
private fun UsernameAccountDialog(
    title: String,
    subtitle: String,
    buttonLabel: String,
    accentColor: Color,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var username by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF262626),
        titleContentColor = Color.White,
        textContentColor = Color(0xFFD0D0D0),
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFFBDBDBD))
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.take(16) },
                    label = { Text("Minecraft Username", color = Color(0xFFB5B5B5)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = Color(0xFF555555),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("account_username_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(username.trim()) },
                enabled = username.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.White),
                modifier = Modifier.testTag("create_account_button"),
            ) { Text(buttonLabel, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = Color(0xFFD0D0D0)) }
        },
    )
}

private fun wallpaperDrawableFor(preset: LauncherWallpaperPreset): Int = when (preset) {
    LauncherWallpaperPreset.MIDNIGHT_CITADEL -> R.drawable.img_bg_midnight_citadel_1798189611505
    LauncherWallpaperPreset.EMERALD_VALLEY -> R.drawable.img_bg_emerald_valley_1798189613715
    LauncherWallpaperPreset.GOLDEN_PEAKS -> R.drawable.img_bg_golden_peaks_1798189614299
    LauncherWallpaperPreset.CLASSIC_SHADER -> R.drawable.img_home_shader_bg_1798145996636
    LauncherWallpaperPreset.CUSTOM -> R.drawable.img_bg_midnight_citadel_1798189611505
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemesBottomSheet(
    currentThemeName: String,
    currentWallpaperName: String,
    customBackgroundPath: String,
    liveBackground: Boolean,
    backgroundDim: Int,
    onSelectTheme: (LauncherThemePreset) -> Unit,
    onSelectWallpaper: (LauncherWallpaperPreset) -> Unit,
    onUploadCustomWallpaper: (Uri) -> Unit,
    onClearCustomWallpaper: () -> Unit,
    onUpdateBackground: (live: Boolean, dimPct: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var live by remember(liveBackground) { mutableStateOf(liveBackground) }
    var dim by remember(backgroundDim) { mutableFloatStateOf(backgroundDim.toFloat()) }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            onUploadCustomWallpaper(uri)
        }
    }
    val builtInWallpapers = listOf(
        LauncherWallpaperPreset.MIDNIGHT_CITADEL,
        LauncherWallpaperPreset.EMERALD_VALLEY,
        LauncherWallpaperPreset.GOLDEN_PEAKS,
        LauncherWallpaperPreset.CLASSIC_SHADER,
    )
    val hasCustomFile = remember(customBackgroundPath) {
        customBackgroundPath.isNotBlank() && File(customBackgroundPath).exists()
    }
    val primary = MaterialTheme.colorScheme.primary

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Themes & Background",
                fontFamily = InterFamily,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            // Wallpapers gallery + custom upload
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Background Wallpaper",
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (hasCustomFile) {
                        TextButton(onClick = onClearCustomWallpaper) {
                            Text("Reset custom", fontSize = 12.sp)
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Custom Upload tile
                    val isCustomSelected = currentWallpaperName == LauncherWallpaperPreset.CUSTOM.name && hasCustomFile
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.width(86.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(86.dp)
                                .height(124.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    width = if (isCustomSelected) 2.5.dp else 1.dp,
                                    color = if (isCustomSelected) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.7f))
                                .clickable {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("upload_custom_wallpaper_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (hasCustomFile) {
                                AsyncImage(
                                    model = File(customBackgroundPath),
                                    contentDescription = "Custom wallpaper",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.32f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AddPhotoAlternate,
                                        contentDescription = "Replace photo",
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp),
                                    )
                                }
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AddPhotoAlternate,
                                        contentDescription = "Upload photo",
                                        tint = primary,
                                        modifier = Modifier.size(26.dp),
                                    )
                                    Text(
                                        text = "Upload",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                            if (isCustomSelected) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(primary),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Active",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                        Text(
                            text = "Custom",
                            fontSize = 11.sp,
                            fontWeight = if (isCustomSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isCustomSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }

                    // Built-in shader wallpapers
                    builtInWallpapers.forEach { wp ->
                        val selected = currentWallpaperName == wp.name
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.width(86.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(86.dp)
                                    .height(124.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                        shape = RoundedCornerShape(12.dp),
                                    )
                                    .clickable { onSelectWallpaper(wp) }
                                    .testTag("wallpaper_${wp.name.lowercase()}"),
                            ) {
                                AsyncImage(
                                    model = wallpaperDrawableFor(wp),
                                    contentDescription = wp.label,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                if (selected) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(primary),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Active",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = wp.label.substringBefore(" "),
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Live Background Motion", style = MaterialTheme.typography.titleSmall)
                    Text("Turn off on low-end devices for zero overhead", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = live,
                    onCheckedChange = {
                        live = it
                        onUpdateBackground(live, dim.toInt())
                    },
                )
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Backdrop Dimmer", style = MaterialTheme.typography.bodyMedium)
                    Text("${dim.toInt()}%", style = MaterialTheme.typography.labelSmall, color = primary)
                }
                Slider(
                    value = dim,
                    onValueChange = {
                        dim = it
                        onUpdateBackground(live, dim.toInt())
                    },
                    valueRange = 15f..85f,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            Text(
                text = "Accent Theme",
                fontFamily = InterFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            LauncherThemePreset.entries.forEach { preset ->
                val selected = preset.name == currentThemeName
                Surface(
                    onClick = { onSelectTheme(preset) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, if (selected) Color(preset.accentHex) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(preset.bgHex))
                                .padding(5.dp),
                        ) {
                            Box(modifier = Modifier.fillMaxSize().clip(CircleShape).background(Color(preset.accentHex)))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(preset.label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            Text(preset.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (selected) Icon(Icons.Rounded.Check, contentDescription = "Active", tint = Color(preset.accentHex))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InstanceSwitcherSheet(
    instances: List<InstanceEntity>,
    activeInstanceId: String?,
    playtimeJson: String,
    instanceMetaJson: String,
    onSelect: (String) -> Unit,
    onEdit: (InstanceEntity) -> Unit,
    onRequestDelete: (InstanceEntity) -> Unit,
    onCreateNew: () -> Unit,
    onManageAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val playtimeMap = remember(playtimeJson) {
        runCatching { JSONObject(playtimeJson) }.getOrDefault(JSONObject())
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Instances",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            if (instances.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No instances yet. Tap New to create one.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            } else {
                instances.forEach { inst ->
                    val selected = inst.id == activeInstanceId
                    val playedSec = playtimeMap.optLong(inst.id, 0L)
                    val playedSuffix = if (playedSec > 0L) " • ${formatPlaytime(playedSec)}" else ""
                    val loaderEnum = LoaderType.entries.firstOrNull { it.name == inst.loaderType } ?: LoaderType.FABRIC
                    val accent = loaderAccentColor(loaderEnum)

                    Surface(
                        onClick = { onSelect(inst.id) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.38f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(accent.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = resolveInstanceIcon(null),
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = inst.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (selected) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(StatusEmerald),
                                        )
                                    }
                                }
                                Text(
                                    text = "${loaderEnum.label} ${inst.mcVersion} • ${inst.ramMb} MB$playedSuffix",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = { onEdit(inst) },
                                modifier = Modifier.testTag("edit_instance_${inst.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit ${inst.name}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            IconButton(
                                onClick = { onRequestDelete(inst) },
                                modifier = Modifier.testTag("delete_instance_${inst.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete ${inst.name}",
                                    tint = Color(0xFFFB7185),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onManageAll,
                    modifier = Modifier.weight(1f).height(48.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) { Text("Backups", fontWeight = FontWeight.Bold) }
                Button(
                    onClick = onCreateNew,
                    modifier = Modifier.weight(1f).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun formatPlaytime(totalSeconds: Long): String {
    val hrs = totalSeconds / 3600L
    val mins = (totalSeconds % 3600L) / 60L
    return when {
        hrs > 0L -> "${hrs}h ${mins}m"
        mins > 0L -> "${mins}m"
        else -> "${totalSeconds}s"
    }
}
