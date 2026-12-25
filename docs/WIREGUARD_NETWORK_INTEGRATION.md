# Laya v1.10.1 network integration map

| Laya path | Integration | Reason |
|---|---|---|
| `shared/.../data/Http.kt` | Main authenticated proxy transport plus separate transport-only client | InnerTube, ExoPlayer/Media3, audio cache, probes and ordinary HTTP users share this client. |
| `shared/.../platform/KtorClient.kt` | Inherits the shared OkHttp transport | Ktor requests that already use this platform factory inherit the process route. |
| `shared/.../platform/NetHttp.kt` | No direct edit required | Its client factory is derived from `Http.client`. |
| `LayaApplication.kt` | Start native tunnel before constructing clients; Coil uses shared transport | Ensures the first request cannot race ahead of route configuration. |
| `QuickJsExecutor.kt` | `Http.transportClient` | Preserves third-party module isolation from the WebDAV auth interceptor. |
| `KizzyRPC.kt` and `GatewayPlatform.jvm.kt` | Use shared Ktor/OkHttp transport | Covers Discord REST and gateway WebSocket requests. |
| `YtMusicLoginScreen.kt` | WebKit proxy override + loopback-only HTTP auth | WebView does not inherit OkHttp's proxy configuration. |
| `SpotifyLoginScreen.kt`, `DiscordLoginScreen.kt` | Same WebView route and auth guard | Keeps sign-in browser traffic on the selected route. |
| `AndroidSpotifyHarvest.kt` | Proxy gate and loopback-only auth | Its hidden Spotify WebView loads remote player code to mint a token. |
| `LosslessVerifyDialog.kt` | Proxy gate and loopback-only auth | Handles Tidal/Qobuz broker verification in a WebView. |
| `PoTokenWebView.kt` | No proxy override | Its WebView blocks all network loads; remote requests are made through `Http.client`. |

The HTTP transport is configured once per process. A proxy mode/profile change
is committed first and then activates a helper activity in `:proxy_relaunch`
which terminates the old process and starts a clean app process. This is
intentional: rebuilding an Activity alone would leave OkHttp, Chromium and the
native tunnel on the previous process route.

The proxy's localhost username/password are generated on each process start;
only the WireGuard `.conf` is persisted, encrypted at rest. Proxy auth is not
added as an origin `Authorization` header. The WebView callback releases it only
when host and realm match the expected local listener.
