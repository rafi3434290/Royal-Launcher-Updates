package com.example.data.runtime

import android.content.Context
import com.example.data.network.NetworkClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.json.JSONArray
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest

data class InstalledJreInfo(
    val javaVersion: Int,
    val javaHome: File,
    val libJvmFile: File,
    val javaExecutable: File?,
)

/**
 * On-demand OpenJDK arm64-v8a runtime manager.
 * Downloads `jre8`, `jre17`, or `jre21` directly from
 * `PojavLauncherTeam/android-openjdk-build-multiarch` releases (keeping APK size tiny)
 * and extracts `.tar.xz` / `.tar.gz` archives into `filesDir/runtime/jre/jre{ver}`.
 */
class OpenJdkRuntimeManager(private val context: Context) {

    private val client = NetworkClient.okHttpClient

    val jreRoot: File
        get() = File(context.filesDir, "runtime/jre").apply { mkdirs() }

    fun getJreDir(javaVersion: Int): File = File(jreRoot, "jre$javaVersion")

    fun findInstalledJre(javaVersion: Int): InstalledJreInfo? {
        val dir = getJreDir(javaVersion)
        if (!dir.exists()) return null
        val libJvm = findLibJvm(dir) ?: return null
        val javaExec = findJavaBinary(dir)
        val home = resolveJavaHomeFromLibJvm(dir, libJvm)
        return InstalledJreInfo(
            javaVersion = javaVersion,
            javaHome = home,
            libJvmFile = libJvm,
            javaExecutable = javaExec,
        )
    }

    fun findAnyInstalledJre(): InstalledJreInfo? =
        listOf(21, 17, 8).firstNotNullOfOrNull { findInstalledJre(it) }

