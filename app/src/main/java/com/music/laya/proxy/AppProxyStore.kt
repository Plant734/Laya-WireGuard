package com.music.laya.proxy

import android.content.Context
import com.music.laya.data.AppProxyKind
import com.music.laya.data.AppProxyRoute

/** Persists only the selected mode. Never writes a private key, token or dynamic port here. */
object AppProxyStore {
    private const val PREFS = "laya_app_proxy_v1"
    private const val KEY_MODE = "mode"

    /** New installs start in WireGuard mode; no imported profile means fail-closed networking. */
    fun read(context: Context): AppProxyRoute {
        val mode = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_MODE, AppProxyKind.WIREGUARD_LOCAL.name)
        return when (mode) {
            AppProxyKind.DIRECT.name -> AppProxyRoute.DIRECT
            AppProxyKind.WIREGUARD_LOCAL.name, null ->
                AppProxyRoute(AppProxyKind.WIREGUARD_LOCAL, "127.0.0.1", 9)
            else -> AppProxyRoute.FAIL_CLOSED
        }
    }

    @Synchronized
    fun save(context: Context, route: AppProxyRoute) {
        val checked = route.validated()
        val value = when (checked.kind) {
            AppProxyKind.DIRECT -> AppProxyKind.DIRECT.name
            AppProxyKind.WIREGUARD_LOCAL -> AppProxyKind.WIREGUARD_LOCAL.name
            AppProxyKind.HTTP -> error("Manual HTTP proxy mode is not exposed by Laya")
        }
        check(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_MODE, value)
                .commit(),
        ) { "Could not persist proxy mode before restarting Laya" }
    }
}
