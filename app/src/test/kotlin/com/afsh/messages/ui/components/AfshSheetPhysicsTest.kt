package com.afsh.messages.ui.components

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetValue
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalMaterial3Api::class)
class AfshSheetPhysicsTest {
    @Test
    fun `tapping the handle toggles between partial and expanded when partial state exists`() {
        assertEquals(
            SheetValue.Expanded,
            nextHandleTarget(SheetValue.PartiallyExpanded, hasPartiallyExpanded = true),
        )
        assertEquals(
            SheetValue.PartiallyExpanded,
            nextHandleTarget(SheetValue.Expanded, hasPartiallyExpanded = true),
        )
    }

    @Test
    fun `tapping the handle dismisses a single-detent sheet`() {
        assertEquals(
            SheetValue.Hidden,
            nextHandleTarget(SheetValue.Expanded, hasPartiallyExpanded = false),
        )
        assertEquals(
            SheetValue.Hidden,
            nextHandleTarget(SheetValue.Hidden, hasPartiallyExpanded = true),
        )
    }

    @Test
    fun `sheet thresholds stay stricter than Material 3 stock defaults`() {
        assertTrue(SheetPositionalThreshold > 56.dp)
        assertTrue(SheetVelocityThresholdPerSec > 125.dp)
    }

    @Test
    fun `two-detent sheet caps expanded height below full screen`() {
        assertTrue(TWO_DETENT_SHEET_MAX_HEIGHT_FRACTION in 0.70f..0.80f)
        assertTrue(DEFAULT_SHEET_MAX_HEIGHT_FRACTION < 1f)
        assertTrue(TWO_DETENT_SHEET_MAX_HEIGHT_FRACTION < DEFAULT_SHEET_MAX_HEIGHT_FRACTION)
    }
}
