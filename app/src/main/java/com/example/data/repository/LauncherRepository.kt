package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.example.data.files.LauncherFileManager
import com.example.data.local.AccountEntity
import com.example.data.local.AccountType
import com.example.data.local.ConsoleLogEntity
import com.example.data.local.ControlButtonSpec
import com.example.data.local.ControlLayoutEntity
import com.example.data.local.ControlLayoutSerializer
import com.example.data.local.FpsPreset
import com.example.data.local.InstalledModEntity
import com.example.data.local.InstanceEntity
import com.example.data.local.LauncherDatabase
import com.example.data.local.LauncherPreferences
import com.example.data.local.LauncherPrefs
import com.example.data.local.LoaderType
import com.example.data.local.LogLevel
import com.example.data.local.ModSource
import com.example.data.local.ModrinthContentType
import com.example.data.local.PlayerSkinEntity
import com.example.data.local.RendererBackend
import com.example.data.local.ServerEntryEntity
import com.example.data.local.SkinModelType
import com.example.data.network.ModrinthProjectHit
import com.example.data.network.ModrinthVersionDto
import com.example.data.network.MojangVersionSummary
import com.example.data.network.NetworkClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.UUID

sealed class ModDownloadOutcome {
    data class Installed(val mod: InstalledModEntity, val verifiedSha1: Boolean, val folder: String) : ModDownloadOutcome()
    data class VersionFallbackAvailable(
        val project: ModrinthProjectHit,
        val contentType: ModrinthContentType,
        val fallbackVersion: ModrinthVersionDto,
    ) : ModDownloadOutcome()
    data class Failed(val reason: String) : ModDownloadOutcome()
}

class LauncherRepository(context: Context) {
    private val db = LauncherDatabase.getInstance(context)
    private val instanceDao = db.instanceDao()
    private val modDao = db.installedModDao()
    private val skinDao = db.playerSkinDao()
    private val accountDao = db.accountDao()
    private val controlLayoutDao = db.controlLayoutDao()
    private val serverDao = db.serverDao()
    private val logDao = db.consoleLogDao()

    val preferences = LauncherPreferences(context)
    val fileManager = LauncherFileManager(context)

    val instancesFlow: Flow<List<InstanceEntity>> = instanceDao.observeAll()
    val allModsFlow: Flow<List<InstalledModEntity>> = modDao.observeAll()
    val skinsFlow: Flow<List<PlayerSkinEntity>> = skinDao.observeAll()
    val accountsFlow: Flow<List<AccountEntity>> = accountDao.observeAll()
    val controlLayoutsFlow: Flow<List<ControlLayoutEntity>> = controlLayoutDao.observeAll()
    val serversFlow: Flow<List<ServerEntryEntity>> = serverDao.observeAll()
    val logsFlow: Flow<List<ConsoleLogEntity>> = logDao.observeAll()
    val prefsFlow: Flow<LauncherPrefs> = preferences.prefsFlow

