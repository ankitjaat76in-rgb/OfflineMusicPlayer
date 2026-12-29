package com.sonora.offlineplayer.playback

/**
 * Pure state machine for A-B Repeat Loop:
 * - First tap sets Point A at current position
 * - Second tap sets Point B (must be at least 500ms after A) and activates looping
 * - Third tap clears the A-B loop
 */
class AbLoopController {
    var state: AbLoopState = AbLoopState()
        private set

    fun toggleNextStep(currentPositionMs: Long, trackDurationMs: Long): AbLoopState {
        val pos = currentPositionMs.coerceAtLeast(0L)
        val current = state
        state = when {
            current.pointAMs == null -> {
                AbLoopState(pointAMs = pos, pointBMs = null)
            }
            current.pointBMs == null -> {
                val pointA = current.pointAMs
                if (pos > pointA + MIN_LOOP_SPAN_MS) {
                    AbLoopState(pointAMs = pointA, pointBMs = pos)
                } else {
                    // If user taps B before A or too close to A, shift A or expand cleanly
                    val clampedEnd = (pointA + DEFAULT_SHORT_SPAN_MS).coerceAtMost(trackDurationMs.coerceAtLeast(pointA + MIN_LOOP_SPAN_MS))
                    if (pos < pointA) {
                        AbLoopState(pointAMs = pos, pointBMs = pointA.coerceAtLeast(pos + MIN_LOOP_SPAN_MS))
                    } else {
                        AbLoopState(pointAMs = pointA, pointBMs = clampedEnd)
                    }
                }
            }
            else -> AbLoopState()
        }
        return state
    }

    fun setPoints(pointAMs: Long?, pointBMs: Long?): AbLoopState {
        state = if (pointAMs != null && pointBMs != null && pointBMs <= pointAMs) {
            AbLoopState(pointAMs = pointAMs, pointBMs = null)
        } else {
            AbLoopState(pointAMs = pointAMs, pointBMs = pointBMs)
        }
        return state
    }

    fun clear(): AbLoopState {
        state = AbLoopState()
        return state
    }

    /**
     * Returns Point A seek target if currentPositionMs crossed Point B while loop is active.
     */
    fun checkLoopSeekTarget(currentPositionMs: Long): Long? {
        val a = state.pointAMs ?: return null
        val b = state.pointBMs ?: return null
        if (b <= a) return null
        return if (currentPositionMs >= b || currentPositionMs < a - SEEK_TOLERANCE_MS) {
            a
        } else {
            null
        }
    }

    companion object {
        const val MIN_LOOP_SPAN_MS = 500L
        const val DEFAULT_SHORT_SPAN_MS = 5000L
        const val SEEK_TOLERANCE_MS = 400L
    }
}
