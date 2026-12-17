package com.music.laya.data

import java.net.InetSocketAddress
import java.net.Proxy

/** A process-frozen route used by Laya's shared Android/JVM network transport. */
enum class AppProxyKind { DIRECT, HTTP, WIREGUARD_LOCAL }

data class AppProxyRoute(
    val kind: AppProxyKind = AppProxyKind.DIRECT,
    val host: String = "",
    val port: Int = 0,
) {
    fun validated(): AppProxyRoute {
        if (kind == AppProxyKind.DIRECT) {
            require(host.isEmpty() && port == 0) { "Direct mode cannot specify a proxy" }
            return this
        }
        require(port in 1..65535) { "Proxy port must be in 1..65535" }
        require(host.isNotBlank() && host == host.trim()) { "Invalid proxy host" }
        require(host.none { it.isWhitespace() || it == '/' || it == '@' || it == '#' || it.code < 33 || it.code == 127 }) {
            "Enter a host, not a URL"
        }
        require(!host.contains("://")) { "Enter a host, not a URL" }
        if (kind == AppProxyKind.WIREGUARD_LOCAL) {
            require(host == "127.0.0.1" || host == "::1") { "WireGuard listener must use loopback" }
        }
        return this
    }

    fun javaProxy(): Proxy = when (validated().kind) {
        AppProxyKind.DIRECT -> Proxy.NO_PROXY
        AppProxyKind.HTTP, AppProxyKind.WIREGUARD_LOCAL ->
            Proxy(Proxy.Type.HTTP, InetSocketAddress(host, port))
    }

    companion object {
        val DIRECT = AppProxyRoute()
        /** An invalid or unavailable route must fail locally, never become DIRECT. */
        val FAIL_CLOSED = AppProxyRoute(AppProxyKind.HTTP, "127.0.0.1", 9)
    }
}