    suspend fun initializeDefaults() = withContext(Dispatchers.IO) {
        if (instanceDao.count() == 0) {
            val primaryId = "inst_royal_fabric_1214"
            val secondaryId = "inst_forge_1201"
            val primary = InstanceEntity(
                id = primaryId,
                name = "Royal Fabric",
                mcVersion = "1.21.4",
                loaderType = LoaderType.FABRIC.name,
                loaderVersion = "0.16.10",
                ramMb = FpsPreset.ULTRA_FPS.recommendedRamMb,
                jvmArgs = FpsPreset.ULTRA_FPS.defaultArgs,
                fpsPreset = FpsPreset.ULTRA_FPS.name,
            )
            val secondary = InstanceEntity(
                id = secondaryId,
                name = "Forge Survival",
                mcVersion = "1.20.1",
                loaderType = LoaderType.FORGE.name,
                loaderVersion = "47.3.0",
                ramMb = FpsPreset.BALANCED.recommendedRamMb,
                jvmArgs = FpsPreset.BALANCED.defaultArgs,
                fpsPreset = FpsPreset.BALANCED.name,
            )
            instanceDao.upsert(primary)
            instanceDao.upsert(secondary)
            fileManager.getModsDir(primaryId)
            fileManager.getModsDir(secondaryId)
            preferences.setActiveInstanceId(primaryId)
            addLog(LogLevel.INFO, "INIT", "Royal Launcher initialized with Fabric & Forge profiles.")
        }

        // Clean out legacy default placeholder or removed Ely.by rows so fresh state shows "+ Add account"
        accountDao.deleteById("acc_local_default")
        accountDao.deleteByType("ELY_BY")

        if (controlLayoutDao.count() == 0) {
            controlLayoutDao.upsert(
                ControlLayoutEntity(
                    id = "ctrl_royal_default",
                    name = "Royal Default",
                    buttonsJson = ControlLayoutSerializer.encode(ControlLayoutSerializer.defaultButtons()),
                    isActive = true,
                )
            )
            controlLayoutDao.upsert(
                ControlLayoutEntity(
                    id = "ctrl_pojav_classic",
                    name = "Pojav Classic",
                    buttonsJson = ControlLayoutSerializer.encode(ControlLayoutSerializer.pojavClassicButtons()),
                    isActive = false,
                )
            )
            controlLayoutDao.upsert(
                ControlLayoutEntity(
                    id = "ctrl_pvp_compact",
                    name = "PvP Crystal Pro",
                    buttonsJson = ControlLayoutSerializer.encode(ControlLayoutSerializer.pvpCompactButtons()),
                    isActive = false,
                )
            )
            controlLayoutDao.upsert(
                ControlLayoutEntity(
                    id = "ctrl_survival_builder",
                    name = "Survival Builder",
                    buttonsJson = ControlLayoutSerializer.encode(ControlLayoutSerializer.survivalBuilderButtons()),
                    isActive = false,
                )
            )
        }

        if (skinDao.count() == 0) {
            val builtIns = fileManager.ensureBuiltInSkins()
            builtIns.forEachIndexed { index, (name, model, file) ->
                skinDao.upsert(
                    PlayerSkinEntity(
                        id = "builtin_${name.lowercase().replace(" ", "_")}",
                        name = name,
                        filePath = file.absolutePath,
                        modelType = model,
                        isActive = index == 0,
                        isBuiltIn = true,
                    )
                )
            }
        }

        if (serverDao.count() == 0) {
            val starters = listOf(
                Triple("Hypixel Network", "mc.hypixel.net", "srv_hypixel"),
                Triple("CubeCraft Games", "play.cubecraft.net", "srv_cubecraft"),
                Triple("DonutSMP", "donutsmp.net", "srv_donutsmp"),
                Triple("2b2t Anarchy", "2b2t.org", "srv_2b2t"),
            )
            starters.forEach { (name, address, id) ->
                serverDao.upsert(ServerEntryEntity(id = id, name = name, address = address))
            }
        }
    }

    suspend fun addLog(level: LogLevel, tag: String, message: String) {
        logDao.insert(ConsoleLogEntity(level = level.name, tag = tag, message = message))
        logDao.trimOld()
    }

    suspend fun clearLogs() {
        logDao.clearAll()
        addLog(LogLevel.INFO, "CONSOLE", "Console buffer cleared.")
    }

    // --- Accounts (Offline + Real Microsoft OAuth + Auto Skin Sync) ---

    suspend fun createLocalAccount(username: String): AccountEntity = withContext(Dispatchers.IO) {
        val clean = username.trim().take(16).ifBlank { "Player" }
        val headUrl = "https://minotar.net/helm/$clean/64.png"
        val entity = AccountEntity(
            id = "acc_local_${UUID.randomUUID().toString().take(8)}",
            username = clean,
            accountType = AccountType.LOCAL.name,
            uuid = offlineUuid(clean),
            isActive = true,
            skinHeadUrl = headUrl,
            skinFilePath = null,
        )
        accountDao.upsert(entity)
        accountDao.setActive(entity.id)
        preferences.setPlayerName(entity.username)
        addLog(LogLevel.INFO, "AUTH", "Created local account '${entity.username}'. Fetching matching skin...")

        // Automatically fetch the real skin for this username & add to main Skins wardrobe!
        val syncedSkin = runCatching { downloadOnlineSkinByUsername(clean) }.getOrNull()
        val finalEntity = if (syncedSkin != null) {
            entity.copy(skinFilePath = syncedSkin.filePath).also {
                accountDao.upsert(it)
            }
        } else {
            entity
        }
        finalEntity
    }

    suspend fun syncAccountSkin(account: AccountEntity): PlayerSkinEntity? = withContext(Dispatchers.IO) {
        val downloaded = runCatching { downloadOnlineSkinByUsername(account.username) }.getOrNull()
        if (downloaded != null) {
            accountDao.upsert(account.copy(skinFilePath = downloaded.filePath))
        }
        downloaded
    }

