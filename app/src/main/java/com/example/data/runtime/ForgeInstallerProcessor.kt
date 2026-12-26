package com.example.data.runtime

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.jar.JarFile
import java.util.zip.ZipFile

/**
 * Headless Forge / NeoForge installer processor.
 * Reads `install_profile.json` + `version.json` from the installer JAR,
 * resolves `{TOKEN}` paths, extracts bundled `data/client.lzma`, downloads
 * processor dependencies, and runs client-side processors using the installed
 * OpenJDK runtime (`bin/java`).
 */
object ForgeInstallerProcessor {

    data class ForgeProcessResult(
        val mergedVersionJson: JSONObject,
        val processorCountExecuted: Int,
        val mainClass: String,
    )

    fun extractInstallerMetadata(
        installerJar: File,
        outVersionJsonFile: File,
        outInstallProfileFile: File,
    ): Pair<JSONObject, JSONObject> {
        ZipFile(installerJar).use { zip ->
            val versionEntry = zip.getEntry("version.json")
                ?: throw IllegalStateException("Missing version.json in ${installerJar.name}")
            val profileEntry = zip.getEntry("install_profile.json")
                ?: throw IllegalStateException("Missing install_profile.json in ${installerJar.name}")

            val versionText = zip.getInputStream(versionEntry).bufferedReader().use { it.readText() }
            val profileText = zip.getInputStream(profileEntry).bufferedReader().use { it.readText() }

            outVersionJsonFile.parentFile?.mkdirs()
            outVersionJsonFile.writeText(versionText)
            outInstallProfileFile.writeText(profileText)

            return JSONObject(profileText) to JSONObject(versionText)
        }
    }

    /**
     * Merges a child mod-loader profile JSON (`inheritsFrom`) on top of its parent
     * Mojang vanilla version JSON (Fabric, Quilt, Forge, NeoForge).
     */
    fun mergeInheritsFrom(parent: JSONObject, child: JSONObject): JSONObject {
        val merged = JSONObject(parent.toString())

        if (child.has("id")) merged.put("id", child.getString("id"))
        if (child.has("mainClass")) merged.put("mainClass", child.getString("mainClass"))
        if (child.has("type")) merged.put("type", child.getString("type"))

        // Merge libraries (child entries come first so loader overrides win)
        val mergedLibs = JSONArray()
        child.optJSONArray("libraries")?.let { arr ->
            for (i in 0 until arr.length()) mergedLibs.put(arr.get(i))
        }
        parent.optJSONArray("libraries")?.let { arr ->
            for (i in 0 until arr.length()) mergedLibs.put(arr.get(i))
        }
        merged.put("libraries", mergedLibs)

        // Merge arguments.game and arguments.jvm
        val parentArgs = parent.optJSONObject("arguments") ?: JSONObject()
        val childArgs = child.optJSONObject("arguments") ?: JSONObject()
        val mergedArgs = JSONObject(parentArgs.toString())

        listOf("game", "jvm").forEach { key ->
            val combined = JSONArray()
            parentArgs.optJSONArray(key)?.let { arr ->
                for (i in 0 until arr.length()) combined.put(arr.get(i))
            }
            childArgs.optJSONArray(key)?.let { arr ->
                for (i in 0 until arr.length()) combined.put(arr.get(i))
            }
            if (combined.length() > 0) mergedArgs.put(key, combined)
        }
        if (mergedArgs.length() > 0) merged.put("arguments", mergedArgs)

        // Legacy minecraftArguments override if present
        if (child.has("minecraftArguments")) {
            merged.put("minecraftArguments", child.getString("minecraftArguments"))
        }

        return merged
    }

