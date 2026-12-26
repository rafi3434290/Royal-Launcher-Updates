package com.example.data.runtime

import android.content.Context
import android.os.Build
import java.io.File

/**
 * Clean plug-in contract between Royal Launcher's Kotlin/Compose UI and the native
 * OpenJDK + LWJGL3/EGL execution engine compiled via Android NDK/CMake (`arm64-v8a`).
 */
data class NativeLaunchSpec(
    val instanceId: String,
    val mcVersion: String,
    val loaderType: String,
    val javaVersion: Int,
    val ramMb: Int,
    val jvmArgs: String,
    val rendererCode: String,
    val resolutionWidth: Int,
    val resolutionHeight: Int,
    val playerName: String,
    val uuid: String,
    val accessToken: String = "0",
    val userType: String = "legacy",
    val serverAddress: String,
    val assetIndexId: String = "",
    val gameDir: File,
    val librariesDir: File,
    val assetsDir: File,
    val versionJar: File,
    val mainClass: String = "net.minecraft.client.main.Main",
    val classpathJars: List<File> = emptyList(),
    val extraAppArgs: List<String> = emptyList(),
    val javaHome: File? = null,
    val libJvmPath: File? = null,
)

sealed class NativeLaunchResult {
    data class Started(val pidHint: String) : NativeLaunchResult()
    data class MissingNativeEngine(val missingLibraries: List<String>) : NativeLaunchResult()
    data class Failed(val reason: String) : NativeLaunchResult()
}

interface NativeRuntimeBridge {
    val deviceAbi: String
    fun inspectNativeLibraries(): List<NativeLibraryStatus>
    fun isNativeEngineReady(): Boolean = inspectNativeLibraries().all { it.isPresent }
    fun launch(spec: NativeLaunchSpec): NativeLaunchResult
}

/**
 * Real JNI-backed bridge using `RoyalNativeBridge` (`libpojavexec.so` + `libglfw.so`)
 * plus on-demand OpenJDK `libjvm.so` downloaded into `filesDir/runtime/jre/`.
 */
class DefaultNativeRuntimeBridge(private val context: Context) : NativeRuntimeBridge {

    private val jreManager = OpenJdkRuntimeManager(context)

    override val deviceAbi: String
        get() = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"

    private val nativeOverrideDir: File
        get() = File(context.filesDir, "runtime/native").apply { mkdirs() }

    override fun inspectNativeLibraries(): List<NativeLibraryStatus> {
        val apkNativeDir = context.applicationInfo.nativeLibraryDir?.let(::File)
        val installedJre = jreManager.findAnyInstalledJre()

        val checks = listOf(
            "libjvm.so" to "OpenJDK JVM",
            "libpojavexec.so" to "Android JNI Bridge",
            "libglfw.so" to "LWJGL3 Window",
        )
        return checks.map { (name, purpose) ->
            val resolved = when (name) {
                "libjvm.so" -> installedJre?.libJvmFile
                    ?: apkNativeDir?.let { File(it, name) }?.takeIf { it.exists() && it.length() > 0L }
                    ?: File(nativeOverrideDir, name).takeIf { it.exists() && it.length() > 0L }
                else -> apkNativeDir?.let { File(it, name) }?.takeIf { it.exists() && it.length() > 0L }
                    ?: File(nativeOverrideDir, name).takeIf { it.exists() && it.length() > 0L }
            }
            NativeLibraryStatus(
                fileName = name,
                purpose = purpose,
                isPresent = resolved != null,
                sizeBytes = resolved?.length() ?: 0L,
            )
        }
    }

