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

// Main-thread entry points (source switch, player, notification and session controls).
// No Activity, controller, URL or grant is retained in the queue.
internal object VerificationQueue {
    class Request(val provider: LosslessProvider, val switchId: String?, val recover: Boolean) {
        // Each provider gets its own window when its dialog reaches the front.
        val deadline by lazy { android.os.SystemClock.elapsedRealtime() + 180_000L }
        var started = false
        var original: String? = null
        var changed = false
    }

    private val pending = kotlinx.coroutines.flow.MutableStateFlow<List<Request>>(emptyList())
    val requests: kotlinx.coroutines.flow.StateFlow<List<Request>> get() = pending

    fun add(provider: LosslessProvider, switchId: String? = null) {
        if (pending.value.none { it.provider == provider }) {
            pending.value += Request(provider, switchId, provider.session.expired.value)
        }
    }

    fun finish(request: Request, success: Boolean): Boolean {
        if (pending.value.firstOrNull() !== request) return false
        pending.value = pending.value.drop(1)
        if (!success) request.switchId?.let { SourceRegistry.setEnabled(it, false) }
        return success && request.recover
    }
}

@Composable
internal fun SessionNotificationHost(mediaId: String?, restore: (String) -> Unit) {
    val requested by LosslessRenewLink.requested.collectAsStateWithLifecycle()
    LaunchedEffect(requested) {
        if (requested) {
            LosslessProvider.all.filter { it.session.expired.value }.forEach { VerificationQueue.add(it) }
            LosslessRenewLink.requested.value = false
        }
    }
    val queue by VerificationQueue.requests.collectAsStateWithLifecycle()
    val request = queue.firstOrNull() ?: return
    val provider = request.provider
    val configs by SourceRegistry.configs.collectAsStateWithLifecycle()
    val enabled = configs.any { it.kind == LosslessSource.kindOf(provider) && it.enabled }
    val context = androidx.compose.ui.platform.LocalContext.current
    key(request) {
        LaunchedEffect(request, mediaId) {
            if (!request.started) {
                request.started = true
                request.original = mediaId
            } else if (request.original != mediaId) {
                request.changed = true
            }
        }
        val latestRestore by rememberUpdatedState(restore)
        val latestId by rememberUpdatedState(mediaId)
        fun finish(success: Boolean) {
            val original = request.original
            val inTime = android.os.SystemClock.elapsedRealtime() < request.deadline
            if (VerificationQueue.finish(request, success && inTime) && original != null && !request.changed &&
                original == latestId && !AppWireGuard.isBlocked
            ) latestRestore(original)
        }
        if (!enabled || AppWireGuard.isBlocked) {
            LaunchedEffect(Unit) {
                if (AppWireGuard.isBlocked) android.widget.Toast.makeText(
                    context, R.string.session_blocked, android.widget.Toast.LENGTH_SHORT,
                ).show()
                finish(false)
            }
        } else {
            LaunchedEffect(request) {
                delay((request.deadline - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L))
                finish(false)
                android.widget.Toast.makeText(context, R.string.session_timeout, android.widget.Toast.LENGTH_SHORT).show()
            }
            LosslessVerifyDialog(provider) { finish(provider.session.verified.value) }
        }
    }
}

@Composable
internal fun PlayerVerificationAction(modifier: Modifier = Modifier) {
    val configs by SourceRegistry.configs.collectAsStateWithLifecycle()
    val pending = mutableListOf<LosslessProvider>()
    for (provider in LosslessProvider.all) {
        val expired by provider.session.expired.collectAsStateWithLifecycle()
        if (expired && configs.any { it.kind == LosslessSource.kindOf(provider) && it.enabled }) pending.add(provider)
    }
    if (pending.isEmpty()) return
    FilledTonalButton(onClick = { pending.forEach { VerificationQueue.add(it) } }, modifier = modifier) {
        Text(stringResource(R.string.session_player_verify, pending.joinToString { it.label }))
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
    "no_match" -> stringResource(R.string.session_no_match)
    "search_failed" -> stringResource(R.string.session_search_failed)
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
                checks.forEach { VerificationQueue.add(it) }
            } finally {
                busy = false
            }
        }
    }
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
                        val blockedUntil by p.session.blockedUntil.collectAsStateWithLifecycle()
                    val end by p.session.expiresAtMs.collectAsStateWithLifecycle()
                        val reason by p.session.reason.collectAsStateWithLifecycle()
                        val valid by p.session.verified.collectAsStateWithLifecycle()
                        val events by p.session.events.collectAsStateWithLifecycle()
                        var history by remember { mutableStateOf(false) }
                        val expires = end
                        Text(p.label, style = MaterialTheme.typography.titleMedium)
                        Text(when {
                            !valid -> sessionReason(reason)
                        blockedUntil > now -> stringResource(R.string.session_limited_until, stamp(blockedUntil))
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
                            TextButton(onClick = { VerificationQueue.add(p) }, enabled = !busy && !AppWireGuard.isBlocked) {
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
