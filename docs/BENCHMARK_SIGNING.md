# Persistent signing for manual benchmark APKs

The manual `Laya Android WireGuard build` workflow produces the `DevBenchmark`
APK. To install later builds over an existing install, every APK must use the
same signing certificate. GitHub-hosted runners are disposable, so the workflow
uses a dedicated JKS keystore restored from repository Actions secrets instead
of Gradle's automatically generated debug keystore.

## Configure once

Run this on a trusted Windows machine with the JDK's `keytool` available:

```powershell
keytool -genkeypair -v -keystore "$env:USERPROFILE\laya-benchmark.jks" -storetype JKS -alias laya-benchmark -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Laya Benchmark, OU=Development, O=Personal, L=Seoul, ST=Seoul, C=KR"
```

When prompted, choose a strong keystore password. At the key-password prompt,
press Enter to reuse the same password.

Copy the Base64-encoded keystore to the clipboard:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$env:USERPROFILE\laya-benchmark.jks")) | Set-Clipboard
```

In the repository, open **Settings → Secrets and variables → Actions** and add:

- `BENCHMARK_KEYSTORE_BASE64`: paste the clipboard contents.
- `BENCHMARK_KEYSTORE_PASSWORD`: the password chosen above.

Do not commit the JKS file or the Base64 value. Do not reuse the production
`KEYSTORE_BASE64` secret. Keep a secure backup of the JKS and its password:
losing or regenerating this key will prevent future APKs from updating existing
installs signed with it.

## One-time migration from older CI builds

Older manual APKs used a runner-generated debug key. Their signing certificate
cannot be reused by the new workflow, so the first APK signed with this
persistent key requires one uninstall/reinstall. After that first installation,
subsequent APKs signed with this same key install as updates and preserve app
data.

Before the one-time uninstall, use **Settings → Your data → Export data** in
the old app. After installing the new APK, use **Settings → Your data → Import
data**. This backup includes preferences (but not credentials) and listening
history; it does not include downloaded audio, caches, or artwork. Sign in again
after the migration.
