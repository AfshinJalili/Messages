package com.afsh.messages.ui.applock

import android.app.Activity
import android.app.KeyguardManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.afsh.messages.R as AppR
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.components.AfshButton
import com.afsh.messages.ui.components.AfshDialog
import kotlinx.coroutines.delay
import com.afsh.commons.R as CommonsR
import com.afsh.commons.helpers.MINIMUM_PIN_LENGTH
import com.afsh.commons.helpers.PROTECTION_FINGERPRINT
import com.afsh.commons.helpers.PROTECTION_PATTERN
import com.afsh.commons.helpers.PROTECTION_PIN
import java.math.BigInteger
import java.security.MessageDigest

/**
 * Dialog to set up or verify app lock (PIN, pattern, or biometric). When [requiredHash] is empty,
 * sets up a new lock; otherwise verifies against it. [showTabIndex] picks the initial tab (or shows
 * all when -1). [onResult] receives (hash, type, success).
 */
@Composable
fun SecuritySetupDialog(
    requiredHash: String,
    showTabIndex: Int,
    onDismiss: () -> Unit,
    onResult: (hash: String, type: Int, success: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val biometricAvailable = remember {
        val manager = BiometricManager.from(context)
        manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
    }

    val tabs = buildList {
        add(PROTECTION_PATTERN to stringResource(CommonsR.string.pattern))
        add(PROTECTION_PIN to stringResource(CommonsR.string.pin))
        if (biometricAvailable) {
            add(
                PROTECTION_FINGERPRINT to if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    stringResource(CommonsR.string.biometrics)
                } else {
                    stringResource(CommonsR.string.fingerprint)
                },
            )
        }
    }

    val showAllTabs = showTabIndex == -1
    val unavailableStoredBiometric = !showAllTabs && showTabIndex == PROTECTION_FINGERPRINT && !biometricAvailable
    val initialTab = tabs.indexOfFirst { it.first == showTabIndex }.takeIf { it >= 0 } ?: 0
    var selectedTab by remember(showTabIndex) { mutableIntStateOf(initialTab) }
    val (selectedType, _) = tabs[selectedTab]

    AfshDialog(
        title = stringResource(AppR.string.app_lock),
        onDismiss = { onResult("", 0, false); onDismiss() },
        dismissLabel = stringResource(android.R.string.cancel),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Afsh.spacing.lg)) {
            if (showAllTabs) {
                TabRow(selectedTab) {
                    tabs.forEachIndexed { index, (_, label) ->
                        Tab(selectedTab == index, onClick = { selectedTab = index }, text = { Text(label) })
                    }
                }
            }

            if (unavailableStoredBiometric) {
                BiometricUnavailableRecovery(onResult)
            } else {
                when (selectedType) {
                    PROTECTION_PIN -> PinSecurityTab(requiredHash, onResult)
                    PROTECTION_PATTERN -> PatternSecurityTab(requiredHash, onResult)
                    PROTECTION_FINGERPRINT -> BiometricSecurityTab(activity, requiredHash, onResult)
                }
            }
        }
    }
}

@Composable
private fun PinSecurityTab(
    requiredHash: String,
    onResult: (String, Int, Boolean) -> Unit,
) {
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var computedHash by remember { mutableStateOf(requiredHash) }
    var title by remember { mutableStateOf(context.getString(CommonsR.string.enter_pin)) }
    var wrongAttempt by remember { mutableStateOf(false) }
    val lockout = rememberLockout()

    fun hashPin(value: String): String {
        val md = MessageDigest.getInstance("SHA-1")
        md.update(value.toByteArray())
        val digest = md.digest()
        val bigInt = BigInteger(1, digest)
        return String.format("%0${digest.size * 2}x", bigInt).lowercase()
    }

    fun onConfirm() {
        if (lockout.isLockedOut) return
        val newHash = hashPin(pin)
        when {
            pin.isEmpty() -> return
            computedHash.isEmpty() && pin.length < MINIMUM_PIN_LENGTH -> {
                pin = ""
                title = context.getString(CommonsR.string.pin_must_be_4_digits_long)
            }
            computedHash.isEmpty() -> {
                computedHash = newHash
                pin = ""
                title = context.getString(CommonsR.string.repeat_pin)
            }
            computedHash == newHash -> {
                lockout.onCorrect()
                // Success: caller dismisses via onResult. Do not call onDismiss — AppLockActivity's
                // onDismiss re-locks and finishes the task.
                onResult(computedHash, PROTECTION_PIN, true)
            }
            else -> {
                pin = ""
                wrongAttempt = true
                title = context.getString(CommonsR.string.wrong_pin)
                lockout.onIncorrect()
                if (requiredHash.isEmpty()) computedHash = ""
            }
        }
    }

    LaunchedEffect(wrongAttempt) {
        if (wrongAttempt) {
            delay(1000)
            wrongAttempt = false
            title = context.getString(CommonsR.string.enter_pin)
        }
    }

    LockoutTitle(title, lockout.countdown, lockout.isLockedOut)
    PinInput(pin, { if (it.length <= 10) pin = it }, ::onConfirm, !lockout.isLockedOut)
}

