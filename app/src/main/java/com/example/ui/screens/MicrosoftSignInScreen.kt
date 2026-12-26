package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.network.MicrosoftAuthService
import com.example.ui.components.MicrosoftLogoIcon
import com.example.viewmodel.MicrosoftOAuthState

private val MsHeaderBg = Color(0xFF1F1F1F)
private val McGreen = Color(0xFF49812D)

/**
 * Opens Microsoft's REAL official OAuth 2.0 sign-in webpage directly inside a WebView
 * (login.live.com/oauth20_authorize.srf with Minecraft's standard public client ID),
 * capturing the authorization code upon redirect to exchange for Xbox Live -> XSTS -> Minecraft profile.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MicrosoftSignInScreen(
    savedClientId: String,
    oauthState: MicrosoftOAuthState,
    onBack: () -> Unit,
    onAuthCodeCaptured: (clientId: String, code: String) -> Unit,
    onCancelOAuth: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val effectiveClientId = remember(savedClientId) {
        savedClientId.trim().ifBlank { MicrosoftAuthService.DEFAULT_MINECRAFT_CLIENT_ID }
    }
    val authorizeUrl = remember(effectiveClientId) {
        MicrosoftAuthService.buildAuthorizeUrl(effectiveClientId)
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var codeCaptured by remember { mutableStateOf(false) }
    var webError by remember { mutableStateOf<String?>(null) }

    fun handleRedirectIfMatched(urlString: String): Boolean {
        if (codeCaptured) return true
        if (!urlString.startsWith(MicrosoftAuthService.OAUTH_REDIRECT_URI)) return false
        val uri = runCatching { Uri.parse(urlString) }.getOrNull() ?: return false
        val code = uri.getQueryParameter("code")
        val errorDesc = uri.getQueryParameter("error_description") ?: uri.getQueryParameter("error")
        return when {
            !code.isNullOrBlank() -> {
                codeCaptured = true
                onAuthCodeCaptured(effectiveClientId, code)
                true
            }
            !errorDesc.isNullOrBlank() -> {
                codeCaptured = true
                onMessage("Microsoft sign-in cancelled: $errorDesc")
                onCancelOAuth()
                onBack()
                true
            }
            else -> false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef?.stopLoading()
                webViewRef?.destroy()
                webViewRef = null
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MsHeaderBg),
    ) {
        // Minimal authentic browser top bar showing real login.live.com host
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MsHeaderBg)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    onCancelOAuth()
                    onBack()
                },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
            }
            MicrosoftLogoIcon(size = 20.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Microsoft Sign in",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = Color(0xFF34D399),
                        modifier = Modifier.size(11.dp),
                    )
                    Text(
                        text = if (effectiveClientId == MicrosoftAuthService.DEFAULT_MINECRAFT_CLIENT_ID)
                            "login.live.com" else "login.microsoftonline.com",
                        color = Color(0xFFB5B5B5),
                        fontSize = 11.sp,
                    )
                }
            }
            IconButton(
                onClick = {
                    webError = null
                    codeCaptured = false
                    webViewRef?.loadUrl(authorizeUrl)
                },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Reload Microsoft login", tint = Color.White)
            }
        }

        if (loadProgress in 1..99 && !codeCaptured && webError == null) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                color = McGreen,
                trackColor = Color(0xFF333333),
                modifier = Modifier.fillMaxWidth().height(3.dp),
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                oauthState is MicrosoftOAuthState.ExchangingToken -> {
                    Box(
                        modifier = Modifier.fillMaxSize().background(MsHeaderBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.padding(24.dp),
                        ) {
                            CircularProgressIndicator(color = McGreen, strokeWidth = 3.dp, modifier = Modifier.size(44.dp))
                            Text(
                                text = "Verifying Xbox Live & Minecraft profile...",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "Syncing your real username, UUID, and skin",
                                color = Color(0xFFB5B5B5),
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }

                oauthState is MicrosoftOAuthState.Error -> {
                    Box(
                        modifier = Modifier.fillMaxSize().background(MsHeaderBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF2B2B2B),
                            modifier = Modifier.padding(24.dp).fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = Color(0xFFFB7185), modifier = Modifier.size(36.dp))
                                Text("Could not complete sign-in", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                Text(oauthState.message, color = Color(0xFFD0D0D0), fontSize = 13.sp, textAlign = TextAlign.Center)
                                Button(
                                    onClick = {
                                        onCancelOAuth()
                                        codeCaptured = false
                                        webError = null
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = McGreen, contentColor = Color.White),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Try Again", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                webError != null -> {
                    Box(
                        modifier = Modifier.fillMaxSize().background(MsHeaderBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = Color(0xFFFB7185), modifier = Modifier.size(36.dp))
                            Text("Unable to load Microsoft login page", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text(webError.orEmpty(), color = Color(0xFFB5B5B5), fontSize = 12.sp, textAlign = TextAlign.Center)
                            Button(
                                onClick = {
                                    webError = null
                                    codeCaptured = false
                                    webViewRef?.loadUrl(authorizeUrl)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = McGreen, contentColor = Color.White),
                            ) {
                                Text("Retry")
                            }
                        }
                    }
                }

                else -> {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                webViewRef = this
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                // Remove old sessions so users always see Microsoft's clean account sign-in
                                CookieManager.getInstance().removeAllCookies(null)
                                CookieManager.getInstance().flush()
                                clearCache(true)
                                clearHistory()

                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    databaseEnabled = true
                                    useWideViewPort = true
                                    loadWithOverviewMode = true
                                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                }

                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        loadProgress = newProgress
                                    }
                                }

                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): Boolean {
                                        val url = request?.url?.toString().orEmpty()
                                        return handleRedirectIfMatched(url)
                                    }

                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        if (!url.isNullOrBlank() && handleRedirectIfMatched(url)) {
                                            view?.stopLoading()
                                        }
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?,
                                    ) {
                                        if (request?.isForMainFrame == true && !codeCaptured) {
                                            webError = error?.description?.toString() ?: "Check your internet connection."
                                        }
                                    }
                                }

                                loadUrl(authorizeUrl)
                            }
                        },
                    )
                }
            }
        }
    }
}
