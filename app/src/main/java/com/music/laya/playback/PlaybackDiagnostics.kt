package com.music.laya.playback

import android.os.SystemClock
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.music.laya.data.TrackLog
import com.music.laya.data.settings.AppSettings
import com.music.laya.playback.audio.AudioBlock
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

/** Audio-thread writer, diagnostics reader. No PCM retained, locks, logging or buffer mutation. */
internal class SignalProbe {
    @Volatile var frames = 0L
    @Volatile var before = -1f
    @Volatile var after = -1f
    @Volatile var audibleInput = 0L
    @Volatile var audibleOutput = 0L
    @Volatile var sinkUs = Long.MIN_VALUE

    fun peak(block: AudioBlock): Float {
        var peak = 0f
        // Sample short groups of channels across the block.
        val step = maxOf(1, block.frameCount / 32) * block.channelCount
        var i = 0
        while (i < block.sampleCount) {
            for (channel in 0 until block.channelCount) {
                peak = maxOf(peak, abs(block.samples[i + channel]))
            }
            i += step
        }
        return peak
    }

    fun observe(input: Float, output: Float, count: Int) {
        before = input
        after = output
        if (input > 0.0001f) audibleInput++
        if (output > 0.0001f) audibleOutput++
        frames += count
    }

    // On the unprocessed path observe only bytes actually accepted by the sink.
    fun pcm16(buffer: ByteBuffer, start: Int, channels: Int) {
        val bytes = buffer.position() - start
        if (channels <= 0 || bytes < 2) return
        var peak = 0
        var i = start
        val step = maxOf(1, bytes / 128) * 2
        while (i + 1 < start + bytes) {
            peak = maxOf(peak, abs(buffer.getShort(i).toInt()))
            if (i + 3 < start + bytes) peak = maxOf(peak, abs(buffer.getShort(i + 2).toInt()))
            i += step
        }
        val level = peak / 32768f
        observe(level, level, bytes / 2 / channels)
    }
}

/** Include concurrent prefetch for the same media ID, never attribute another track's reads. */
internal class ReadProbe {
    val bytes = AtomicLong()
    @Volatile var readingSince = -1L
    @Volatile var openSince = -1L
}