    suspend fun saveAuthenticatedMicrosoftAccount(
        uuid: String,
        username: String,
        skinUrl: String?,
        skinVariant: String?,
    ): AccountEntity = withContext(Dispatchers.IO) {
        val formattedUuid = formatDashedUuid(uuid.replace("-", ""))
        var savedSkinPath: String? = null
        if (!skinUrl.isNullOrBlank()) {
            runCatching {
                val safeUrl = skinUrl.replace("http://", "https://")
                val bytes = NetworkClient.modrinthApi.downloadFile(safeUrl).bytes()
                val file = fileManager.saveSkinBytes(username, bytes)
                val model = if (skinVariant.equals("SLIM", ignoreCase = true)) SkinModelType.SLIM else SkinModelType.CLASSIC
                val skinEntity = PlayerSkinEntity(
                    id = "skin_ms_${username.lowercase().replace(Regex("[^a-z0-9_]"), "_")}",
                    name = username,
                    filePath = file.absolutePath,
                    modelType = model.name,
                    isActive = true,
                    isBuiltIn = false,
                )
                skinDao.upsert(skinEntity)
                skinDao.setActive(skinEntity.id)
                savedSkinPath = file.absolutePath
            }
        } else {
            savedSkinPath = runCatching { downloadOnlineSkinByUsername(username).filePath }.getOrNull()
        }

        val entity = AccountEntity(
            id = "acc_ms_${formattedUuid.take(8)}",
            username = username,
            accountType = AccountType.MICROSOFT.name,
            uuid = formattedUuid,
            isActive = true,
            skinHeadUrl = "https://minotar.net/avatar/$username/64.png",
            skinFilePath = savedSkinPath,
        )
        accountDao.upsert(entity)
        accountDao.setActive(entity.id)
        preferences.setPlayerName(username)
        addLog(LogLevel.INFO, "AUTH", "Signed in via Microsoft OAuth as '$username' (UUID verified).")
        entity
    }

    suspend fun addMicrosoftAccount(username: String): AccountEntity = withContext(Dispatchers.IO) {
        val clean = username.trim().take(16)
        if (clean.isBlank()) throw IllegalArgumentException("Enter a valid Minecraft username.")
        val profile = runCatching {
            NetworkClient.mojangProfileApi.getProfileByUsername(clean)
        }.getOrNull()
        val resolvedName = profile?.name ?: clean
        val resolvedUuid = profile?.id?.let(::formatDashedUuid) ?: offlineUuid(clean)
        val syncedSkin = runCatching { downloadOnlineSkinByUsername(resolvedName) }.getOrNull()
        val entity = AccountEntity(
            id = "acc_ms_${UUID.randomUUID().toString().take(8)}",
            username = resolvedName,
            accountType = AccountType.MICROSOFT.name,
            uuid = resolvedUuid,
            isActive = true,
            skinHeadUrl = "https://minotar.net/avatar/$resolvedName/64.png",
            skinFilePath = syncedSkin?.filePath,
        )
        accountDao.upsert(entity)
        accountDao.setActive(entity.id)
        preferences.setPlayerName(entity.username)
        addLog(
            LogLevel.INFO,
            "AUTH",
            "Linked Microsoft profile '$resolvedName' (${if (profile != null) "Mojang UUID verified" else "local fallback"}).",
        )
        entity
    }

    suspend fun selectAccount(account: AccountEntity) {
        accountDao.setActive(account.id)
        preferences.setPlayerName(account.username)
        if (!account.skinFilePath.isNullOrBlank()) {
            // Equip matching skin in Skins tab when switching accounts
            val matched = skinDao.getActive()
            if (matched?.filePath != account.skinFilePath) {
                addLog(LogLevel.INFO, "AUTH", "Active account switched to '${account.username}'.")
                return
            }
        }
        addLog(LogLevel.INFO, "AUTH", "Active account switched to '${account.username}' (${account.accountType}).")
    }

    suspend fun deleteAccount(account: AccountEntity) {
        accountDao.deleteById(account.id)
        addLog(LogLevel.WARN, "AUTH", "Removed account '${account.username}'.")
    }

    // --- Custom Control Layouts (PojavLauncher-compatible) ---

    suspend fun saveControlLayout(layoutId: String?, name: String, buttons: List<ControlButtonSpec>): ControlLayoutEntity {
        val id = layoutId ?: "ctrl_${UUID.randomUUID().toString().take(8)}"
        val entity = ControlLayoutEntity(
            id = id,
            name = name.trim().ifBlank { "Custom Layout" },
            buttonsJson = ControlLayoutSerializer.encode(buttons),
            isActive = true,
        )
        controlLayoutDao.upsert(entity)
        controlLayoutDao.setActive(entity.id)
        // Also write Pojav-format controlmap JSON to disk so System Files app can view/share it
        withContext(Dispatchers.IO) {
            val mapDir = File(fileManager.instancesRoot.parentFile, "controlmaps").apply { mkdirs() }
            val safe = entity.name.lowercase().replace(Regex("[^a-z0-9]+"), "_")
            File(mapDir, "$safe.json").writeText(ControlLayoutSerializer.exportToPojavJson(buttons))
        }
        addLog(LogLevel.INFO, "CONTROLS", "Saved control layout '${entity.name}' (${buttons.size} widgets) + Pojav JSON.")
        return entity
    }

