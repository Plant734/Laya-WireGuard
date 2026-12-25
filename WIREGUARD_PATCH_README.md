# Laya v1.10.1 — app-local WireGuard build

This branch upgrades the customized Laya build from **v1.9.9** to the
upstream **v1.10.1** release and retains the local patches maintained in
`Plant734/Laya-WireGuard`.

## Upstream baseline

- Repository: `impin2rex/Laya`
- Tag: `v1.10.1`
- Commit: `e3ce57296ad989bea6c058df9f892cf767e2e4f9`
- App version: `1.10.1`
- Version code: `41`

The upgrade is a Git merge from the shared v1.9.9 base. It brings forward
upstream changes from v1.9.9 through v1.10.1 rather than copying only the
version number.

## Local changes retained

- App-local userspace WireGuard engine, using the pinned Morphe WireGuard
  native source at `d03b7439f517eeed13d12edc1f922ee0e640cd13`.
- Encrypted `.conf` profile storage using Android Keystore AES-256-GCM.
- Authenticated loopback HTTP CONNECT proxy with per-process random port and
  credentials.
- Shared OkHttp / Media3 / Ktor routing, plus Coil and QuickJS routing.
- Discord REST and Gateway routing through the shared transport.
- WebView proxy override and loopback-only proxy authentication for YouTube,
  Spotify, Discord, lossless verification and Spotify token harvesting.
- Fail-closed behavior when WireGuard is selected but its profile or native
  engine cannot start.
- Android-only proxy settings screen, profile editor and process restart.
- Korean translations for Android and shared Compose UI.
- User-controlled priority ordering for custom addons, Qobuz, Tidal and
  HiRes-Nightly; JioSaavn and YouTube remain fixed-rank sources.
- Persistent source-priority migration and tests.
- App update notification toggle.
- Preview remains available, but is not included in the bottom navigation bar.
- Listen Together entry points are removed from the player and Settings UI;
  the underlying party synchronization and playback state remain in place.

## Upstream v1.10.1 features retained

The merge retains the upstream v1.10.1 additions, including device-local music
and playlists, YouTube Premium audio selection, saved download lyrics, richer
song information, Preview recommendation improvements, DAC software volume,
lossless session fallback and source playback-failure fallback.

## WireGuard architecture and limits

This is an **app-local HTTP CONNECT proxy**, not Android `VpnService`, not a
system-wide VPN and not a kill switch. It routes only Laya networking paths
that have been explicitly connected to the shared transport or WebView proxy.
It does not capture other apps, arbitrary native sockets, Cast receiver
traffic or Wear OS traffic.

A ready local proxy listener does not prove that the remote WireGuard peer has
completed a handshake. Verify the egress address and DNS on a physical device.

## Build and distribution

The upgrade branch uses:

`.github/workflows/upgrade-laya-1.10.1.yml`

The workflow:

1. Merges upstream `v1.10.1` if it is not already in the branch.
2. Resolves the known semantic conflicts by taking the v1.10.1 implementation
   and reapplying only the local customizations.
3. Builds WireGuard native libraries for `arm64-v8a` and `x86_64`.
4. Runs Android unit tests and assembles the R8-optimized
   `devBenchmark` APKs.
5. Verifies the APK contains the native WireGuard library and reports version
   `1.10.1`.
6. Creates a GitHub **Draft Pre-release** for the test APKs instead of Actions
   artifacts, because this repository's Actions artifact storage quota has been
   reached. Keep this release as a draft: NIGHTLY_TOKEN is compiled into
   Android BuildConfig and can be extracted from any distributed APK. Rotate
   the token if a credential-bearing APK was ever published publicly.

The benchmark APK uses a separate application ID from the official Laya
installation. It is intended for testing alongside the official app, not as
an official signed update. A matching signing key is required to update an
already-installed package without uninstalling it.

## Required physical-device verification

Before relying on this build, verify:

- WireGuard profile import, encryption and restart behavior.
- Tunnel egress IP and DNS, including invalid profile and unreachable peer.
- Wi-Fi/mobile transitions.
- YouTube Music search, playback and downloads.
- HiRes-Nightly FLAC playback and Tidal/Qobuz verification.
- Spotify and Discord login.
- Lossless fallback and source priority behavior.
- DAC / Direct USB behavior.
- Local Music, on-device playlists, downloaded lyrics and Preview.
- Korean UI and settings migration.

The CI build alone does not prove these device-dependent behaviors.

## License

The patch follows Laya's GPL-3.0 licensing. The embedded WireGuard
dependency's upstream license and notice files are packaged by the workflow.
