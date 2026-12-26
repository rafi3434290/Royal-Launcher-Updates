package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.royalDataStore: DataStore<Preferences> by preferencesDataStore(name = "royal_launcher_prefs")

data class LauncherPrefs(
    val playerName: String = "RoyalPlayer",
    val activeInstanceId: String = "",
    val defaultRamMb: Int = 2048,
    val selectedServerAddress: String = "mc.hypixel.net",
    val showSnapshots: Boolean = false,
    // Appearance & low-end shader controls
    val themePreset: String = LauncherThemePreset.ROYAL_OBSIDIAN.name,
    val wallpaperPreset: String = LauncherWallpaperPreset.MIDNIGHT_CITADEL.name,
    val customBackgroundPath: String = "",
    val liveBackground: Boolean = true,
    val backgroundDim: Int = 46,
    // In-app updates (GitHub repo like "owner/repo" or custom manifest URL)
    val updateRepo: String = "",
    val dismissedUpdateTag: String = "",
    // Microsoft OAuth client ID (Azure AD public client app)
    val microsoftClientId: String = "",
    // Real Minecraft access tokens keyed by account.id (JSON map) for NativeLaunchSpec
    val microsoftTokensJson: String = "{}",
    // Smoothness & performance tuning
    val renderer: String = RendererBackend.ANGLE_VULKAN.name,
    val resolutionScalePct: Int = 85,
    val fpsCap: Int = 60,
    val hardwareAccel: Boolean = true,
    val lowLatencyInput: Boolean = true,
    val preloadAssets: Boolean = true,
    val autoCleanCache: Boolean = true,
    // Playtime & world coords notes (JSON maps keyed by instanceId)
    val playtimeJson: String = "{}",
    val worldNotesJson: String = "{}",
    // Per-instance extra metadata: icon, categoryTag, javaRuntime, renderer (JSON map keyed by instanceId)
    val instanceMetaJson: String = "{}",
)

class LauncherPreferences(private val context: Context) {
    private object Keys {
        val PLAYER_NAME = stringPreferencesKey("player_name")
        val ACTIVE_INSTANCE_ID = stringPreferencesKey("active_instance_id")
        val DEFAULT_RAM_MB = intPreferencesKey("default_ram_mb")
        val SELECTED_SERVER_ADDRESS = stringPreferencesKey("selected_server_address")
        val SHOW_SNAPSHOTS = booleanPreferencesKey("show_snapshots")
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val WALLPAPER_PRESET = stringPreferencesKey("wallpaper_preset")
        val CUSTOM_BACKGROUND_PATH = stringPreferencesKey("custom_background_path")
        val LIVE_BACKGROUND = booleanPreferencesKey("live_background")
        val BACKGROUND_DIM = intPreferencesKey("background_dim")
        val UPDATE_REPO = stringPreferencesKey("update_repo")
        val DISMISSED_UPDATE_TAG = stringPreferencesKey("dismissed_update_tag")
        val MICROSOFT_CLIENT_ID = stringPreferencesKey("microsoft_client_id")
        val MICROSOFT_TOKENS_JSON = stringPreferencesKey("microsoft_tokens_json")
        val RENDERER = stringPreferencesKey("renderer")
        val RESOLUTION_SCALE_PCT = intPreferencesKey("resolution_scale_pct")
        val FPS_CAP = intPreferencesKey("fps_cap")
        val HARDWARE_ACCEL = booleanPreferencesKey("hardware_accel")
        val LOW_LATENCY_INPUT = booleanPreferencesKey("low_latency_input")
        val PRELOAD_ASSETS = booleanPreferencesKey("preload_assets")
        val AUTO_CLEAN_CACHE = booleanPreferencesKey("auto_clean_cache")
        val PLAYTIME_JSON = stringPreferencesKey("playtime_json")
        val WORLD_NOTES_JSON = stringPreferencesKey("world_notes_json")
        val INSTANCE_META_JSON = stringPreferencesKey("instance_meta_json")
    }