    suspend fun setActiveControlLayout(id: String) {
        controlLayoutDao.setActive(id)
    }

    suspend fun deleteControlLayout(id: String) {
        controlLayoutDao.deleteById(id)
    }

    suspend fun preloadInstanceWorkspace(instanceId: String) = withContext(Dispatchers.IO) {
        listOf("mods", "resourcepacks", "shaderpacks", "modpacks", "datapacks").forEach { folder ->
            fileManager.getContentDir(instanceId, folder)
        }
        File(fileManager.instancesRoot.parentFile, "controlmaps").mkdirs()
        fileManager.skinsRoot.mkdirs()
        addLog(LogLevel.INFO, "PRELOAD", "Pre-warmed workspace folders for instance '$instanceId'.")
    }

    suspend fun stageLaunchFiles(
        instance: InstanceEntity,
        prefs: LauncherPrefs,
        launchCommand: String,
        activeLayout: ControlLayoutEntity?,
    ): File = withContext(Dispatchers.IO) {
        val dir = fileManager.getInstanceDir(instance.id)
        // Real Minecraft options.txt applying user's FPS cap and smoothness settings!
        val optionsText = buildString {
            appendLine("version:3955")
            appendLine("maxFps:${if (prefs.fpsCap <= 0) 260 else prefs.fpsCap}")
            appendLine("enableVsync:${prefs.fpsCap == 60}")
            appendLine("fov:0.0")
            appendLine("renderDistance:${if (prefs.resolutionScalePct <= 70) 6 else if (prefs.resolutionScalePct <= 85) 8 else 12}")
            appendLine("simulationDistance:${if (prefs.resolutionScalePct <= 70) 5 else 8}")
            appendLine("graphicsMode:${if (prefs.hardwareAccel) 1 else 0}")
            appendLine("ao:${prefs.hardwareAccel}")
            appendLine("guiScale:0")
            appendLine("rawMouseInput:${prefs.lowLatencyInput}")
        }
        File(dir, "options.txt").writeText(optionsText)
        File(dir, "launch_command.txt").writeText(launchCommand)

        val renderer = runCatching { RendererBackend.valueOf(prefs.renderer) }.getOrDefault(RendererBackend.ANGLE_VULKAN)
        val profileJson = JSONObject().apply {
            put("instance", instance.name)
            put("mcVersion", instance.mcVersion)
            put("loader", instance.loaderType)
            put("loaderVersion", instance.loaderVersion)
            put("rendererEnv", renderer.envCode)
            put("resolutionScalePct", prefs.resolutionScalePct)
            put("fpsCap", prefs.fpsCap)
            put("hardwareAccel", prefs.hardwareAccel)
            put("lowLatencyInput", prefs.lowLatencyInput)
            put("ramMb", instance.ramMb)
            put("jvmArgs", instance.jvmArgs)
            put("stagedAt", System.currentTimeMillis())
        }.toString(2)
        File(dir, "launcher_profiles.json").writeText(profileJson)

        if (activeLayout != null) {
            val mapDir = File(fileManager.instancesRoot.parentFile, "controlmaps").apply { mkdirs() }
            val buttons = ControlLayoutSerializer.decode(activeLayout.buttonsJson)
            File(mapDir, "active_controlmap.json").writeText(ControlLayoutSerializer.exportToPojavJson(buttons))
        }
        dir
    }

    // --- Instances ---

    suspend fun setActiveInstance(instanceId: String) {
        preferences.setActiveInstanceId(instanceId)
    }

    suspend fun createInstance(
        name: String,
        mcVersion: String,
        loaderType: LoaderType,
        loaderVersion: String,
        ramMb: Int,
        preset: FpsPreset,
        customJvmArgs: String? = null,
    ): InstanceEntity {
        val id = "inst_${UUID.randomUUID().toString().take(8)}"
        val resolvedArgs = customJvmArgs?.trim()?.takeIf { it.isNotBlank() } ?: preset.defaultArgs
        val entity = InstanceEntity(
            id = id,
            name = name.trim(),
            mcVersion = mcVersion,
            loaderType = loaderType.name,
            loaderVersion = loaderVersion.ifBlank { if (loaderType == LoaderType.VANILLA) "vanilla" else "latest" },
            ramMb = ramMb,
            jvmArgs = resolvedArgs,
            fpsPreset = preset.name,
        )
        instanceDao.upsert(entity)
        fileManager.getModsDir(id)
        preferences.setActiveInstanceId(id)
        addLog(LogLevel.INFO, "INSTANCE", "Created '${entity.name}' (${entity.mcVersion} • ${loaderType.label} • ${ramMb} MB).")
        return entity
    }

