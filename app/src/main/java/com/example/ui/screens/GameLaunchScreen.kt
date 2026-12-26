package com.example.ui.screens

import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.AccountEntity
import com.example.data.local.ControlLayoutEntity
import com.example.data.local.ControlLayoutSerializer
import com.example.data.local.InstanceEntity
import com.example.data.local.LauncherPrefs
import com.example.data.local.LoaderType
import com.example.data.local.RendererBackend
import com.example.data.network.AppUpdateChecker
import com.example.data.runtime.RoyalNativeBridge
import com.example.data.runtime.RuntimeEngineManager
import com.example.data.runtime.RuntimeInstallProgress
import com.example.data.runtime.RuntimeInstallScope
import com.example.data.runtime.RuntimeSnapshot
import com.example.ui.components.ControlWidgetVisual
import com.example.ui.components.LandscapeImmersiveEffect
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.delay
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * Self-contained landscape Runtime, Full Asset/Library Downloader, GitHub Actions Build Guide,
 * and Touch Controls Test Shell. Zero dependency on external third-party launchers.
 */
@Composable
fun GameLaunchScreen(
    instance: InstanceEntity?,
    account: AccountEntity?,
    activeLayout: ControlLayoutEntity?,
    prefs: LauncherPrefs,
    enabledModsCount: Int,
    isLaunching: Boolean,
    runtimeSnapshot: RuntimeSnapshot,
    runtimeProgress: RuntimeInstallProgress?,
    isInstallingRuntime: Boolean,
    launchCommand: String,
    onExit: () -> Unit,
    onInstallPackage: (RuntimeInstallScope) -> Unit,
    onCancelInstall: () -> Unit,
    onClearLibraries: () -> Unit,
    onOpenControls: () -> Unit,
    onOpenConsole: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDoctor: () -> Unit,
    onPlaytimeTick: (instanceId: String, deltaSeconds: Long) -> Unit,
    onSaveWorldNote: (instanceId: String, note: String) -> Unit,
    onStartNativeJvm: () -> Unit = {},
    onCopiedMessage: (String) -> Unit,
) {
    LandscapeImmersiveEffect()

    val clipboardManager = LocalClipboardManager.current

    val buttons = remember(activeLayout?.id, activeLayout?.buttonsJson) {
        activeLayout?.let { ControlLayoutSerializer.decode(it.buttonsJson) } ?: ControlLayoutSerializer.defaultButtons()
    }
    var toggledKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var expandedDrawers by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedHotbar by remember { mutableIntStateOf(1) }
    var activeInputStatus by remember { mutableStateOf("Ready • ${activeLayout?.name ?: "Default"}") }
    var showRuntimeCard by remember { mutableStateOf(!runtimeSnapshot.hasFullNativeEngine) }
    var showPauseMenu by remember { mutableStateOf(false) }
    var showBuildGuide by remember { mutableStateOf(false) }
    var showNotesPad by remember { mutableStateOf(false) }
    var showTextInputDialog by remember { mutableStateOf(false) }
    var chatInputDraft by remember { mutableStateOf("") }
    var cursorGrabbed by remember { mutableStateOf(true) }
    var activeJoyKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    DisposableEffect(Unit) {
        val exitListener: (Int) -> Unit = { code ->
            activeInputStatus = if (code == 0) "Exited cleanly" else "Exited (code $code)"
        }
        RoyalNativeBridge.addExitListener(exitListener)
        RoyalNativeBridge.setCursorGrabbed(cursorGrabbed)
        onDispose {
            RoyalNativeBridge.removeExitListener(exitListener)
            RoyalNativeBridge.detachSurface()
        }
    }

    val savedNote = remember(instance?.id, prefs.worldNotesJson) {
        val id = instance?.id ?: return@remember ""
        runCatching { JSONObject(prefs.worldNotesJson).optString(id, "") }.getOrDefault("")
    }
    var noteDraft by remember(instance?.id, savedNote) { mutableStateOf(savedNote) }

    LaunchedEffect(instance?.id, isLaunching, showRuntimeCard) {
        val instId = instance?.id ?: return@LaunchedEffect
        if (isLaunching || showRuntimeCard) return@LaunchedEffect
        while (true) {
            delay(15_000L)
            onPlaytimeTick(instId, 15L)
        }
    }

    val renderer = remember(prefs.renderer) {
        runCatching { RendererBackend.valueOf(prefs.renderer) }.getOrDefault(RendererBackend.ANGLE_VULKAN)
    }
    val primary = MaterialTheme.colorScheme.primary

    val sway = if (prefs.liveBackground) {
        val t = rememberInfiniteTransition(label = "game_world_sway")
        t.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(18000, easing = LinearEasing), RepeatMode.Reverse),
            label = "sway",
        ).value
    } else 0.5f

    val missingNativeLibs = remember(runtimeSnapshot.nativeLibraries) {
        runtimeSnapshot.nativeLibraries.filterNot { it.isPresent }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // Real ANativeWindow / EGL SurfaceView bound to libpojavexec.so + libglfw.so
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    keepScreenOn = true
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            RoyalNativeBridge.setRenderer(renderer.envCode)
                            RoyalNativeBridge.attachSurface(holder.surface, width, height)
                        }

                        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                            RoyalNativeBridge.attachSurface(holder.surface, width, height)
                        }

                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            RoyalNativeBridge.detachSurface()
                        }
                    })
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(cursorGrabbed, showRuntimeCard, showPauseMenu) {
                    if (showRuntimeCard || showPauseMenu) return@pointerInput
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        if (cursorGrabbed) {
                            RoyalNativeBridge.sendCursorDelta(dragAmount.x.toDouble(), dragAmount.y.toDouble())
                        } else {
                            RoyalNativeBridge.sendCursorPos(change.position.x.toDouble(), change.position.y.toDouble())
                        }
                    }
                }
                .pointerInput(cursorGrabbed, showRuntimeCard, showPauseMenu) {
                    if (showRuntimeCard || showPauseMenu) return@pointerInput
                    detectTapGestures { offset ->
                        if (!cursorGrabbed) {
                            RoyalNativeBridge.sendCursorPos(offset.x.toDouble(), offset.y.toDouble())
                            RoyalNativeBridge.sendMouseButton(RoyalNativeBridge.GLFW_MOUSE_BUTTON_LEFT, RoyalNativeBridge.GLFW_PRESS)
                            RoyalNativeBridge.sendMouseButton(RoyalNativeBridge.GLFW_MOUSE_BUTTON_LEFT, RoyalNativeBridge.GLFW_RELEASE)
                        }
                    }
                },
        )

        // Ambient wallpaper fallback when native JVM isn't actively rendering frames yet
        if (!RoyalNativeBridge.isRunning()) {
            AsyncImage(
                model = R.drawable.img_game_world_bg_1798146001364,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.04f + sway * 0.04f
                        scaleY = 1.04f + sway * 0.04f
                        translationX = (sway - 0.5f) * 26f
                    },
            )
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))
        }

        // Crosshair during Test Controls mode
        if (!isLaunching && !showRuntimeCard && !showPauseMenu) {
            Box(modifier = Modifier.align(Alignment.Center), contentAlignment = Alignment.Center) {
                Box(modifier = Modifier.size(16.dp, 2.dp).background(Color.White.copy(alpha = 0.78f)))
                Box(modifier = Modifier.size(2.dp, 16.dp).background(Color.White.copy(alpha = 0.78f)))
            }
        }

        // Live Touch Controls Overlay during Test Controls mode
        if (!isLaunching && !showRuntimeCard) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val density = LocalDensity.current
                val arenaW = with(density) { maxWidth.toPx() }
                val arenaH = with(density) { maxHeight.toPx() }

                buttons.filter { it.displayInGame }.forEach { spec ->
                    val halfW = with(density) { (spec.widthDp / 2f).dp.toPx() }
                    val halfH = with(density) { (spec.heightDp / 2f).dp.toPx() }
                    val px = (spec.xFrac * arenaW - halfW).roundToInt()
                    val py = (spec.yFrac * arenaH - halfH).roundToInt()

                    ControlWidgetVisual(
                        spec = spec,
                        isSelected = false,
                        isPlayMode = true,
                        isToggledOn = toggledKeys.contains(spec.keyCode),
                        drawerExpanded = expandedDrawers.contains(spec.id),
                        selectedHotbarSlot = selectedHotbar,
                        lowLatency = prefs.lowLatencyInput,
                        onSelectHotbar = { slot ->
                            selectedHotbar = slot
                            activeInputStatus = "Slot $slot"
                            val keyName = "KEY_$slot"
                            RoyalNativeBridge.dispatchVirtualControlKey(keyName, true)
                            RoyalNativeBridge.dispatchVirtualControlKey(keyName, false)
                        },
                        onToggleDrawer = {
                            expandedDrawers = if (expandedDrawers.contains(spec.id)) expandedDrawers - spec.id else expandedDrawers + spec.id
                        },
                        onKeyPress = { key, down ->
                            if (key == "MOUSE_TOGGLE") {
                                if (down) {
                                    cursorGrabbed = !cursorGrabbed
                                    RoyalNativeBridge.setCursorGrabbed(cursorGrabbed)
                                    toggledKeys = if (!cursorGrabbed) toggledKeys + key else toggledKeys - key
                                    activeInputStatus = if (cursorGrabbed) "Look Mode" else "Cursor Mode"
                                }
                            } else if (spec.isToggle) {
                                val nextDown = !toggledKeys.contains(key)
                                toggledKeys = if (nextDown) toggledKeys + key else toggledKeys - key
                                RoyalNativeBridge.dispatchVirtualControlKey(key, nextDown)
                                activeInputStatus = "$key ${if (nextDown) "ON" else "OFF"}"
                            } else {
                                spec.allKeys.forEach { k -> RoyalNativeBridge.dispatchVirtualControlKey(k, down) }
                                activeInputStatus = "${spec.label}: ${spec.allKeys.joinToString("+")}"
                            }
                            if (key == "KEY_ESCAPE" && down) showPauseMenu = true
                        },
                        onJoystickVector = { dx, dy ->
                            val next = mutableSetOf<String>()
                            if (dy < -0.35f) next += "KEY_W"
                            if (dy > 0.35f) next += "KEY_S"
                            if (dx < -0.35f) next += "KEY_A"
                            if (dx > 0.35f) next += "KEY_D"
                            (activeJoyKeys - next).forEach { RoyalNativeBridge.dispatchVirtualControlKey(it, false) }
                            (next - activeJoyKeys).forEach { RoyalNativeBridge.dispatchVirtualControlKey(it, true) }
                            activeJoyKeys = next
                            activeInputStatus = if (next.isEmpty()) "Idle"
                            else "Move ${"%.1f".format(dx)}, ${"%.1f".format(-dy)}"
                        },
                        modifier = Modifier.offset { IntOffset(px, py) },
                    )
                }
            }
        }

        // Top Minimal HUD Strip
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(99.dp),
                color = Color(0xBB0D0C16),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (runtimeSnapshot.hasGameFilesReady && runtimeSnapshot.hasAssetsReady) Color(0xFF34D399) else Color(0xFFFBBF24)),
                    )
                    Text(
                        text = "${instance?.mcVersion ?: "1.21.4"} ${instance?.loaderType ?: "FABRIC"} • Java ${runtimeSnapshot.requiredJavaVersion} • ${runtimeSnapshot.deviceAbi}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!showRuntimeCard) {
                    Surface(shape = RoundedCornerShape(99.dp), color = Color(0xBB0D0C16)) {
                        Text(
                            text = activeInputStatus,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color(0xCC11101C),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .clickable { showTextInputDialog = true },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Keyboard, contentDescription = "Type Chat/Command", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = Color(0xCC11101C),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .testTag("game_menu_button")
                        .clickable { showPauseMenu = true },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Menu, contentDescription = "Game Menu", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        // Loading / Staging Overlay
        AnimatedVisibility(visible = isLaunching, enter = fadeIn(), exit = fadeOut()) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color(0xDD0B0A12)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = primary, strokeWidth = 3.dp, modifier = Modifier.size(44.dp))
                    Text(
                        text = "Checking ${instance?.name ?: "Minecraft"}...",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Inspecting runtime • ${renderer.envCode} • $enabledModsCount mod(s)",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.72f),
                    )
                }
            }
        }

        // Self-Contained Built-in Runtime, Asset Downloader & Native Build Guide Card
        AnimatedVisibility(
            visible = !isLaunching && showRuntimeCard && !showPauseMenu,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xAA090810))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xF5161421),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${instance?.name ?: "Instance"} • Runtime Manager",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${instance?.loaderType ?: "FABRIC"} ${instance?.mcVersion ?: "1.21.4"} • ${RuntimeEngineManager.formatBytes(runtimeSnapshot.totalRuntimeBytes)} stored • Lean APK Mode",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 10.sp,
                                    color = if (runtimeSnapshot.hasGameFilesReady && runtimeSnapshot.hasAssetsReady) Color(0xFF34D399) else Color.White.copy(alpha = 0.72f),
                                )
                            }
                            IconButton(
                                onClick = { showRuntimeCard = false },
                                modifier = Modifier.testTag("dismiss_runtime_card"),
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close to Test Controls", tint = Color.White.copy(alpha = 0.8f))
                            }
                        }

                        // Real Component Status Chips
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ComponentBadge(
                                label = if (runtimeSnapshot.hasClientJar) "client.jar (${RuntimeEngineManager.formatBytes(runtimeSnapshot.clientJarBytes)})" else "client.jar missing",
                                ready = runtimeSnapshot.hasClientJar,
                            )
                            val loaderNeeded = instance?.loaderType != LoaderType.VANILLA.name
                            if (loaderNeeded) {
                                ComponentBadge(
                                    label = if (runtimeSnapshot.hasLoaderProfile) "${instance?.loaderType} OK" else "${instance?.loaderType} missing",
                                    ready = runtimeSnapshot.hasLoaderProfile,
                                )
                            }
                            ComponentBadge(
                                label = "${runtimeSnapshot.installedLibraryCount} JARs (${RuntimeEngineManager.formatBytes(runtimeSnapshot.librariesSizeBytes)})",
                                ready = runtimeSnapshot.installedLibraryCount > 0,
                            )
                            ComponentBadge(
                                label = if (runtimeSnapshot.expectedAssetCount > 0) {
                                    "Assets ${runtimeSnapshot.installedAssetCount}/${runtimeSnapshot.expectedAssetCount}"
                                } else "Assets missing",
                                ready = runtimeSnapshot.hasAssetsReady,
                            )
                            ComponentBadge(
                                label = if (runtimeSnapshot.hasFullNativeEngine) "Native Engine OK" else "Native .so missing",
                                ready = runtimeSnapshot.hasFullNativeEngine,
                            )
                        }

                        // Live Progress Bar with Speed & Cancel
                        if (isInstallingRuntime && runtimeProgress != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF1F1C2E),
                                border = BorderStroke(1.dp, primary.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = runtimeProgress.stage,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        val speedText = RuntimeEngineManager.formatSpeed(runtimeProgress.speedBytesPerSec)
                                        Text(
                                            text = buildString {
                                                append("${runtimeProgress.completedItems}/${runtimeProgress.totalItems}")
                                                append(" • ${RuntimeEngineManager.formatBytes(runtimeProgress.bytesDownloaded)}")
                                                if (speedText.isNotBlank()) append(" • $speedText")
                                            },
                                            fontFamily = JetBrainsMonoFamily,
                                            fontSize = 9.5.sp,
                                            color = primary,
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { runtimeProgress.fraction },
                                        color = primary,
                                        trackColor = Color.White.copy(alpha = 0.12f),
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)),
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = runtimeProgress.currentItem,
                                            fontFamily = JetBrainsMonoFamily,
                                            fontSize = 9.5.sp,
                                            color = Color.White.copy(alpha = 0.7f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(
                                            onClick = onCancelInstall,
                                            modifier = Modifier.testTag("cancel_runtime_download"),
                                        ) {
                                            Icon(Icons.Rounded.Cancel, contentDescription = null, tint = Color(0xFFFB7185), modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Cancel", color = Color(0xFFFB7185), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        } else if (!runtimeSnapshot.hasFullNativeEngine) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF231F33),
                                border = BorderStroke(1.dp, Color(0xFFFBBF24).copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = Color(0xFFFBBF24),
                                        modifier = Modifier.size(16.dp).padding(top = 1.dp),
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "Full client, loader, JARs & sounds/textures download right inside this app. To run desktop bytecode on Android, build with the included GitHub Actions kit (${missingNativeLibs.size} native .so missing for ${runtimeSnapshot.deviceAbi}).",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.88f),
                                            lineHeight = 14.sp,
                                        )
                                        if (!runtimeSnapshot.lastError.isNullOrBlank()) {
                                            Text(
                                                text = "Error: ${runtimeSnapshot.lastError}",
                                                fontFamily = JetBrainsMonoFamily,
                                                fontSize = 9.5.sp,
                                                color = Color(0xFFFB7185),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Download Actions Row (All / Libs / Assets)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Button(
                                onClick = { onInstallPackage(RuntimeInstallScope.ALL) },
                                enabled = !isInstallingRuntime,
                                colors = ButtonDefaults.buttonColors(containerColor = primary),
                                modifier = Modifier.weight(1.25f).testTag("install_runtime_all_button"),
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Install All", fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onInstallPackage(RuntimeInstallScope.LIBRARIES) },
                                enabled = !isInstallingRuntime,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                modifier = Modifier.weight(1f).testTag("install_runtime_libs_button"),
                            ) {
                                Text("Libs Only", color = Color.White, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onInstallPackage(RuntimeInstallScope.ASSETS) },
                                enabled = !isInstallingRuntime,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                modifier = Modifier.weight(1f).testTag("install_runtime_assets_button"),
                            ) {
                                Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color.White)
                                Spacer(Modifier.width(4.dp))
                                Text("Assets", color = Color.White, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onClearLibraries,
                                enabled = !isInstallingRuntime && runtimeSnapshot.totalRuntimeBytes > 0L,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                modifier = Modifier.weight(0.75f).testTag("clear_runtime_libs_button"),
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clean runtime cache", modifier = Modifier.size(16.dp), tint = Color.White)
                            }
                        }

                        // Secondary Actions Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (runtimeSnapshot.hasFullNativeEngine && runtimeSnapshot.hasGameFilesReady) {
                                Button(
                                    onClick = {
                                        showRuntimeCard = false
                                        onStartNativeJvm()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34D399), contentColor = Color.Black),
                                    modifier = Modifier.weight(1.25f).testTag("start_native_jvm_button"),
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Launch", fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { showBuildGuide = true },
                                    border = BorderStroke(1.dp, primary.copy(alpha = 0.5f)),
                                    modifier = Modifier.weight(1.15f).testTag("open_build_guide_button"),
                                ) {
                                    Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(15.dp), tint = primary)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Build Guide", color = Color.White, maxLines = 1)
                                }
                            }
                            OutlinedButton(
                                onClick = { showRuntimeCard = false },
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                modifier = Modifier.weight(1f).testTag("test_controls_button"),
                            ) {
                                Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color.White)
                                Spacer(Modifier.width(4.dp))
                                Text("Controls", color = Color.White, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    if (launchCommand.isNotBlank()) {
                                        clipboardManager.setText(AnnotatedString(launchCommand))
                                        onCopiedMessage("Copied launch command")
                                    }
                                },
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                modifier = Modifier.weight(0.9f).testTag("copy_launch_command_button"),
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
                                Spacer(Modifier.width(4.dp))
                                Text("Cmd", color = Color.White, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onOpenConsole,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                modifier = Modifier.weight(0.85f).testTag("runtime_logs_button"),
                            ) {
                                Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
                                Spacer(Modifier.width(4.dp))
                                Text("Logs", color = Color.White, maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    RoyalNativeBridge.requestExit()
                                    onExit()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFB7185), contentColor = Color.Black),
                                modifier = Modifier.weight(0.75f).testTag("runtime_exit_button"),
                            ) {
                                Text("Exit", fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // Bottom pill during Controls Test Mode
        if (!isLaunching && !showRuntimeCard && !showPauseMenu) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp)
                    .minimumInteractiveComponentSize()
                    .clickable { showRuntimeCard = true },
                shape = RoundedCornerShape(99.dp),
                color = Color(0xAA0B0A12),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
            ) {
                Text(
                    text = "Touch Controls Test Mode • Tap for Runtime Manager",
                    fontSize = 10.sp,
                    color = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }

        // Pause / Game Menu Overlay
        AnimatedVisibility(visible = showPauseMenu, enter = fadeIn(), exit = fadeOut()) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color(0xB8090810)).clickable { showPauseMenu = false },
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xF0161423),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier.widthIn(max = 410.dp).fillMaxWidth(0.84f).clickable(enabled = false) {},
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(instance?.name ?: "Game Menu", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
                            IconButton(onClick = { showPauseMenu = false }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Resume", tint = Color.White)
                            }
                        }
                        Text(
                            text = "${account?.username ?: "Player"} • ${renderer.label} • ${instance?.ramMb ?: 2048} MB RAM",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f),
                        )
                        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = { showPauseMenu = false; showRuntimeCard = true }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Runtime", maxLines = 1)
                            }
                            OutlinedButton(onClick = { showPauseMenu = false; onOpenConsole() }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Logs", maxLines = 1)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = { showPauseMenu = false; onOpenControls() }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Gamepad, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Controls", maxLines = 1)
                            }
                            OutlinedButton(onClick = { showPauseMenu = false; onOpenDoctor() }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Healing, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Doctor", maxLines = 1)
                            }
                        }
                        OutlinedButton(onClick = { showNotesPad = !showNotesPad }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Base Coords & Notes", maxLines = 1)
                        }
                        if (showNotesPad && instance != null) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF1F1D2E),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Base Coords & World Notes", style = MaterialTheme.typography.labelMedium, color = Color.White)
                                    OutlinedTextField(
                                        value = noteDraft,
                                        onValueChange = { noteDraft = it.take(600) },
                                        placeholder = { Text("e.g. Home: 120 64 -450 • Portal: -32 70 88", color = Color(0xFF8C88A8)) },
                                        maxLines = 3,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White,
                                            focusedBorderColor = primary,
                                            unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                                        ),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Button(
                                        onClick = { onSaveWorldNote(instance.id, noteDraft) },
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = ButtonDefaults.buttonColors(containerColor = primary),
                                    ) {
                                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Save Notes")
                                    }
                                }
                            }
                        }
                        OutlinedButton(onClick = { showPauseMenu = false; onOpenSettings() }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Smoothness & JVM Settings")
                        }
                        Button(
                            onClick = onExit,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFB7185), contentColor = Color.Black),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Exit to Launcher", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showBuildGuide) {
        GitHubBuildGuideDialog(
            deviceAbi = runtimeSnapshot.deviceAbi,
            requiredJava = runtimeSnapshot.requiredJavaVersion,
            onCopy = { label, text ->
                clipboardManager.setText(AnnotatedString(text))
                onCopiedMessage("Copied $label")
            },
            onDismiss = { showBuildGuide = false },
        )
    }

    if (showTextInputDialog) {
        AlertDialog(
            onDismissRequest = { showTextInputDialog = false },
            containerColor = Color(0xFF191726),
            title = { Text("Send Text / Chat", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = chatInputDraft,
                    onValueChange = { chatInputDraft = it },
                    placeholder = { Text("Type command or message...", color = Color(0xFF8C88A8)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (chatInputDraft.isNotBlank()) {
                            RoyalNativeBridge.sendText(chatInputDraft + "\n")
                            chatInputDraft = ""
                        }
                        showTextInputDialog = false
                    },
                ) {
                    Text("Send")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTextInputDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun GitHubBuildGuideDialog(
    deviceAbi: String,
    requiredJava: Int,
    onCopy: (label: String, text: String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF191726),
        title = {
            Text(
                text = "GitHub Actions Native Build Guide",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Build APKs straight from your phone without a PC using the workflow included in this project:",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f),
                )
                GuideStep(1, "Push project to your GitHub repo.")
                GuideStep(2, "Open GitHub on mobile → Actions tab → select 'Build Royal Launcher APK (Native Ready)'.")
                GuideStep(3, "Tap 'Run workflow'. Enable 'create_release' to publish updates automatically.")
                GuideStep(4, "To keep APK small, target only '$deviceAbi' and add OpenJDK JRE $requiredJava + LWJGL3/GL4ES (.so) into jniLibs/$deviceAbi/.")
                GuideStep(5, "Bind your compiled JNI launch entry in NativeRuntimeBridge to boot libjvm.so directly.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { onCopy("repo", AppUpdateChecker.DEFAULT_GITHUB_REPO) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Copy Repo", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onCopy("workflow", ".github/workflows/build-royal-native.yml") },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Copy Path", maxLines = 1)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Done", fontWeight = FontWeight.Bold) }
        },
    )
}

@Composable
private fun GuideStep(number: Int, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
            modifier = Modifier.size(20.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(number.toString(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
        }
        Text(text, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
    }
}

@Composable
private fun ComponentBadge(label: String, ready: Boolean) {
    val accent = if (ready) Color(0xFF34D399) else Color(0xFFFBBF24)
    val bg = if (ready) Color(0xFF1A2A26) else Color(0xFF2B241A)
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.38f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = if (ready) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = label,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                color = Color.White,
                maxLines = 1,
            )
        }
    }
}