    val prefsFlow: Flow<LauncherPrefs> = context.royalDataStore.data.map { prefs ->
        LauncherPrefs(
            playerName = prefs[Keys.PLAYER_NAME]?.takeIf { it.isNotBlank() } ?: "RoyalPlayer",
            activeInstanceId = prefs[Keys.ACTIVE_INSTANCE_ID] ?: "",
            defaultRamMb = prefs[Keys.DEFAULT_RAM_MB] ?: 2048,
            selectedServerAddress = prefs[Keys.SELECTED_SERVER_ADDRESS] ?: "mc.hypixel.net",
            showSnapshots = prefs[Keys.SHOW_SNAPSHOTS] ?: false,
            themePreset = prefs[Keys.THEME_PRESET] ?: LauncherThemePreset.ROYAL_OBSIDIAN.name,
            wallpaperPreset = prefs[Keys.WALLPAPER_PRESET] ?: LauncherWallpaperPreset.MIDNIGHT_CITADEL.name,
            customBackgroundPath = prefs[Keys.CUSTOM_BACKGROUND_PATH] ?: "",
            liveBackground = prefs[Keys.LIVE_BACKGROUND] ?: true,
            backgroundDim = (prefs[Keys.BACKGROUND_DIM] ?: 46).coerceIn(15, 85),
            updateRepo = prefs[Keys.UPDATE_REPO] ?: "",
            dismissedUpdateTag = prefs[Keys.DISMISSED_UPDATE_TAG] ?: "",
            microsoftClientId = prefs[Keys.MICROSOFT_CLIENT_ID] ?: "",
            microsoftTokensJson = prefs[Keys.MICROSOFT_TOKENS_JSON] ?: "{}",
            renderer = prefs[Keys.RENDERER] ?: RendererBackend.ANGLE_VULKAN.name,
            resolutionScalePct = (prefs[Keys.RESOLUTION_SCALE_PCT] ?: 85).coerceIn(50, 100),
            fpsCap = prefs[Keys.FPS_CAP] ?: 60,
            hardwareAccel = prefs[Keys.HARDWARE_ACCEL] ?: true,
            lowLatencyInput = prefs[Keys.LOW_LATENCY_INPUT] ?: true,
            preloadAssets = prefs[Keys.PRELOAD_ASSETS] ?: true,
            autoCleanCache = prefs[Keys.AUTO_CLEAN_CACHE] ?: true,
            playtimeJson = prefs[Keys.PLAYTIME_JSON] ?: "{}",
            worldNotesJson = prefs[Keys.WORLD_NOTES_JSON] ?: "{}",
            instanceMetaJson = prefs[Keys.INSTANCE_META_JSON] ?: "{}",
        )
    }

    suspend fun setPlayerName(name: String) {
        context.royalDataStore.edit { it[Keys.PLAYER_NAME] = name.trim().take(16).ifBlank { "RoyalPlayer" } }
    }

    suspend fun setActiveInstanceId(id: String) {
        context.royalDataStore.edit { it[Keys.ACTIVE_INSTANCE_ID] = id }
    }

    suspend fun setSelectedServerAddress(address: String) {
        context.royalDataStore.edit { it[Keys.SELECTED_SERVER_ADDRESS] = address.trim() }
    }

    suspend fun setShowSnapshots(show: Boolean) {
        context.royalDataStore.edit { it[Keys.SHOW_SNAPSHOTS] = show }
    }

    suspend fun setThemePreset(preset: LauncherThemePreset) {
        context.royalDataStore.edit { it[Keys.THEME_PRESET] = preset.name }
    }

    suspend fun setBackgroundSettings(liveBackground: Boolean, backgroundDim: Int) {
        context.royalDataStore.edit {
            it[Keys.LIVE_BACKGROUND] = liveBackground
            it[Keys.BACKGROUND_DIM] = backgroundDim.coerceIn(15, 85)
        }
    }

    suspend fun setWallpaperPreset(preset: LauncherWallpaperPreset) {
        context.royalDataStore.edit {
            it[Keys.WALLPAPER_PRESET] = preset.name
        }
    }

    suspend fun setCustomBackgroundPath(path: String) {
        context.royalDataStore.edit {
            it[Keys.CUSTOM_BACKGROUND_PATH] = path
            if (path.isNotBlank()) {
                it[Keys.WALLPAPER_PRESET] = LauncherWallpaperPreset.CUSTOM.name
            }
        }
    }

    suspend fun setUpdateRepo(repoOrUrl: String) {
        context.royalDataStore.edit {
            it[Keys.UPDATE_REPO] = repoOrUrl.trim()
        }
    }

    suspend fun setDismissedUpdateTag(tag: String) {
        context.royalDataStore.edit {
            it[Keys.DISMISSED_UPDATE_TAG] = tag.trim()
        }
    }

    suspend fun setMicrosoftClientId(clientId: String) {
        context.royalDataStore.edit { it[Keys.MICROSOFT_CLIENT_ID] = clientId.trim() }
    }

    suspend fun saveAccountAccessToken(accountId: String, accessToken: String) {
        if (accountId.isBlank() || accessToken.isBlank()) return
        context.royalDataStore.edit { prefs ->
            val map = runCatching { org.json.JSONObject(prefs[Keys.MICROSOFT_TOKENS_JSON] ?: "{}") }.getOrDefault(org.json.JSONObject())
            map.put(accountId, accessToken)
            prefs[Keys.MICROSOFT_TOKENS_JSON] = map.toString()
        }
    }