@Composable
private fun PatternSecurityTab(
    requiredHash: String,
    onResult: (String, Int, Boolean) -> Unit,
) {
    val context = LocalContext.current
    var computedHash by remember { mutableStateOf(requiredHash) }
    var title by remember { mutableStateOf(context.getString(CommonsR.string.insert_pattern)) }
    var patternState by remember { mutableStateOf(PatternState.Default) }
    val lockout = rememberLockout()

    fun onPatternComplete(newHash: String) {
        if (lockout.isLockedOut) return
        when {
            computedHash.isEmpty() -> {
                computedHash = newHash
                title = context.getString(CommonsR.string.repeat_pattern)
                patternState = PatternState.Default
            }
            computedHash == newHash -> {
                patternState = PatternState.Correct
                lockout.onCorrect()
                onResult(computedHash, PROTECTION_PATTERN, true)
            }
            else -> {
                patternState = PatternState.Wrong
                lockout.onIncorrect()
                title = context.getString(CommonsR.string.wrong_pattern)
                if (requiredHash.isEmpty()) computedHash = ""
            }
        }
    }

    LaunchedEffect(patternState) {
        if (patternState == PatternState.Wrong) {
            delay(300)
            patternState = PatternState.Default
            title = context.getString(if (requiredHash.isEmpty()) CommonsR.string.insert_pattern else CommonsR.string.insert_pattern)
        }
    }

    LockoutTitle(title, lockout.countdown, lockout.isLockedOut)
    PatternInput(::onPatternComplete, patternState, !lockout.isLockedOut)
}

@Composable
private fun BiometricSecurityTab(
    activity: FragmentActivity?,
    requiredHash: String,
    onResult: (String, Int, Boolean) -> Unit,
) {
    val context = LocalContext.current
    val currentOnResult by rememberUpdatedState(onResult)
    val currentRequiredHash by rememberUpdatedState(requiredHash)
    var attempt by remember { mutableIntStateOf(0) }
    var canRetry by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    if (activity == null) {
        BiometricUnavailableRecovery(onResult)
        return
    }

    DisposableEffect(activity, attempt) {
        canRetry = false
        errorMessage = null
        val executor = ContextCompat.getMainExecutor(context)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                currentOnResult(currentRequiredHash.ifEmpty { "biometric" }, PROTECTION_FINGERPRINT, true)
            }
            override fun onAuthenticationFailed() {}
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                    currentOnResult("", 0, false)
                } else {
                    canRetry = true
                    errorMessage = errString.toString().takeIf {
                        it.isNotBlank() &&
                            errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                            errorCode != BiometricPrompt.ERROR_CANCELED
                    }
                }
            }
        }
        val prompt = BiometricPrompt(activity, executor, callback)
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(context.getString(AppR.string.app_lock))
            .setNegativeButtonText(context.getString(android.R.string.cancel))
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()
        prompt.authenticate(info)
        onDispose { runCatching { prompt.cancelAuthentication() } }
    }

    Text(errorMessage ?: stringResource(CommonsR.string.place_finger))
    if (canRetry) {
        AfshButton(
            label = stringResource(AppR.string.thread_retry),
            onClick = { attempt++ },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun BiometricUnavailableRecovery(onResult: (String, Int, Boolean) -> Unit) {
    val context = LocalContext.current
    val currentOnResult by rememberUpdatedState(onResult)
    val keyguard = remember(context) { context.getSystemService(KeyguardManager::class.java) }
    val hasPhoneLock = remember(keyguard) { keyguard?.isDeviceSecure == true }
    val phoneLock = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            currentOnResult("", PROTECTION_FINGERPRINT, true)
        }
    }
    val appLockTitle = stringResource(AppR.string.app_lock)
    val unavailableMessage = stringResource(AppR.string.app_lock_biometric_unavailable)
    val unlockedMessage = stringResource(AppR.string.app_lock_biometric_unavailable_unlocked)
    Text(
        if (hasPhoneLock) unavailableMessage else unlockedMessage,
        style = MaterialTheme.typography.bodyMedium,
    )
    AfshButton(
        label = stringResource(if (hasPhoneLock) AppR.string.app_lock_use_phone_lock else AppR.string.continue_action),
        onClick = {
            if (hasPhoneLock) {
                @Suppress("DEPRECATION")
                val intent = keyguard?.createConfirmDeviceCredentialIntent(
                    appLockTitle,
                    unavailableMessage,
                )
                if (intent != null) phoneLock.launch(intent) else currentOnResult("", PROTECTION_FINGERPRINT, true)
            } else {
                currentOnResult("", PROTECTION_FINGERPRINT, true)
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun LockoutTitle(title: String, countdown: Int, isLockedOut: Boolean) {
    val displayTitle = if (isLockedOut && countdown > 0) {
        stringResource(CommonsR.string.too_many_incorrect_attempts, countdown)
    } else {
        title
    }
    Text(displayTitle, style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth())
}
