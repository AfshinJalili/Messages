package com.afsh.messages.ui.firstrun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RestrictedSettingsDeviceTest {

    @Test
    fun `only Android 13 and above need the restricted settings guide`() {
        assertFalse(needsRestrictedSettingsGuide(sdkInt = 32))
        assertTrue(needsRestrictedSettingsGuide(sdkInt = 33))
        assertTrue(needsRestrictedSettingsGuide(sdkInt = 35))
        assertTrue(needsRestrictedSettingsGuide(sdkInt = 36))
    }

    @Test
    fun `detects Samsung, Xiaomi sub-brands, and generic fallback`() {
        assertEquals(RestrictedSettingsBrand.SAMSUNG, detectRestrictedSettingsBrand("samsung"))
        assertEquals(RestrictedSettingsBrand.SAMSUNG, detectRestrictedSettingsBrand("Samsung"))
        assertEquals(RestrictedSettingsBrand.XIAOMI, detectRestrictedSettingsBrand("Xiaomi"))
        assertEquals(RestrictedSettingsBrand.XIAOMI, detectRestrictedSettingsBrand("Xiaomi", "Redmi"))
        assertEquals(RestrictedSettingsBrand.XIAOMI, detectRestrictedSettingsBrand(null, "POCO"))
        assertEquals(RestrictedSettingsBrand.OTHER, detectRestrictedSettingsBrand("Google"))
        assertEquals(RestrictedSettingsBrand.OTHER, detectRestrictedSettingsBrand(null, null))
    }

    @Test
    fun `hides guide and failed-attempt nudge on Android 12 and below`() {
        val state = restrictedSettingsUiState(
            sdkInt = 32,
            manufacturer = "samsung",
            attemptFailed = true,
        )
        assertFalse(state.showGuide)
        assertFalse(state.attemptFailed)
    }

    @Test
    fun `surfaces detected brand and failed-attempt nudge on Android 13+`() {
        val state = restrictedSettingsUiState(
            sdkInt = 34,
            manufacturer = "samsung",
            attemptFailed = true,
        )
        assertTrue(state.showGuide)
        assertTrue(state.attemptFailed)
        assertEquals(RestrictedSettingsBrand.SAMSUNG, state.detectedBrand)
    }
}