    suspend fun duplicateInstance(source: InstanceEntity): InstanceEntity = withContext(Dispatchers.IO) {
        val newId = "inst_${UUID.randomUUID().toString().take(8)}"
        val copy = source.copy(
            id = newId,
            name = "${source.name} Copy",
            lastPlayedAt = 0L,
            createdAt = System.currentTimeMillis(),
        )
        instanceDao.upsert(copy)
        fileManager.copyInstanceMods(source.id, newId)
        val sourceMods = modDao.getByInstance(source.id)
        sourceMods.forEach { mod ->
            modDao.upsert(
                mod.copy(
                    id = "mod_${UUID.randomUUID().toString().take(10)}",
                    instanceId = newId,
                )
            )
        }
        addLog(LogLevel.INFO, "INSTANCE", "Duplicated '${source.name}' → '${copy.name}' (${sourceMods.size} items).")
        copy
    }

    suspend fun deleteInstance(instance: InstanceEntity) = withContext(Dispatchers.IO) {
        modDao.deleteByInstance(instance.id)
        instanceDao.deleteById(instance.id)
        fileManager.deleteInstanceDir(instance.id)
        preferences.removeInstanceMeta(instance.id)
        addLog(LogLevel.WARN, "INSTANCE", "Permanently deleted '${instance.name}' and all its device files.")
    }

    suspend fun updateInstanceFull(
        instance: InstanceEntity,
        name: String,
        mcVersion: String,
        loaderType: LoaderType,
        loaderVersion: String,
        ramMb: Int,
        jvmArgs: String,
        preset: FpsPreset,
    ): InstanceEntity {
        val updated = instance.copy(
            name = name.trim().ifBlank { "${loaderType.label} $mcVersion" },
            mcVersion = mcVersion,
            loaderType = loaderType.name,
            loaderVersion = loaderVersion.ifBlank { if (loaderType == LoaderType.VANILLA) "vanilla" else "latest" },
            ramMb = ramMb,
            jvmArgs = jvmArgs.trim().ifBlank { preset.defaultArgs },
            fpsPreset = preset.name,
        )
        instanceDao.update(updated)
        addLog(LogLevel.INFO, "INSTANCE", "Updated '${updated.name}' (${loaderType.label} ${updated.mcVersion} • ${updated.ramMb} MB).")
        return updated
    }

    suspend fun updateInstanceTuning(
        instance: InstanceEntity,
        ramMb: Int,
        jvmArgs: String,
        preset: FpsPreset,
    ) {
        instanceDao.update(
            instance.copy(
                ramMb = ramMb,
                jvmArgs = jvmArgs,
                fpsPreset = preset.name,
            )
        )
    }

    suspend fun markInstancePlayed(instance: InstanceEntity) {
        instanceDao.update(instance.copy(lastPlayedAt = System.currentTimeMillis()))
    }

    // --- Mojang & Fabric Meta APIs ---

    suspend fun fetchMojangVersions(includeSnapshots: Boolean): List<MojangVersionSummary> =
        withContext(Dispatchers.IO) {
            val manifest = NetworkClient.mojangMetaApi.getVersionManifest()
            manifest.versions.filter { includeSnapshots || it.type == "release" }.take(60)
        }

    suspend fun fetchFabricLoaderVersion(mcVersion: String): String = withContext(Dispatchers.IO) {
        runCatching {
            val loaders = NetworkClient.fabricMetaApi.getLoadersForVersion(mcVersion)
            loaders.firstOrNull { it.loader.stable }?.loader?.version
                ?: loaders.firstOrNull()?.loader?.version
                ?: "0.16.10"
        }.getOrDefault("0.16.10")
    }

    // --- Modrinth API v2 (Mods, Resource Packs, Shaders, Modpacks, Data Packs) ---

