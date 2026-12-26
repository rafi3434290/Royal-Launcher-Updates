package com.example.data.runtime

import android.content.Context
import android.os.Build
import com.example.data.local.InstanceEntity
import com.example.data.local.LoaderType
import com.example.data.network.NetworkClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

enum class RuntimeInstallScope(val label: String) {
    LIBRARIES("Client + Loader + Libs"),
    ASSETS("Sounds & Assets"),
    ALL("Complete Package"),
}

data class NativeLibraryStatus(
    val fileName: String,
    val purpose: String,
    val isPresent: Boolean,
    val sizeBytes: Long = 0L,
)

data class RuntimeSnapshot(
    val deviceAbi: String = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a",
    val requiredJavaVersion: Int = 21,
    val instanceId: String = "",
    val mcVersion: String = "1.21.4",
    val loaderType: String = LoaderType.FABRIC.name,
    val hasVersionJson: Boolean = false,
    val hasClientJar: Boolean = false,
    val clientJarBytes: Long = 0L,
    val hasLoaderProfile: Boolean = false,
    val loaderResolvedVersion: String = "",
    val installedLibraryCount: Int = 0,
    val expectedLibraryCount: Int = 0,
    val assetIndexId: String = "",
    val installedAssetCount: Int = 0,
    val expectedAssetCount: Int = 0,
    val librariesSizeBytes: Long = 0L,
    val assetsSizeBytes: Long = 0L,
    val totalRuntimeBytes: Long = 0L,
    val hasJreReady: Boolean = false,
    val nativeLibraries: List<NativeLibraryStatus> = emptyList(),
    val lastError: String? = null,
) {
    val hasFullNativeEngine: Boolean
        get() = nativeLibraries.isNotEmpty() && nativeLibraries.all { it.isPresent }

    val hasGameFilesReady: Boolean
        get() = hasVersionJson && hasClientJar && (loaderType == LoaderType.VANILLA.name || hasLoaderProfile)

    val hasAssetsReady: Boolean
        get() = expectedAssetCount > 0 && installedAssetCount >= expectedAssetCount
}

data class RuntimeInstallProgress(
    val stage: String,
    val currentItem: String,
    val completedItems: Int,
    val totalItems: Int,
    val bytesDownloaded: Long,
    val speedBytesPerSec: Long = 0L,
    val overallFraction: Float? = null,
) {
    val fraction: Float
        get() = overallFraction?.coerceIn(0f, 1f)
            ?: if (totalItems <= 0) 0f else (completedItems.toFloat() / totalItems.toFloat()).coerceIn(0f, 1f)
}

private data class MavenDownloadTask(
    val relativePath: String,
    val url: String,
    val expectedSha1: String?,
)

private data class AssetObjectTask(
    val hash: String,
    val size: Long,
    val virtualName: String,
)

/**
 * Built-in, lightweight on-demand runtime, library, and full Mojang asset downloader.
 * Keeps APK size small while fetching real client.jar, loader profiles, cross-platform Java
 * libraries, and assetIndex objects (sounds/textures/lang) with parallel SHA-1 verification.
 */
class RuntimeEngineManager(private val context: Context) {

    val nativeBridge: NativeRuntimeBridge = DefaultNativeRuntimeBridge(context)
    val jreManager: OpenJdkRuntimeManager = OpenJdkRuntimeManager(context)

    val runtimeRoot: File get() = File(context.filesDir, "runtime").apply { mkdirs() }
    val versionsRoot: File get() = File(runtimeRoot, "versions").apply { mkdirs() }
    val librariesRoot: File get() = File(runtimeRoot, "libraries").apply { mkdirs() }
    val assetsRoot: File get() = File(runtimeRoot, "assets").apply { mkdirs() }
    val assetIndexesRoot: File get() = File(assetsRoot, "indexes").apply { mkdirs() }
    val assetObjectsRoot: File get() = File(assetsRoot, "objects").apply { mkdirs() }

    private val client = NetworkClient.okHttpClient

