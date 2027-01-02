package com.afsh.messages.ui.applock

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import com.afsh.commons.extensions.baseConfig
import com.afsh.commons.helpers.DEFAULT_PASSWORD_COUNTDOWN
import com.afsh.commons.helpers.MAX_PASSWORD_RETRY_COUNT

private const val MILLIS_PER_SECOND = 1000L
private const val ROUND_UP_MS = MILLIS_PER_SECOND - 1L

/**
 * Lockout state for password attempts. Tracks retry count and countdown. Use [onCorrect] to reset,
 * [onIncorrect] to increment retries and start countdown when threshold is reached.
 */
class LockoutState(
    private val getRetryCount: () -> Int,
    private val setRetryCount: (Int) -> Unit,
    private val getCountdownStart: () -> Long,
    private val setCountdownStart: (Long) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    var countdown by mutableIntStateOf(0)
        private set

    val isLockedOut: Boolean
        get() = countdown > 0

    fun onCorrect() {
        setRetryCount(0)
        setCountdownStart(0)
        countdown = 0
    }

    /** Restores any active lockout without counting opening the screen as a failed attempt. */
    fun syncFromPrefs() {
        if (getRetryCount() < MAX_PASSWORD_RETRY_COUNT) {
            countdown = 0
            return
        }
        val countdownStartMs = getCountdownStart()
        if (countdownStartMs == 0L) {
            onCorrect()
            return
        }
        val remainingMs = (DEFAULT_PASSWORD_COUNTDOWN * MILLIS_PER_SECOND) - (clock() - countdownStartMs)
        if (remainingMs > 0L) {
            countdown = ((remainingMs + ROUND_UP_MS) / MILLIS_PER_SECOND).toInt()
        } else {
            onCorrect()
        }
    }

    fun onIncorrect() {
        val count = getRetryCount() + 1
        setRetryCount(count)
        if (count >= MAX_PASSWORD_RETRY_COUNT) {
            startCountdown()
        }
    }

    private fun startCountdown() {
        val currentMs = clock()
        val countdownStartMs = getCountdownStart()
        val remainingMs = if (countdownStartMs == 0L) {
            0L
        } else {
            (DEFAULT_PASSWORD_COUNTDOWN * MILLIS_PER_SECOND) - (currentMs - countdownStartMs)
        }
        if (countdownStartMs == 0L || remainingMs <= 0L) {
            setCountdownStart(currentMs)
            countdown = DEFAULT_PASSWORD_COUNTDOWN
        } else {
            countdown = ((remainingMs + ROUND_UP_MS) / MILLIS_PER_SECOND).toInt()
        }
    }

    fun tick() {
        if (countdown > 0) {
            countdown--
            if (countdown == 0) {
                setRetryCount(0)
                setCountdownStart(0)
            }
        }
    }
}

@Composable
fun rememberLockout(): LockoutState {
    val context = LocalContext.current
    val config = context.baseConfig

    val state = remember {
        LockoutState(
            getRetryCount = { config.passwordRetryCount },
            setRetryCount = { config.passwordRetryCount = it },
            getCountdownStart = { config.passwordCountdownStartMs },
            setCountdownStart = { config.passwordCountdownStartMs = it },
        )
    }

    // Restore any active lockout on first render without incrementing retryCount.
    LaunchedEffect(Unit) {
        state.syncFromPrefs()
    }

    // Countdown timer
    LaunchedEffect(state.isLockedOut) {
        while (state.countdown > 0) {
            delay(1000)
            state.tick()
        }
    }

    return state
}