    override fun launch(spec: NativeLaunchSpec): NativeLaunchResult {
        val missing = inspectNativeLibraries().filterNot { it.isPresent }.map { it.fileName }
        if (missing.isNotEmpty()) {
            return NativeLaunchResult.MissingNativeEngine(missing)
        }

        val jre = if (spec.libJvmPath != null && spec.javaHome != null && spec.libJvmPath.exists()) {
            InstalledJreInfo(spec.javaVersion, spec.javaHome, spec.libJvmPath, null)
        } else {
            jreManager.findInstalledJre(spec.javaVersion) ?: jreManager.findAnyInstalledJre()
        } ?: return NativeLaunchResult.MissingNativeEngine(listOf("libjvm.so"))

        if (!RoyalNativeBridge.loadLibraries()) {
            return NativeLaunchResult.Failed(
                "Could not load libpojavexec.so / libglfw.so: ${RoyalNativeBridge.loadError ?: "unknown error"}"
            )
        }

        // Build full classpath from resolved jars + client.jar
        val cpFiles = buildList {
            addAll(spec.classpathJars.filter { it.exists() && it.length() > 0L })
            if (spec.versionJar.exists() && spec.versionJar.length() > 0L) {
                add(spec.versionJar)
            }
        }.distinctBy { it.absolutePath }
        val classpath = cpFiles.joinToString(File.pathSeparator) { it.absolutePath }

        val xms = (spec.ramMb / 2).coerceAtLeast(512)
        val userTokens = spec.jvmArgs
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

        val jvmOptions = buildList {
            add("-Xms${xms}M")
            add("-Xmx${spec.ramMb}M")
            add("-Djava.library.path=${context.applicationInfo.nativeLibraryDir ?: nativeOverrideDir.absolutePath}")
            add("-Dorg.lwjgl.opengl.libname=${rendererLibFor(spec.rendererCode)}")
            add("-Dorg.lwjgl.opengl.Display.width=${spec.resolutionWidth}")
            add("-Dorg.lwjgl.opengl.Display.height=${spec.resolutionHeight}")
            add("-DPOJAV_RENDERER=${spec.rendererCode}")
            add("-Duser.home=${spec.gameDir.absolutePath}")
            add("-Djava.io.tmpdir=${context.cacheDir.absolutePath}")
            add("-Djava.awt.headless=true")
            addAll(userTokens)
            add("-Djava.class.path=$classpath")
        }

        val appArgs = buildList {
            add("--username"); add(spec.playerName)
            add("--version"); add(spec.mcVersion)
            add("--gameDir"); add(spec.gameDir.absolutePath)
            add("--assetsDir"); add(spec.assetsDir.absolutePath)
            if (spec.assetIndexId.isNotBlank()) {
                add("--assetIndex"); add(spec.assetIndexId)
            }
            add("--uuid"); add(spec.uuid)
            add("--accessToken"); add(spec.accessToken.ifBlank { "0" })
            add("--userType"); add(spec.userType)
            add("--versionType"); add("RoyalLauncher")
            add("--width"); add(spec.resolutionWidth.toString())
            add("--height"); add(spec.resolutionHeight.toString())
            if (spec.serverAddress.isNotBlank()) {
                add("--quickPlayMultiplayer"); add(spec.serverAddress)
            }
            addAll(spec.extraAppArgs)
        }

        RoyalNativeBridge.setRenderer(spec.rendererCode)
        val code = RoyalNativeBridge.launchJvm(
            javaHome = jre.javaHome.absolutePath,
            libJvmPath = jre.libJvmFile.absolutePath,
            jvmArgs = jvmOptions.toTypedArray(),
            mainClass = spec.mainClass,
            appArgs = appArgs.toTypedArray(),
            gameDir = spec.gameDir.absolutePath,
        )

        return if (code == 0) {
            NativeLaunchResult.Started("jvm-${spec.instanceId}")
        } else {
            NativeLaunchResult.Failed("Native JVM launch rejected with code $code (${RoyalNativeBridge.getEngineInfo()})")
        }
    }

    private fun rendererLibFor(rendererCode: String): String = when (rendererCode) {
        "mobileglues" -> "libmobileglues.so"
        "vulkan_zink", "opengles3_desktopgl_zink_kopper" -> "libGLESv2_angle.so"
        else -> "libgl4es_114.so"
    }
}
