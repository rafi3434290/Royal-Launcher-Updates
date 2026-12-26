package com.example.data.network

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val latestTag: String,
    val releaseName: String,
    val notes: String,
    val apkDownloadUrl: String?,
    val releasePageUrl: String,
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data object NotConfigured : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

object AppUpdateChecker {
    const val DEFAULT_GITHUB_REPO = "rafi3434290/Royal-Launcher-Updates"

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    fun getCurrentVersionName(context: Context): String {
        return runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName ?: "1.0"
        }.getOrDefault("1.0")
    }

    suspend fun checkForUpdate(
        context: Context,
        repoOrManifestUrl: String,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val target = repoOrManifestUrl.trim()
        if (target.isBlank()) return@withContext UpdateCheckResult.NotConfigured

        val currentVersion = getCurrentVersionName(context)
        val isManifestUrl = target.startsWith("https://", ignoreCase = true) ||
            target.startsWith("http://", ignoreCase = true)

        val requestUrl = if (isManifestUrl) {
            target
        } else {
            val cleanRepo = target
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .trim('/')
            if (!cleanRepo.contains('/') || cleanRepo.split('/').size != 2) {
                return@withContext UpdateCheckResult.Error("Enter GitHub repo as owner/repo (e.g. name/royal-launcher) or a JSON URL.")
            }
            "https://api.github.com/repos/$cleanRepo/releases/latest"
        }

        return@withContext runCatching {
            val request = Request.Builder()
                .url(requestUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "RoyalLauncher-Android/$currentVersion")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@runCatching UpdateCheckResult.Error("Server returned HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)

                val info = if (isManifestUrl) {
                    val version = json.optString("version", json.optString("tag_name", "")).trim()
                    val apkUrl = json.optString("apkUrl", json.optString("download_url", "")).takeIf { it.isNotBlank() }
                    val pageUrl = json.optString("releaseUrl", apkUrl ?: target)
                    AppUpdateInfo(
                        latestTag = version,
                        releaseName = json.optString("title", "Royal Launcher $version"),
                        notes = json.optString("notes", "A new version of Royal Launcher is ready to download."),
                        apkDownloadUrl = apkUrl,
                        releasePageUrl = pageUrl,
                    )
                } else {
                    val tag = json.optString("tag_name", "").trim()
                    val title = json.optString("name", tag).ifBlank { "Royal Launcher $tag" }
                    val notes = json.optString("body", "Bug fixes and improvements.").ifBlank { "New update available." }
                    val htmlUrl = json.optString("html_url", "https://github.com")
                    var apkUrl: String? = null
                    val assets = json.optJSONArray("assets")
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.optJSONObject(i) ?: continue
                            val assetName = asset.optString("name", "")
                            if (assetName.endsWith(".apk", ignoreCase = true)) {
                                apkUrl = asset.optString("browser_download_url", "").takeIf { it.isNotBlank() }
                                break
                            }
                        }
                    }
                    AppUpdateInfo(
                        latestTag = tag,
                        releaseName = title,
                        notes = notes,
                        apkDownloadUrl = apkUrl,
                        releasePageUrl = htmlUrl,
                    )
                }

                if (info.latestTag.isBlank()) {
                    return@runCatching UpdateCheckResult.Error("No version tag found in release.")
                }

                if (isNewerVersion(info.latestTag, currentVersion)) {
                    UpdateCheckResult.UpdateAvailable(info)
                } else {
                    UpdateCheckResult.UpToDate(currentVersion)
                }
            }
        }.getOrElse { err ->
            UpdateCheckResult.Error(err.localizedMessage ?: "Failed to check for updates.")
        }
    }

    /**
     * Compares semver strings like "v1.2.0" vs "1.0" safely.
     */
    internal fun isNewerVersion(latestRaw: String, currentRaw: String): Boolean {
        val latest = parseParts(latestRaw)
        val current = parseParts(currentRaw)
        val maxLen = maxOf(latest.size, current.size)
        for (i in 0 until maxLen) {
            val l = latest.getOrElse(i) { 0 }
            val c = current.getOrElse(i) { 0 }
            if (l > c) return true
            if (l < c) return false
        }
        return false
    }

    private fun parseParts(raw: String): List<Int> {
        return raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
            .split('.')
            .map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
    }

    /**
     * Downloads the APK via Android DownloadManager (notification bar) or opens the release page.
     * Returns a user-facing status string.
     */
    fun downloadOrOpenUpdate(context: Context, info: AppUpdateInfo): String {
        val apkUrl = info.apkDownloadUrl
        if (!apkUrl.isNullOrBlank() && apkUrl.startsWith("https://", ignoreCase = true)) {
            val started = runCatching {
                val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                    ?: return@runCatching false
                val safeTag = info.latestTag.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val request = DownloadManager.Request(Uri.parse(apkUrl))
                    .setTitle("Royal Launcher $safeTag")
                    .setDescription("Downloading update APK...")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "RoyalLauncher-$safeTag.apk")
                    .setMimeType("application/vnd.android.package-archive")
                dm.enqueue(request)
                true
            }.getOrDefault(false)
            if (started) {
                return "Downloading RoyalLauncher APK — tap the notification when finished to install."
            }
        }

        val fallbackUrl = apkUrl?.takeIf { it.isNotBlank() } ?: info.releasePageUrl
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "Opening update download page..."
        }.getOrElse {
            "Could not open download link."
        }
    }
}
