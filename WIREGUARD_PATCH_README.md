# Laya v1.9.9 — app-local WireGuard source patch

This patch overlay targets **`impin2rex/Laya` tag `v1.9.9`**, commit
`707ad0656c67db90da257502eba931502795413d`. It is based on the app-local
userspace WireGuard design in `Plant734/BitChord-1.10-4pril`, adapted to Laya's
network stack.

> **Build status:** no Gradle build, APK signing, native compilation or device
> test is performed by this patch bundle. Applying the patch only modifies a
> clean local Laya source checkout. The GitHub Actions workflow is manual-only
> and does not start until someone explicitly runs it.

## What it changes

- Embeds the userspace WireGuard engine as `libmorphewireguard.so` for
  `arm64-v8a` and `x86_64`. The workflow checks out a pinned source revision
  and builds the native libraries; no prebuilt `.so` is bundled here.
- Imports a WireGuard `.conf` through Android's document picker, validates it
  with the native parser, and stores it encrypted using Android Keystore
  AES-256-GCM in `noBackupFilesDir`.
- Starts an authenticated loopback HTTP CONNECT proxy at process launch. The
  local listener uses a random port and per-process random credentials.
- Connects the shared Laya OkHttp transport (and its Media3/Ktor users) to that
  route. Coil, QuickJS module HTTP, Discord REST and the Discord Gateway
  WebSocket are also wired to the app-local proxy transport.
- Applies a WebView proxy override for Google/YouTube, Spotify, Discord login,
  lossless verification and Spotify token harvesting. Proxy credentials are
  supplied only for the loopback host and the expected proxy-auth realm.
- Fails closed when WireGuard is selected but the profile/native engine is
  missing or cannot start. It does not fall back to direct Internet access.
- Adds an Android-only Settings row, a `.conf` editor and a separate-process
  restart helper. Changing route requires a full app-process restart.

## Apply to a clean source checkout

Use Git. The Windows helper checks for Python 3.10+ and, when none is available, attempts to install Python 3.12 for the current user through winget. If winget is unavailable, install Python 3.10+ manually. Do not apply this to a modified Laya worktree.

On Windows, extract this bundle, open PowerShell in its folder, and run:

```powershell
powershell -ExecutionPolicy Bypass -File .\apply_on_windows.ps1
```

The helper clones Laya v1.9.9 into a new `Laya-WireGuard-v1.9.9` folder,
applies the source overlay and runs the static pre-build integrity check.
Alternatively, apply manually:

```bash
git clone --branch v1.9.9 --depth 1 https://github.com/impin2rex/Laya.git Laya-WG
git -C ./Laya-WG switch -c main
git -C ./Laya-WG remote rename origin upstream
python scripts/apply_to_laya.py --source ./Laya-WG
python scripts/verify_patched_source.py --source ./Laya-WG
```

The Windows helper also creates a local `main` branch from the pinned release
and configures the read-only upstream remote as `upstream`. It validates that the selected interpreter is real (and not the Microsoft
Store execution-alias stub), automatically installs Python 3.12 through winget
when needed, captures native process output safely under Windows PowerShell
5.1, and prints the resolved Python executable and version.
The patcher checks the exact tag and commit, checks destination collisions and
expected source anchors before modifying files, and refuses to overwrite
existing upstream files. The original upstream repository is not modified.

To enable the manual Actions build, create an empty GitHub repository under an
account you control, then from the patched folder run (replace the URL):

```bash
git remote add origin https://github.com/YOUR_ACCOUNT/YOUR_REPO.git
git add .
git commit -m "Add app-local WireGuard proxy to Laya 1.9.9"
git push -u origin main
```

The `upstream` remote remains pointed at `impin2rex/Laya`; the new `origin` is
your repository where the manual workflow can run from its default `main`
branch. The patch bundle does not create a remote GitHub repository or push
code automatically. To avoid the workflow running on the original project,
use a new empty repository that you control.

## Build later (not run by patch application)

1. Push the patched working copy to a repository you control.
2. Open **Actions → Laya Android WireGuard build (manual)**.
3. Run the workflow. It builds `devBenchmark`, which uses R8/resource shrinking
   and a debug signing key, with a distinct package ID so it can coexist with
   the official Laya installation.
4. Download the artifact. Optionally select `publish_prerelease` to publish a
   GitHub pre-release.

The workflow uses JDK 21, Go 1.26.10 and Android NDK `28.2.13676358`, and pins
Morphe WireGuard sources to commit
`d03b7439f517eeed13d12edc1f922ee0e640cd13`.

## Important limitations and verification

This is an **app-local HTTP CONNECT proxy**, not Android `VpnService` and not a
system-wide VPN or kill switch. It only protects networking paths that have
been explicitly connected to the proxy. The patch routes the identified core
Laya clients and WebViews, but it cannot automatically capture arbitrary
third-party SDK sockets, native libraries, Cast receiver traffic, Wear OS
traffic or traffic from other apps.

A native listener becoming ready is not proof that the remote WireGuard peer
has completed a handshake. After building, test on a real Android device and
independently check egress IP and DNS while testing: first-run without a
profile, valid profile, invalid profile, remote peer down, Wi-Fi/mobile
switching, YouTube Music search and playback, FLAC sources, downloads, album
art, Google login/2FA, Spotify login, Discord, and Tidal/Qobuz verification.

The Google/Chromium WebView provider's handling of HTTP 407 authentication is
version-dependent. If it does not expose the proxy-auth callback, the patched
login screen deliberately blocks rather than bypassing the proxy. That needs
real-device validation.

The app keeps its existing upstream package ID for `prod`; the supplied test
workflow builds the `devBenchmark` flavor, which is a separate installation
and does not inherit data from the official Laya package. Replacing/updating the
official app would require a compatible signing key, which this bundle does
not contain or attempt to obtain.

## License

The patch is distributed under GPL-3.0, consistent with Laya. See `COPYING`.
The native WireGuard dependency's upstream `LICENSE`, `NOTICE` and license
files are copied into the APK by the build workflow.
