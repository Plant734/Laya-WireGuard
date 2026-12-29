package com.music.laya

import com.music.laya.playback.autoplayQueueNeedsRefresh
import com.music.laya.playback.autoplayRoom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoplayFallbackTest {
    @Test
    fun `standalone song gets 25 suggestions and refills only missing rows`() {
        assertEquals(25, autoplayRoom(0, 0, false))
        assertEquals(15, autoplayRoom(10, 10, false))
        assertEquals(1, autoplayRoom(24, 24, false))
        assertEquals(0, autoplayRoom(25, 25, false))
    }

    @Test
    fun `mixed queues and parties keep ten even if the queue changes during loading`() {
        assertEquals(10, autoplayRoom(1, 0, false))
        assertEquals(3, autoplayRoom(12, 7, false))
        assertEquals(0, autoplayRoom(11, 10, false))
        assertEquals(0, autoplayRoom(26, 25, false))
        assertEquals(10, autoplayRoom(0, 0, true))
        assertEquals(0, autoplayRoom(10, 10, true))
    }

    @Test
    fun `enabled autoplay refreshes when current track has no queue after it`() {
        assertTrue(
            autoplayQueueNeedsRefresh(
                enabled = true,
                repeatAll = false,
                currentIndex = 2,
                itemCount = 3,
                loadInProgress = false,
            ),
        )
    }

    @Test
    fun `an existing queue or active load does not start a duplicate refresh`() {
        assertFalse(autoplayQueueNeedsRefresh(true, false, 1, 3, false))
        assertFalse(autoplayQueueNeedsRefresh(true, false, 2, 3, true))
    }

    @Test
    fun `disabled autoplay repeat all and a missing current track do not refresh`() {
        assertFalse(autoplayQueueNeedsRefresh(false, false, 0, 1, false))
        assertFalse(autoplayQueueNeedsRefresh(true, true, 0, 1, false))
        assertFalse(autoplayQueueNeedsRefresh(true, false, -1, 0, false))
    }
}