    suspend fun searchModrinthProjects(
        query: String,
        contentType: ModrinthContentType,
        loaderFilter: LoaderType?,
        mcVersion: String?,
        sortIndex: String,
    ): List<ModrinthProjectHit> = withContext(Dispatchers.IO) {
        val facets = mutableListOf<String>()
        facets += "[\"project_type:${contentType.apiType}\"]"
        // Only apply loader facet for mods and modpacks
        if (contentType == ModrinthContentType.MOD || contentType == ModrinthContentType.MODPACK) {
            loaderFilter?.modrinthId?.let { facets += "[\"categories:$it\"]" }
        }
        if (!mcVersion.isNullOrBlank()) {
            facets += "[\"versions:$mcVersion\"]"
        }
        val facetJson = "[${facets.joinToString(",")}]"
        val response = NetworkClient.modrinthApi.searchProjects(
            query = query.trim(),
            facets = facetJson,
            index = sortIndex,
            limit = 25,
        )
        response.hits
    }

    suspend fun downloadModrinthProject(
        project: ModrinthProjectHit,
        contentType: ModrinthContentType,
        instance: InstanceEntity,
        explicitVersion: ModrinthVersionDto? = null,
        onProgress: (Float) -> Unit,
    ): ModDownloadOutcome = withContext(Dispatchers.IO) {
        try {
            val loader = LoaderType.entries.firstOrNull { it.name == instance.loaderType } ?: LoaderType.FABRIC
            val applyLoader = contentType == ModrinthContentType.MOD || contentType == ModrinthContentType.MODPACK

            val targetVersion = explicitVersion ?: run {
                val loadersParam = if (applyLoader) loader.modrinthId?.let { "[\"$it\"]" } else null
                val gameVerParam = "[\"${instance.mcVersion}\"]"
                val exact = NetworkClient.modrinthApi.getProjectVersions(
                    projectId = project.projectId,
                    loaders = loadersParam,
                    gameVersions = gameVerParam,
                )
                exact.firstOrNull { it.files.isNotEmpty() } ?: run {
                    val anyVersion = NetworkClient.modrinthApi.getProjectVersions(
                        projectId = project.projectId,
                        loaders = loadersParam,
                        gameVersions = null,
                    ).firstOrNull { it.files.isNotEmpty() }
                    if (anyVersion != null) {
                        return@withContext ModDownloadOutcome.VersionFallbackAvailable(project, contentType, anyVersion)
                    }
                    val broad = NetworkClient.modrinthApi.getProjectVersions(project.projectId)
                        .firstOrNull { it.files.isNotEmpty() }
                        ?: return@withContext ModDownloadOutcome.Failed("No downloadable file found for ${project.title}.")
                    return@withContext ModDownloadOutcome.VersionFallbackAvailable(project, contentType, broad)
                }
            }

            val fileDto = targetVersion.files.firstOrNull { it.primary }
                ?: targetVersion.files.firstOrNull()
                ?: return@withContext ModDownloadOutcome.Failed("Version ${targetVersion.versionNumber} has no files.")

            addLog(LogLevel.INFO, "MODRINTH", "Downloading ${project.title} (${contentType.label}) → ${contentType.folderName}/")
            val body = NetworkClient.modrinthApi.downloadFile(fileDto.url)
            val saved = fileManager.saveStreamedContent(
                instanceId = instance.id,
                folderName = contentType.folderName,
                targetFileName = fileDto.filename,
                expectedSha1 = fileDto.hashes?.sha1,
                body = body,
                onProgress = onProgress,
            )

            val entity = InstalledModEntity(
                id = "mod_${instance.id}_${project.projectId}",
                instanceId = instance.id,
                source = ModSource.MODRINTH.name,
                projectType = contentType.apiType,
                projectId = project.projectId,
                versionId = targetVersion.id,
                title = project.title,
                author = project.author.ifBlank { "Community" },
                versionNumber = targetVersion.versionNumber,
                fileName = saved.fileName,
                sha1 = saved.sha1Hex,
                fileSizeBytes = saved.fileSizeBytes,
                iconUrl = project.iconUrl,
                isEnabled = true,
            )
            modDao.upsert(entity)
            addLog(
                LogLevel.INFO,
                "MODRINTH",
                "Saved ${saved.fileName} to ${contentType.folderName}/ (${formatBytes(saved.fileSizeBytes)}).",
            )
            ModDownloadOutcome.Installed(entity, saved.sha1Verified, contentType.folderName)
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Download failed."
            addLog(LogLevel.ERROR, "MODRINTH", "${project.title}: $msg")
            ModDownloadOutcome.Failed(msg)
        }
    }

