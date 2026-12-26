package com.example.data.network

import com.squareup.moshi.Moshi
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

interface ModrinthApiService {
    @GET("v2/search")
    suspend fun searchProjects(
        @Query("query") query: String,
        @Query("facets") facets: String,
        @Query("index") index: String = "downloads",
        @Query("limit") limit: Int = 25,
        @Query("offset") offset: Int = 0,
    ): ModrinthSearchResponse

    @GET("v2/project/{id}/version")
    suspend fun getProjectVersions(
        @Path("id") projectId: String,
        @Query("loaders") loaders: String? = null,
        @Query("game_versions") gameVersions: String? = null,
    ): List<ModrinthVersionDto>

    @Streaming
    @GET
    suspend fun downloadFile(@Url fileUrl: String): ResponseBody
}

interface MojangMetaApiService {
    @GET("mc/game/version_manifest_v2.json")
    suspend fun getVersionManifest(): MojangVersionManifest
}

interface MojangProfileApiService {
    @GET("users/profiles/minecraft/{username}")
    suspend fun getProfileByUsername(@Path("username") username: String): MojangProfileResponse
}

interface MojangSessionApiService {
    @GET("session/minecraft/profile/{uuid}")
    suspend fun getSessionProfile(@Path("uuid") uuid: String): MojangSessionProfileResponse
}

interface FabricMetaApiService {
    @GET("v2/versions/loader/{gameVersion}")
    suspend fun getLoadersForVersion(
        @Path("gameVersion") gameVersion: String,
    ): List<FabricLoaderEntry>
}

interface McSrvStatApiService {
    @GET("3/{address}")
    suspend fun getServerStatus(
        @Path("address", encoded = false) address: String,
    ): McSrvStatResponse
}

object NetworkClient {
    private const val USER_AGENT = "RoyalLauncherAndroid/1.1.0 (contact@royallauncher.app)"

    private val moshi: Moshi = Moshi.Builder().build()

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", USER_AGENT)
                .build()
            chain.proceed(request)
        }
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    val modrinthApi: ModrinthApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.modrinth.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(ModrinthApiService::class.java)
    }

    val mojangMetaApi: MojangMetaApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://piston-meta.mojang.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(MojangMetaApiService::class.java)
    }

    val mojangProfileApi: MojangProfileApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.mojang.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(MojangProfileApiService::class.java)
    }

    val mojangSessionApi: MojangSessionApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://sessionserver.mojang.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(MojangSessionApiService::class.java)
    }

    val fabricMetaApi: FabricMetaApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://meta.fabricmc.net/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(FabricMetaApiService::class.java)
    }

    val mcSrvStatApi: McSrvStatApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.mcsrvstat.us/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(McSrvStatApiService::class.java)
    }
}
