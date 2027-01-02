package com.afsh.messages.ui.applock

import com.afsh.commons.helpers.DEFAULT_PASSWORD_COUNTDOWN
import com.afsh.commons.helpers.MAX_PASSWORD_RETRY_COUNT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockoutStateTest {
    private var nowMs = 10_000L
    private var retries = 0
    private var countdownStart = 0L

    private fun newState() = LockoutState(
        getRetryCount = { retries },
        setRetryCount = { retries = it },
        getCountdownStart = { countdownStart },
        setCountdownStart = { countdownStart = it },
        clock = { nowMs },
    )

    @Test
    fun syncFromPrefsDoesNotIncrementRetries() {
        retries = 1
        val state = newState()
        state.syncFromPrefs()
        assertEquals(1, retries)
        assertFalse(state.isLockedOut)
    }

    @Test
    fun syncFromPrefsRestoresActiveLockoutWithoutIncrementing() {
        retries = MAX_PASSWORD_RETRY_COUNT
        countdownStart = nowMs - 1_500L
        val state = newState()
        state.syncFromPrefs()
        assertEquals(MAX_PASSWORD_RETRY_COUNT, retries)
        assertEquals(DEFAULT_PASSWORD_COUNTDOWN - 1, state.countdown)
        assertTrue(state.isLockedOut)
    }

    @Test
    fun expiredLockoutResetsAndAllowsFutureLockout() {
        retries = MAX_PASSWORD_RETRY_COUNT
        countdownStart = nowMs - (DEFAULT_PASSWORD_COUNTDOWN * 1000L) - 5_000L
        val state = newState()

        state.syncFromPrefs()
        assertEquals(0, retries)
        assertEquals(0L, countdownStart)
        assertFalse(state.isLockedOut)

        // Reaching MAX_PASSWORD_RETRY_COUNT again starts a brand-new countdown.
        repeat(MAX_PASSWORD_RETRY_COUNT) { state.onIncorrect() }
        assertTrue(state.isLockedOut)
        assertEquals(DEFAULT_PASSWORD_COUNTDOWN, state.countdown)
        assertEquals(nowMs, countdownStart)
    }

    @Test
    fun incorrectAfterUnresetExpiredLockoutStartsFreshCountdown() {
        retries = MAX_PASSWORD_RETRY_COUNT
        countdownStart = nowMs - (DEFAULT_PASSWORD_COUNTDOWN * 1000L) - 10_000L
        val state = newState()

        state.onIncorrect()
        assertTrue(state.isLockedOut)
        assertEquals(DEFAULT_PASSWORD_COUNTDOWN, state.countdown)
        assertEquals(nowMs, countdownStart)
    }
}
