#!/usr/bin/env python3
"""Resolve the three known semantic conflicts when porting Laya 1.9.9 patches to 1.10.1."""

from pathlib import Path
import subprocess

def run(*args: str) -> None:
    subprocess.run(args, check=True)

def replace_once(text: str, old: str, new: str, label: str) -> str:
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"{label}: expected one anchor, found {count}")
    return text.replace(old, new, 1)

conflicts = [
    "app/src/main/java/com/music/laya/LayaApplication.kt",
    "app/src/main/java/com/music/laya/MainActivity.kt",
    "sharedUi/src/commonMain/composeResources/values/strings.xml",
]

# Theirs is the exact v1.10.1 upstream side. Reapply only the local customizations
# to that version; never discard the upstream additions wholesale.
for path in conflicts:
    run("git", "checkout", "--theirs", "--", path)
    run("git", "add", "--", path)

# 1) Preserve the v1.10.1 startup additions, but initialize the app-local
# WireGuard transport before any Laya service or network client is created.
path = Path(conflicts[0])
text = path.read_text(encoding="utf-8")
text = replace_once(
    text,
    "import com.music.laya.auth.AuthStore\n",
    "import com.music.laya.auth.AuthStore\n"
    "import com.music.laya.data.Http\n"
    "import com.music.laya.proxy.AppWireGuard\n"
    "import com.music.laya.proxy.AppProxyStore\n"
    "import com.music.laya.proxy.AppProxyRelaunchActivity\n",
    "LayaApplication imports",
)
text = replace_once(
    text,
    "        super.onCreate()\n        com.music.laya.data.LocalSongInfo.install(this)\n",
    "        super.onCreate()\n"
    "        if (AppProxyRelaunchActivity.isRelaunchProcess(this)) return\n"
    "        val proxyStartup = AppWireGuard.startAtProcessLaunch(this, AppProxyStore.read(this))\n"
    "        Http.configureAtStartup(proxyStartup.route, proxyStartup.proxyAuthorization)\n"
    "        com.music.laya.data.LocalSongInfo.install(this)\n",
    "LayaApplication startup order",
)
text = replace_once(
    text,
    "        OkHttpClient.Builder()\n",
    "        Http.transportClient.newBuilder()\n",
    "LayaApplication Coil transport",
)
path.write_text(text, encoding="utf-8")

# 2) Keep v1.10.1's navigation and Preview system, but do not display Preview
# in the bottom bar. Keep the new navPreview setting for Home/QS Preview behavior.
# Also restore the existing update-notification preference and remove only the
# Listen Together player entry callback, not its synchronization implementation.
path = Path(conflicts[1])
text = path.read_text(encoding="utf-8")
text = replace_once(
    text,
    "    val updateAvailable by viewModel.updateAvailable.collectAsStateWithLifecycle()\n",
    "    val updateAvailable by viewModel.updateAvailable.collectAsStateWithLifecycle()\n"
    "    val showUpdateNotifications by AppSettings.showUpdateNotifications.collectAsStateWithLifecycle()\n",
    "MainActivity update setting state",
)
text = replace_once(
    text,
    "    val updateNotice = updateAvailable\n",
    "    val updateNotice = updateAvailable.takeIf { showUpdateNotifications }\n",
    "MainActivity update notice gate",
)
text = replace_once(
    text,
    "    LaunchedEffect(updateNotice) {\n",
    "    LaunchedEffect(showUpdateNotifications) {\n"
    "        if (!showUpdateNotifications) showUpdateDialog = false\n"
    "    }\n"
    "    LaunchedEffect(updateNotice) {\n",
    "MainActivity update notification effect",
)
old_preview = (
    "    val previewBar = remember(tabs, previewLabel, previewIcon, navPreview, hiddenTabs) {\n"
    "        com.music.laya.ui.components.PreviewInBar(tabs, BottomTab(previewLabel, previewIcon), navPreview, hiddenTabs)\n"
    "    }\n"
)
new_preview = (
    "    val previewBar = remember(tabs, previewLabel, previewIcon, navPreview, hiddenTabs) {\n"
    "        com.music.laya.ui.components.PreviewInBar(\n"
    "            tabs,\n"
    "            BottomTab(previewLabel, previewIcon),\n"
    "            showPreview = false,\n"
    "            hidden = hiddenTabs,\n"
    "        )\n"
    "    }\n"
)
text = replace_once(text, old_preview, new_preview, "MainActivity hide Preview bottom tab")
old_party = (
    "            onListenTogether = {\n"
    "                // The player is a sheet over the page, so it has to come down\n"
    "                // for the page to be read at all.\n"
    "                dismissPlayer()\n"
    "                navigator.pushAll(AppRoute.Settings, AppRoute.ListenTogether)\n"
    "            },\n"
)
text = replace_once(text, old_party, "", "MainActivity remove Listen Together entry")
path.write_text(text, encoding="utf-8")

# 3) Keep all upstream 1.10.1 English resources, and append the custom update
# notification labels that were introduced by the local Android UI patch.
path = Path(conflicts[2])
text = path.read_text(encoding="utf-8")
text = replace_once(
    text,
    "</resources>",
    '    <string name="show_update_notifications">App update notifications</string>\n'
    '    <string name="show_update_notifications_subtitle">Show a notice when a newer Laya version is available.</string>\n'
    "</resources>",
    "Shared English update notification strings",
)
path.write_text(text, encoding="utf-8")

for path in conflicts:
    run("git", "add", "--", path)

print("Resolved:", *conflicts, sep="\n- ")
