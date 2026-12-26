package com.example.viewmodel

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AccountEntity
import com.example.data.local.ConsoleLogEntity
import com.example.data.local.ControlButtonSpec
import com.example.data.local.ControlLayoutEntity
import com.example.data.local.ControlLayoutSerializer
import com.example.data.local.FpsPreset
import com.example.data.local.InstalledModEntity
import com.example.data.local.InstanceEntity
import com.example.data.local.LauncherPrefs
import com.example.data.local.LoaderType
import com.example.data.local.LogLevel
import com.example.data.local.ModrinthContentType
import com.example.data.local.PlayerSkinEntity
import com.example.data.local.RendererBackend
import com.example.data.local.ServerEntryEntity
import com.example.data.local.SkinModelType
import com.example.data.network.ModrinthProjectHit
import com.example.data.network.ModrinthVersionDto
import com.example.data.network.MojangVersionSummary
import com.example.data.repository.LauncherRepository
import com.example.data.local.LauncherWallpaperPreset
import com.example.data.network.AppUpdateChecker
import com.example.data.network.AppUpdateInfo
import com.example.data.network.UpdateCheckResult
import com.example.data.repository.ModDownloadOutcome
import com.example.data.runtime.NativeLaunchResult
import com.example.data.runtime.RoyalNativeBridge
import com.example.data.runtime.RuntimeEngineManager
import com.example.data.runtime.RuntimeInstallProgress
import com.example.data.runtime.RuntimeInstallScope
import com.example.data.runtime.RuntimeSnapshot
import com.example.ui.screens.CreateInstanceRequest
import com.example.ui.screens.EditInstanceRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.example.data.local.LauncherThemePreset
import com.example.data.network.MicrosoftAuthService
import com.example.data.network.TokenPollResult
import java.io.File
import java.util.UUID

enum class LauncherTab(val label: String) {
    PLAY("Play"),
    MODS("Mods"),
    SKINS("Skins"),
}

enum class LauncherOverlay(val title: String) {
    NONE(""),
    GAME("Game Runtime"),
    MS_LOGIN("Microsoft Sign In"),
    DOCTOR("Health Doctor"),
    SERVERS("Servers"),
    CONTROLS("Controls Builder"),
    FILES("File Manager"),
    JVM("Settings & Smoothness"),
    CONSOLE("Console Logs"),
    BACKUPS("Instances & Backups"),
}

sealed class MicrosoftOAuthState {
    data object Idle : MicrosoftOAuthState()
    data object RequestingCode : MicrosoftOAuthState()
    data class AwaitingUser(val userCode: String, val verificationUri: String, val statusText: String = "Waiting for browser approval...") : MicrosoftOAuthState()
    data object ExchangingToken : MicrosoftOAuthState()
    data class Success(val username: String) : MicrosoftOAuthState()
    data class Error(val message: String) : MicrosoftOAuthState()
}

enum class ModSortOption(val label: String, val apiIndex: String) {
    DOWNLOADS("Top Downloads", "downloads"),
    RELEVANCE("Relevance", "relevance"),
    UPDATED("Recently Updated", "updated"),
    NEWEST("Newest", "newest"),
}

data class FallbackModDialogState(
    val project: ModrinthProjectHit,
    val contentType: ModrinthContentType,
    val fallbackVersion: ModrinthVersionDto,
)

class LauncherViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = LauncherRepository(application)
    private val runtimeManager = RuntimeEngineManager(application)

    val deviceMaxRamMb: Int = run {
        val am = application.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(info)
        val totalMb = (info.totalMem / (1024L * 1024L)).toInt()
        ((totalMb * 0.6f).toInt() / 256 * 256).coerceIn(2048, 8192)
    }

    val instances: StateFlow<List<InstanceEntity>> = repository.instancesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allMods: StateFlow<List<InstalledModEntity>> = repository.allModsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val skins: StateFlow<List<PlayerSkinEntity>> = repository.skinsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val accounts: StateFlow<List<AccountEntity>> = repository.accountsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val controlLayouts: StateFlow<List<ControlLayoutEntity>> = repository.controlLayoutsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val servers: StateFlow<List<ServerEntryEntity>> = repository.serversFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val logs: StateFlow<List<ConsoleLogEntity>> = repository.logsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val prefs: StateFlow<LauncherPrefs> = repository.prefsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LauncherPrefs())

    val activeInstance: StateFlow<InstanceEntity?> = combine(instances, prefs) { list, p ->
        list.firstOrNull { it.id == p.activeInstanceId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeMods: StateFlow<List<InstalledModEntity>> = combine(allMods, activeInstance) { mods, inst ->
        if (inst == null) emptyList() else mods.filter { it.instanceId == inst.id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeSkin: StateFlow<PlayerSkinEntity?> = combine(skins) { arr ->
        val list = arr.first()
        list.firstOrNull { it.isActive } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeAccount: StateFlow<AccountEntity?> = combine(accounts) { arr ->
        val list = arr.first()
        list.firstOrNull { it.isActive } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeControlLayout: StateFlow<ControlLayoutEntity?> = combine(controlLayouts) { arr ->
        val list = arr.first()
        list.firstOrNull { it.isActive } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Navigation & UI state
    private val _currentTab = MutableStateFlow(LauncherTab.PLAY)
    val currentTab: StateFlow<LauncherTab> = _currentTab.asStateFlow()

    private val _activeOverlay = MutableStateFlow(LauncherOverlay.NONE)
    val activeOverlay: StateFlow<LauncherOverlay> = _activeOverlay.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    // Launch state
    private val _isLaunching = MutableStateFlow(false)
    val isLaunching: StateFlow<Boolean> = _isLaunching.asStateFlow()

    // Mojang Versions
    private val _mojangVersions = MutableStateFlow<List<MojangVersionSummary>>(emptyList())
    val mojangVersions: StateFlow<List<MojangVersionSummary>> = _mojangVersions.asStateFlow()

    private val _isLoadingVersions = MutableStateFlow(false)
    val isLoadingVersions: StateFlow<Boolean> = _isLoadingVersions.asStateFlow()

    // Modrinth Explore state (now supports Mods, Resource Packs, Shaders, Modpacks, Data Packs!)
    private val _modContentType = MutableStateFlow(ModrinthContentType.MOD)
    val modContentType: StateFlow<ModrinthContentType> = _modContentType.asStateFlow()

    private val _modSearchQuery = MutableStateFlow("")
    val modSearchQuery: StateFlow<String> = _modSearchQuery.asStateFlow()

    private val _modSort = MutableStateFlow(ModSortOption.DOWNLOADS)
    val modSort: StateFlow<ModSortOption> = _modSort.asStateFlow()

    private val _modLoaderFilter = MutableStateFlow<LoaderType?>(LoaderType.FABRIC)
    val modLoaderFilter: StateFlow<LoaderType?> = _modLoaderFilter.asStateFlow()

    private val _matchActiveVersionOnly = MutableStateFlow(false)
    val matchActiveVersionOnly: StateFlow<Boolean> = _matchActiveVersionOnly.asStateFlow()

    private val _searchResults = MutableStateFlow<List<ModrinthProjectHit>>(emptyList())
    val searchResults: StateFlow<List<ModrinthProjectHit>> = _searchResults.asStateFlow()

    private val _isSearchingMods = MutableStateFlow(false)
    val isSearchingMods: StateFlow<Boolean> = _isSearchingMods.asStateFlow()

    private val _modSearchError = MutableStateFlow<String?>(null)
    val modSearchError: StateFlow<String?> = _modSearchError.asStateFlow()

    private val _downloadProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val downloadProgress: StateFlow<Map<String, Float>> = _downloadProgress.asStateFlow()

    private val _fallbackDialog = MutableStateFlow<FallbackModDialogState?>(null)
    val fallbackDialog: StateFlow<FallbackModDialogState?> = _fallbackDialog.asStateFlow()

    // Online Skin Download state
    private val _isFetchingOnlineSkin = MutableStateFlow(false)
    val isFetchingOnlineSkin: StateFlow<Boolean> = _isFetchingOnlineSkin.asStateFlow()

    // Microsoft OAuth Device Code flow state
    private val _oauthState = MutableStateFlow<MicrosoftOAuthState>(MicrosoftOAuthState.Idle)
    val oauthState: StateFlow<MicrosoftOAuthState> = _oauthState.asStateFlow()
    private var oauthJob: Job? = null

    // Servers pinging state
    private val _pingingServerIds = MutableStateFlow<Set<String>>(emptySet())
    val pingingServerIds: StateFlow<Set<String>> = _pingingServerIds.asStateFlow()

    // File Manager trigger counter to refresh UI on changes
    private val _fileRefreshTick = MutableStateFlow(0)
    val fileRefreshTick: StateFlow<Int> = _fileRefreshTick.asStateFlow()

    // In-App Auto-Update state
    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _updateStatusMessage = MutableStateFlow<String?>(null)
    val updateStatusMessage: StateFlow<String?> = _updateStatusMessage.asStateFlow()

    // Built-in Runtime & Library Manager state
    private val _runtimeSnapshot = MutableStateFlow(RuntimeSnapshot())
    val runtimeSnapshot: StateFlow<RuntimeSnapshot> = _runtimeSnapshot.asStateFlow()

    private val _runtimeProgress = MutableStateFlow<RuntimeInstallProgress?>(null)
    val runtimeProgress: StateFlow<RuntimeInstallProgress?> = _runtimeProgress.asStateFlow()

    private val _isInstallingRuntime = MutableStateFlow(false)
    val isInstallingRuntime: StateFlow<Boolean> = _isInstallingRuntime.asStateFlow()

    private var runtimeJob: Job? = null
    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            RoyalNativeBridge.addLogListener { line ->
                viewModelScope.launch {
                    val lvl = when {
                        line.contains("error", ignoreCase = true) || line.contains("exception", ignoreCase = true) -> LogLevel.ERROR
                        line.contains("warn", ignoreCase = true) -> LogLevel.WARN
                        else -> LogLevel.INFO
                    }
                    repository.addLog(lvl, "GAME", line)
                }
            }
            RoyalNativeBridge.addExitListener { code ->
                viewModelScope.launch {
                    val lvl = if (code == 0) LogLevel.INFO else LogLevel.ERROR
                    repository.addLog(lvl, "GAME", "Minecraft process exited with code $code")
                }
            }
            repository.initializeDefaults()
            val initialPrefs = prefs.value
            if (initialPrefs.autoCleanCache) {
                repository.clearCache()
            }
            if (initialPrefs.preloadAssets) {
                activeInstance.value?.let { repository.preloadInstanceWorkspace(it.id) }
            }
            loadModrinthResults(immediate = true)
            fetchVersions(includeSnapshots = false)
            checkForAppUpdate(silent = true)
        }
    }

    fun selectTab(tab: LauncherTab) {
        _activeOverlay.value = LauncherOverlay.NONE
        _currentTab.value = tab
    }

    fun openOverlay(overlay: LauncherOverlay) {
        _activeOverlay.value = overlay
    }

    fun closeOverlay() {
        _activeOverlay.value = LauncherOverlay.NONE
    }

    // --- Accounts (Offline + Real Microsoft OAuth Device Code Flow) ---

    fun createLocalAccount(username: String) {
        viewModelScope.launch {
            runCatching {
                repository.createLocalAccount(username)
            }.onSuccess { acc ->
                _fileRefreshTick.value++
                emitMessage("Offline '${acc.username}' ready • skin synced!")
            }.onFailure { err ->
                emitMessage(err.localizedMessage ?: "Could not create account")
            }
        }
    }

    fun completeMicrosoftWebViewCode(clientId: String, code: String) {
        val effectiveClientId = clientId.trim().ifBlank { MicrosoftAuthService.DEFAULT_MINECRAFT_CLIENT_ID }
        oauthJob?.cancel()
        oauthJob = viewModelScope.launch {
            if (clientId.isNotBlank()) {
                repository.preferences.setMicrosoftClientId(effectiveClientId)
            }
            _oauthState.value = MicrosoftOAuthState.ExchangingToken
            runCatching {
                val mcProfile = MicrosoftAuthService.exchangeAuthCodeForMinecraft(effectiveClientId, code)
                val saved = repository.saveAuthenticatedMicrosoftAccount(
                    uuid = mcProfile.uuid,
                    username = mcProfile.username,
                    skinUrl = mcProfile.skinUrl,
                    skinVariant = mcProfile.skinVariant,
                )
                repository.preferences.saveAccountAccessToken(saved.id, mcProfile.accessToken)
                _oauthState.value = MicrosoftOAuthState.Success(saved.username)
                _fileRefreshTick.value++
                _activeOverlay.value = LauncherOverlay.NONE
                emitMessage("Signed in as ${saved.username} via Microsoft!")
            }.onFailure { err ->
                _oauthState.value = MicrosoftOAuthState.Error(err.localizedMessage ?: "Microsoft login failed.")
            }
        }
    }

    fun startMicrosoftDeviceLogin(clientId: String) {
        val cleanId = clientId.trim()
        if (cleanId.isBlank()) {
            _oauthState.value = MicrosoftOAuthState.Error(
                "Enter a Mojang-approved Azure AD Client ID first (Microsoft blocks password login)."
            )
            return
        }
        oauthJob?.cancel()
        oauthJob = viewModelScope.launch {
            repository.preferences.setMicrosoftClientId(cleanId)
            _oauthState.value = MicrosoftOAuthState.RequestingCode
            runCatching {
                val dc = MicrosoftAuthService.requestDeviceCode(cleanId)
                _oauthState.value = MicrosoftOAuthState.AwaitingUser(
                    userCode = dc.userCode,
                    verificationUri = dc.verificationUri,
                )
                var interval = dc.intervalSec
                val deadline = System.currentTimeMillis() + (dc.expiresIn * 1000L)
                var msAccessToken: String? = null
                while (System.currentTimeMillis() < deadline && msAccessToken == null) {
                    delay(interval * 1000L)
                    when (val res = MicrosoftAuthService.pollForMicrosoftToken(cleanId, dc.deviceCode, interval)) {
                        is TokenPollResult.Success -> msAccessToken = res.accessToken
                        TokenPollResult.Pending -> Unit
                        is TokenPollResult.SlowDown -> interval = res.nextIntervalSec
                        is TokenPollResult.Error -> throw IllegalStateException(res.message)
                    }
                }
                val token = msAccessToken ?: throw IllegalStateException("Device login timed out.")
                _oauthState.value = MicrosoftOAuthState.ExchangingToken
                val mcProfile = MicrosoftAuthService.exchangeMicrosoftTokenForMinecraft(token)
                val saved = repository.saveAuthenticatedMicrosoftAccount(
                    uuid = mcProfile.uuid,
                    username = mcProfile.username,
                    skinUrl = mcProfile.skinUrl,
                    skinVariant = mcProfile.skinVariant,
                )
                repository.preferences.saveAccountAccessToken(saved.id, mcProfile.accessToken)
                _oauthState.value = MicrosoftOAuthState.Success(saved.username)
                _fileRefreshTick.value++
                emitMessage("Signed in as ${saved.username} via Microsoft!")
            }.onFailure { err ->
                _oauthState.value = MicrosoftOAuthState.Error(err.localizedMessage ?: "Microsoft sign-in failed.")
            }
        }
    }

    fun cancelMicrosoftOAuth() {
        oauthJob?.cancel()
        _oauthState.value = MicrosoftOAuthState.Idle
    }

    fun addMicrosoftAccount(username: String) {
        viewModelScope.launch {
            runCatching {
                repository.addMicrosoftAccount(username)
            }.onSuccess { acc ->
                _fileRefreshTick.value++
                emitMessage("Linked profile '${acc.username}' • skin synced!")
            }.onFailure { err ->
                emitMessage(err.localizedMessage ?: "Could not add account")
            }
        }
    }

    fun selectAccount(account: AccountEntity) {
        viewModelScope.launch {
            repository.selectAccount(account)
            if (account.skinFilePath.isNullOrBlank()) {
                repository.syncAccountSkin(account)
            }
            emitMessage("Signed in as ${account.username}")
        }
    }

    fun deleteAccount(account: AccountEntity) {
        viewModelScope.launch {
            repository.deleteAccount(account)
            repository.preferences.removeAccountAccessToken(account.id)
            val next = accounts.value.firstOrNull { it.id != account.id }
            if (next != null) {
                repository.selectAccount(next)
            } else {
                repository.preferences.setPlayerName("Player")
            }
            emitMessage("Removed '${account.username}'")
        }
    }

    // --- Custom Controls Builder ---

    fun saveControlLayout(layoutId: String?, name: String, buttons: List<ControlButtonSpec>) {
        viewModelScope.launch {
            repository.saveControlLayout(layoutId, name, buttons)
            emitMessage("Saved layout '$name'")
        }
    }

    fun selectControlLayout(layout: ControlLayoutEntity) {
        viewModelScope.launch {
            repository.setActiveControlLayout(layout.id)
            emitMessage("Active controls: ${layout.name}")
        }
    }

    fun deleteControlLayout(layout: ControlLayoutEntity) {
        viewModelScope.launch {
            if (controlLayouts.value.size <= 1) {
                emitMessage("Keep at least one control preset.")
                return@launch
            }
            repository.deleteControlLayout(layout.id)
            val next = controlLayouts.value.firstOrNull { it.id != layout.id }
            if (next != null) repository.setActiveControlLayout(next.id)
            emitMessage("Deleted '${layout.name}'")
        }
    }

    fun importControlJson(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val raw = getApplication<Application>().contentResolver.openInputStream(uri)
                    ?.bufferedReader()?.use { it.readText() }
                    ?: throw IllegalStateException("Cannot read JSON file.")
                val parsed = ControlLayoutSerializer.decode(raw)
                repository.saveControlLayout(null, "Imported Pojav", parsed)
            }.onSuccess {
                emitMessage("Imported controlmap '${it.name}'")
            }.onFailure {
                emitMessage("Invalid control JSON: ${it.localizedMessage}")
            }
        }
    }

    fun exportControlJson(uri: Uri, buttons: List<ControlButtonSpec>) {
        viewModelScope.launch {
            runCatching {
                val json = ControlLayoutSerializer.exportToPojavJson(buttons)
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use {
                    it.write(json.toByteArray(Charsets.UTF_8))
                } ?: throw IllegalStateException("Cannot write JSON file.")
            }.onSuccess {
                emitMessage("Exported Pojav controlmap JSON!")
            }.onFailure {
                emitMessage("Export failed: ${it.localizedMessage}")
            }
        }
    }

    // --- Instances ---

    fun selectInstance(instanceId: String) {
        viewModelScope.launch {
            repository.setActiveInstance(instanceId)
            val inst = instances.value.firstOrNull { it.id == instanceId }
            if (inst != null) {
                if (prefs.value.preloadAssets) {
                    repository.preloadInstanceWorkspace(inst.id)
                }
                val loader = LoaderType.entries.firstOrNull { it.name == inst.loaderType }
                if (loader != null && loader != LoaderType.VANILLA) {
                    _modLoaderFilter.value = loader
                }
                emitMessage("Switched to ${inst.name}")
            }
        }
    }

    fun fetchVersions(includeSnapshots: Boolean) {
        viewModelScope.launch {
            repository.preferences.setShowSnapshots(includeSnapshots)
            _isLoadingVersions.value = true
            runCatching {
                repository.fetchMojangVersions(includeSnapshots)
            }.onSuccess { list ->
                _mojangVersions.value = list
            }.onFailure { err ->
                repository.addLog(LogLevel.WARN, "MOJANG", "Version feed unavailable: ${err.localizedMessage}")
            }
            _isLoadingVersions.value = false
        }
    }

    fun createInstance(request: CreateInstanceRequest) {
        viewModelScope.launch {
            val loaderVersion = when {
                request.loaderVersionOverride.isNotBlank() -> request.loaderVersionOverride
                request.loader == LoaderType.FABRIC -> repository.fetchFabricLoaderVersion(request.mcVersion)
                request.loader == LoaderType.VANILLA -> "vanilla"
                else -> "recommended"
            }
            val created = repository.createInstance(
                name = request.name,
                mcVersion = request.mcVersion,
                loaderType = request.loader,
                loaderVersion = loaderVersion,
                ramMb = request.ramMb,
                preset = request.preset,
                customJvmArgs = request.customJvmArgs,
            )
            repository.preferences.setInstanceMeta(
                instanceId = created.id,
                iconKey = request.iconKey,
                categoryTag = request.categoryTag,
                javaRuntime = request.javaRuntime,
                renderer = request.rendererBackend.name,
            )
            if (request.notes.isNotBlank()) {
                repository.preferences.setWorldNote(created.id, request.notes)
            }
            if (request.resolutionScalePct != null || request.rendererBackend.name != prefs.value.renderer) {
                repository.preferences.setRendererAndScale(
                    renderer = request.rendererBackend.name,
                    resolutionScalePct = request.resolutionScalePct,
                )
            }
            emitMessage("Created ${created.name} (${created.mcVersion})")

            if (request.autoInstallBoostPack && request.loader != LoaderType.VANILLA) {
                installBoostPackInternal(created)
            }
            if (request.launchAfterCreate) {
                delay(180L)
                launchActiveInstance()
            }
        }
    }

    fun updateInstance(request: EditInstanceRequest) {
        viewModelScope.launch {
            val loaderVersion = when {
                request.loaderVersionOverride.isNotBlank() -> request.loaderVersionOverride
                request.loader == LoaderType.FABRIC && request.instance.mcVersion != request.mcVersion ->
                    repository.fetchFabricLoaderVersion(request.mcVersion)
                request.loader == LoaderType.VANILLA -> "vanilla"
                else -> request.instance.loaderVersion
            }
            val updated = repository.updateInstanceFull(
                instance = request.instance,
                name = request.name,
                mcVersion = request.mcVersion,
                loaderType = request.loader,
                loaderVersion = loaderVersion,
                ramMb = request.ramMb,
                jvmArgs = request.customJvmArgs,
                preset = request.preset,
            )
            repository.preferences.setInstanceMeta(
                instanceId = updated.id,
                iconKey = "cube",
                categoryTag = "",
                javaRuntime = request.javaRuntime,
                renderer = prefs.value.renderer,
            )
            repository.preferences.setWorldNote(updated.id, request.notes)
            emitMessage("Saved ${updated.name}")
        }
    }

    fun duplicateInstance(instance: InstanceEntity) {
        viewModelScope.launch {
            val copy = repository.duplicateInstance(instance)
            emitMessage("Duplicated as ${copy.name}")
        }
    }

    fun deleteInstance(instance: InstanceEntity) {
        viewModelScope.launch {
            val next = instances.value.firstOrNull { it.id != instance.id }
            repository.deleteInstance(instance)
            if (next != null) {
                repository.setActiveInstance(next.id)
            } else {
                repository.setActiveInstance("")
            }
            emitMessage("Permanently deleted ${instance.name}")
        }
    }

    // --- Launch Pre-Flight -> Guaranteed Zero-Error Landscape Runtime Stage ---

    fun launchActiveInstance() {
        val instance = activeInstance.value ?: instances.value.firstOrNull()
        if (instance == null) {
            emitMessage("Create an instance first (+ button above PLAY)")
            return
        }
        if (_isLaunching.value || _isInstallingRuntime.value) return
        viewModelScope.launch {
            _isLaunching.value = true
            var shouldOpenRuntimeWindow = false
            try {
                val acc = activeAccount.value
                val player = acc?.username ?: prefs.value.playerName
                val uuid = acc?.uuid ?: offlineUuid(player)
                val enabledMods = activeMods.value.filter { it.isEnabled }
                val ctrl = activeControlLayout.value
                val p = prefs.value

                val cmd = buildLaunchCommand(instance, player, p.selectedServerAddress)
                runCatching { repository.stageLaunchFiles(instance, p, cmd, ctrl) }
                if (p.autoCleanCache) runCatching { repository.clearCache() }

                val snapshot = runtimeManager.inspectInstance(instance)
                _runtimeSnapshot.value = snapshot

                repository.addLog(
                    LogLevel.PREFLIGHT,
                    "LAUNCH",
                    "PLAY pressed for '${instance.name}' (${instance.loaderType} ${instance.mcVersion}) • ${enabledModsCountText(enabledMods.size)} • $player ($uuid)",
                )

                val needsDownload = !snapshot.hasGameFilesReady || !snapshot.hasAssetsReady
                if (needsDownload) {
                    // Stay right on the Home screen and auto-download everything with the inline bar under PLAY!
                    _isLaunching.value = false
                    installInstancePackage(RuntimeInstallScope.ALL)
                    return@launch
                }

                // Files are already downloaded & verified on disk!
                repository.markInstancePlayed(instance)
                if (snapshot.hasFullNativeEngine) {
                    shouldOpenRuntimeWindow = true
                } else {
                    emitMessage("${instance.loaderType} ${instance.mcVersion} files ready! Open Runtime Manager to review native .so status.")
                }
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Launch check failed"
                repository.addLog(LogLevel.ERROR, "LAUNCH", msg)
                emitMessage(msg)
            } finally {
                _isLaunching.value = false
            }

            if (shouldOpenRuntimeWindow) {
                _activeOverlay.value = LauncherOverlay.GAME
                startNativeJvm()
            }
        }
    }

    /**
     * Launches the active instance on the real JNI/OpenJDK engine (`RoyalNativeBridge` -> `libpojavexec.so`).
     */
    fun startNativeJvm() {
        val instance = activeInstance.value ?: instances.value.firstOrNull() ?: return
        if (RoyalNativeBridge.isRunning()) return
        viewModelScope.launch(Dispatchers.IO) {
            val acc = activeAccount.value
            val p = prefs.value
            val player = acc?.username ?: p.playerName
            val uuid = acc?.uuid ?: offlineUuid(player)
            val isMicrosoft = acc?.accountType == "MICROSOFT"
            val token = if (isMicrosoft && acc != null) {
                runCatching { org.json.JSONObject(p.microsoftTokensJson).optString(acc.id, "0") }
                    .getOrDefault("0")
                    .ifBlank { "0" }
            } else "0"
            val userType = if (isMicrosoft && token != "0") "msa" else "legacy"
            val renderer = runCatching { RendererBackend.valueOf(p.renderer) }
                .getOrDefault(RendererBackend.GL4ES)
            val scaledW = (1280 * p.resolutionScalePct / 100).coerceAtLeast(640)
            val scaledH = (720 * p.resolutionScalePct / 100).coerceAtLeast(360)
            val gameDir = repository.fileManager.getInstanceDir(instance.id)

            val spec = runtimeManager.buildNativeLaunchSpec(
                instance = instance,
                playerName = player,
                uuid = uuid,
                accessToken = token,
                userType = userType,
                rendererCode = renderer.envCode,
                resolutionWidth = scaledW,
                resolutionHeight = scaledH,
                serverAddress = p.selectedServerAddress,
                gameDir = gameDir,
            )

            when (val result = runtimeManager.nativeBridge.launch(spec)) {
                is NativeLaunchResult.Started -> {
                    repository.addLog(LogLevel.INFO, "NATIVE", "Started JVM (${result.pidHint}) for ${instance.name} [$userType]")
                }
                is NativeLaunchResult.MissingNativeEngine -> {
                    val msg = "Missing native components: ${result.missingLibraries.joinToString(", ")}"
                    repository.addLog(LogLevel.WARN, "NATIVE", msg)
                    emitMessage(msg)
                }
                is NativeLaunchResult.Failed -> {
                    repository.addLog(LogLevel.ERROR, "NATIVE", result.reason)
                    emitMessage(result.reason)
                }
            }
        }
    }

    private fun enabledModsCountText(count: Int): String = "$count mod(s)"

    fun refreshRuntimeSnapshot() {
        val inst = activeInstance.value ?: instances.value.firstOrNull()
        viewModelScope.launch {
            _runtimeSnapshot.value = runtimeManager.inspectInstance(inst)
        }
    }

    fun installInstanceLibraries() = installInstancePackage(RuntimeInstallScope.LIBRARIES)

    fun installInstancePackage(scope: RuntimeInstallScope) {
        val inst = activeInstance.value ?: instances.value.firstOrNull()
        if (inst == null) {
            emitMessage("Create an instance first")
            return
        }
        if (_isInstallingRuntime.value) return
        runtimeJob?.cancel()
        runtimeJob = viewModelScope.launch {
            _isInstallingRuntime.value = true
            _runtimeSnapshot.value = _runtimeSnapshot.value.copy(lastError = null)
            _runtimeProgress.value = RuntimeInstallProgress(
                stage = "Preparing ${inst.loaderType} ${inst.mcVersion}",
                currentItem = "Checking files...",
                completedItems = 0,
                totalItems = 1,
                bytesDownloaded = 0L,
                overallFraction = 0.02f,
            )
            try {
                val updated = runtimeManager.installInstancePackage(
                    instance = inst,
                    scope = scope,
                    onProgress = { prog -> _runtimeProgress.value = prog },
                    onLog = { msg -> viewModelScope.launch { repository.addLog(LogLevel.INFO, "RUNTIME", msg) } },
                )
                _runtimeSnapshot.value = updated
                repository.markInstancePlayed(inst)
                if (updated.hasFullNativeEngine && scope == RuntimeInstallScope.ALL) {
                    emitMessage("Ready! Launching ${inst.name}...")
                    _activeOverlay.value = LauncherOverlay.GAME
                } else {
                    emitMessage(
                        "${inst.loaderType} ${inst.mcVersion} downloaded (${RuntimeEngineManager.formatBytes(updated.totalRuntimeBytes)})"
                    )
                }
            } catch (_: CancellationException) {
                repository.addLog(LogLevel.WARN, "RUNTIME", "Cancelled ${scope.label} download.")
                emitMessage("Download cancelled")
                _runtimeSnapshot.value = runtimeManager.inspectInstance(inst)
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Download failed"
                _runtimeSnapshot.value = _runtimeSnapshot.value.copy(lastError = msg)
                repository.addLog(LogLevel.ERROR, "RUNTIME", msg)
                emitMessage(msg)
            } finally {
                _isInstallingRuntime.value = false
                delay(1800)
                if (!_isInstallingRuntime.value) {
                    _runtimeProgress.value = null
                }
            }
        }
    }

    fun cancelRuntimeInstall() {
        if (!_isInstallingRuntime.value) return
        runtimeJob?.cancel()
        runtimeJob = null
    }

    fun clearRuntimeLibraryCache() {
        if (_isInstallingRuntime.value) return
        viewModelScope.launch {
            val freed = runtimeManager.clearRuntimeLibraries()
            _runtimeSnapshot.value = runtimeManager.inspectInstance(activeInstance.value)
            repository.addLog(LogLevel.INFO, "RUNTIME", "Cleared downloaded runtime libraries (${RuntimeEngineManager.formatBytes(freed)} freed).")
            emitMessage("Freed ${RuntimeEngineManager.formatBytes(freed)} of runtime libraries")
        }
    }

    // --- Playtime Tracker, World Notes, Health Doctor & 1-Tap Boost ---

    fun recordPlaytimeTick(instanceId: String, deltaSeconds: Long) {
        viewModelScope.launch {
            runCatching { repository.preferences.addPlaytimeSeconds(instanceId, deltaSeconds) }
        }
    }

    fun saveWorldNote(instanceId: String, note: String) {
        viewModelScope.launch {
            runCatching { repository.preferences.setWorldNote(instanceId, note) }
            emitMessage("Saved world coords / notes")
        }
    }

    fun runDoctorFix(actionKey: String) {
        val inst = activeInstance.value
        viewModelScope.launch {
            when (actionKey) {
                "FIX_RAM" -> if (inst != null) {
                    val safeRam = inst.ramMb.coerceIn(1536, deviceMaxRamMb)
                    val preset = FpsPreset.entries.firstOrNull { it.name == inst.fpsPreset } ?: FpsPreset.BALANCED
                    repository.updateInstanceTuning(inst, safeRam, inst.jvmArgs, preset)
                    emitMessage("Clamped RAM to safe $safeRam MB")
                }
                "FIX_MODS" -> {
                    activeMods.value.filter { it.isEnabled && it.fileSizeBytes <= 0L }.forEach {
                        repository.toggleMod(it, false)
                    }
                    emitMessage("Disabled broken zero-byte mod entries")
                }
                "FIX_SCALE" -> {
                    val p = prefs.value
                    repository.preferences.setSmoothnessOptions(
                        renderer = p.renderer,
                        resolutionScalePct = 80,
                        fpsCap = if (p.fpsCap == 0) 60 else p.fpsCap,
                        hardwareAccel = true,
                        lowLatencyInput = true,
                        preloadAssets = p.preloadAssets,
                        autoCleanCache = true,
                    )
                    emitMessage("Optimized resolution scale to 80% for smooth FPS")
                }
                "FIX_CACHE" -> clearLauncherCache()
            }
        }
    }

    fun runDoctorFixAll() {
        runDoctorFix("FIX_RAM")
        runDoctorFix("FIX_MODS")
        runDoctorFix("FIX_SCALE")
        runDoctorFix("FIX_CACHE")
        emitMessage("Applied all Health Doctor auto-fixes!")
    }

    fun installBoostPack() {
        val inst = activeInstance.value ?: return
        viewModelScope.launch {
            installBoostPackInternal(inst)
        }
    }

    private suspend fun installBoostPackInternal(inst: InstanceEntity) {
        emitMessage("Finding best FPS mods for ${inst.loaderType} ${inst.mcVersion}...")
        val boostSlugs = listOf("sodium", "lithium", "ferrite-core", "entityculling", "immediatelyfast")
        var installedCount = 0
        for (slug in boostSlugs) {
            runCatching {
                val hits = repository.searchModrinthProjects(
                    query = slug,
                    contentType = ModrinthContentType.MOD,
                    loaderFilter = LoaderType.entries.firstOrNull { it.name == inst.loaderType },
                    mcVersion = null,
                    sortIndex = "downloads",
                )
                val top = hits.firstOrNull { it.slug.equals(slug, true) || it.title.contains(slug.replace("-", " "), true) }
                    ?: hits.firstOrNull()
                if (top != null && activeMods.value.none { it.instanceId == inst.id && it.projectId == top.projectId }) {
                    val outcome = repository.downloadModrinthProject(
                        project = top,
                        contentType = ModrinthContentType.MOD,
                        instance = inst,
                        onProgress = {},
                    )
                    if (outcome is ModDownloadOutcome.Installed) installedCount++
                }
            }
        }
        _fileRefreshTick.value++
        emitMessage(
            if (installedCount > 0) "Boost Pack installed $installedCount FPS mod(s)!"
            else "Boost Pack mods already installed or unavailable for ${inst.loaderType}."
        )
    }

    fun buildLaunchCommand(instance: InstanceEntity, playerName: String, serverAddress: String): String {
        val xms = (instance.ramMb / 2).coerceAtLeast(512)
        val p = prefs.value
        val uuid = activeAccount.value?.uuid ?: offlineUuid(playerName)
        val quickPlay = if (serverAddress.isNotBlank()) " --quickPlayMultiplayer $serverAddress" else ""
        val loaderClass = when (instance.loaderType) {
            LoaderType.FABRIC.name -> "net.fabricmc.loader.impl.launch.knot.KnotClient"
            LoaderType.QUILT.name -> "org.quiltmc.loader.impl.launch.knot.KnotClient"
            LoaderType.FORGE.name, LoaderType.NEOFORGE.name -> "cpw.mods.bootstraplauncher.BootstrapLauncher"
            else -> "net.minecraft.client.main.Main"
        }
        val rendererFlag = when (p.renderer) {
            RendererBackend.ANGLE_VULKAN.name -> "-Dorg.lwjgl.opengl.libname=libGLESv2_angle.so -DPOJAV_RENDERER=vulkan_zink"
            RendererBackend.ZINK.name -> "-Dorg.lwjgl.opengl.libname=libGL.so.1 -DMESA_LOADER_DRIVER_OVERRIDE=zink"
            RendererBackend.MOBILEGLUES.name -> "-Dorg.lwjgl.opengl.libname=libmobileglues.so -DPOJAV_RENDERER=mobileglues"
            else -> "-Dorg.lwjgl.opengl.libname=libgl4es_114.so -DPOJAV_RENDERER=opengles2"
        }
        val scaledW = (1280 * p.resolutionScalePct / 100).coerceAtLeast(640)
        val scaledH = (720 * p.resolutionScalePct / 100).coerceAtLeast(360)
        val fpsFlag = if (p.fpsCap > 0) " -Droyal.maxFps=${p.fpsCap}" else ""
        return "java -Xms${xms}M -Xmx${instance.ramMb}M $rendererFlag$fpsFlag -Dorg.lwjgl.opengl.Display.width=$scaledW -Dorg.lwjgl.opengl.Display.height=$scaledH ${instance.jvmArgs} $loaderClass --username $playerName --uuid $uuid --version ${instance.mcVersion} --gameDir ./instances/${instance.id}$quickPlay"
    }

    // --- Modrinth Multi-Type Search & Download ---

    fun updateModContentType(type: ModrinthContentType) {
        _modContentType.value = type
        loadModrinthResults(immediate = true)
    }

    fun updateModSearchQuery(query: String) {
        _modSearchQuery.value = query
        loadModrinthResults(immediate = false)
    }

    fun updateModSort(sort: ModSortOption) {
        _modSort.value = sort
        loadModrinthResults(immediate = true)
    }

    fun updateModLoaderFilter(loader: LoaderType?) {
        _modLoaderFilter.value = loader
        loadModrinthResults(immediate = true)
    }

    fun toggleMatchActiveVersion(match: Boolean) {
        _matchActiveVersionOnly.value = match
        loadModrinthResults(immediate = true)
    }

    fun retryModSearch() {
        loadModrinthResults(immediate = true)
    }

    private fun loadModrinthResults(immediate: Boolean) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (!immediate) delay(360)
            _isSearchingMods.value = true
            _modSearchError.value = null
            val mcFilter = if (_matchActiveVersionOnly.value) activeInstance.value?.mcVersion else null
            runCatching {
                repository.searchModrinthProjects(
                    query = _modSearchQuery.value,
                    contentType = _modContentType.value,
                    loaderFilter = _modLoaderFilter.value,
                    mcVersion = mcFilter,
                    sortIndex = _modSort.value.apiIndex,
                )
            }.onSuccess { hits ->
                _searchResults.value = hits
            }.onFailure { err ->
                _modSearchError.value = err.localizedMessage ?: "Unable to connect to Modrinth."
                repository.addLog(LogLevel.ERROR, "MODRINTH", "Search failed: ${err.localizedMessage}")
            }
            _isSearchingMods.value = false
        }
    }

    fun downloadMod(
        project: ModrinthProjectHit,
        contentType: ModrinthContentType = _modContentType.value,
        explicitVersion: ModrinthVersionDto? = null,
    ) {
        val instance = activeInstance.value
        if (instance == null) {
            emitMessage("Select an instance first.")
            return
        }
        if (_downloadProgress.value.containsKey(project.projectId)) return

        viewModelScope.launch {
            _downloadProgress.value = _downloadProgress.value + (project.projectId to 0.03f)
            val outcome = repository.downloadModrinthProject(
                project = project,
                contentType = contentType,
                instance = instance,
                explicitVersion = explicitVersion,
                onProgress = { progress ->
                    _downloadProgress.value = _downloadProgress.value + (project.projectId to progress)
                },
            )
            _downloadProgress.value = _downloadProgress.value - project.projectId

            when (outcome) {
                is ModDownloadOutcome.Installed -> {
                    _fileRefreshTick.value++
                    emitMessage("Saved ${outcome.mod.title} → ${outcome.folder}/")
                }
                is ModDownloadOutcome.VersionFallbackAvailable -> {
                    _fallbackDialog.value = FallbackModDialogState(
                        project = outcome.project,
                        contentType = outcome.contentType,
                        fallbackVersion = outcome.fallbackVersion,
                    )
                }
                is ModDownloadOutcome.Failed -> {
                    emitMessage("Download failed: ${outcome.reason}")
                }
            }
        }
    }

    fun dismissFallbackDialog() {
        _fallbackDialog.value = null
    }

    fun confirmFallbackDownload() {
        val state = _fallbackDialog.value ?: return
        _fallbackDialog.value = null
        downloadMod(state.project, state.contentType, state.fallbackVersion)
    }

    fun importLocalJar(uri: Uri) {
        val instance = activeInstance.value ?: return
        viewModelScope.launch {
            runCatching {
                repository.importLocalJar(instance, uri)
            }.onSuccess { mod ->
                _fileRefreshTick.value++
                emitMessage("Imported ${mod.fileName}")
            }.onFailure { err ->
                emitMessage(err.localizedMessage ?: "Failed to import JAR.")
            }
        }
    }

    fun toggleModEnabled(mod: InstalledModEntity, enabled: Boolean) {
        viewModelScope.launch { repository.toggleMod(mod, enabled) }
    }

    fun deleteMod(mod: InstalledModEntity) {
        viewModelScope.launch {
            repository.deleteMod(mod)
            _fileRefreshTick.value++
            emitMessage("Removed ${mod.title}")
        }
    }

    // --- Skins (Photo Picker + Online NameMC/Mojang API) ---

    fun importSkin(uri: Uri, modelType: SkinModelType) {
        viewModelScope.launch {
            runCatching { repository.importSkin(uri, modelType) }
                .onSuccess {
                    _fileRefreshTick.value++
                    emitMessage("Imported '${it.name}'")
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Could not import skin.") }
        }
    }

    fun fetchOnlineSkin(username: String) {
        if (username.isBlank()) {
            emitMessage("Enter a Minecraft username.")
            return
        }
        viewModelScope.launch {
            _isFetchingOnlineSkin.value = true
            runCatching {
                repository.downloadOnlineSkinByUsername(username)
            }.onSuccess { skin ->
                _fileRefreshTick.value++
                emitMessage("Equipped skin for '${skin.name}'!")
            }.onFailure { err ->
                emitMessage("Skin not found: ${err.localizedMessage}")
            }
            _isFetchingOnlineSkin.value = false
        }
    }

    fun selectSkin(skin: PlayerSkinEntity) {
        viewModelScope.launch {
            repository.setActiveSkin(skin)
            emitMessage("Equipped '${skin.name}'")
        }
    }

    fun updateSkinModel(skin: PlayerSkinEntity, modelType: SkinModelType) {
        viewModelScope.launch { repository.updateSkinModel(skin, modelType) }
    }

    fun deleteSkin(skin: PlayerSkinEntity) {
        viewModelScope.launch {
            repository.deleteSkin(skin)
            _fileRefreshTick.value++
            emitMessage("Removed '${skin.name}'")
        }
    }

    // --- File Manager ---

    fun getFolderFiles(folder: String): List<File> =
        repository.getFolderFiles(activeInstance.value?.id, folder)

    fun importFileToFolder(folder: String, uri: Uri) {
        val inst = activeInstance.value ?: return
        viewModelScope.launch {
            runCatching {
                repository.importFileToFolder(inst.id, folder, uri)
            }.onSuccess { name ->
                _fileRefreshTick.value++
                emitMessage("Saved $name to $folder/")
            }.onFailure { emitMessage(it.localizedMessage ?: "Import failed.") }
        }
    }

    fun deleteManagedFile(file: File) {
        if (repository.deleteFile(file)) {
            _fileRefreshTick.value++
            emitMessage("Deleted ${file.name}")
        }
    }

    fun clearLauncherCache() {
        viewModelScope.launch {
            val freed = repository.clearCache()
            emitMessage("Freed ${LauncherRepository.formatBytes(freed)} cache")
        }
    }

    // --- Servers ---

    fun addOrUpdateServer(id: String?, name: String, address: String) {
        if (address.isBlank()) {
            emitMessage("Enter a valid server address.")
            return
        }
        viewModelScope.launch {
            repository.addOrUpdateServer(id, name, address)
            emitMessage("Saved ${name.ifBlank { address }}")
        }
    }

    fun deleteServer(server: ServerEntryEntity) {
        viewModelScope.launch {
            repository.deleteServer(server)
            emitMessage("Removed ${server.name}")
        }
    }

    fun selectTargetServer(address: String) {
        viewModelScope.launch {
            repository.preferences.setSelectedServerAddress(address)
            emitMessage("Target server: $address")
        }
    }

    fun pingServer(server: ServerEntryEntity) {
        if (_pingingServerIds.value.contains(server.id)) return
        viewModelScope.launch {
            _pingingServerIds.value = _pingingServerIds.value + server.id
            repository.pingServer(server)
            _pingingServerIds.value = _pingingServerIds.value - server.id
        }
    }

    fun pingAllServers() {
        val list = servers.value
        if (list.isEmpty()) return
        viewModelScope.launch {
            list.forEach { srv ->
                launch {
                    _pingingServerIds.value = _pingingServerIds.value + srv.id
                    repository.pingServer(srv)
                    _pingingServerIds.value = _pingingServerIds.value - srv.id
                }
            }
        }
    }

    // --- Themes, Background & Smoothness Settings ---

    fun setThemePreset(preset: LauncherThemePreset) {
        viewModelScope.launch {
            repository.preferences.setThemePreset(preset)
            emitMessage("Theme: ${preset.label}")
        }
    }

    fun updateBackgroundSettings(liveBackground: Boolean, backgroundDim: Int) {
        viewModelScope.launch {
            repository.preferences.setBackgroundSettings(liveBackground, backgroundDim)
        }
    }

    fun setWallpaperPreset(preset: LauncherWallpaperPreset) {
        viewModelScope.launch {
            repository.preferences.setWallpaperPreset(preset)
            emitMessage("Wallpaper: ${preset.label}")
        }
    }

    fun importCustomWallpaper(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val context = getApplication<Application>()
                val destFile = File(context.filesDir, "custom_wallpaper_${System.currentTimeMillis()}.jpg")
                withContext(Dispatchers.IO) {
                    // Clean old custom wallpapers so storage stays tidy
                    context.filesDir.listFiles { f -> f.name.startsWith("custom_wallpaper_") }
                        ?.forEach { it.delete() }
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        destFile.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("Could not read selected image.")
                }
                repository.preferences.setCustomBackgroundPath(destFile.absolutePath)
            }.onSuccess {
                emitMessage("Custom background applied!")
            }.onFailure { err ->
                emitMessage("Background upload failed: ${err.localizedMessage}")
            }
        }
    }

    fun clearCustomWallpaper() {
        viewModelScope.launch {
            val context = getApplication<Application>()
            withContext(Dispatchers.IO) {
                context.filesDir.listFiles { f -> f.name.startsWith("custom_wallpaper_") }
                    ?.forEach { it.delete() }
            }
            repository.preferences.setCustomBackgroundPath("")
            repository.preferences.setWallpaperPreset(LauncherWallpaperPreset.MIDNIGHT_CITADEL)
            emitMessage("Reset to default wallpaper")
        }
    }

    // --- In-App Auto-Update Checker (built-in GitHub Releases repo) ---

    fun checkForAppUpdate(silent: Boolean = false) {
        val source = AppUpdateChecker.DEFAULT_GITHUB_REPO
        if (_isCheckingUpdate.value) return
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            _updateStatusMessage.value = "Checking for updates..."
            val result = AppUpdateChecker.checkForUpdate(getApplication(), source)
            _isCheckingUpdate.value = false
            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    val isDismissed = silent && result.info.latestTag == prefs.value.dismissedUpdateTag
                    _updateStatusMessage.value = "Update available: ${result.info.latestTag}"
                    if (!isDismissed) {
                        _availableUpdate.value = result.info
                    }
                    if (!silent) {
                        emitMessage("New version ${result.info.latestTag} available!")
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    _availableUpdate.value = null
                    _updateStatusMessage.value = "Up to date (v${result.currentVersion})"
                    if (!silent) emitMessage("You're on the latest version (v${result.currentVersion}).")
                }
                UpdateCheckResult.NotConfigured -> {
                    _updateStatusMessage.value = null
                }
                is UpdateCheckResult.Error -> {
                    _updateStatusMessage.value = result.message
                    if (!silent) {
                        val friendlyMsg = if (result.message.contains("HTTP 404")) {
                            "No update released yet on GitHub."
                        } else {
                            "Update check failed: ${result.message}"
                        }
                        emitMessage(friendlyMsg)
                    }
                }
            }
        }
    }

    fun dismissUpdateDialog(tag: String) {
        _availableUpdate.value = null
        viewModelScope.launch {
            repository.preferences.setDismissedUpdateTag(tag)
        }
    }

    fun triggerUpdateDownload(info: AppUpdateInfo) {
        val status = AppUpdateChecker.downloadOrOpenUpdate(getApplication(), info)
        emitMessage(status)
    }

    fun updateSmoothnessOptions(
        renderer: String,
        resolutionScalePct: Int,
        fpsCap: Int,
        hardwareAccel: Boolean,
        lowLatencyInput: Boolean,
        preloadAssets: Boolean,
        autoCleanCache: Boolean,
    ) {
        viewModelScope.launch {
            repository.preferences.setSmoothnessOptions(
                renderer = renderer,
                resolutionScalePct = resolutionScalePct,
                fpsCap = fpsCap,
                hardwareAccel = hardwareAccel,
                lowLatencyInput = lowLatencyInput,
                preloadAssets = preloadAssets,
                autoCleanCache = autoCleanCache,
            )
            if (autoCleanCache) repository.clearCache()
            if (preloadAssets) activeInstance.value?.let { repository.preloadInstanceWorkspace(it.id) }
        }
    }

    fun updatePlayerName(name: String) {
        viewModelScope.launch {
            repository.preferences.setPlayerName(name)
        }
    }

    fun updateInstanceTuning(ramMb: Int, jvmArgs: String, preset: FpsPreset) {
        val inst = activeInstance.value ?: return
        viewModelScope.launch {
            repository.updateInstanceTuning(inst, ramMb, jvmArgs, preset)
        }
    }

    fun applyFpsPreset(preset: FpsPreset) {
        val inst = activeInstance.value ?: return
        val clampedRam = preset.recommendedRamMb.coerceAtMost(deviceMaxRamMb)
        viewModelScope.launch {
            repository.updateInstanceTuning(inst, clampedRam, preset.defaultArgs, preset)
            emitMessage("Applied ${preset.label} preset")
        }
    }

    fun clearLogs() {
        viewModelScope.launch { repository.clearLogs() }
    }

    fun exportBackup(destinationUri: Uri, instance: InstanceEntity) {
        viewModelScope.launch {
            runCatching {
                repository.exportBackupWithPlayer(destinationUri, instance, prefs.value.playerName)
            }.onSuccess { bytes ->
                emitMessage("Backup ZIP exported (${LauncherRepository.formatBytes(bytes)})")
            }.onFailure { err ->
                emitMessage("Backup failed: ${err.localizedMessage}")
            }
        }
    }

    fun emitMessage(msg: String) {
        _snackbarEvents.tryEmit(msg)
    }

    companion object {
        fun offlineUuid(playerName: String): String = LauncherRepository.offlineUuid(playerName)
    }
}
