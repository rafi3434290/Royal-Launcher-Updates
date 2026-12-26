package com.example.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class DeviceCodeResponse(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val expiresIn: Int,
    val intervalSec: Int,
)

sealed class TokenPollResult {
    data class Success(val accessToken: String, val refreshToken: String?) : TokenPollResult()
    data object Pending : TokenPollResult()
    data class SlowDown(val nextIntervalSec: Int) : TokenPollResult()
    data class Error(val message: String) : TokenPollResult()
}

data class MinecraftAuthenticatedProfile(
    val uuid: String,
    val username: String,
    val accessToken: String,
    val skinUrl: String?,
    val skinVariant: String?,
)

/**
 * Real Microsoft OAuth 2.0 Device Code -> Xbox Live (XBL) -> XSTS -> Minecraft Services
 * authentication pipeline used by modern Minecraft Java launchers.
 *
 * Security: Never prompts for or transmits raw Microsoft passwords inside the app.
 */
object MicrosoftAuthService {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private const val DEVICE_CODE_URL = "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode"
    private const val TOKEN_URL = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token"
    private const val XBL_URL = "https://user.auth.xboxlive.com/user/authenticate"
    private const val XSTS_URL = "https://xsts.auth.xboxlive.com/xsts/authorize"
    private const val MC_LOGIN_URL = "https://api.minecraftservices.com/authentication/login_with_xbox"
    private const val MC_PROFILE_URL = "https://api.minecraftservices.com/minecraft/profile"

