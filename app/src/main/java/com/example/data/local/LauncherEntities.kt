package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class LoaderType(val label: String, val modrinthId: String?) {
    FABRIC("Fabric", "fabric"),
    FORGE("Forge", "forge"),
    NEOFORGE("NeoForge", "neoforge"),
    QUILT("Quilt", "quilt"),
    VANILLA("Vanilla", null),
}

enum class ModrinthContentType(val apiType: String, val label: String, val folderName: String) {
    MOD("mod", "Mods", "mods"),
    RESOURCE_PACK("resourcepack", "Resources", "resourcepacks"),
    SHADER("shader", "Shaders", "shaderpacks"),
    MODPACK("modpack", "Modpacks", "modpacks"),
    DATA_PACK("datapack", "Data Packs", "datapacks"),
}

enum class AccountType(val label: String) {
    LOCAL("Offline"),
    MICROSOFT("Microsoft"),
}

enum class LauncherThemePreset(val label: String, val subtitle: String, val accentHex: Long, val bgHex: Long) {
    ROYAL_OBSIDIAN("Royal Obsidian", "Indigo night & crystal violet", 0xFF9372FF, 0xFF0F0E17),
    EMERALD_FOREST("Emerald Forest", "Deep moss slate & emerald", 0xFF34D399, 0xFF0C1411),
    SHADER_SUNSET("Shader Sunset", "Twilight charcoal & golden amber", 0xFFF59E0B, 0xFF17110D),
    ARCTIC_FROST("Arctic Frost", "Midnight blue & glacier cyan", 0xFF38BDF8, 0xFF0B121B),
    CRIMSON_NETHER("Crimson Nether", "Basalt dark & ruby glow", 0xFFFB7185, 0xFF160C11),
    OLED_PURE("OLED Pure Black", "True black battery saver", 0xFF9F85FF, 0xFF000000),
}

enum class LauncherWallpaperPreset(val label: String) {
    MIDNIGHT_CITADEL("Midnight Citadel"),
    EMERALD_VALLEY("Twilight Valley"),
    GOLDEN_PEAKS("Golden Peaks"),
    CLASSIC_SHADER("Misty Forest"),
    CUSTOM("Custom Photo"),
}

enum class RendererBackend(val label: String, val hint: String, val envCode: String) {
    ANGLE_VULKAN("ANGLE / Vulkan", "Lowest overhead on modern GPUs", "vulkan_zink"),
    GL4ES("GL4ES", "Broadest compatibility for older versions", "opengles2"),
    ZINK("Zink (OpenGL 4.6)", "Required for heavy modern shaders", "opengles3_desktopgl_zink_kopper"),
    MOBILEGLUES("MobileGLUES", "Fast OpenGL 3.2+ for sodium & shaders", "mobileglues"),
}

enum class FpsPreset(val label: String, val description: String, val defaultArgs: String, val recommendedRamMb: Int) {
    BALANCED(
        label = "Balanced",
        description = "Stable frame pacing with G1GC defaults",
        defaultArgs = "-XX:+UseG1GC -XX:+UnlockExperimentalVMOptions -XX:G1NewSizePercent=20 -XX:G1ReservePercent=20 -XX:MaxGCPauseMillis=50",
        recommendedRamMb = 2048,
    ),
    ULTRA_FPS(
        label = "Ultra FPS",
        description = "Aikar-style low-pause flags for max frames",
        defaultArgs = "-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=35 -XX:+UnlockExperimentalVMOptions -XX:+DisableExplicitGC -XX:+AlwaysPreTouch -XX:G1HeapRegionSize=8M",
        recommendedRamMb = 3072,
    ),
    BATTERY_SAVER(
        label = "Battery Saver",
        description = "Lower heap footprint to reduce heat & drain",
        defaultArgs = "-XX:+UseSerialGC -XX:MinHeapFreeRatio=15 -XX:MaxHeapFreeRatio=35 -Dfml.readTimeout=90",
        recommendedRamMb = 1536,
    ),
    HEAVY_MODPACK(
        label = "Heavy Modpack",
        description = "Tuned GC headroom for 80+ content mods",
        defaultArgs = "-XX:+UseG1GC -XX:+UnlockExperimentalVMOptions -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=60 -XX:G1NewSizePercent=30 -XX:G1MaxNewSizePercent=40 -XX:G1HeapRegionSize=16M -XX:InitiatingHeapOccupancyPercent=15",
        recommendedRamMb = 4096,
    ),
}

enum class SkinModelType(val label: String, val armPixels: Int) {
    CLASSIC("Classic (4px)", 4),
    SLIM("Slim (3px)", 3),
}

enum class LogLevel(val label: String) {
    PREFLIGHT("PREFLIGHT"),
    INFO("INFO"),
    WARN("WARN"),
    ERROR("ERROR"),
}

enum class ModSource(val label: String) {
    MODRINTH("Modrinth"),
    LOCAL("Local"),
}

@Entity(tableName = "instances")
data class InstanceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val mcVersion: String,
    val loaderType: String,
    val loaderVersion: String,
    val ramMb: Int,
    val jvmArgs: String,
    val fpsPreset: String,
    val lastPlayedAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "installed_mods")
data class InstalledModEntity(
    @PrimaryKey val id: String,
    val instanceId: String,
    val source: String,
    val projectType: String = ModrinthContentType.MOD.apiType,
    val projectId: String?,
    val versionId: String?,
    val title: String,
    val author: String,
    val versionNumber: String,
    val fileName: String,
    val sha1: String?,
    val fileSizeBytes: Long,
    val iconUrl: String?,
    val isEnabled: Boolean = true,
    val installedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "player_skins")
data class PlayerSkinEntity(
    @PrimaryKey val id: String,
    val name: String,
    val filePath: String,
    val modelType: String,
    val isActive: Boolean,
    val isBuiltIn: Boolean,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String,
    val username: String,
    val accountType: String, // LOCAL or MICROSOFT
    val uuid: String,
    val isActive: Boolean,
    val skinHeadUrl: String? = null,
    val skinFilePath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "control_layouts")
data class ControlLayoutEntity(
    @PrimaryKey val id: String,
    val name: String,
    val buttonsJson: String,
    val isActive: Boolean,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "servers")
data class ServerEntryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val address: String,
    val isOnline: Boolean? = null,
    val playersOnline: Int = 0,
    val playersMax: Int = 0,
    val motd: String = "",
    val version: String = "",
    val software: String = "",
    val latencyMs: Long = -1L,
    val faviconBase64: String? = null,
    val lastCheckedAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "console_logs")
data class ConsoleLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val level: String,
    val tag: String,
    val message: String,
)
