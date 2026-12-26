package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.LauncherThemePreset
import com.example.ui.theme.InterFamily
import com.example.ui.screens.ConsoleSettingsScreen
import com.example.ui.screens.ControlsBuilderScreen
import com.example.ui.screens.FileManagerScreen
import com.example.ui.screens.GameLaunchScreen
import com.example.ui.screens.HealthDoctorScreen
import com.example.ui.screens.MicrosoftSignInScreen
import com.example.ui.screens.ModsHubScreen
import com.example.ui.screens.PlayHubScreen
import com.example.ui.screens.ServersScreen
import com.example.ui.screens.SkinsScreen
import com.example.ui.theme.RoyalLauncherTheme
import com.example.viewmodel.LauncherOverlay
import com.example.viewmodel.LauncherTab
import com.example.viewmodel.LauncherViewModel

private data class NavDestination(
    val tab: LauncherTab,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val primaryDestinations = listOf(
    NavDestination(LauncherTab.PLAY, Icons.Rounded.PlayArrow, Icons.Outlined.PlayArrow),
    NavDestination(LauncherTab.MODS, Icons.Rounded.Extension, Icons.Outlined.Extension),
    NavDestination(LauncherTab.SKINS, Icons.Rounded.Face, Icons.Outlined.Face),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: LauncherViewModel = viewModel()
            val prefs by viewModel.prefs.collectAsStateWithLifecycle()
            val themePreset = remember(prefs.themePreset) {
                runCatching { LauncherThemePreset.valueOf(prefs.themePreset) }
                    .getOrDefault(LauncherThemePreset.ROYAL_OBSIDIAN)
            }
            RoyalLauncherTheme(themePreset = themePreset) {
                RoyalLauncherApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun RoyalLauncherApp(
    viewModel: LauncherViewModel,
) {
    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val activeOverlay by viewModel.activeOverlay.collectAsStateWithLifecycle()
    val instances by viewModel.instances.collectAsStateWithLifecycle()
    val activeInstance by viewModel.activeInstance.collectAsStateWithLifecycle()
    val allMods by viewModel.allMods.collectAsStateWithLifecycle()
    val activeMods by viewModel.activeMods.collectAsStateWithLifecycle()
    val skins by viewModel.skins.collectAsStateWithLifecycle()
    val activeSkin by viewModel.activeSkin.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val activeAccount by viewModel.activeAccount.collectAsStateWithLifecycle()
    val controlLayouts by viewModel.controlLayouts.collectAsStateWithLifecycle()
    val activeControlLayout by viewModel.activeControlLayout.collectAsStateWithLifecycle()
    val servers by viewModel.servers.collectAsStateWithLifecycle()
    val pingingIds by viewModel.pingingServerIds.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val oauthState by viewModel.oauthState.collectAsStateWithLifecycle()
    val isLaunching by viewModel.isLaunching.collectAsStateWithLifecycle()
    val mojangVersions by viewModel.mojangVersions.collectAsStateWithLifecycle()
    val isLoadingVersions by viewModel.isLoadingVersions.collectAsStateWithLifecycle()
    val isFetchingOnlineSkin by viewModel.isFetchingOnlineSkin.collectAsStateWithLifecycle()
    val fileRefreshTick by viewModel.fileRefreshTick.collectAsStateWithLifecycle()
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val runtimeSnapshot by viewModel.runtimeSnapshot.collectAsStateWithLifecycle()
    val runtimeProgress by viewModel.runtimeProgress.collectAsStateWithLifecycle()
    val isInstallingRuntime by viewModel.isInstallingRuntime.collectAsStateWithLifecycle()

    // Modrinth state
    val modContentType by viewModel.modContentType.collectAsStateWithLifecycle()
    val modSearchQuery by viewModel.modSearchQuery.collectAsStateWithLifecycle()
    val modSort by viewModel.modSort.collectAsStateWithLifecycle()
    val modLoaderFilter by viewModel.modLoaderFilter.collectAsStateWithLifecycle()
    val matchActiveVersionOnly by viewModel.matchActiveVersionOnly.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val isSearchingMods by viewModel.isSearchingMods.collectAsStateWithLifecycle()
    val modSearchError by viewModel.modSearchError.collectAsStateWithLifecycle()
    val downloadProgress by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val fallbackDialog by viewModel.fallbackDialog.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }

    BackHandler(enabled = activeOverlay != LauncherOverlay.NONE || currentTab != LauncherTab.PLAY) {
        if (activeOverlay != LauncherOverlay.NONE) viewModel.closeOverlay() else viewModel.selectTab(LauncherTab.PLAY)
    }

    val isLandscapeFullscreen = activeOverlay == LauncherOverlay.CONTROLS || activeOverlay == LauncherOverlay.GAME

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp
        val showPrimaryNav = activeOverlay == LauncherOverlay.NONE

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = if (isLandscapeFullscreen) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showPrimaryNav && !useNavigationRail) {
                    Column {
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 1.dp)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            tonalElevation = 0.dp,
                        ) {
                            primaryDestinations.forEach { dest ->
                                val selected = currentTab == dest.tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(dest.tab) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.tab.label,
                                            modifier = Modifier.size(if (selected) 26.dp else 24.dp),
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = dest.tab.label,
                                            fontFamily = InterFamily,
                                            fontWeight = if (selected) FontWeight.Black else FontWeight.Bold,
                                            fontSize = 13.sp,
                                            letterSpacing = 0.1.sp,
                                            maxLines = 1,
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color.White,
                                        selectedTextColor = Color.White,
                                        indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                        unselectedIconColor = Color(0xFF9A98AD),
                                        unselectedTextColor = Color(0xFF9A98AD),
                                    ),
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (showPrimaryNav && useNavigationRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)) {
                        primaryDestinations.forEach { dest ->
                            val selected = currentTab == dest.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.tab.label,
                                        modifier = Modifier.size(if (selected) 26.dp else 24.dp),
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.tab.label,
                                        fontFamily = InterFamily,
                                        fontWeight = if (selected) FontWeight.Black else FontWeight.Bold,
                                        fontSize = 13.sp,
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = Color.White,
                                    selectedTextColor = Color.White,
                                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                    unselectedIconColor = Color(0xFF9A98AD),
                                    unselectedTextColor = Color(0xFF9A98AD),
                                ),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    Crossfade(
                        targetState = if (activeOverlay != LauncherOverlay.NONE) activeOverlay else currentTab,
                        animationSpec = tween(220),
                        label = "royal_nav_crossfade",
                    ) { destination ->
                        when (destination) {
                            LauncherOverlay.GAME -> GameLaunchScreen(
                                instance = activeInstance,
                                account = activeAccount,
                                activeLayout = activeControlLayout,
                                prefs = prefs,
                                enabledModsCount = activeMods.count { it.isEnabled },
                                isLaunching = isLaunching,
                                runtimeSnapshot = runtimeSnapshot,
                                runtimeProgress = runtimeProgress,
                                isInstallingRuntime = isInstallingRuntime,
                                launchCommand = activeInstance?.let {
                                    viewModel.buildLaunchCommand(
                                        instance = it,
                                        playerName = activeAccount?.username ?: prefs.playerName,
                                        serverAddress = prefs.selectedServerAddress,
                                    )
                                }.orEmpty(),
                                onExit = viewModel::closeOverlay,
                                onInstallPackage = viewModel::installInstancePackage,
                                onCancelInstall = viewModel::cancelRuntimeInstall,
                                onClearLibraries = viewModel::clearRuntimeLibraryCache,
                                onOpenControls = { viewModel.openOverlay(LauncherOverlay.CONTROLS) },
                                onOpenConsole = { viewModel.openOverlay(LauncherOverlay.CONSOLE) },
                                onOpenSettings = { viewModel.openOverlay(LauncherOverlay.JVM) },
                                onOpenDoctor = { viewModel.openOverlay(LauncherOverlay.DOCTOR) },
                                onPlaytimeTick = viewModel::recordPlaytimeTick,
                                onSaveWorldNote = viewModel::saveWorldNote,
                                onStartNativeJvm = viewModel::startNativeJvm,
                                onCopiedMessage = viewModel::emitMessage,
                            )

                            LauncherOverlay.MS_LOGIN -> MicrosoftSignInScreen(
                                savedClientId = prefs.microsoftClientId,
                                oauthState = oauthState,
                                onBack = viewModel::closeOverlay,
                                onAuthCodeCaptured = viewModel::completeMicrosoftWebViewCode,
                                onCancelOAuth = viewModel::cancelMicrosoftOAuth,
                                onMessage = viewModel::emitMessage,
                            )

                            LauncherOverlay.DOCTOR -> HealthDoctorScreen(
                                activeInstance = activeInstance,
                                activeMods = activeMods,
                                activeAccount = activeAccount,
                                activeSkin = activeSkin,
                                activeControlLayout = activeControlLayout,
                                prefs = prefs,
                                deviceMaxRamMb = viewModel.deviceMaxRamMb,
                                onBack = viewModel::closeOverlay,
                                onFixAll = viewModel::runDoctorFixAll,
                                onRunSingleFix = viewModel::runDoctorFix,
                            )

                            LauncherOverlay.CONTROLS -> ControlsBuilderScreen(
                                layouts = controlLayouts,
                                activeLayout = activeControlLayout,
                                lowLatencyInput = prefs.lowLatencyInput,
                                onBack = viewModel::closeOverlay,
                                onSelectLayout = viewModel::selectControlLayout,
                                onSaveLayout = viewModel::saveControlLayout,
                                onDeleteLayout = viewModel::deleteControlLayout,
                                onImportPojavJson = viewModel::importControlJson,
                                onExportPojavJson = viewModel::exportControlJson,
                            )

                            LauncherOverlay.FILES -> FileManagerScreen(
                                activeInstance = activeInstance,
                                refreshTick = fileRefreshTick,
                                getFolderFiles = viewModel::getFolderFiles,
                                onBack = viewModel::closeOverlay,
                                onImportFile = viewModel::importFileToFolder,
                                onDeleteFile = viewModel::deleteManagedFile,
                                onClearCache = viewModel::clearLauncherCache,
                            )

                            LauncherOverlay.SERVERS -> ServersScreen(
                                servers = servers,
                                pingingIds = pingingIds,
                                selectedServerAddress = prefs.selectedServerAddress,
                                onBack = viewModel::closeOverlay,
                                onPingServer = viewModel::pingServer,
                                onPingAll = viewModel::pingAllServers,
                                onSelectTargetServer = viewModel::selectTargetServer,
                                onSaveServer = viewModel::addOrUpdateServer,
                                onDeleteServer = viewModel::deleteServer,
                                onCopiedMessage = viewModel::emitMessage,
                            )

                            LauncherOverlay.CONSOLE,
                            LauncherOverlay.JVM,
                            LauncherOverlay.BACKUPS -> ConsoleSettingsScreen(
                                overlay = destination as LauncherOverlay,
                                logs = logs,
                                prefs = prefs,
                                activeInstance = activeInstance,
                                instances = instances,
                                allMods = allMods,
                                deviceMaxRamMb = viewModel.deviceMaxRamMb,
                                launchCommandBuilder = viewModel::buildLaunchCommand,
                                onBack = viewModel::closeOverlay,
                                onClearLogs = viewModel::clearLogs,
                                onApplyPreset = viewModel::applyFpsPreset,
                                onSaveTuning = viewModel::updateInstanceTuning,
                                onSaveSmoothness = viewModel::updateSmoothnessOptions,
                                onUpdateBackground = viewModel::updateBackgroundSettings,
                                onClearCache = viewModel::clearLauncherCache,
                                onSelectInstance = viewModel::selectInstance,
                                onDuplicateInstance = viewModel::duplicateInstance,
                                onDeleteInstance = viewModel::deleteInstance,
                                onExportBackup = viewModel::exportBackup,
                                onCopiedMessage = viewModel::emitMessage,
                            )

                            LauncherTab.PLAY -> PlayHubScreen(
                                activeAccount = activeAccount,
                                accounts = accounts,
                                activeInstance = activeInstance,
                                instances = instances,
                                activeMods = activeMods,
                                activeSkin = activeSkin,
                                prefs = prefs,
                                isLaunching = isLaunching,
                                runtimeProgress = runtimeProgress,
                                isInstallingRuntime = isInstallingRuntime,
                                mojangVersions = mojangVersions,
                                isLoadingVersions = isLoadingVersions,
                                showSnapshots = prefs.showSnapshots,
                                deviceMaxRamMb = viewModel.deviceMaxRamMb,
                                onSelectAccount = viewModel::selectAccount,
                                onCreateLocalAccount = viewModel::createLocalAccount,
                                onDeleteAccount = viewModel::deleteAccount,
                                onSelectTheme = viewModel::setThemePreset,
                                onSelectWallpaper = viewModel::setWallpaperPreset,
                                onUploadCustomWallpaper = viewModel::importCustomWallpaper,
                                onClearCustomWallpaper = viewModel::clearCustomWallpaper,
                                onUpdateBackground = viewModel::updateBackgroundSettings,
                                onSelectInstance = viewModel::selectInstance,
                                onLaunchClick = viewModel::launchActiveInstance,
                                onCancelDownload = viewModel::cancelRuntimeInstall,
                                onOpenOverlay = viewModel::openOverlay,
                                onToggleSnapshots = viewModel::fetchVersions,
                                onCreateInstance = viewModel::createInstance,
                                onUpdateInstance = viewModel::updateInstance,
                                onDuplicateInstance = viewModel::duplicateInstance,
                                onDeleteInstance = viewModel::deleteInstance,
                                onCheckForUpdate = { viewModel.checkForAppUpdate(silent = false) },
                                onMessage = viewModel::emitMessage,
                            )

                            LauncherTab.MODS -> ModsHubScreen(
                                activeInstance = activeInstance,
                                installedMods = activeMods,
                                contentType = modContentType,
                                searchQuery = modSearchQuery,
                                sortOption = modSort,
                                loaderFilter = modLoaderFilter,
                                matchActiveVersionOnly = matchActiveVersionOnly,
                                searchResults = searchResults,
                                isSearching = isSearchingMods,
                                searchError = modSearchError,
                                downloadProgress = downloadProgress,
                                fallbackDialog = fallbackDialog,
                                onContentTypeChange = viewModel::updateModContentType,
                                onSearchQueryChange = viewModel::updateModSearchQuery,
                                onSortChange = viewModel::updateModSort,
                                onLoaderFilterChange = viewModel::updateModLoaderFilter,
                                onToggleMatchVersion = viewModel::toggleMatchActiveVersion,
                                onRetrySearch = viewModel::retryModSearch,
                                onDownloadMod = { viewModel.downloadMod(it) },
                                onConfirmFallback = viewModel::confirmFallbackDownload,
                                onDismissFallback = viewModel::dismissFallbackDialog,
                                onImportLocalJar = viewModel::importLocalJar,
                                onOpenFiles = { viewModel.openOverlay(LauncherOverlay.FILES) },
                                onInstallBoostPack = viewModel::installBoostPack,
                                onToggleModEnabled = viewModel::toggleModEnabled,
                                onDeleteMod = viewModel::deleteMod,
                            )

                            LauncherTab.SKINS -> SkinsScreen(
                                skins = skins,
                                activeSkin = activeSkin,
                                isFetchingOnline = isFetchingOnlineSkin,
                                onSelectSkin = viewModel::selectSkin,
                                onImportSkin = viewModel::importSkin,
                                onFetchOnlineSkin = viewModel::fetchOnlineSkin,
                                onUpdateModelType = viewModel::updateSkinModel,
                                onDeleteSkin = viewModel::deleteSkin,
                            )
                        }
                    }
                }
            }
        }
    }

    val update = availableUpdate
    if (update != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissUpdateDialog(update.latestTag) },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = "Update Available (${update.latestTag})",
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = update.notes.take(450),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.triggerUpdateDownload(update)
                        viewModel.dismissUpdateDialog(update.latestTag)
                    },
                ) {
                    Text(
                        text = if (update.apkDownloadUrl != null) "Download APK" else "Open Release",
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissUpdateDialog(update.latestTag) }) {
                    Text("Later")
                }
            },
        )
    }
}