    /**
     * Runs client-side processors listed in `install_profile.json` using the
     * downloaded OpenJDK `bin/java` executable (when available on disk).
     */
    fun runProcessors(
        installerJar: File,
        installProfile: JSONObject,
        mergedVersionJson: JSONObject,
        vanillaClientJar: File,
        librariesRoot: File,
        runtimeRoot: File,
        jreInfo: InstalledJreInfo?,
        onLog: (String) -> Unit,
    ): ForgeProcessResult {
        val mainClass = mergedVersionJson.optString("mainClass")
            .ifBlank { "cpw.mods.bootstraplauncher.BootstrapLauncher" }

        val processors = installProfile.optJSONArray("processors")
            ?: return ForgeProcessResult(mergedVersionJson, 0, mainClass)

        val javaExec = jreInfo?.javaExecutable?.takeIf { it.exists() && it.canExecute() }
        if (javaExec == null) {
            onLog("OpenJDK bin/java not available for headless Forge processors — saved metadata & libraries for runtime.")
            return ForgeProcessResult(mergedVersionJson, 0, mainClass)
        }

        val dataDir = File(runtimeRoot, "forge-data").apply { mkdirs() }
        val tokenMap = buildDataTokenMap(
            installerJar = installerJar,
            installProfile = installProfile,
            vanillaClientJar = vanillaClientJar,
            librariesRoot = librariesRoot,
            runtimeRoot = runtimeRoot,
            dataDir = dataDir,
        )

        var executed = 0
        for (i in 0 until processors.length()) {
            val proc = processors.optJSONObject(i) ?: continue
            val sides = proc.optJSONArray("sides")
            if (sides != null) {
                var runsOnClient = false
                for (s in 0 until sides.length()) {
                    if (sides.optString(s).equals("client", ignoreCase = true)) {
                        runsOnClient = true
                        break
                    }
                }
                if (!runsOnClient) continue
            }

            val jarCoord = proc.optString("jar")
            val jarRel = mavenCoordToRelativePath(jarCoord) ?: continue
            val procJar = File(librariesRoot, jarRel)
            if (!procJar.exists()) {
                onLog("Skipping Forge processor (missing JAR): $jarCoord")
                continue
            }

            val procMainClass = readJarMainClass(procJar) ?: continue
            val cpEntries = mutableListOf(procJar.absolutePath)
            proc.optJSONArray("classpath")?.let { cpArr ->
                for (c in 0 until cpArr.length()) {
                    val rel = mavenCoordToRelativePath(cpArr.optString(c)) ?: continue
                    val f = File(librariesRoot, rel)
                    if (f.exists()) cpEntries += f.absolutePath
                }
            }

            val cmd = mutableListOf(
                javaExec.absolutePath,
                "-cp",
                cpEntries.joinToString(File.pathSeparator),
                procMainClass,
            )
            proc.optJSONArray("args")?.let { argsArr ->
                for (a in 0 until argsArr.length()) {
                    cmd += resolveArgToken(argsArr.optString(a), tokenMap, librariesRoot)
                }
            }

            onLog("Running Forge processor ${i + 1}/${processors.length()}: ${procJar.name}")
            val process = ProcessBuilder(cmd)
                .directory(runtimeRoot)
                .redirectErrorStream(true)
                .start()

            process.inputStream.bufferedReader().useLines { lines ->
                lines.take(8).forEach { line ->
                    if (line.isNotBlank()) onLog("  [proc] ${line.take(180)}")
                }
            }
            val code = process.waitFor()
            if (code == 0) {
                executed++
            } else {
                onLog("Processor ${procJar.name} exited with code $code")
            }
        }

        return ForgeProcessResult(mergedVersionJson, executed, mainClass)
    }

    private fun buildDataTokenMap(
        installerJar: File,
        installProfile: JSONObject,
        vanillaClientJar: File,
        librariesRoot: File,
        runtimeRoot: File,
        dataDir: File,
    ): Map<String, String> {
        val map = mutableMapOf(
            "SIDE" to "client",
            "MINECRAFT_JAR" to vanillaClientJar.absolutePath,
            "ROOT" to runtimeRoot.absolutePath,
            "LIBRARY_DIR" to librariesRoot.absolutePath,
            "INSTALLER" to installerJar.absolutePath,
        )

        val dataObj = installProfile.optJSONObject("data") ?: return map
        ZipFile(installerJar).use { zip ->
            val keys = dataObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val raw = dataObj.optJSONObject(key)?.optString("client")?.trim().orEmpty()
                if (raw.isBlank()) continue
                when {
                    raw.startsWith("[") && raw.endsWith("]") -> {
                        val rel = mavenCoordToRelativePath(raw.removeSurrounding("[", "]"))
                        if (rel != null) map[key] = File(librariesRoot, rel).absolutePath
                    }
                    raw.startsWith("'") && raw.endsWith("'") -> {
                        map[key] = raw.removeSurrounding("'", "'")
                    }
                    raw.startsWith("/") -> {
                        val entryName = raw.removePrefix("/")
                        val entry = zip.getEntry(entryName)
                        if (entry != null) {
                            val out = File(dataDir, entryName.substringAfterLast('/'))
                            zip.getInputStream(entry).use { input ->
                                FileOutputStream(out).use { output -> input.copyTo(output) }
                            }
                            map[key] = out.absolutePath
                        }
                    }
                    else -> map[key] = raw
                }
            }
        }
        return map
    }

    private fun resolveArgToken(raw: String, tokens: Map<String, String>, librariesRoot: File): String {
        if (raw.startsWith("[") && raw.endsWith("]")) {
            val rel = mavenCoordToRelativePath(raw.removeSurrounding("[", "]"))
            if (rel != null) return File(librariesRoot, rel).absolutePath
        }
        var out = raw
        tokens.forEach { (k, v) ->
            out = out.replace("{$k}", v)
        }
        return out
    }

    private fun readJarMainClass(jar: File): String? = runCatching {
        JarFile(jar).use { jf ->
            jf.manifest?.mainAttributes?.getValue("Main-Class")
        }
    }.getOrNull()

    fun mavenCoordToRelativePath(coord: String): String? {
        val clean = coord.substringBefore('@')
        val ext = if (coord.contains('@')) coord.substringAfter('@') else "jar"
        val parts = clean.split(":")
        if (parts.size < 3) return null
        val groupPath = parts[0].replace('.', '/')
        val artifact = parts[1]
        val version = parts[2]
        val classifier = parts.getOrNull(3)
        val fileName = if (classifier.isNullOrBlank()) {
            "$artifact-$version.$ext"
        } else {
            "$artifact-$version-$classifier.$ext"
        }
        return "$groupPath/$artifact/$version/$fileName"
    }
}
