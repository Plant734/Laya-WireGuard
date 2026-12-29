package com.music.laya

import com.music.laya.data.model.QueueTier
import com.music.laya.playback.autoplayQueueNeedsRefresh
import com.music.laya.playback.autoplayRoom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoplayFallbackTest {
    private fun suggestions(count: Int) = List(count) { QueueTier.AUTOPLAY }.asSequence()

    @Test
    fun `standalone songs and playlists both get 25 recommendations`() {
        val playlist = sequenceOf(QueueTier.CONTEXT, QueueTier.CONTEXT, QueueTier.USER_QUEUE)
        assertEquals(25, autoplayRoom(emptySequence(), false))
        assertEquals(25, autoplayRoom(playlist, false))
        assertEquals(15, autoplayRoom(playlist + suggestions(10), false))
        assertEquals(15, autoplayRoom(suggestions(10), false))
        assertEquals(1, autoplayRoom(playlist + suggestions(24), false))
        assertEquals(0, autoplayRoom(playlist + suggestions(25), false))
        assertEquals(0, autoplayRoom(suggestions(26), false))
    }

    @Test
    fun `shared parties still get ten recommendations`() {
        assertEquals(10, autoplayRoom(emptySequence(), true))
        assertEquals(3, autoplayRoom(suggestions(7), true))
        assertEquals(0, autoplayRoom(suggestions(10), true))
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