    suspend fun importLocalJar(instance: InstanceEntity, uri: Uri): InstalledModEntity =
        withContext(Dispatchers.IO) {
            val saved = fileManager.importLocalJar(instance.id, uri)
            val cleanTitle = saved.fileName.removeSuffix(".jar").replace(Regex("[-_]"), " ")
            val entity = InstalledModEntity(
                id = "local_${UUID.randomUUID().toString().take(8)}",
                instanceId = instance.id,
                source = ModSource.LOCAL.name,
                projectType = ModrinthContentType.MOD.apiType,
                projectId = null,
                versionId = null,
                title = cleanTitle.replaceFirstChar { it.uppercase() },
                author = "Local Import",
                versionNumber = "local",
                fileName = saved.fileName,
                sha1 = saved.sha1Hex,
                fileSizeBytes = saved.fileSizeBytes,
                iconUrl = null,
                isEnabled = true,
            )
            modDao.upsert(entity)
            addLog(LogLevel.INFO, "IMPORT", "Imported '${saved.fileName}' into mods/.")
            entity
        }

    suspend fun toggleMod(mod: InstalledModEntity, enable: Boolean) = withContext(Dispatchers.IO) {
        val folder = ModrinthContentType.entries.firstOrNull { it.apiType == mod.projectType }?.folderName ?: "mods"
        val newFileName = fileManager.toggleModFile(mod.instanceId, folder, mod.fileName, enable)
        modDao.updateEnabledState(mod.id, enable, newFileName)
        addLog(LogLevel.INFO, "MODS", "${if (enable) "Enabled" else "Disabled"} ${mod.title}.")
    }

    suspend fun deleteMod(mod: InstalledModEntity) = withContext(Dispatchers.IO) {
        val folder = ModrinthContentType.entries.firstOrNull { it.apiType == mod.projectType }?.folderName ?: "mods"
        fileManager.deleteModFile(mod.instanceId, folder, mod.fileName)
        modDao.deleteById(mod.id)
        addLog(LogLevel.WARN, "MODS", "Removed ${mod.title}.")
    }

    // --- Skins (Photo Picker + Online Mojang/NameMC Username Fetch) ---

    suspend fun importSkin(uri: Uri, modelType: SkinModelType): PlayerSkinEntity =
        withContext(Dispatchers.IO) {
            val (name, file) = fileManager.importSkinPng(uri)
            val entity = PlayerSkinEntity(
                id = "skin_${UUID.randomUUID().toString().take(8)}",
                name = name,
                filePath = file.absolutePath,
                modelType = modelType.name,
                isActive = true,
                isBuiltIn = false,
            )
            skinDao.upsert(entity)
            skinDao.setActive(entity.id)
            addLog(LogLevel.INFO, "SKINS", "Imported custom skin '${entity.name}'.")
            entity
        }

    suspend fun downloadOnlineSkinByUsername(username: String): PlayerSkinEntity = withContext(Dispatchers.IO) {
        val clean = username.trim()
        if (clean.isBlank()) throw IllegalArgumentException("Enter a Minecraft username.")

        var skinUrl: String? = null
        var detectedModel = SkinModelType.CLASSIC
        var resolvedName = clean

        // 1. Official Mojang Profile -> Sessionserver -> Base64 textures (same pipeline NameMC indexes)
        runCatching {
            val profile = NetworkClient.mojangProfileApi.getProfileByUsername(clean)
            resolvedName = profile.name
            val session = NetworkClient.mojangSessionApi.getSessionProfile(profile.id)
            val texProp = session.properties.firstOrNull { it.name == "textures" }?.value
            if (!texProp.isNullOrBlank()) {
                val decodedJson = String(Base64.decode(texProp, Base64.DEFAULT), Charsets.UTF_8)
                val skinObj = JSONObject(decodedJson).optJSONObject("textures")?.optJSONObject("SKIN")
                skinUrl = skinObj?.optString("url")?.replace("http://", "https://")
                val modelStr = skinObj?.optJSONObject("metadata")?.optString("model")
                if (modelStr.equals("slim", ignoreCase = true)) {
                    detectedModel = SkinModelType.SLIM
                }
            }
        }

        // 2. Fallback to Minotar raw PNG endpoint if Mojang rate-limits
        val downloadUrl = skinUrl ?: "https://minotar.net/skin/$clean"
        val body = NetworkClient.modrinthApi.downloadFile(downloadUrl)
        val bytes = body.bytes()
        val file = fileManager.saveSkinBytes(resolvedName, bytes)

        val entity = PlayerSkinEntity(
            id = "skin_${UUID.randomUUID().toString().take(8)}",
            name = resolvedName,
            filePath = file.absolutePath,
            modelType = detectedModel.name,
            isActive = true,
            isBuiltIn = false,
        )
        skinDao.upsert(entity)
        skinDao.setActive(entity.id)
        addLog(LogLevel.INFO, "SKINS", "Downloaded online skin for '$resolvedName' (${detectedModel.label}).")
        entity
    }

