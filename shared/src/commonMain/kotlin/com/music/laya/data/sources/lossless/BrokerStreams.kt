package com.music.laya.data.sources.lossless

import com.music.laya.data.TrackLog
import com.music.laya.data.sources.module.SharedCalls
import com.music.laya.platform.currentTimeMillis
import com.music.laya.platform.ioDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

/** A short handoff from direct lookup to quality upgrade. Tickets are never cached. */
internal class BrokerStreams(private val name: String, private val now: () -> Long = ::currentTimeMillis) {
    private class NoStream : Exception()
    private val calls = SharedCalls<LosslessStream>(
        ttlMs = 35_000L,
        scope = CoroutineScope(SupervisorJob() + ioDispatcher),
        log = { TrackLog.d("Laya", it) },
        now = now,
    )

    fun clear() = calls.clear()
    fun invalidateCompleted() = calls.clearCompleted()

    suspend fun get(track: String, fetch: suspend () -> LosslessStream?): LosslessStream? {
        val result = calls.getTimed(track, { "AUTH $name same-track" }, fromCompletion = true) {
            runCatching { fetch() ?: throw NoStream() }
        }
        val stream = result.getOrElse { if (it is NoStream) return null else throw it }
        // Never retain local manifests or links close to their own explicit expiry.
        val expiry = expirySeconds.find(stream.url)?.groupValues?.get(1)?.toLongOrNull()
        if (!stream.url.startsWith("https://") || (expiry != null && expiry <= now() / 1000 + 40)) {
            invalidateCompleted()
        }
        return stream
    }

    private val expirySeconds = Regex("""[?&](?:exp|expires|expire|expires_at)=([0-9]+)(?:&|$)""", RegexOption.IGNORE_CASE)
}
