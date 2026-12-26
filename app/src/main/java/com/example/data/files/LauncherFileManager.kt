package com.example.data.files

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.InstanceEntity
import com.example.data.local.InstalledModEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class DownloadedModFile(
    val fileName: String,
    val fileSizeBytes: Long,
    val sha1Hex: String,
    val sha1Verified: Boolean,
)

class LauncherFileManager(private val context: Context) {

    val instancesRoot: File get() = File(context.filesDir, "instances").apply { mkdirs() }
    val skinsRoot: File get() = File(context.filesDir, "skins").apply { mkdirs() }

    fun getInstanceDir(instanceId: String): File =
        File(instancesRoot, instanceId).apply { mkdirs() }

    fun getContentDir(instanceId: String, folderName: String): File =
        File(getInstanceDir(instanceId), folderName).apply { mkdirs() }

    fun getModsDir(instanceId: String): File =
        getContentDir(instanceId, "mods")

    fun listFolderFiles(dir: File): List<File> =
        dir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }.orEmpty()

    fun clearLauncherCache(): Long {
        var deletedBytes = 0L
        context.cacheDir?.listFiles()?.forEach { file ->
            deletedBytes += file.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
            file.deleteRecursively()
        }
        return deletedBytes
    }

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return cleaned.ifBlank { "mod_${System.currentTimeMillis()}.jar" }
    }

    suspend fun saveStreamedContent(
        instanceId: String,
        folderName: String,
        targetFileName: String,
        expectedSha1: String?,
        body: ResponseBody,
        onProgress: (Float) -> Unit,
    ): DownloadedModFile = withContext(Dispatchers.IO) {
        val safeName = sanitizeFileName(targetFileName)
        val targetDir = getContentDir(instanceId, folderName)
        val tempFile = File(targetDir, "$safeName.tmp")
        val finalFile = File(targetDir, safeName)

        val totalBytes = body.contentLength()
        var downloaded = 0L
        val digest = MessageDigest.getInstance("SHA-1")

        body.byteStream().use { input ->
            FileOutputStream(tempFile).use { output ->
                val buffer = ByteArray(16 * 1024)
                var lastEmit = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                    digest.update(buffer, 0, read)
                    downloaded += read
                    val now = System.currentTimeMillis()
                    if (now - lastEmit > 60L || (totalBytes > 0L && downloaded >= totalBytes)) {
                        lastEmit = now
                        val progress = if (totalBytes > 0L) {
                            (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0.5f
                        }
                        onProgress(progress)
                    }
                }
                output.flush()
            }
        }

        val sha1Hex = digest.digest().joinToString("") { "%02x".format(it) }
        val verified = expectedSha1.isNullOrBlank() || expectedSha1.equals(sha1Hex, ignoreCase = true)

        if (!verified) {
            tempFile.delete()
            throw IllegalStateException("SHA-1 mismatch! Expected ${expectedSha1?.take(8)}, got ${sha1Hex.take(8)}")
        }

        if (finalFile.exists()) finalFile.delete()
        if (!tempFile.renameTo(finalFile)) {
            tempFile.copyTo(finalFile, overwrite = true)
            tempFile.delete()
        }
        onProgress(1f)

        DownloadedModFile(
            fileName = safeName,
            fileSizeBytes = finalFile.length(),
            sha1Hex = sha1Hex,
            sha1Verified = verified,
        )
    }

    suspend fun importLocalFile(instanceId: String, folderName: String, uri: Uri): DownloadedModFile = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val displayName = resolveDisplayName(uri) ?: "imported_${System.currentTimeMillis()}.jar"
        val safeName = sanitizeFileName(displayName)
        val finalFile = File(getContentDir(instanceId, folderName), safeName)
        val digest = MessageDigest.getInstance("SHA-1")

        val input = resolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to read the selected file.")
        input.use { stream ->
            FileOutputStream(finalFile).use { output ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = stream.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                    digest.update(buffer, 0, read)
                }
            }
        }

        val sha1Hex = digest.digest().joinToString("") { "%02x".format(it) }
        DownloadedModFile(
            fileName = safeName,
            fileSizeBytes = finalFile.length(),
            sha1Hex = sha1Hex,
            sha1Verified = true,
        )
    }

    suspend fun importLocalJar(instanceId: String, uri: Uri): DownloadedModFile {
        val displayName = resolveDisplayName(uri) ?: "imported.jar"
        if (!displayName.lowercase().endsWith(".jar")) {
            throw IllegalArgumentException("Please select a valid .jar mod file.")
        }
        return importLocalFile(instanceId, "mods", uri)
    }

    suspend fun saveSkinBytes(name: String, bytes: ByteArray): File = withContext(Dispatchers.IO) {
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IllegalArgumentException("Downloaded texture is not a valid PNG skin.")
        val normalized = when {
            decoded.width == 64 && decoded.height == 64 -> decoded
            decoded.width == 64 && decoded.height == 32 -> {
                val upgraded = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(upgraded)
                canvas.drawBitmap(decoded, 0f, 0f, null)
                decoded.recycle()
                upgraded
            }
            else -> {
                decoded.recycle()
                throw IllegalArgumentException("Skin texture dimensions must be 64x64 or 64x32.")
            }
        }
        val clean = name.replace(Regex("[^a-zA-Z0-9_]"), "_").lowercase()
        val file = File(skinsRoot, "online_${clean}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            normalized.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        normalized.recycle()
        file
    }

    fun toggleModFile(instanceId: String, folderName: String, currentFileName: String, enable: Boolean): String {
        val dir = getContentDir(instanceId, folderName)
        val currentFile = File(dir, currentFileName)
        val newName = if (enable) {
            currentFileName.removeSuffix(".disabled")
        } else {
            if (currentFileName.endsWith(".disabled")) currentFileName else "$currentFileName.disabled"
        }
        if (currentFile.exists() && newName != currentFileName) {
            val target = File(dir, newName)
            if (target.exists()) target.delete()
            currentFile.renameTo(target)
        }
        return newName
    }

    fun deleteModFile(instanceId: String, folderName: String, fileName: String) {
        val file = File(getContentDir(instanceId, folderName), fileName)
        if (file.exists()) file.delete()
    }

    fun deleteInstanceDir(instanceId: String) {
        val dir = File(instancesRoot, instanceId)
        if (dir.exists()) dir.deleteRecursively()
    }

    fun copyInstanceMods(sourceInstanceId: String, targetInstanceId: String) {
        val src = getModsDir(sourceInstanceId)
        val dst = getModsDir(targetInstanceId)
        if (src.exists()) {
            src.listFiles()?.forEach { file ->
                if (file.isFile) {
                    file.copyTo(File(dst, file.name), overwrite = true)
                }
            }
        }
    }

    suspend fun importSkinPng(uri: Uri): Pair<String, File> = withContext(Dispatchers.IO) {
        val displayName = (resolveDisplayName(uri) ?: "Custom Skin")
            .substringBeforeLast(".")
            .replace("_", " ")
            .ifBlank { "Custom Skin" }

        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Could not open the selected skin image.")
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IllegalArgumentException("Selected file is not a valid image.")

        val normalized = when {
            decoded.width == 64 && decoded.height == 64 -> decoded
            decoded.width == 64 && decoded.height == 32 -> {
                // Convert legacy 64x32 skin format to 64x64 seamlessly
                val upgraded = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(upgraded)
                canvas.drawBitmap(decoded, 0f, 0f, null)
                decoded.recycle()
                upgraded
            }
            else -> {
                val msg = "Minecraft skins must be 64x64 or 64x32 PNG (got ${decoded.width}x${decoded.height})."
                decoded.recycle()
                throw IllegalArgumentException(msg)
            }
        }

        val file = File(skinsRoot, "skin_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            normalized.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        normalized.recycle()
        displayName to file
    }

    fun deleteSkinFile(path: String) {
        val file = File(path)
        if (file.exists() && file.parentFile?.canonicalPath == skinsRoot.canonicalPath) {
            file.delete()
        }
    }

    suspend fun exportInstanceBackupZip(
        destinationUri: Uri,
        instance: InstanceEntity,
        mods: List<InstalledModEntity>,
        activeSkinPath: String?,
        playerName: String,
    ): Long = withContext(Dispatchers.IO) {
        var archivedFiles = 0
        val outStream = context.contentResolver.openOutputStream(destinationUri)
            ?: throw IllegalStateException("Cannot write to selected backup location.")

        ZipOutputStream(outStream).use { zip ->
            // 1. instance.json
            val instanceJson = JSONObject().apply {
                put("id", instance.id)
                put("name", instance.name)
                put("mcVersion", instance.mcVersion)
                put("loaderType", instance.loaderType)
                put("loaderVersion", instance.loaderVersion)
                put("ramMb", instance.ramMb)
                put("jvmArgs", instance.jvmArgs)
                put("fpsPreset", instance.fpsPreset)
                put("playerName", playerName)
                put("exportedAt", System.currentTimeMillis())
                put("launcher", "Royal Launcher for Android")
            }.toString(2)
            zip.putNextEntry(ZipEntry("instance.json"))
            zip.write(instanceJson.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            archivedFiles++

            // 2. mods_manifest.json
            val modsArray = JSONArray()
            mods.forEach { mod ->
                modsArray.put(
                    JSONObject().apply {
                        put("title", mod.title)
                        put("fileName", mod.fileName)
                        put("source", mod.source)
                        put("versionNumber", mod.versionNumber)
                        put("enabled", mod.isEnabled)
                        put("sha1", mod.sha1 ?: "")
                        put("sizeBytes", mod.fileSizeBytes)
                    }
                )
            }
            zip.putNextEntry(ZipEntry("mods_manifest.json"))
            zip.write(modsArray.toString(2).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            archivedFiles++

            // 3. Real mod files inside mods/
            val modsDir = getModsDir(instance.id)
            modsDir.listFiles()?.forEach { file ->
                if (file.isFile) {
                    zip.putNextEntry(ZipEntry("mods/${file.name}"))
                    FileInputStream(file).use { fis -> fis.copyTo(zip) }
                    zip.closeEntry()
                    archivedFiles++
                }
            }

            // 4. Active custom skin if available
            if (!activeSkinPath.isNullOrBlank()) {
                val skinFile = File(activeSkinPath)
                if (skinFile.exists()) {
                    zip.putNextEntry(ZipEntry("skin.png"))
                    FileInputStream(skinFile).use { fis -> fis.copyTo(zip) }
                    zip.closeEntry()
                    archivedFiles++
                }
            }
        }

        // Return byte size if queryable, else file count fallback
        context.contentResolver.query(destinationUri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && !c.isNull(idx)) return@withContext c.getLong(idx)
            }
        }
        archivedFiles.toLong()
    }

    /** Generates 3 crisp built-in 64x64 Minecraft skins so the Skin Wardrobe is immediately rich. */
    fun ensureBuiltInSkins(): List<Triple<String, String, File>> {
        val defs = listOf(
            Triple("royal_sovereign", "Royal Sovereign", "CLASSIC"),
            Triple("crystal_mage", "Crystal Mage", "SLIM"),
            Triple("emerald_ranger", "Emerald Ranger", "CLASSIC"),
        )
        return defs.map { (id, name, model) ->
            val file = File(skinsRoot, "builtin_$id.png")
            if (!file.exists()) {
                val bmp = when (id) {
                    "royal_sovereign" -> buildRoyalSovereignSkin()
                    "crystal_mage" -> buildCrystalMageSkin()
                    else -> buildEmeraldRangerSkin()
                }
                FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bmp.recycle()
            }
            Triple(name, model, file)
        }
    }

    private fun fillRect(bmp: Bitmap, x: Int, y: Int, w: Int, h: Int, color: Int) {
        for (px in x until (x + w)) {
            for (py in y until (y + h)) {
                if (px in 0 until bmp.width && py in 0 until bmp.height) {
                    bmp.setPixel(px, py, color)
                }
            }
        }
    }

    private fun buildRoyalSovereignSkin(): Bitmap {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val armor = Color.rgb(32, 28, 52)
        val armorDark = Color.rgb(20, 17, 36)
        val violet = Color.rgb(147, 114, 255)
        val lavender = Color.rgb(207, 194, 255)
        val skin = Color.rgb(230, 192, 166)
        val hair = Color.rgb(30, 22, 48)
        val eye = Color.rgb(176, 148, 255)

        // Head inner
        fillRect(bmp, 8, 8, 8, 8, skin) // Front
        fillRect(bmp, 8, 8, 8, 2, hair) // Bangs
        fillRect(bmp, 9, 12, 2, 1, Color.WHITE) // Left eye white
        fillRect(bmp, 10, 12, 1, 1, eye) // Left iris
        fillRect(bmp, 13, 12, 2, 1, Color.WHITE) // Right eye white
        fillRect(bmp, 13, 12, 1, 1, eye) // Right iris
        fillRect(bmp, 11, 14, 2, 1, Color.rgb(180, 128, 114)) // Mouth
        fillRect(bmp, 0, 8, 8, 8, hair) // Right
        fillRect(bmp, 16, 8, 8, 8, hair) // Left
        fillRect(bmp, 24, 8, 8, 8, hair) // Back
        fillRect(bmp, 8, 0, 8, 8, hair) // Top

        // Crystal Crown on Hat Overlay (front/sides/back)
        for (fx in listOf(40, 32, 48, 56)) {
            fillRect(bmp, fx, 10, 8, 2, violet)
            fillRect(bmp, fx + 1, 9, 2, 1, lavender)
            fillRect(bmp, fx + 4, 8, 2, 2, lavender)
            fillRect(bmp, fx + 3, 10, 2, 1, Color.WHITE)
        }

        // Torso
        fillRect(bmp, 20, 20, 8, 12, armor)
        fillRect(bmp, 23, 21, 2, 6, violet)
        fillRect(bmp, 23, 22, 2, 2, lavender)
        fillRect(bmp, 20, 29, 8, 2, armorDark)
        fillRect(bmp, 23, 29, 2, 2, lavender) // Belt gem
        fillRect(bmp, 32, 20, 8, 12, armorDark) // Back
        fillRect(bmp, 33, 20, 6, 9, Color.rgb(88, 60, 178)) // Royal cape
        fillRect(bmp, 16, 20, 4, 12, armorDark)
        fillRect(bmp, 28, 20, 4, 12, armorDark)
        fillRect(bmp, 20, 16, 8, 4, armor)

        // Right arm (classic)
        fillRect(bmp, 40, 16, 16, 4, armor)
        fillRect(bmp, 40, 20, 16, 12, armor)
        fillRect(bmp, 44, 21, 4, 3, violet) // Pauldron
        fillRect(bmp, 44, 29, 4, 3, skin) // Hand
        fillRect(bmp, 52, 29, 4, 3, skin)

        // Left arm
        fillRect(bmp, 32, 48, 16, 4, armor)
        fillRect(bmp, 32, 52, 16, 12, armor)
        fillRect(bmp, 36, 53, 4, 3, violet)
        fillRect(bmp, 36, 61, 4, 3, skin)
        fillRect(bmp, 44, 61, 4, 3, skin)

        // Right leg
        fillRect(bmp, 0, 20, 16, 12, armorDark)
        fillRect(bmp, 4, 28, 4, 4, armor)
        fillRect(bmp, 4, 27, 4, 1, violet)
        fillRect(bmp, 4, 16, 4, 4, armorDark)

        // Left leg
        fillRect(bmp, 16, 52, 16, 12, armorDark)
        fillRect(bmp, 20, 60, 4, 4, armor)
        fillRect(bmp, 20, 59, 4, 1, violet)
        fillRect(bmp, 20, 48, 4, 4, armorDark)

        return bmp
    }

    private fun buildCrystalMageSkin(): Bitmap {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val robe = Color.rgb(34, 40, 82)
        val robeTrim = Color.rgb(122, 178, 255)
        val hood = Color.rgb(24, 27, 60)
        val skin = Color.rgb(242, 212, 192)
        val glow = Color.rgb(102, 232, 255)

        // Head
        fillRect(bmp, 8, 8, 8, 8, skin)
        fillRect(bmp, 8, 8, 8, 2, hood)
        fillRect(bmp, 9, 12, 2, 1, glow)
        fillRect(bmp, 13, 12, 2, 1, glow)
        fillRect(bmp, 0, 8, 8, 8, hood)
        fillRect(bmp, 16, 8, 8, 8, hood)
        fillRect(bmp, 24, 8, 8, 8, hood)
        fillRect(bmp, 8, 0, 8, 8, hood)
        // Hood trim overlay
        fillRect(bmp, 40, 8, 8, 1, robeTrim)
        fillRect(bmp, 40, 9, 1, 7, hood)
        fillRect(bmp, 47, 9, 1, 7, hood)

        // Torso
        fillRect(bmp, 16, 20, 24, 12, robe)
        fillRect(bmp, 23, 20, 2, 12, robeTrim)
        fillRect(bmp, 22, 23, 4, 2, glow)
        fillRect(bmp, 20, 16, 8, 4, hood)

        // Arms (slim friendly)
        fillRect(bmp, 40, 16, 16, 16, robe)
        fillRect(bmp, 44, 28, 4, 2, robeTrim)
        fillRect(bmp, 44, 30, 4, 2, skin)
        fillRect(bmp, 32, 48, 16, 16, robe)
        fillRect(bmp, 36, 60, 4, 2, robeTrim)
        fillRect(bmp, 36, 62, 4, 2, skin)

        // Legs
        fillRect(bmp, 0, 16, 16, 16, robe)
        fillRect(bmp, 4, 30, 4, 2, hood)
        fillRect(bmp, 16, 48, 16, 16, robe)
        fillRect(bmp, 20, 62, 4, 2, hood)

        return bmp
    }

    private fun buildEmeraldRangerSkin(): Bitmap {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val tunic = Color.rgb(28, 128, 92)
        val tunicLight = Color.rgb(52, 211, 153)
        val leather = Color.rgb(88, 56, 38)
        val hair = Color.rgb(74, 48, 30)
        val skin = Color.rgb(220, 174, 138)
        val eye = Color.rgb(34, 114, 82)

        // Head
        fillRect(bmp, 8, 8, 8, 8, skin)
        fillRect(bmp, 8, 8, 8, 2, hair)
        fillRect(bmp, 9, 12, 2, 1, Color.WHITE)
        fillRect(bmp, 10, 12, 1, 1, eye)
        fillRect(bmp, 13, 12, 2, 1, Color.WHITE)
        fillRect(bmp, 13, 12, 1, 1, eye)
        fillRect(bmp, 11, 14, 2, 1, Color.rgb(168, 116, 90))
        fillRect(bmp, 0, 8, 8, 8, hair)
        fillRect(bmp, 16, 8, 8, 8, hair)
        fillRect(bmp, 24, 8, 8, 8, hair)
        fillRect(bmp, 8, 0, 8, 8, hair)
        // Emerald headband overlay
        fillRect(bmp, 40, 10, 8, 1, tunicLight)
        fillRect(bmp, 32, 10, 8, 1, tunicLight)
        fillRect(bmp, 48, 10, 8, 1, tunicLight)
        fillRect(bmp, 56, 10, 8, 1, tunicLight)

        // Torso
        fillRect(bmp, 16, 20, 24, 12, tunic)
        fillRect(bmp, 20, 29, 8, 2, leather)
        fillRect(bmp, 23, 29, 2, 2, tunicLight)
        fillRect(bmp, 20, 16, 8, 4, tunic)

        // Arms
        fillRect(bmp, 40, 16, 16, 4, tunic)
        fillRect(bmp, 40, 20, 16, 6, tunic)
        fillRect(bmp, 40, 26, 16, 6, skin)
        fillRect(bmp, 32, 48, 16, 4, tunic)
        fillRect(bmp, 32, 52, 16, 6, tunic)
        fillRect(bmp, 32, 58, 16, 6, skin)

        // Legs
        fillRect(bmp, 0, 16, 16, 16, Color.rgb(54, 62, 78))
        fillRect(bmp, 4, 28, 4, 4, leather)
        fillRect(bmp, 16, 48, 16, 16, Color.rgb(54, 62, 78))
        fillRect(bmp, 20, 60, 4, 4, leather)

        return bmp
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        }
    }
}
