package com.music.laya.proxy

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.music.laya.data.AppProxyKind
import com.music.laya.data.AppProxyRoute
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppProxySettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    ProxySettingsContent()
                }
            }
        }
    }
}

@Composable
private fun ProxySettingsContent() {
    val context = LocalContext.current
    val activity = context.findActivity() ?: return
    val scope = rememberCoroutineScope()
    var selected by remember {
        mutableStateOf(AppProxyStore.read(context).kind.let {
            if (it == AppProxyKind.DIRECT) AppProxyKind.DIRECT else AppProxyKind.WIREGUARD_LOCAL
        })
    }
    var profileExists by remember { mutableStateOf(WireGuardProfileStore.hasProfile(context)) }
    var working by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var restartRequired by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null && !working) {
            scope.launch {
                working = true
                errorMessage = null
                try {
                    withContext(Dispatchers.IO) {
                        val displayName = context.contentResolver.query(
                            uri,
                            arrayOf(OpenableColumns.DISPLAY_NAME),
                            null,
                            null,
                            null,
                        )?.use { cursor ->
                            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
                        }
                        require(displayName != null && displayName.lowercase(Locale.ROOT).endsWith(".conf")) {
                            "선택한 파일 이름이 .conf로 끝나야 합니다."
                        }
                        val profile = context.contentResolver.openInputStream(uri)?.use(WireGuardProfileStore::readPlaintext)
                            ?: error("설정 파일을 읽을 수 없습니다.")
                        WireGuardProfileStore.saveValidated(context, profile)
                        AppProxyStore.save(
                            context,
                            AppProxyRoute(AppProxyKind.WIREGUARD_LOCAL, "127.0.0.1", 9),
                        )
                    }
                    selected = AppProxyKind.WIREGUARD_LOCAL
                    profileExists = true
                    restartRequired = true
                } catch (e: Exception) {
                    errorMessage = e.message?.takeIf { it.length < 120 } ?: "설정 파일을 가져오지 못했습니다."
                } finally {
                    working = false
                }
            }
        }
    }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("앱 전용 프록시", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Laya의 네트워크 요청만 내장 WireGuard를 통해 보냅니다. Android의 시스템 VPN 설정은 변경하지 않습니다.",
            style = MaterialTheme.typography.bodyMedium,
        )
        listOf(AppProxyKind.WIREGUARD_LOCAL, AppProxyKind.DIRECT).forEach { mode ->
            Row(
                Modifier.fillMaxWidth().clickable { selected = mode },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected == mode, onClick = { selected = mode })
                Column(Modifier.padding(start = 8.dp)) {
                    Text(if (mode == AppProxyKind.WIREGUARD_LOCAL) "내장 WireGuard 사용" else "프록시 사용 안 함")
                    Text(
                        if (mode == AppProxyKind.WIREGUARD_LOCAL) "Laya 트래픽을 WireGuard 서버로 전달" else "일반 네트워크로 직접 연결",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Text(
            if (profileExists) "WireGuard 설정 파일: 저장됨" else "WireGuard 설정 파일: 없음",
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedButton(
            onClick = { picker.launch(arrayOf("*/*")) },
            enabled = !working,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (working) "가져오는 중..." else "WireGuard .conf 가져오기")
        }
        Button(
            onClick = {
                try {
                    AppProxyStore.save(
                        context,
                        if (selected == AppProxyKind.DIRECT) AppProxyRoute.DIRECT
                        else AppProxyRoute(AppProxyKind.WIREGUARD_LOCAL, "127.0.0.1", 9),
                    )
                    restartRequired = true
                    errorMessage = null
                } catch (e: Exception) {
                    errorMessage = e.message ?: "설정을 저장하지 못했습니다."
                }
            },
            enabled = !working && (selected != AppProxyKind.WIREGUARD_LOCAL || profileExists),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("설정 저장 및 적용") }
        errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Text(
            "설정을 바꾸면 Laya의 전체 프로세스를 다시 시작해야 적용됩니다.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (restartRequired) {
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
            ),
            title = { Text("Laya를 다시 시작해야 합니다") },
            text = { Text("프록시 설정을 저장했습니다. 새 네트워크 경로를 적용하려면 앱 프로세스를 다시 시작해야 합니다.") },
            confirmButton = {
                TextButton(onClick = { AppProxyRelaunchActivity.restartFrom(activity) }) {
                    Text("다시 시작")
                }
            },
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