    suspend fun ensureJreInstalled(
        javaVersion: Int,
        onProgress: (stage: String, item: String, fraction: Float, bytes: Long) -> Unit,
        onLog: (String) -> Unit,
    ): InstalledJreInfo = withContext(Dispatchers.IO) {
        findInstalledJre(javaVersion)?.let { existing ->
            onLog("OpenJDK $javaVersion runtime already ready (${existing.libJvmFile.name})")
            return@withContext existing
        }

        val targetDir = getJreDir(javaVersion)
        val downloadUrl = resolveBestJreUrl(javaVersion)
        val ext = if (downloadUrl.endsWith(".tar.gz", ignoreCase = true)) ".tar.gz" else ".tar.xz"
        val archiveFile = File(jreRoot, "jre$javaVersion-arm64$ext")

        onLog("Downloading OpenJDK $javaVersion (arm64-v8a) from $downloadUrl")
        onProgress("Downloading OpenJDK $javaVersion", archiveFile.name, 0.05f, 0L)

        var bytesTotal = 0L
        val sha256 = MessageDigest.getInstance("SHA-256")
        val req = Request.Builder()
            .url(downloadUrl)
            .header("User-Agent", "RoyalLauncher-Android/1.0")
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("OpenJDK $javaVersion download failed (HTTP ${resp.code})")
            }
            val body = resp.body ?: throw IllegalStateException("Empty OpenJDK response body")
            val contentLength = body.contentLength().coerceAtLeast(1L)
            val tmp = File(jreRoot, "${archiveFile.name}.part")
            body.byteStream().use { input ->
                FileOutputStream(tmp).use { output ->
                    val buf = ByteArray(32 * 1024)
                    var lastEmit = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        output.write(buf, 0, read)
                        sha256.update(buf, 0, read)
                        bytesTotal += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmit > 150L) {
                            lastEmit = now
                            val frac = 0.05f + (bytesTotal.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f) * 0.65f
                            onProgress("Downloading OpenJDK $javaVersion", archiveFile.name, frac, bytesTotal)
                        }
                    }
                    output.flush()
                }
            }
            if (archiveFile.exists()) archiveFile.delete()
            if (!tmp.renameTo(archiveFile)) {
                tmp.copyTo(archiveFile, overwrite = true)
                tmp.delete()
            }
        }

        val digestHex = sha256.digest().joinToString("") { "%02x".format(it) }.take(12)
        onLog("Downloaded OpenJDK $javaVersion (${RuntimeEngineManager.formatBytes(bytesTotal)}, sha256:$digestHex...)")
        onProgress("Extracting OpenJDK $javaVersion", "Unpacking archive...", 0.72f, bytesTotal)

        if (targetDir.exists()) targetDir.deleteRecursively()
        targetDir.mkdirs()

        extractTarArchive(archiveFile, targetDir) { count ->
            if (count % 50 == 0) {
                val frac = (0.72f + (count / 900f).coerceAtMost(0.26f)).coerceAtMost(0.98f)
                onProgress("Extracting OpenJDK $javaVersion", "$count files unpacked", frac, bytesTotal)
            }
        }
        archiveFile.delete()

        val installed = findInstalledJre(javaVersion)
            ?: throw IllegalStateException("OpenJDK $javaVersion extracted, but libjvm.so was not found.")
        onLog("OpenJDK $javaVersion ready at ${installed.javaHome.absolutePath}")
        onProgress("OpenJDK $javaVersion Ready", installed.libJvmFile.name, 1f, bytesTotal)
        installed
    }

    private fun resolveBestJreUrl(javaVersion: Int): String {
        val dynamic = runCatching { queryGitHubForJre(javaVersion) }.getOrNull()
        if (!dynamic.isNullOrBlank()) return dynamic
        return when (javaVersion) {
            17 -> VERIFIED_JRE17_ANDROID_ARM64
            21 -> VERIFIED_JRE17_ANDROID_ARM64 // Fallback note: GitHub API returns jre21 when published
            else -> FALLBACK_JRE8_ANDROID_ARM64
        }
    }

    private fun queryGitHubForJre(javaVersion: Int): String? {
        val req = Request.Builder()
            .url("https://api.github.com/repos/PojavLauncherTeam/android-openjdk-build-multiarch/releases?per_page=30")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "RoyalLauncher-Android/1.0")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val releases = JSONArray(resp.body?.string().orEmpty())
            val versionTag = "jre$javaVersion"
            for (i in 0 until releases.length()) {
                val rel = releases.optJSONObject(i) ?: continue
                val name = rel.optString("name", "")
                val tag = rel.optString("tag_name", "")
                if (name.contains("iOS", ignoreCase = true) || tag.contains("ios", ignoreCase = true)) continue
                if (!tag.startsWith(versionTag, ignoreCase = true) && !name.contains("JRE$javaVersion", ignoreCase = true)) {
                    continue
                }
                val assets = rel.optJSONArray("assets") ?: continue
                for (j in 0 until assets.length()) {
                    val asset = assets.optJSONObject(j) ?: continue
                    val assetName = asset.optString("name", "").lowercase()
                    if (
                        (assetName.contains("arm64") || assetName.contains("aarch64")) &&
                        !assetName.contains("ios") &&
                        (assetName.endsWith(".tar.xz") || assetName.endsWith(".tar.gz"))
                    ) {
                        return asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                    }
                }
            }
            return null
        }
    }

    private fun extractTarArchive(archiveFile: File, destDir: File, onEntry: (Int) -> Unit) {
        val canonicalDest = destDir.canonicalPath
        val rawIn = BufferedInputStream(FileInputStream(archiveFile))
        val decompressed = if (archiveFile.name.endsWith(".tar.gz", ignoreCase = true)) {
            GzipCompressorInputStream(rawIn)
        } else {
            XZCompressorInputStream(rawIn)
        }
        var count = 0
        TarArchiveInputStream(decompressed).use { tar ->
            while (true) {
                val entry = tar.nextEntry ?: break
                val outFile = File(destDir, entry.name)
                if (!outFile.canonicalPath.startsWith(canonicalDest)) {
                    continue // Prevent Zip Slip / path traversal
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { out ->
                        tar.copyTo(out)
                    }
                    // Restore executable bit for bin/java and shared libraries
                    if ((entry.mode and 0b001_000_000) != 0 ||
                        outFile.parentFile?.name == "bin" ||
                        outFile.name.endsWith(".so")
                    ) {
                        outFile.setExecutable(true, false)
                    }
                }
                count++
                onEntry(count)
            }
        }
    }

    private fun findLibJvm(root: File): File? =
        root.walkTopDown().firstOrNull { it.isFile && it.name == "libjvm.so" && it.length() > 100_000L }

    private fun findJavaBinary(root: File): File? =
        root.walkTopDown().firstOrNull { it.isFile && it.name == "java" && it.parentFile?.name == "bin" }

    private fun resolveJavaHomeFromLibJvm(root: File, libJvm: File): File {
        var cur: File? = libJvm.parentFile
        while (cur != null && cur != root.parentFile) {
            if (cur.name == "lib") {
                return cur.parentFile ?: root
            }
            cur = cur.parentFile
        }
        return root
    }

    companion object {
        // Verified Android arm64 release asset from PojavLauncherTeam/android-openjdk-build-multiarch
        const val VERIFIED_JRE17_ANDROID_ARM64 =
            "https://github.com/PojavLauncherTeam/android-openjdk-build-multiarch/releases/download/jre17-ec28559/jre17-arm64-20210825-release.tar.xz"
        const val FALLBACK_JRE8_ANDROID_ARM64 =
            "https://github.com/PojavLauncherTeam/android-openjdk-build-multiarch/releases/download/jre8-40df388/jre8-arm64-20220811-release.tar.xz"
    }
}