    suspend fun removeAccountAccessToken(accountId: String) {
        if (accountId.isBlank()) return
        context.royalDataStore.edit { prefs ->
            val map = runCatching { org.json.JSONObject(prefs[Keys.MICROSOFT_TOKENS_JSON] ?: "{}") }.getOrDefault(org.json.JSONObject())
            map.remove(accountId)
            prefs[Keys.MICROSOFT_TOKENS_JSON] = map.toString()
        }
    }

    suspend fun addPlaytimeSeconds(instanceId: String, deltaSeconds: Long) {
        if (instanceId.isBlank() || deltaSeconds <= 0L) return
        context.royalDataStore.edit { prefs ->
            val map = runCatching { org.json.JSONObject(prefs[Keys.PLAYTIME_JSON] ?: "{}") }.getOrDefault(org.json.JSONObject())
            map.put(instanceId, map.optLong(instanceId, 0L) + deltaSeconds)
            prefs[Keys.PLAYTIME_JSON] = map.toString()
        }
    }

    suspend fun setWorldNote(instanceId: String, note: String) {
        if (instanceId.isBlank()) return
        context.royalDataStore.edit { prefs ->
            val map = runCatching { org.json.JSONObject(prefs[Keys.WORLD_NOTES_JSON] ?: "{}") }.getOrDefault(org.json.JSONObject())
            map.put(instanceId, note.take(600))
            prefs[Keys.WORLD_NOTES_JSON] = map.toString()
        }
    }

    suspend fun setInstanceMeta(
        instanceId: String,
        iconKey: String,
        categoryTag: String,
        javaRuntime: String,
        renderer: String,
    ) {
        if (instanceId.isBlank()) return
        context.royalDataStore.edit { prefs ->
            val map = runCatching { org.json.JSONObject(prefs[Keys.INSTANCE_META_JSON] ?: "{}") }.getOrDefault(org.json.JSONObject())
            val entry = org.json.JSONObject().apply {
                put("icon", iconKey)
                put("tag", categoryTag)
                put("java", javaRuntime)
                put("renderer", renderer)
            }
            map.put(instanceId, entry)
            prefs[Keys.INSTANCE_META_JSON] = map.toString()
        }
    }

    suspend fun removeInstanceMeta(instanceId: String) {
        if (instanceId.isBlank()) return
        context.royalDataStore.edit { prefs ->
            val metaMap = runCatching { org.json.JSONObject(prefs[Keys.INSTANCE_META_JSON] ?: "{}") }.getOrDefault(org.json.JSONObject())
            metaMap.remove(instanceId)
            prefs[Keys.INSTANCE_META_JSON] = metaMap.toString()

            val notesMap = runCatching { org.json.JSONObject(prefs[Keys.WORLD_NOTES_JSON] ?: "{}") }.getOrDefault(org.json.JSONObject())
            notesMap.remove(instanceId)
            prefs[Keys.WORLD_NOTES_JSON] = notesMap.toString()

            val playMap = runCatching { org.json.JSONObject(prefs[Keys.PLAYTIME_JSON] ?: "{}") }.getOrDefault(org.json.JSONObject())
            playMap.remove(instanceId)
            prefs[Keys.PLAYTIME_JSON] = playMap.toString()

            if (prefs[Keys.ACTIVE_INSTANCE_ID] == instanceId) {
                prefs[Keys.ACTIVE_INSTANCE_ID] = ""
            }
        }
    }

    suspend fun setRendererAndScale(renderer: String?, resolutionScalePct: Int?) {
        context.royalDataStore.edit { prefs ->
            if (!renderer.isNullOrBlank()) prefs[Keys.RENDERER] = renderer
            if (resolutionScalePct != null) prefs[Keys.RESOLUTION_SCALE_PCT] = resolutionScalePct.coerceIn(50, 100)
        }
    }

    suspend fun setSmoothnessOptions(
        renderer: String,
        resolutionScalePct: Int,
        fpsCap: Int,
        hardwareAccel: Boolean,
        lowLatencyInput: Boolean,
        preloadAssets: Boolean,
        autoCleanCache: Boolean,
    ) {
        context.royalDataStore.edit {
            it[Keys.RENDERER] = renderer
            it[Keys.RESOLUTION_SCALE_PCT] = resolutionScalePct.coerceIn(50, 100)
            it[Keys.FPS_CAP] = fpsCap
            it[Keys.HARDWARE_ACCEL] = hardwareAccel
            it[Keys.LOW_LATENCY_INPUT] = lowLatencyInput
            it[Keys.PRELOAD_ASSETS] = preloadAssets
            it[Keys.AUTO_CLEAN_CACHE] = autoCleanCache
        }
    }
}