    suspend fun requestDeviceCode(clientId: String): DeviceCodeResponse = withContext(Dispatchers.IO) {
        val body = FormBody.Builder()
            .add("client_id", clientId.trim())
            .add("scope", "XboxLive.signin offline_access")
            .build()
        val req = Request.Builder()
            .url(DEVICE_CODE_URL)
            .post(body)
            .build()
        NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val err = runCatching { JSONObject(raw).optString("error_description") }.getOrNull()
                throw IllegalStateException(err?.takeIf { it.isNotBlank() } ?: "Microsoft rejected Client ID (${resp.code}).")
            }
            val json = JSONObject(raw)
            DeviceCodeResponse(
                deviceCode = json.getString("device_code"),
                userCode = json.getString("user_code"),
                verificationUri = json.optString("verification_uri", "https://www.microsoft.com/link"),
                expiresIn = json.optInt("expires_in", 900),
                intervalSec = json.optInt("interval", 5).coerceAtLeast(3),
            )
        }
    }

    suspend fun pollForMicrosoftToken(clientId: String, deviceCode: String, currentInterval: Int): TokenPollResult =
        withContext(Dispatchers.IO) {
            val body = FormBody.Builder()
                .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
                .add("client_id", clientId.trim())
                .add("device_code", deviceCode)
                .build()
            val req = Request.Builder()
                .url(TOKEN_URL)
                .post(body)
                .build()
            NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrNull()
                if (resp.isSuccessful && json != null && json.has("access_token")) {
                    return@withContext TokenPollResult.Success(
                        accessToken = json.getString("access_token"),
                        refreshToken = json.optString("refresh_token").takeIf { it.isNotBlank() },
                    )
                }
                val error = json?.optString("error").orEmpty()
                when (error) {
                    "authorization_pending" -> TokenPollResult.Pending
                    "slow_down" -> TokenPollResult.SlowDown(currentInterval + 2)
                    "expired_token" -> TokenPollResult.Error("Device code expired. Please try again.")
                    "authorization_declined" -> TokenPollResult.Error("Sign-in cancelled in browser.")
                    else -> TokenPollResult.Error(
                        json?.optString("error_description")?.takeIf { it.isNotBlank() }
                            ?: "Token exchange failed (${resp.code})."
                    )
                }
            }
        }

    const val DEFAULT_MINECRAFT_CLIENT_ID = "00000000402b5328"
    const val OAUTH_REDIRECT_URI = "https://login.live.com/oauth20_desktop.srf"
    private const val LIVE_AUTHORIZE_URL = "https://login.live.com/oauth20_authorize.srf"
    private const val LIVE_TOKEN_URL = "https://login.live.com/oauth20_token.srf"
    private const val LIVE_SCOPE = "service::user.auth.xboxlive.com::MBI_SSL"

    fun buildAuthorizeUrl(clientId: String = DEFAULT_MINECRAFT_CLIENT_ID): String {
        val effectiveId = clientId.trim().ifBlank { DEFAULT_MINECRAFT_CLIENT_ID }
        return if (effectiveId == DEFAULT_MINECRAFT_CLIENT_ID) {
            "$LIVE_AUTHORIZE_URL" +
                "?client_id=$effectiveId" +
                "&response_type=code" +
                "&scope=${java.net.URLEncoder.encode(LIVE_SCOPE, "UTF-8")}" +
                "&redirect_uri=${java.net.URLEncoder.encode(OAUTH_REDIRECT_URI, "UTF-8")}" +
                "&prompt=select_account"
        } else {
            "https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize" +
                "?client_id=${java.net.URLEncoder.encode(effectiveId, "UTF-8")}" +
                "&response_type=code" +
                "&redirect_uri=${java.net.URLEncoder.encode(OAUTH_REDIRECT_URI, "UTF-8")}" +
                "&scope=${java.net.URLEncoder.encode("XboxLive.signin offline_access", "UTF-8")}" +
                "&prompt=select_account"
        }
    }

    suspend fun exchangeAuthCodeForMinecraft(
        clientId: String = DEFAULT_MINECRAFT_CLIENT_ID,
        code: String,
    ): MinecraftAuthenticatedProfile = withContext(Dispatchers.IO) {
        val effectiveId = clientId.trim().ifBlank { DEFAULT_MINECRAFT_CLIENT_ID }
        val isLiveLegacy = effectiveId == DEFAULT_MINECRAFT_CLIENT_ID
        val body = FormBody.Builder()
            .add("client_id", effectiveId)
            .add("code", code)
            .add("grant_type", "authorization_code")
            .add("redirect_uri", OAUTH_REDIRECT_URI)
            .add("scope", if (isLiveLegacy) LIVE_SCOPE else "XboxLive.signin offline_access")
            .build()
        val req = Request.Builder()
            .url(if (isLiveLegacy) LIVE_TOKEN_URL else TOKEN_URL)
            .post(body)
            .build()
        val msAccessToken = NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val err = runCatching {
                    val obj = JSONObject(raw)
                    obj.optString("error_description").ifBlank { obj.optString("error") }
                }.getOrNull()
                throw IllegalStateException(err?.takeIf { it.isNotBlank() } ?: "Microsoft token error (${resp.code}).")
            }
            JSONObject(raw).getString("access_token")
        }
        exchangeMicrosoftTokenForMinecraft(msAccessToken, prependD = !isLiveLegacy)
    }

    suspend fun exchangeMicrosoftTokenForMinecraft(
        msAccessToken: String,
        prependD: Boolean = true,
    ): MinecraftAuthenticatedProfile = withContext(Dispatchers.IO) {
        val rpsTicket = if (prependD && !msAccessToken.startsWith("d=")) "d=$msAccessToken" else msAccessToken
        // 1. Xbox Live (XBL)
        val xblPayload = JSONObject().apply {
            put("Properties", JSONObject().apply {
                put("AuthMethod", "RPS")
                put("SiteName", "user.auth.xboxlive.com")
                put("RpsTicket", rpsTicket)
            })
            put("RelyingParty", "http://auth.xboxlive.com")
            put("TokenType", "JWT")
        }
        val xblJson = postJson(XBL_URL, xblPayload, "Xbox Live authentication failed")
        val xblToken = xblJson.getString("Token")
        val userHash = xblJson.getJSONObject("DisplayClaims")
            .getJSONArray("xui").getJSONObject(0).getString("uhs")

            // 2. XSTS
            val xstsPayload = JSONObject().apply {
                put("Properties", JSONObject().apply {
                    put("SandboxId", "RETAIL")
                    put("UserTokens", JSONArray().put(xblToken))
                })
                put("RelyingParty", "rp://api.minecraftservices.com/")
                put("TokenType", "JWT")
            }
            val xstsJson = postJson(XSTS_URL, xstsPayload, "Xbox XSTS authorization failed")
            val xstsToken = xstsJson.getString("Token")

            // 3. Minecraft Services Login
            val mcLoginPayload = JSONObject().apply {
                put("identityToken", "XBL3.0 x=$userHash;$xstsToken")
            }
            val mcLoginJson = postJson(
                MC_LOGIN_URL,
                mcLoginPayload,
                "Minecraft login rejected (Azure Client ID must be Mojang-approved for production login)"
            )
            val mcAccessToken = mcLoginJson.getString("access_token")

            // 4. Fetch Java Profile
            val profileReq = Request.Builder()
                .url(MC_PROFILE_URL)
                .header("Authorization", "Bearer $mcAccessToken")
                .header("Accept", "application/json")
                .get()
                .build()
            NetworkClient.okHttpClient.newCall(profileReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (resp.code == 404) {
                    throw IllegalStateException("This Microsoft account does not own Minecraft: Java Edition.")
                }
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Could not load Minecraft profile (${resp.code}).")
                }
                val json = JSONObject(raw)
                val skins = json.optJSONArray("skins")
                var activeSkinUrl: String? = null
                var activeVariant: String? = null
                if (skins != null) {
                    for (i in 0 until skins.length()) {
                        val s = skins.getJSONObject(i)
                        if (s.optString("state") == "ACTIVE" || activeSkinUrl == null) {
                            activeSkinUrl = s.optString("url").takeIf { it.isNotBlank() }
                            activeVariant = s.optString("variant").takeIf { it.isNotBlank() }
                        }
                    }
                }
                MinecraftAuthenticatedProfile(
                    uuid = json.getString("id"),
                    username = json.getString("name"),
                    accessToken = mcAccessToken,
                    skinUrl = activeSkinUrl,
                    skinVariant = activeVariant,
                )
            }
        }

    private fun postJson(url: String, payload: JSONObject, errorPrefix: String): JSONObject {
        val req = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        NetworkClient.okHttpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val xerr = runCatching { JSONObject(raw).optLong("XErr", 0L) }.getOrDefault(0L)
                val friendly = when (xerr) {
                    2148916233L -> "This account has no Xbox profile yet. Sign into xbox.com once first."
                    2148916238L -> "Child account requires parental consent in a Microsoft family group."
                    2148916235L -> "Xbox Live is unavailable in this region."
                    else -> "$errorPrefix (${resp.code})"
                }
                throw IllegalStateException(friendly)
            }
            return JSONObject(raw)
        }
    }
}
