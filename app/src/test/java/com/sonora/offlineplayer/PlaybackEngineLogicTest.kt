package com.sonora.offlineplayer

import com.sonora.offlineplayer.playback.AbLoopController
import com.sonora.offlineplayer.playback.HeadsetTapAction
import com.sonora.offlineplayer.playback.HeadsetTapHandler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackEngineLogicTest {

    @Test
    fun abLoopStateTransitionsAndWrapsAtPointB() {
        val controller = AbLoopController()

        val s1 = controller.toggleNextStep(currentPositionMs = 10_000L, trackDurationMs = 120_000L)
        assertEquals(10_000L, s1.pointAMs)
        assertNull(s1.pointBMs)
        assertTrue(s1.isWaitingForB)
        assertFalse(s1.isActive)

        val s2 = controller.toggleNextStep(currentPositionMs = 25_000L, trackDurationMs = 120_000L)
        assertEquals(10_000L, s2.pointAMs)
        assertEquals(25_000L, s2.pointBMs)
        assertTrue(s2.isActive)

        assertNull(controller.checkLoopSeekTarget(18_000L))
        assertEquals(10_000L, controller.checkLoopSeekTarget(25_050L))

        val s3 = controller.toggleNextStep(currentPositionMs = 15_000L, trackDurationMs = 120_000L)
        assertNull(s3.pointAMs)
        assertNull(s3.pointBMs)
        assertFalse(s3.isActive)
    }

    @Test
    fun headsetTapHandlerDetectsSingleDoubleAndTripleTaps() = runTest {
        val received = mutableListOf<HeadsetTapAction>()
        val handler = HeadsetTapHandler(scope = this, tapWindowMs = 350L) {
            received.add(it)
        }

        // Single tap
        handler.registerTap()
        advanceTimeBy(400L)
        assertEquals(listOf(HeadsetTapAction.SINGLE_PLAY_PAUSE), received)

        // Double tap
        handler.registerTap()
        advanceTimeBy(150L)
        handler.registerTap()
        advanceTimeBy(400L)
        assertEquals(
            listOf(HeadsetTapAction.SINGLE_PLAY_PAUSE, HeadsetTapAction.DOUBLE_NEXT),
            received
        )

        // Triple tap triggers immediately on 3rd tap
        handler.registerTap()
        advanceTimeBy(100L)
        handler.registerTap()
        advanceTimeBy(100L)
        handler.registerTap()
        assertEquals(
            listOf(
                HeadsetTapAction.SINGLE_PLAY_PAUSE,
                HeadsetTapAction.DOUBLE_NEXT,
                HeadsetTapAction.TRIPLE_PREVIOUS
            ),
            received
        )
    }
}