@UnstableApi
internal class ObservedSource(
    private val source: DataSource,
    private val diagnostics: PlaybackDiagnostics,
    private val identify: (DataSpec) -> String?,
) : DataSource by source {
    private var probe: ReadProbe? = null

    override fun open(dataSpec: DataSpec): Long {
        val id = runCatching { identify(dataSpec) }.getOrNull() ?: return source.open(dataSpec)
        val p = ReadProbe()
        probe = p
        diagnostics.reads[p] = id
        p.openSince = SystemClock.elapsedRealtime()
        try {
            return source.open(dataSpec)
        } finally {
            p.openSince = -1L
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val p = probe ?: return source.read(buffer, offset, length)
        p.readingSince = SystemClock.elapsedRealtime()
        try {
            val count = source.read(buffer, offset, length)
            if (count > 0) p.bytes.addAndGet(count.toLong())
            return count
        } catch (e: java.io.IOException) {
            diagnostics.reads[p]?.let { id ->
                TrackLog.w("Laya", "DIAG read-error ${e.javaClass.simpleName} bytes=${p.bytes.get()}", about = id)
            }
            throw e
        } finally {
            p.readingSince = -1L
        }
    }

    override fun close() {
        probe?.let { diagnostics.reads.remove(it) }
        probe = null
        source.close()
    }
}

internal class PlaybackDiagnostics {
    val reads = ConcurrentHashMap<ReadProbe, String>()
    private var track: String? = null
    private var previous: SignalProbe? = null
    private var lastFrames = 0L
    private var lastIn = 0L
    private var lastOut = 0L
    private var lastUi: Long? = null
    private val history = DiagnosticWindow()

    fun reset() {
        track = null
        previous = null
        lastUi = null
        history.clear()
    }

    fun sample(player: Player, signal: SignalProbe?) {
        val id = player.currentMediaItem?.mediaId ?: return reset()
        if (!player.isPlaying && player.playbackState != Player.STATE_BUFFERING) return reset()
        val now = SystemClock.elapsedRealtime()
        if (track != id || previous !== signal) {
            reset()
            track = id
            previous = signal
            lastFrames = signal?.frames ?: 0
            lastIn = signal?.audibleInput ?: 0
            lastOut = signal?.audibleOutput ?: 0
        }
        val pos = player.currentPosition
        val ui = screen?.takeIf { it.id == id && now - it.time in 0L..1250L }
        val uiBack = ui != null && ui.ms + 250 < (lastUi ?: 0)
        lastUi = ui?.ms
        var readMs = 0L
        var openMs = 0L
        var bytes = 0L
        var sources = 0
        for ((p, key) in reads) if (key == id) {
            sources++
            bytes += p.bytes.get()
            val start = p.readingSince
            if (start >= 0) readMs = maxOf(readMs, now - start)
            val opening = p.openSince
            if (opening >= 0) openMs = maxOf(openMs, now - opening)
        }
        val frames = signal?.frames ?: 0L
        val input = signal?.audibleInput ?: 0L
        val output = signal?.audibleOutput ?: 0L
        val delta = frames - lastFrames
        val quiet = delta > 0 && output == lastOut
        val hasInput = input != lastIn
        lastFrames = frames
        lastIn = input
        lastOut = output
        val line = "t=$now pos=$pos ui=${ui?.ms} age=${ui?.let { now - it.time }} " +
            "state=${player.playbackState} playing=${player.isPlaying} buf=${player.totalBufferedDuration} " +
            "sources=$sources activeBytes=$bytes openMs=$openMs readMs=$readMs " +
            "sinkUs=${signal?.sinkUs?.takeUnless { it == Long.MIN_VALUE }} frames=$delta " +
            "peak=${if (delta > 0) "${signal?.before}/${signal?.after}" else "n/a"} vol=${player.volume} gain=${AppSettings.appGain()}"
        val alert = history.add(pos, player.isPlaying, uiBack, readMs, quiet, hasInput, line, frames > 0 && delta == 0L)
        TrackLog.playbackTail(id, history.tail())
        if (alert != null) TrackLog.w("Laya", "DIAG $alert", about = id)
    }

    private data class Screen(val id: String, val ms: Long, val time: Long)
    companion object {
        private var screen: Screen? = null
        fun screenPosition(id: String?, ms: Long) {
            screen = id?.let { Screen(it, ms, SystemClock.elapsedRealtime()) }
        }
    }
}

internal class DiagnosticWindow {
    private val rows = ArrayDeque<String>()
    private var last: Long? = null
    private var quietTicks = 0
    private var stoppedTicks = 0
    private var missingTicks = 0
    private var cooldown = 0

    fun clear() {
        rows.clear()
        last = null
        quietTicks = 0
        stoppedTicks = 0
        missingTicks = 0
        cooldown = 0
    }

    fun tail() = rows.joinToString("\n")

    fun add(pos: Long, playing: Boolean, uiBack: Boolean, readMs: Long, quiet: Boolean,
            hasInput: Boolean, line: String, missing: Boolean = false): String? {
        val old = last
        last = pos
        quietTicks = if (playing && quiet) quietTicks + 1 else 0
        stoppedTicks = if (playing && old == pos) stoppedTicks + 1 else 0
        missingTicks = if (playing && missing) missingTicks + 1 else 0
        val reason = when {
            old != null && pos + 250 < old -> "position-back"
            uiBack -> "ui-back"
            stoppedTicks >= 2 -> "position-still"
            quietTicks >= 3 -> if (hasInput) "quiet-after-dsp" else "quiet-input"
            missingTicks >= 3 -> "no-observed-pcm"
            readMs >= 3000 -> "read-wait"
            else -> null
        }
        if (rows.size >= 10) rows.removeFirst()
        rows.addLast(if (reason == null) line else "$reason $line")
        if (cooldown > 0) { cooldown--; return null }
        if (reason == null) return null
        cooldown = 14
        return "$reason " + rows.takeLast(3).joinToString(" | ")
    }
}
