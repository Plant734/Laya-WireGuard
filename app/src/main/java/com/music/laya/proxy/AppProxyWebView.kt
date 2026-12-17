package com.music.laya.proxy

import android.content.Context
import android.webkit.HttpAuthHandler
import androidx.core.content.ContextCompat
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.music.laya.data.AppProxyKind
import com.music.laya.data.Http
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** WebView has a separate Chromium transport and must be configured explicitly. */
object AppProxyWebView {
    suspend fun prepare(context: Context): Boolean {
        val route = Http.configuredRoute
        val saved = AppProxyStore.read(context)
        if (saved.kind != route.kind && !(saved.kind == AppProxyKind.WIREGUARD_LOCAL && AppWireGuard.isBlocked)) {
            return false
        }
        if (AppWireGuard.isBlocked) return false
        if (route.kind == AppProxyKind.DIRECT) {
            // Remove any provider-level override left by an earlier process.
            // A provider without this feature has never received an override from this build.
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) return true
            return withTimeoutOrNull(5_000) {
                suspendCancellableCoroutine { continuation ->
                    try {
                        ProxyController.getInstance().clearProxyOverride(
                            ContextCompat.getMainExecutor(context),
                            Runnable { if (continuation.isActive) continuation.resume(true) },
                        )
                    } catch (_: Exception) {
                        if (continuation.isActive) continuation.resume(false)
                    }
                }
            } ?: false
        }
        if (route.kind != AppProxyKind.WIREGUARD_LOCAL || !AppWireGuard.isReady) return false
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) return false
        val host = if (":" in route.host) "[${route.host}]" else route.host
        val config = ProxyConfig.Builder()
            .addProxyRule("http://$host:${route.port}")
            .removeImplicitRules()
            .build()
        return withTimeoutOrNull(5_000) {
            suspendCancellableCoroutine { continuation ->
                try {
                    ProxyController.getInstance().setProxyOverride(
                        config,
                        ContextCompat.getMainExecutor(context),
                        Runnable { if (continuation.isActive) continuation.resume(true) },
                    )
                } catch (_: Exception) {
                    if (continuation.isActive) continuation.resume(false)
                }
            }
        } ?: false
    }

    fun handleHttpAuth(handler: HttpAuthHandler?, host: String?, realm: String?) {
        val credentials = AppWireGuard.credentialForWebView(host, realm)
        if (credentials != null && handler != null) handler.proceed(credentials.first, credentials.second)
        else handler?.cancel()
    }
}