    suspend fun setActiveSkin(skin: PlayerSkinEntity) {
        skinDao.setActive(skin.id)
        addLog(LogLevel.INFO, "SKINS", "Equipped skin '${skin.name}'.")
    }

    suspend fun updateSkinModel(skin: PlayerSkinEntity, modelType: SkinModelType) {
        skinDao.updateModelType(skin.id, modelType.name)
    }

    suspend fun deleteSkin(skin: PlayerSkinEntity) = withContext(Dispatchers.IO) {
        if (skin.isBuiltIn) return@withContext
        skinDao.deleteById(skin.id)
        fileManager.deleteSkinFile(skin.filePath)
        addLog(LogLevel.WARN, "SKINS", "Deleted skin '${skin.name}'.")
    }

    // --- File Manager helpers ---

    fun getFolderFiles(instanceId: String?, folder: String): List<File> {
        val dir = if (folder == "skins" || instanceId == null) {
            fileManager.skinsRoot
        } else {
            fileManager.getContentDir(instanceId, folder)
        }
        return fileManager.listFolderFiles(dir)
    }

    suspend fun importFileToFolder(instanceId: String, folder: String, uri: Uri): String {
        val saved = fileManager.importLocalFile(instanceId, folder, uri)
        addLog(LogLevel.INFO, "FILES", "Imported '${saved.fileName}' → $folder/")
        return saved.fileName
    }

    fun deleteFile(file: File): Boolean = file.delete()

    suspend fun clearCache(): Long = withContext(Dispatchers.IO) {
        val freed = fileManager.clearLauncherCache()
        addLog(LogLevel.INFO, "CACHE", "Cleared launcher cache (${formatBytes(freed)} freed).")
        freed
    }

    // --- Servers ---

    suspend fun addOrUpdateServer(id: String?, name: String, address: String) {
        val cleanAddress = address.trim()
        val serverId = id ?: "srv_${UUID.randomUUID().toString().take(8)}"
        serverDao.upsert(
            ServerEntryEntity(
                id = serverId,
                name = name.trim().ifBlank { cleanAddress },
                address = cleanAddress,
            )
        )
        addLog(LogLevel.INFO, "SERVERS", "Saved server '$name' ($cleanAddress).")
    }

    suspend fun deleteServer(server: ServerEntryEntity) {
        serverDao.deleteById(server.id)
    }

    suspend fun pingServer(server: ServerEntryEntity): ServerEntryEntity = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val encoded = URLEncoder.encode(server.address.trim(), "UTF-8")
            val response = NetworkClient.mcSrvStatApi.getServerStatus(encoded)
            val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            val motdClean = response.motd?.clean?.joinToString(" ")?.trim().orEmpty()
            val updated = server.copy(
                isOnline = response.online,
                playersOnline = response.players?.online ?: 0,
                playersMax = response.players?.max ?: 0,
                motd = motdClean,
                version = response.version.orEmpty(),
                software = response.software.orEmpty(),
                latencyMs = latency,
                faviconBase64 = response.icon,
                lastCheckedAt = System.currentTimeMillis(),
            )
            serverDao.upsert(updated)
            updated
        } catch (e: Exception) {
            val updated = server.copy(
                isOnline = false,
                latencyMs = -1L,
                motd = "Unable to reach status service",
                lastCheckedAt = System.currentTimeMillis(),
            )
            serverDao.upsert(updated)
            updated
        }
    }

    // --- Backup ---

    suspend fun exportBackupWithPlayer(destinationUri: Uri, instance: InstanceEntity, playerName: String): Long =
        withContext(Dispatchers.IO) {
            val mods = modDao.getByInstance(instance.id)
            val activeSkin = skinDao.getActive()
            val size = fileManager.exportInstanceBackupZip(
                destinationUri = destinationUri,
                instance = instance,
                mods = mods,
                activeSkinPath = activeSkin?.filePath,
                playerName = playerName,
            )
            addLog(LogLevel.INFO, "BACKUP", "Exported '${instance.name}' ZIP (${formatBytes(size)}).")
            size
        }

    companion object {
        fun offlineUuid(playerName: String): String =
            UUID.nameUUIDFromBytes("OfflinePlayer:$playerName".toByteArray(Charsets.UTF_8)).toString()

        private fun formatDashedUuid(raw: String): String {
            if (raw.length != 32) return raw
            return "${raw.substring(0, 8)}-${raw.substring(8, 12)}-${raw.substring(12, 16)}-${raw.substring(16, 20)}-${raw.substring(20, 32)}"
        }

        fun formatBytes(bytes: Long): String {
            return when {
                bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1_048_576.0)
                bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
                else -> "$bytes B"
            }
        }
    }
}
