package com.afsh.messages.ui.firstrun

import androidx.compose.runtime.Immutable
import java.util.Locale

internal const val RESTRICTED_SETTINGS_MIN_SDK = 33

/** Device families with distinct Restricted Settings UI paths on Android 13+. */
enum class RestrictedSettingsBrand { SAMSUNG, XIAOMI, OTHER }

/** UI state for the Android 13+ Restricted Settings help entry on [FirstRunScreen]. */
@Immutable
data class RestrictedSettingsUiState(
    val showGuide: Boolean = false,
    val detectedBrand: RestrictedSettingsBrand = RestrictedSettingsBrand.OTHER,
    val attemptFailed: Boolean = false,
)

/** Restricted Settings for sideloaded APKs was introduced in Android 13 (API 33). */
fun needsRestrictedSettingsGuide(sdkInt: Int): Boolean = sdkInt >= RESTRICTED_SETTINGS_MIN_SDK

/** Maps [android.os.Build.MANUFACTURER] and [android.os.Build.BRAND] to the matching guide tab. */
fun detectRestrictedSettingsBrand(manufacturer: String?, brand: String? = null): RestrictedSettingsBrand {
    val combined = listOfNotNull(manufacturer, brand)
        .joinToString(" ")
        .lowercase(Locale.ROOT)
    return when {
        "samsung" in combined -> RestrictedSettingsBrand.SAMSUNG
        "xiaomi" in combined || "redmi" in combined || "poco" in combined -> RestrictedSettingsBrand.XIAOMI
        else -> RestrictedSettingsBrand.OTHER
    }
}

fun restrictedSettingsUiState(
    sdkInt: Int,
    manufacturer: String?,
    brand: String? = null,
    attemptFailed: Boolean = false,
): RestrictedSettingsUiState {
    val showGuide = needsRestrictedSettingsGuide(sdkInt)
    return RestrictedSettingsUiState(
        showGuide = showGuide,
        detectedBrand = detectRestrictedSettingsBrand(manufacturer, brand),
        attemptFailed = showGuide && attemptFailed,
    )
}
