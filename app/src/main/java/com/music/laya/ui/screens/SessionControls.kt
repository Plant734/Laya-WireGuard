package com.music.laya.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.laya.R
import com.music.laya.auth.LosslessVerifyDialog
import com.music.laya.data.sources.LosslessRenewLink
import com.music.laya.data.sources.LosslessSource
import com.music.laya.data.sources.SourceRegistry
import com.music.laya.data.sources.lossless.LosslessProvider
import com.music.laya.proxy.AppWireGuard
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
internal fun SessionNotificationHost() {
    val requested by LosslessRenewLink.requested.collectAsStateWithLifecycle()
    if (requested) {
        val pending = remember { LosslessProvider.all.filter { it.session.expired.value } }
        VerificationQueue(pending) { LosslessRenewLink.requested.value = false }
    }
}

@Composable
private fun VerificationQueue(queue: List<LosslessProvider>, done: () -> Unit) {
    var index by remember(queue) { mutableIntStateOf(0) }
    val provider = queue.getOrNull(index)
    if (provider == null) {
        LaunchedEffect(Unit) { done() }
    } else key(provider.id) {
        LosslessVerifyDialog(provider) {
            if (provider.session.verified.value) index++ else done()
        }
    }
}

private fun stamp(ms: Long) = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(ms))

@Composable
internal fun sessionReason(value: String): String = when (value) {
    "verify428" -> stringResource(R.string.session_verify428)
    "invalid401" -> stringResource(R.string.session_invalid401)
    "expired" -> stringResource(R.string.session_expired_time)
    "retry" -> stringResource(R.string.session_retry)
    else -> stringResource(R.string.session_action_needed)
}

@Composable
private fun status(value: String): String = when (value) {
    "verify428", "invalid401", "expired" -> sessionReason(value)
    "HTTP 429" -> stringResource(R.string.session_busy)
    "HTTP 500", "HTTP 502", "HTTP 503", "HTTP 504" -> stringResource(R.string.session_broker_failure, value)
    "renewed", "granted", "verified" -> stringResource(R.string.session_ok)
    "retry" -> stringResource(R.string.session_retry)
    "unchanged" -> stringResource(R.string.session_unchanged)
    "verify" -> stringResource(R.string.session_action_needed)
    else -> value
}

@Composable
internal fun SessionControls() {
    val configs by SourceRegistry.configs.collectAsStateWithLifecycle()
    val active = LosslessProvider.all.filter { provider ->
        configs.any { it.kind == LosslessSource.kindOf(provider) && it.enabled }
    }
    if (active.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var queue by remember { mutableStateOf(emptyList<LosslessProvider>()) }
    val scope = rememberCoroutineScope()
    fun renew(providers: List<LosslessProvider>) {
        if (busy || AppWireGuard.isBlocked) return
        busy = true
        scope.launch {
            try {
                val checks = mutableListOf<LosslessProvider>()
                for (p in providers) {
                    if (p.session.verified.value) p.session.renewNow()
                    if (p.session.expired.value) checks.add(p)
                }
                queue = checks
            } finally {
                busy = false
            }
        }
    }
    if (queue.isNotEmpty()) VerificationQueue(queue) { queue = emptyList() }
    TextButton(onClick = { expanded = true }, modifier = Modifier.padding(horizontal = 12.dp)) {
        Text(stringResource(R.string.session_manage))
    }
    if (!expanded) return
    val now by produceState(System.currentTimeMillis()) {
        while (true) { value = System.currentTimeMillis(); delay(15000) }
    }
    AlertDialog(
        onDismissRequest = { expanded = false },
        title = { Text(stringResource(R.string.session_manage)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (AppWireGuard.isBlocked) Text(stringResource(R.string.session_blocked))
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                active.forEach { p ->
                    key(p.id) {
                        val end by p.session.expiresAtMs.collectAsStateWithLifecycle()
                        val reason by p.session.reason.collectAsStateWithLifecycle()
                        val valid by p.session.verified.collectAsStateWithLifecycle()
                        val events by p.session.events.collectAsStateWithLifecycle()
                        var history by remember { mutableStateOf(false) }
                        val expires = end
                        Text(p.label, style = MaterialTheme.typography.titleMedium)
                        Text(when {
                            !valid -> sessionReason(reason)
                            expires == null -> stringResource(R.string.session_ok)
                            expires <= now -> stringResource(R.string.session_retry)
                            else -> stringResource(R.string.session_until, stamp(expires), (expires - now + 59999) / 60000)
                        })
                        if (expires != null && valid) {
                            Text(if (expires - now > 3600000) stringResource(R.string.session_next, stamp(expires - 3600000))
                                else stringResource(R.string.session_due))
                        }
                        for ((time, event) in events.take(if (history) 5 else 1)) {
                            Text(stamp(time) + " · " + status(event), style = MaterialTheme.typography.bodySmall)
                        }
                        Row {
                            TextButton(onClick = { renew(listOf(p)) }, enabled = valid && !busy && !AppWireGuard.isBlocked) {
                                Text(stringResource(R.string.session_refresh))
                            }
                            TextButton(onClick = { queue = listOf(p) }, enabled = !busy && !AppWireGuard.isBlocked) {
                                Text(stringResource(R.string.session_verify))
                            }
                        }
                        if (events.size > 1) TextButton(onClick = { history = !history }) {
                            Text(stringResource(R.string.session_history))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { renew(active) }, enabled = !busy && !AppWireGuard.isBlocked) {
                Text(stringResource(R.string.session_all))
            }
        },
        dismissButton = { TextButton(onClick = { expanded = false }) { Text(stringResource(android.R.string.cancel)) } },
    )
}
