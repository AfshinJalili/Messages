package com.afsh.messages

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.afsh.messages.activities.AppLockActivity
import com.afsh.messages.activities.MainActivity
import com.afsh.commons.R as CommonsR
import com.afsh.commons.extensions.appLockManager
import com.afsh.commons.extensions.baseConfig
import com.afsh.commons.helpers.PROTECTION_PIN
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigInteger
import java.security.MessageDigest

/**
 * App lock checks: verify that the Compose lock screen appears when the app is locked and that
 * correct credentials unlock it. The PIN hash matches hashes already stored on the device.
 */
@RunWith(AndroidJUnit4::class)
class AppLockChecks {

    @get:Rule
    val composeTestRule = createEmptyComposeRule()

    private val context = ApplicationProvider.getApplicationContext<App>()
    private val config = context.baseConfig
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private var lockScenario: ActivityScenario<AppLockActivity>? = null

    /**
     * The lock screen reads the app's real settings, so IsolatedPreferences cannot stand in. The previous values
     * are kept and put back, so a check never leaves the device locked or with another PIN.
     */
    private class SavedLock(
        val on: Boolean, val hash: String, val type: Int, val retries: Int, val countdownStart: Long, val locked: Boolean,
    )
    private lateinit var saved: SavedLock

    @Before
    fun setUp() {
        device.waitForIdle()
        saved = SavedLock(
            config.isAppPasswordProtectionOn, config.appPasswordHash, config.appProtectionType,
            config.passwordRetryCount, config.passwordCountdownStartMs, context.appLockManager.isLocked(),
        )
        config.isAppPasswordProtectionOn = false
        config.appPasswordHash = ""
        config.appProtectionType = PROTECTION_PIN
        config.passwordRetryCount = 0
        config.passwordCountdownStartMs = 0
        context.appLockManager.unlock()
    }

    @After
    fun tearDown() {
        lockScenario?.close()
        lockScenario = null
        context.appLockManager.unlock()
        finishLockScreens()
        config.isAppPasswordProtectionOn = saved.on
        config.appPasswordHash = saved.hash
        config.appProtectionType = saved.type
        config.passwordRetryCount = saved.retries
        config.passwordCountdownStartMs = saved.countdownStart
        if (saved.locked) context.appLockManager.lock()
    }

    /** App opens the lock screen itself, outside any scenario, so a check closes it here. */
    private fun finishLockScreens() = InstrumentationRegistry.getInstrumentation().runOnMainSync {
        val monitor = ActivityLifecycleMonitorRegistry.getInstance()
        listOf(Stage.PRE_ON_CREATE, Stage.CREATED, Stage.STARTED, Stage.RESUMED, Stage.PAUSED, Stage.STOPPED)
            .flatMap { monitor.getActivitiesInStage(it) }
            .filterIsInstance<AppLockActivity>()
            .forEach { it.finish() }
    }

    @Test
    fun lockedAppShowsLockScreen() {
        enableLock("1234")

        // Launching MainActivity while locked should surface AppLockActivity via App lifecycle.
        ActivityScenario.launch(MainActivity::class.java).use {
            val enterPin = context.getString(CommonsR.string.enter_pin)
            check(device.wait(Until.hasObject(By.text(enterPin)), 10_000)) {
                "Lock screen did not appear after launching MainActivity while locked"
            }
            // Unlock before the lock screen goes, or MainActivity resuming would open it again.
            context.appLockManager.unlock()
            finishLockScreens()
        }
    }

    @Test
    fun correctPinUnlocksApp() {
        val pin = "5678"
        enableLock(pin)

        // Launch the lock activity only after lock is armed so it does not finish() immediately.
        lockScenario = ActivityScenario.launch(AppLockActivity::class.java)
        composeTestRule.waitForIdle()

        val enterPin = context.getString(CommonsR.string.enter_pin)
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            try {
                composeTestRule.onNodeWithText(enterPin).assertExists()
                true
            } catch (_: AssertionError) {
                false
            }
        }
        composeTestRule.onNodeWithText(enterPin).assertIsDisplayed()

        pin.forEach { digit ->
            composeTestRule.onNodeWithText(digit.toString()).performClick()
        }
        composeTestRule.onNodeWithContentDescription(context.getString(android.R.string.ok)).performClick()
        composeTestRule.waitForIdle()
        device.waitForIdle()

        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            !context.appLockManager.isLocked()
        }
        assertFalse("App should be unlocked after correct PIN", context.appLockManager.isLocked())
    }

    private fun enableLock(pin: String) {
        config.isAppPasswordProtectionOn = true
        config.appPasswordHash = hashPin(pin)
        config.appProtectionType = PROTECTION_PIN
        context.appLockManager.lock()
    }

    /** SHA-1, hex lowercase, matching stored PIN hashes. */
    private fun hashPin(pin: String): String {
        val md = MessageDigest.getInstance("SHA-1")
        md.update(pin.toByteArray())
        val digest = md.digest()
        val bigInt = BigInteger(1, digest)
        return String.format("%0${digest.size * 2}x", bigInt).lowercase()
    }
}
