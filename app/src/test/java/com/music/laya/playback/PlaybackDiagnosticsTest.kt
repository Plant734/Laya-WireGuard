package com.music.laya.playback

import com.music.laya.playback.audio.AudioBlock
import java.nio.ByteBuffer
import org.junit.Assert.*
import org.junit.Test

class PlaybackDiagnosticsTest {
    @Test fun detectsRollbackButResetsOnTrackChange() {
        val w = DiagnosticWindow()
        assertNull(w.add(5000, true, false, 0, false, true, "a"))
        assertTrue(w.add(4000, true, false, 0, false, true, "b")!!.startsWith("position-back"))
        w.clear()
        assertNull(w.add(0, true, false, 0, false, false, "new"))
        assertEquals("new", w.tail())
        assertTrue(w.add(1000, true, true, 0, false, true, "ui")!!.startsWith("ui-back"))
    }

    @Test fun quietNeedsThreeConsecutiveSamplesAndAlertsAreThrottled() {
        val w = DiagnosticWindow()
        for (i in 1..12) {
            val result = w.add(i * 1000L, true, false, 0, true, true, "row$i")
            if (i == 3) assertTrue(result!!.startsWith("quiet-after-dsp")) else assertNull(result)
        }
        assertEquals(10, w.tail().lines().size)
        w.clear()
        assertTrue(w.add(0, false, false, 3100, false, false, "net")!!.startsWith("read-wait"))
    }

    @Test fun noObservedFramesIsDistinctFromQuietAudio() {
        val w = DiagnosticWindow()
        repeat(2) { assertNull(w.add(it * 1000L, true, false, 0, false, false, "a", true)) }
        assertTrue(w.add(2000, true, false, 0, false, false, "b", true)!!.startsWith("no-observed-pcm"))
    }

    @Test fun probesDoNotChangeSamplesOrBufferCursor() {
        val probe = SignalProbe()
        val block = AudioBlock(2, 4)
        block.reset(2)
        block.samples[1] = -0.5f
        block.samples[5] = 1f
        val copy = block.samples.copyOf()
        assertEquals(0.5f, probe.peak(block), 0f)
        assertArrayEquals(copy, block.samples, 0f)
        val pcm = ByteBuffer.allocate(8).putShort(0).putShort(16384)
        probe.pcm16(pcm, 0, 2)
        assertEquals(4, pcm.position())
        assertEquals(8, pcm.limit())
        assertEquals(0.5f, probe.before, 0f)
        assertEquals(1L, probe.frames)
    }
}
