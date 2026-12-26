package com.example.data.network

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

// --- Modrinth API v2 ---

@JsonClass(generateAdapter = true)
data class ModrinthSearchResponse(
    val hits: List<ModrinthProjectHit> = emptyList(),
    val offset: Int = 0,
    val limit: Int = 20,
    @Json(name = "total_hits") val totalHits: Int = 0,
)

@JsonClass(generateAdapter = true)
data class ModrinthProjectHit(
    @Json(name = "project_id") val projectId: String,
    val slug: String = "",
    @Json(name = "project_type") val projectType: String = "mod",
    val title: String,
    val description: String = "",
    val author: String = "",
    val categories: List<String> = emptyList(),
    val downloads: Long = 0L,
    val follows: Long = 0L,
    @Json(name = "icon_url") val iconUrl: String? = null,
    val versions: List<String> = emptyList(),
    @Json(name = "latest_version") val latestVersion: String? = null,
    @Json(name = "date_modified") val dateModified: String? = null,
)

@JsonClass(generateAdapter = true)
data class ModrinthVersionDto(
    val id: String,
    @Json(name = "project_id") val projectId: String,
    val name: String = "",
    @Json(name = "version_number") val versionNumber: String,
    @Json(name = "game_versions") val gameVersions: List<String> = emptyList(),
    val loaders: List<String> = emptyList(),
    @Json(name = "version_type") val versionType: String = "release",
    val files: List<ModrinthFileDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class ModrinthFileDto(
    val hashes: ModrinthHashesDto? = null,
    val url: String,
    val filename: String,
    val primary: Boolean = false,
    val size: Long = 0L,
)

@JsonClass(generateAdapter = true)
data class ModrinthHashesDto(
    val sha1: String? = null,
    val sha512: String? = null,
)

// --- Mojang Piston Meta v2 ---

@JsonClass(generateAdapter = true)
data class MojangVersionManifest(
    val latest: MojangLatestVersions = MojangLatestVersions(),
    val versions: List<MojangVersionSummary> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class MojangLatestVersions(
    val release: String = "1.21.4",
    val snapshot: String = "1.21.4",
)

@JsonClass(generateAdapter = true)
data class MojangVersionSummary(
    val id: String,
    val type: String,
    val url: String = "",
    val releaseTime: String = "",
)

// --- Official Mojang Profile & Skin Sessionserver (NameMC-backed textures) ---

@JsonClass(generateAdapter = true)
data class MojangProfileResponse(
    val id: String,
    val name: String,
)

@JsonClass(generateAdapter = true)
data class MojangSessionProfileResponse(
    val id: String,
    val name: String,
    val properties: List<MojangProfileProperty> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class MojangProfileProperty(
    val name: String,
    val value: String,
)

// --- Fabric Meta v2 ---

@JsonClass(generateAdapter = true)
data class FabricLoaderEntry(
    val loader: FabricLoaderInfo,
)

@JsonClass(generateAdapter = true)
data class FabricLoaderInfo(
    val version: String,
    val stable: Boolean = false,
)

// --- McSrvStat v3 ---

@JsonClass(generateAdapter = true)
data class McSrvStatResponse(
    val online: Boolean = false,
    val ip: String? = null,
    val port: Int? = null,
    val hostname: String? = null,
    val version: String? = null,
    val software: String? = null,
    val icon: String? = null,
    val motd: McSrvStatMotd? = null,
    val players: McSrvStatPlayers? = null,
)

@JsonClass(generateAdapter = true)
data class McSrvStatMotd(
    val raw: List<String> = emptyList(),
    val clean: List<String> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class McSrvStatPlayers(
    val online: Int = 0,
    val max: Int = 0,
)