    fun requiredJavaForVersion(mcVersion: String): Int {
        val parts = mcVersion.split(".").mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() }
        val major = parts.getOrNull(0) ?: 1
        val minor = parts.getOrNull(1) ?: 21
        val patch = parts.getOrNull(2) ?: 0
        return when {
            major > 1 -> 21
            minor >= 21 -> 21
            minor == 20 && patch >= 5 -> 21
            minor >= 17 -> 17
            else -> 8
        }
    }

    suspend fun inspectInstance(instance: InstanceEntity?): RuntimeSnapshot = withContext(Dispatchers.IO) {
        val nativeLibs = nativeBridge.inspectNativeLibraries()
        val libsSize = calculateDirectorySize(librariesRoot)
        val assetsSize = calculateDirectorySize(assetsRoot)
        val totalBytes = calculateDirectorySize(runtimeRoot)

        if (instance == null) {
            return@withContext RuntimeSnapshot(
                deviceAbi = nativeBridge.deviceAbi,
                librariesSizeBytes = libsSize,
                assetsSizeBytes = assetsSize,
                totalRuntimeBytes = totalBytes,
                nativeLibraries = nativeLibs,
            )
        }

        val mcVer = instance.mcVersion
        val verDir = File(versionsRoot, mcVer)
        val verJsonFile = File(verDir, "$mcVer.json")
        val clientJarFile = File(verDir, "$mcVer.jar")
        val loaderFile = File(verDir, "${instance.loaderType.lowercase()}-profile.json")

        val verJson = if (verJsonFile.exists()) runCatching { JSONObject(verJsonFile.readText()) }.getOrNull() else null
        val loaderMeta = if (loaderFile.exists()) runCatching { JSONObject(loaderFile.readText()) }.getOrNull() else null

        val expectedLibs = buildExpectedLibraryCount(verJson, loaderMeta)
        val installedLibs = countJarFiles(librariesRoot)

        val assetIndexId = verJson?.optJSONObject("assetIndex")?.optString("id").orEmpty()
        var expectedAssets = 0
        var installedAssets = 0
        if (assetIndexId.isNotBlank()) {
            val indexFile = File(assetIndexesRoot, "$assetIndexId.json")
            if (indexFile.exists()) {
                runCatching {
                    val objects = JSONObject(indexFile.readText()).optJSONObject("objects")
                    if (objects != null) {
                        val keys = objects.keys()
                        while (keys.hasNext()) {
                            val key = keys.next()
                            val hash = objects.optJSONObject(key)?.optString("hash").orEmpty()
                            if (hash.length >= 2) {
                                expectedAssets++
                                val objFile = File(assetObjectsRoot, "${hash.substring(0, 2)}/$hash")
                                if (objFile.exists() && objFile.length() > 0L) installedAssets++
                            }
                        }
                    }
                }
            }
        }

        RuntimeSnapshot(
            deviceAbi = nativeBridge.deviceAbi,
            requiredJavaVersion = requiredJavaForVersion(mcVer),
            instanceId = instance.id,
            mcVersion = mcVer,
            loaderType = instance.loaderType,
            hasVersionJson = verJsonFile.exists() && verJsonFile.length() > 100L,
            hasClientJar = clientJarFile.exists() && clientJarFile.length() > 100_000L,
            clientJarBytes = if (clientJarFile.exists()) clientJarFile.length() else 0L,
            hasLoaderProfile = loaderFile.exists() && loaderFile.length() > 20L,
            loaderResolvedVersion = loaderMeta?.optString("id").orEmpty().ifBlank { instance.loaderVersion },
            installedLibraryCount = installedLibs,
            expectedLibraryCount = expectedLibs,
            assetIndexId = assetIndexId,
            installedAssetCount = installedAssets,
            expectedAssetCount = expectedAssets,
            librariesSizeBytes = libsSize,
            assetsSizeBytes = assetsSize,
            totalRuntimeBytes = totalBytes,
            hasJreReady = jreManager.findInstalledJre(requiredJavaForVersion(mcVer)) != null,
            nativeLibraries = nativeLibs,
        )
    }

    /**
     * Builds a ready-to-launch `NativeLaunchSpec` with merged `inheritsFrom` profile,
     * resolved classpath JARs, mainClass, and installed OpenJDK JRE paths.
     */
    fun buildNativeLaunchSpec(
        instance: InstanceEntity,
        playerName: String,
        uuid: String,
        accessToken: String,
        userType: String,
        rendererCode: String,
        resolutionWidth: Int,
        resolutionHeight: Int,
        serverAddress: String,
        gameDir: File,
    ): NativeLaunchSpec {
        val mcVer = instance.mcVersion
        val verDir = File(versionsRoot, mcVer)
        val verJsonFile = File(verDir, "$mcVer.json")
        val clientJarFile = File(verDir, "$mcVer.jar")
        val loaderFile = File(verDir, "${instance.loaderType.lowercase()}-profile.json")

        val parentJson = if (verJsonFile.exists()) runCatching { JSONObject(verJsonFile.readText()) }.getOrNull() else null
        val loaderJson = if (loaderFile.exists()) runCatching { JSONObject(loaderFile.readText()) }.getOrNull() else null
        val effectiveJson = when {
            parentJson != null && loaderJson != null -> ForgeInstallerProcessor.mergeInheritsFrom(parentJson, loaderJson)
            loaderJson != null -> loaderJson
            else -> parentJson
        }

        val mainClass = effectiveJson?.optString("mainClass")?.takeIf { it.isNotBlank() } ?: when (instance.loaderType) {
            LoaderType.FABRIC.name -> "net.fabricmc.loader.impl.launch.knot.KnotClient"
            LoaderType.QUILT.name -> "org.quiltmc.loader.impl.launch.knot.KnotClient"
            LoaderType.FORGE.name, LoaderType.NEOFORGE.name -> "cpw.mods.bootstraplauncher.BootstrapLauncher"
            else -> "net.minecraft.client.main.Main"
        }

        val assetIndexId = parentJson?.optJSONObject("assetIndex")?.optString("id").orEmpty()
        val javaVer = requiredJavaForVersion(mcVer)
        val jre = jreManager.findInstalledJre(javaVer) ?: jreManager.findAnyInstalledJre()

        val cpJars = mutableListOf<File>()
        if (librariesRoot.exists()) {
            librariesRoot.walkTopDown()
                .filter { it.isFile && it.name.endsWith(".jar") && !it.name.endsWith("-installer.jar") }
                .forEach { cpJars += it }
        }

        return NativeLaunchSpec(
            instanceId = instance.id,
            mcVersion = mcVer,
            loaderType = instance.loaderType,
            javaVersion = javaVer,
            ramMb = instance.ramMb,
            jvmArgs = instance.jvmArgs,
            rendererCode = rendererCode,
            resolutionWidth = resolutionWidth,
            resolutionHeight = resolutionHeight,
            playerName = playerName,
            uuid = uuid,
            accessToken = accessToken,
            userType = userType,
            serverAddress = serverAddress,
            assetIndexId = assetIndexId,
            gameDir = gameDir.apply { mkdirs() },
            librariesDir = librariesRoot,
            assetsDir = assetsRoot,
            versionJar = clientJarFile,
            mainClass = mainClass,
            classpathJars = cpJars,
            javaHome = jre?.javaHome,
            libJvmPath = jre?.libJvmFile,
        )
    }

    suspend fun installInstancePackage(
        instance: InstanceEntity,
        scope: RuntimeInstallScope,
        onProgress: (RuntimeInstallProgress) -> Unit,
        onLog: (String) -> Unit,
    ): RuntimeSnapshot = withContext(Dispatchers.IO) {
        val mcVer = instance.mcVersion
        val verDir = File(versionsRoot, mcVer).apply { mkdirs() }
        val verJsonFile = File(verDir, "$mcVer.json")
        val clientJarFile = File(verDir, "$mcVer.jar")
        val startedAtMs = System.currentTimeMillis()
        val downloadedBytes = AtomicLong(0L)

        fun calcSpeed(): Long {
            val elapsedSec = ((System.currentTimeMillis() - startedAtMs) / 1000.0).coerceAtLeast(0.5)
            return (downloadedBytes.get() / elapsedSec).toLong()
        }

        // Always ensure Mojang version JSON is present
        val versionJson = ensureVersionJson(mcVer, verJsonFile, onProgress, onLog)

        val isAll = scope == RuntimeInstallScope.ALL
        fun libFrac(done: Int, total: Int): Float {
            val raw = if (total <= 0) 0f else (done.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            return if (isAll) 0.06f + raw * 0.30f else raw
        }
        fun assetFrac(done: Int, total: Int): Float {
            val raw = if (total <= 0) 0f else (done.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            return if (isAll) 0.36f + raw * 0.64f else raw
        }

        if (scope == RuntimeInstallScope.LIBRARIES || scope == RuntimeInstallScope.ALL) {
            // 1. Mod loader profile JSON + Maven coords
            val loaderTasks = mutableListOf<MavenDownloadTask>()
            val loaderType = LoaderType.entries.firstOrNull { it.name == instance.loaderType } ?: LoaderType.VANILLA
            val loaderProfileFile = File(verDir, "${loaderType.name.lowercase()}-profile.json")
            if (loaderType != LoaderType.VANILLA) {
                onProgress(
                    RuntimeInstallProgress(
                        stage = "Resolving ${loaderType.label}",
                        currentItem = "$mcVer loader profile",
                        completedItems = 0,
                        totalItems = 1,
                        bytesDownloaded = downloadedBytes.get(),
                        speedBytesPerSec = calcSpeed(),
                        overallFraction = if (isAll) 0.04f else 0.05f,
                    )
                )
                loaderTasks += resolveLoaderProfileAndLibraries(
                    loaderType = loaderType,
                    mcVersion = mcVer,
                    preferredVersion = instance.loaderVersion,
                    profileOutFile = loaderProfileFile,
                    onLog = onLog,
                )
            }

            // 2. Mojang client.jar + lean cross-platform Java libraries
            val mojangLibTasks = parseMojangLibraryTasks(versionJson)
            val allLibTasks = (loaderTasks + mojangLibTasks).distinctBy { it.relativePath }
            val totalLibs = allLibTasks.size + 1

            val clientObj = versionJson.optJSONObject("downloads")?.optJSONObject("client")
            val clientUrl = clientObj?.optString("url").orEmpty()
            val clientSha1 = clientObj?.optString("sha1")?.takeIf { it.isNotBlank() }
            if (clientUrl.isBlank()) {
                throw IllegalStateException("No client.jar URL found for $mcVer.")
            }

            onProgress(
                RuntimeInstallProgress(
                    stage = "Verifying Minecraft Client",
                    currentItem = "$mcVer.jar",
                    completedItems = 0,
                    totalItems = totalLibs,
                    bytesDownloaded = downloadedBytes.get(),
                    speedBytesPerSec = calcSpeed(),
                )
            )
            if (!isValidFile(clientJarFile, clientSha1)) {
                val b = downloadToFile(clientUrl, clientJarFile, clientSha1)
                downloadedBytes.addAndGet(b)
                onLog("Downloaded & SHA-1 verified $mcVer.jar (${formatBytes(clientJarFile.length())})")
            } else {
                onLog("Verified cached $mcVer.jar")
            }

            val completedLibs = AtomicInteger(1)
            val skippedLibs = AtomicInteger(0)
            val emitMutex = Mutex()
            val semaphore = Semaphore(4)

            coroutineScope {
                allLibTasks.map { task ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            val dest = File(librariesRoot, task.relativePath)
                            if (!isValidFile(dest, task.expectedSha1)) {
                                try {
                                    val b = downloadToFile(task.url, dest, task.expectedSha1)
                                    downloadedBytes.addAndGet(b)
                                } catch (c: CancellationException) {
                                    throw c
                                } catch (e: Exception) {
                                    skippedLibs.incrementAndGet()
                                    onLog("Skipped ${dest.name}: ${e.localizedMessage}")
                                }
                            }
                            val done = completedLibs.incrementAndGet()
                            emitMutex.withLock {
                                onProgress(
                                    RuntimeInstallProgress(
                                        stage = "Downloading Libraries",
                                        currentItem = dest.name,
                                        completedItems = done,
                                        totalItems = totalLibs,
                                        bytesDownloaded = downloadedBytes.get(),
                                        speedBytesPerSec = calcSpeed(),
                                        overallFraction = libFrac(done, totalLibs),
                                    )
                                )
                            }
                        }
                    }
                }.awaitAll()
            }
            onLog("Libraries ready: ${countJarFiles(librariesRoot)} JAR(s) (${skippedLibs.get()} optional skipped).")

            // 3. Ensure OpenJDK arm64 runtime for this Minecraft version (Java 8/17/21)
            val neededJava = requiredJavaForVersion(mcVer)
            val jreInfo = runCatching {
                jreManager.ensureJreInstalled(
                    javaVersion = neededJava,
                    onProgress = { stage, item, frac, bytes ->
                        onProgress(
                            RuntimeInstallProgress(
                                stage = stage,
                                currentItem = item,
                                completedItems = (frac * 100).toInt(),
                                totalItems = 100,
                                bytesDownloaded = downloadedBytes.get() + bytes,
                                speedBytesPerSec = calcSpeed(),
                                overallFraction = if (isAll) 0.30f + frac * 0.06f else frac,
                            )
                        )
                    },
                    onLog = onLog,
                )
            }.onFailure { err ->
                onLog("OpenJDK $neededJava note: ${err.localizedMessage}")
            }.getOrNull()

            // 4. Headless Forge / NeoForge installer processor execution
            val loaderTypeEnum = LoaderType.entries.firstOrNull { it.name == instance.loaderType } ?: LoaderType.VANILLA
            if (loaderTypeEnum == LoaderType.FORGE || loaderTypeEnum == LoaderType.NEOFORGE) {
                val installerJar = librariesRoot.walkTopDown().firstOrNull {
                    it.isFile && it.name.endsWith("-installer.jar") &&
                        (it.name.contains(mcVer) || it.name.contains(loaderTypeEnum.name.lowercase()))
                }
                if (installerJar != null) {
                    runCatching {
                        val mergedOut = File(verDir, "${loaderTypeEnum.name.lowercase()}-profile.json")
                        val installProfileOut = File(verDir, "${loaderTypeEnum.name.lowercase()}-install-profile.json")
                        val (installProfile, childVersionJson) = ForgeInstallerProcessor.extractInstallerMetadata(
                            installerJar = installerJar,
                            outVersionJsonFile = mergedOut,
                            outInstallProfileFile = installProfileOut,
                        )
                        val merged = ForgeInstallerProcessor.mergeInheritsFrom(versionJson, childVersionJson)
                        mergedOut.writeText(merged.toString(2))
                        val procResult = ForgeInstallerProcessor.runProcessors(
                            installerJar = installerJar,
                            installProfile = installProfile,
                            mergedVersionJson = merged,
                            vanillaClientJar = clientJarFile,
                            librariesRoot = librariesRoot,
                            runtimeRoot = runtimeRoot,
                            jreInfo = jreInfo,
                            onLog = onLog,
                        )
                        onLog("${loaderTypeEnum.label} ready (${procResult.processorCountExecuted} processor(s) executed, main=${procResult.mainClass})")
                    }.onFailure { err ->
                        onLog("${loaderTypeEnum.label} processor note: ${err.localizedMessage}")
                    }
                }
            }
        }

        if (scope == RuntimeInstallScope.ASSETS || scope == RuntimeInstallScope.ALL) {
            downloadAssetIndexAndObjects(
                versionJson = versionJson,
                downloadedBytes = downloadedBytes,
                calcSpeed = ::calcSpeed,
                fractionMapper = ::assetFrac,
                onProgress = onProgress,
                onLog = onLog,
            )
        }

        val finalSnap = inspectInstance(instance)
        onProgress(
            RuntimeInstallProgress(
                stage = "Ready",
                currentItem = "${finalSnap.installedLibraryCount} JARs • ${finalSnap.installedAssetCount} assets",
                completedItems = 1,
                totalItems = 1,
                bytesDownloaded = downloadedBytes.get(),
                speedBytesPerSec = calcSpeed(),
                overallFraction = 1f,
            )
        )
        finalSnap
    }

    private suspend fun ensureVersionJson(
        mcVer: String,
        verJsonFile: File,
        onProgress: (RuntimeInstallProgress) -> Unit,
        onLog: (String) -> Unit,
    ): JSONObject {
        if (verJsonFile.exists() && verJsonFile.length() > 100L) {
            runCatching { return JSONObject(verJsonFile.readText()) }
        }
        onProgress(RuntimeInstallProgress("Connecting to Mojang", "version_manifest_v2.json", 0, 1, 0L))
        val manifestText = fetchText("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json")
        val versionsArray = JSONObject(manifestText).optJSONArray("versions") ?: JSONArray()
        var versionUrl: String? = null
        for (i in 0 until versionsArray.length()) {
            val item = versionsArray.optJSONObject(i) ?: continue
            if (item.optString("id") == mcVer) {
                versionUrl = item.optString("url")
                break
            }
        }
        if (versionUrl.isNullOrBlank()) {
            throw IllegalStateException("Minecraft version '$mcVer' was not found in Mojang manifest.")
        }
        onProgress(RuntimeInstallProgress("Downloading Version JSON", "$mcVer.json", 0, 1, 0L))
        val detail = fetchText(versionUrl)
        verJsonFile.writeText(detail)
        onLog("Fetched Mojang metadata for $mcVer")
        return JSONObject(detail)
    }

    private suspend fun downloadAssetIndexAndObjects(
        versionJson: JSONObject,
        downloadedBytes: AtomicLong,
        calcSpeed: () -> Long,
        fractionMapper: (done: Int, total: Int) -> Float,
        onProgress: (RuntimeInstallProgress) -> Unit,
        onLog: (String) -> Unit,
    ) {
        val assetIndexObj = versionJson.optJSONObject("assetIndex")
            ?: throw IllegalStateException("No assetIndex metadata found in version JSON.")
        val indexId = assetIndexObj.optString("id")
        val indexUrl = assetIndexObj.optString("url")
        val indexSha1 = assetIndexObj.optString("sha1")?.takeIf { it.isNotBlank() }
        if (indexId.isBlank() || indexUrl.isBlank()) {
            throw IllegalStateException("Invalid assetIndex metadata.")
        }

        val indexFile = File(assetIndexesRoot, "$indexId.json")
        onProgress(
            RuntimeInstallProgress(
                stage = "Fetching Asset Index",
                currentItem = "$indexId.json",
                completedItems = 0,
                totalItems = 1,
                bytesDownloaded = downloadedBytes.get(),
                speedBytesPerSec = calcSpeed(),
                overallFraction = fractionMapper(0, 1),
            )
        )
        if (!isValidFile(indexFile, indexSha1)) {
            downloadedBytes.addAndGet(downloadToFile(indexUrl, indexFile, indexSha1))
            onLog("Downloaded asset index '$indexId.json'")
        }

        val objectsJson = JSONObject(indexFile.readText()).optJSONObject("objects") ?: JSONObject()
        val tasks = mutableListOf<AssetObjectTask>()
        val keys = objectsJson.keys()
        while (keys.hasNext()) {
            val name = keys.next()
            val entry = objectsJson.optJSONObject(name) ?: continue
            val hash = entry.optString("hash")
            val size = entry.optLong("size", 0L)
            if (hash.length >= 2) {
                tasks += AssetObjectTask(hash = hash, size = size, virtualName = name)
            }
        }
        val uniqueTasks = tasks.distinctBy { it.hash }
        val total = uniqueTasks.size
        val doneCount = AtomicInteger(0)
        val skippedCount = AtomicInteger(0)
        val emitMutex = Mutex()
        val lastEmitMs = AtomicLong(0L)
        val semaphore = Semaphore(6)

        onLog("Syncing $total Mojang asset objects (sounds, textures, languages)...")

        coroutineScope {
            uniqueTasks.map { task ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        val prefix = task.hash.substring(0, 2)
                        val dest = File(assetObjectsRoot, "$prefix/${task.hash}")
                        val alreadyGood = dest.exists() && (task.size <= 0L || dest.length() == task.size)
                        if (!alreadyGood) {
                            val url = "https://resources.download.minecraft.net/$prefix/${task.hash}"
                            try {
                                downloadedBytes.addAndGet(downloadToFile(url, dest, task.hash))
                            } catch (c: CancellationException) {
                                throw c
                            } catch (_: Exception) {
                                skippedCount.incrementAndGet()
                            }
                        }
                        val done = doneCount.incrementAndGet()
                        val now = System.currentTimeMillis()
                        if (done == total || now - lastEmitMs.get() > 110L) {
                            emitMutex.withLock {
                                lastEmitMs.set(now)
                                onProgress(
                                    RuntimeInstallProgress(
                                        stage = "Downloading Assets & Sounds",
                                        currentItem = task.virtualName.substringAfterLast('/'),
                                        completedItems = done,
                                        totalItems = total,
                                        bytesDownloaded = downloadedBytes.get(),
                                        speedBytesPerSec = calcSpeed(),
                                        overallFraction = fractionMapper(done, total),
                                    )
                                )
                            }
                        }
                    }
                }
            }.awaitAll()
        }
        onLog("Assets synced: ${total - skippedCount.get()}/$total object(s) verified (${formatBytes(calculateDirectorySize(assetsRoot))}).")
    }

    suspend fun clearRuntimeLibraries(): Long = withContext(Dispatchers.IO) {
        val freed = calculateDirectorySize(versionsRoot) +
            calculateDirectorySize(librariesRoot) +
            calculateDirectorySize(assetsRoot)
        versionsRoot.deleteRecursively()
        librariesRoot.deleteRecursively()
        assetsRoot.deleteRecursively()
        versionsRoot.mkdirs()
        librariesRoot.mkdirs()
        assetIndexesRoot.mkdirs()
        assetObjectsRoot.mkdirs()
        freed
    }

    private fun resolveLoaderProfileAndLibraries(
        loaderType: LoaderType,
        mcVersion: String,
        preferredVersion: String,
        profileOutFile: File,
        onLog: (String) -> Unit,
    ): List<MavenDownloadTask> {
        val tasks = mutableListOf<MavenDownloadTask>()
        when (loaderType) {
            LoaderType.FABRIC -> {
                val ver = resolveFabricVersion(mcVersion, preferredVersion)
                val profileJsonText = fetchText("https://meta.fabricmc.net/v2/versions/loader/$mcVersion/$ver/profile/json")
                profileOutFile.writeText(profileJsonText)
                val json = JSONObject(profileJsonText)
                parseSimpleMavenLibraries(json.optJSONArray("libraries"), "https://maven.fabricmc.net/", tasks)
                onLog("Resolved Fabric Loader $ver (${tasks.size} library JARs)")
            }
            LoaderType.QUILT -> {
                val ver = resolveQuiltVersion(mcVersion, preferredVersion)
                val profileJsonText = fetchText("https://meta.quiltmc.org/v3/versions/loader/$mcVersion/$ver/profile/json")
                profileOutFile.writeText(profileJsonText)
                val json = JSONObject(profileJsonText)
                parseSimpleMavenLibraries(json.optJSONArray("libraries"), "https://maven.quiltmc.org/repository/release/", tasks)
                onLog("Resolved Quilt Loader $ver (${tasks.size} library JARs)")
            }
            LoaderType.FORGE -> {
                val promoText = fetchText("https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json")
                val promos = JSONObject(promoText).optJSONObject("promos")
                val forgeBuild = promos?.optString("$mcVersion-recommended")?.takeIf { it.isNotBlank() }
                    ?: promos?.optString("$mcVersion-latest")?.takeIf { it.isNotBlank() }
                    ?: preferredVersion.takeIf { it.isNotBlank() && it != "recommended" && it != "latest" }
                    ?: "latest"
                val artifactVer = "$mcVersion-$forgeBuild"
                val installerUrl = "https://maven.minecraftforge.net/net/minecraftforge/forge/$artifactVer/forge-$artifactVer-installer.jar"
                val meta = JSONObject().apply {
                    put("id", "forge-$artifactVer")
                    put("mcVersion", mcVersion)
                    put("loaderVersion", forgeBuild)
                    put("installerUrl", installerUrl)
                    put("mainClass", "cpw.mods.bootstraplauncher.BootstrapLauncher")
                }
                profileOutFile.writeText(meta.toString(2))
                if (forgeBuild != "latest") {
                    tasks += MavenDownloadTask(
                        relativePath = "net/minecraftforge/forge/$artifactVer/forge-$artifactVer-installer.jar",
                        url = installerUrl,
                        expectedSha1 = null,
                    )
                }
                onLog("Resolved Forge $artifactVer profile")
            }
            LoaderType.NEOFORGE -> {
                val metaText = fetchText("https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/neoforge")
                val versions = JSONObject(metaText).optJSONArray("versions") ?: JSONArray()
                val mcMinor = mcVersion.removePrefix("1.")
                var resolved = preferredVersion.takeIf { it.isNotBlank() && it != "recommended" && it != "latest" }
                if (resolved == null) {
                    for (i in versions.length() - 1 downTo 0) {
                        val v = versions.optString(i)
                        if (v.startsWith("$mcMinor.")) {
                            resolved = v
                            break
                        }
                    }
                }
                val finalVer = resolved ?: "latest"
                val installerUrl = "https://maven.neoforged.net/releases/net/neoforged/neoforge/$finalVer/neoforge-$finalVer-installer.jar"
                val meta = JSONObject().apply {
                    put("id", "neoforge-$finalVer")
                    put("mcVersion", mcVersion)
                    put("loaderVersion", finalVer)
                    put("installerUrl", installerUrl)
                    put("mainClass", "cpw.mods.bootstraplauncher.BootstrapLauncher")
                }
                profileOutFile.writeText(meta.toString(2))
                if (finalVer != "latest") {
                    tasks += MavenDownloadTask(
                        relativePath = "net/neoforged/neoforge/$finalVer/neoforge-$finalVer-installer.jar",
                        url = installerUrl,
                        expectedSha1 = null,
                    )
                }
                onLog("Resolved NeoForge $finalVer profile")
            }
            LoaderType.VANILLA -> Unit
        }
        return tasks
    }

    private fun resolveFabricVersion(mcVersion: String, preferred: String): String {
        if (preferred.isNotBlank() && preferred != "recommended" && preferred != "latest" && preferred != "vanilla") {
            return preferred
        }
        val arr = JSONArray(fetchText("https://meta.fabricmc.net/v2/versions/loader/$mcVersion"))
        for (i in 0 until arr.length()) {
            val loader = arr.optJSONObject(i)?.optJSONObject("loader") ?: continue
            if (loader.optBoolean("stable")) return loader.optString("version")
        }
        return arr.optJSONObject(0)?.optJSONObject("loader")?.optString("version") ?: "0.16.10"
    }

    private fun resolveQuiltVersion(mcVersion: String, preferred: String): String {
        if (preferred.isNotBlank() && preferred != "recommended" && preferred != "latest" && preferred != "vanilla") {
            return preferred
        }
        val arr = JSONArray(fetchText("https://meta.quiltmc.org/v3/versions/loader/$mcVersion"))
        return arr.optJSONObject(0)?.optJSONObject("loader")?.optString("version") ?: "0.27.1"
    }

    private fun parseSimpleMavenLibraries(
        libs: JSONArray?,
        defaultRepo: String,
        out: MutableList<MavenDownloadTask>,
    ) {
        if (libs == null) return
        for (i in 0 until libs.length()) {
            val obj = libs.optJSONObject(i) ?: continue
            val name = obj.optString("name")
            val rel = mavenCoordToPath(name) ?: continue
            val base = obj.optString("url").ifBlank { defaultRepo }.let { if (it.endsWith("/")) it else "$it/" }
            out += MavenDownloadTask(
                relativePath = rel,
                url = "$base$rel",
                expectedSha1 = obj.optString("sha1").takeIf { it.isNotBlank() },
            )
        }
    }

    private fun parseMojangLibraryTasks(versionJson: JSONObject): List<MavenDownloadTask> {
        val libs = versionJson.optJSONArray("libraries") ?: return emptyList()
        val tasks = mutableListOf<MavenDownloadTask>()
        for (i in 0 until libs.length()) {
            val lib = libs.optJSONObject(i) ?: continue
            val artifact = lib.optJSONObject("downloads")?.optJSONObject("artifact") ?: continue
            val path = artifact.optString("path")
            val url = artifact.optString("url")
            if (path.isBlank() || url.isBlank()) continue
            val lower = path.lowercase()
            if (
                lower.contains("natives-windows") ||
                lower.contains("natives-macos") ||
                lower.contains("natives-osx") ||
                lower.contains("natives-linux") ||
                lower.contains("text2speech") ||
                lower.contains("ca-weblaf")
            ) {
                continue
            }
            tasks += MavenDownloadTask(
                relativePath = path,
                url = url,
                expectedSha1 = artifact.optString("sha1").takeIf { it.isNotBlank() },
            )
        }
        return tasks
    }

    private fun buildExpectedLibraryCount(verJson: JSONObject?, loaderMeta: JSONObject?): Int {
        var total = 0
        if (verJson != null) total += parseMojangLibraryTasks(verJson).size
        if (loaderMeta != null) total += loaderMeta.optJSONArray("libraries")?.length() ?: 0
        return total
    }

    private fun mavenCoordToPath(coord: String): String? {
        val parts = coord.split(":")
        if (parts.size < 3) return null
        val groupPath = parts[0].replace('.', '/')
        val artifact = parts[1]
        val version = parts[2]
        val classifier = parts.getOrNull(3)
        val fileName = if (classifier.isNullOrBlank()) "$artifact-$version.jar" else "$artifact-$version-$classifier.jar"
        return "$groupPath/$artifact/$version/$fileName"
    }

    private fun fetchText(url: String): String {
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code} from ${resp.request.url.host}")
            return resp.body?.string().orEmpty()
        }
    }

    private fun downloadToFile(url: String, dest: File, expectedSha1: String?): Long {
        dest.parentFile?.mkdirs()
        val tmp = File(dest.parentFile, "${dest.name}.part")
        val digest = MessageDigest.getInstance("SHA-1")
        var total = 0L

        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code} downloading ${dest.name}")
            val body = resp.body ?: throw IllegalStateException("Empty response for ${dest.name}")
            body.byteStream().use { input ->
                FileOutputStream(tmp).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        output.write(buf, 0, read)
                        digest.update(buf, 0, read)
                        total += read
                    }
                    output.flush()
                }
            }
        }

        if (!expectedSha1.isNullOrBlank()) {
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actual.equals(expectedSha1, ignoreCase = true)) {
                tmp.delete()
                throw IllegalStateException("SHA-1 mismatch for ${dest.name}")
            }
        }

        if (dest.exists()) dest.delete()
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
        return total
    }

    private fun isValidFile(file: File, expectedSha1: String?): Boolean {
        if (!file.exists() || file.length() <= 0L) return false
        if (expectedSha1.isNullOrBlank()) return true
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-1")
            file.inputStream().use { input ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    digest.update(buf, 0, read)
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            actual.equals(expectedSha1, ignoreCase = true)
        }.getOrDefault(false)
    }

    private fun countJarFiles(dir: File): Int =
        if (!dir.exists()) 0 else dir.walkTopDown().count { it.isFile && it.name.endsWith(".jar") }

    private fun calculateDirectorySize(dir: File): Long =
        if (!dir.exists()) 0L else dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    companion object {
        fun formatBytes(bytes: Long): String = when {
            bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1_048_576.0)
            bytes >= 1024L -> "%.0f KB".format(bytes / 1024.0)
            else -> "$bytes B"
        }

        fun formatSpeed(bytesPerSec: Long): String = when {
            bytesPerSec >= 1_048_576L -> "%.1f MB/s".format(bytesPerSec / 1_048_576.0)
            bytesPerSec >= 1024L -> "%.0f KB/s".format(bytesPerSec / 1024.0)
            else -> ""
        }
    }
}
