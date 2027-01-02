package com.afsh.messages.activities

import com.afsh.messages.helpers.ScheduleRepeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UiCoreBoundaryTest {
    @Test
    fun `shared stream uri validation rejects file and own provider authorities`() {
        val pkg = "com.afsh.messages.debug"
        val mediaDocs = "com.android.providers.media.documents"
        assertTrue(NewConversationActivity.isAllowedSharedStreamUri("content", mediaDocs, pkg))
        assertTrue(NewConversationActivity.isAllowedSharedStreamUri("CONTENT", "media", pkg))
        assertFalse(NewConversationActivity.isAllowedSharedStreamUri("file", "", pkg))
        assertFalse(NewConversationActivity.isAllowedSharedStreamUri("file", null, pkg))
        assertFalse(NewConversationActivity.isAllowedSharedStreamUri("content", pkg, pkg))
        assertFalse(NewConversationActivity.isAllowedSharedStreamUri("content", "$pkg.provider", pkg))
        assertFalse(NewConversationActivity.isAllowedSharedStreamUri("content", "$pkg.fileprovider", pkg))
        assertFalse(NewConversationActivity.isAllowedSharedStreamUri("content", "user@$pkg.provider:80", pkg))
        assertFalse(NewConversationActivity.isAllowedSharedStreamUri("content", "", pkg))
        assertFalse(NewConversationActivity.isAllowedSharedStreamUri(null, "media", pkg))
    }

    @Test
    fun `scheduled repeat parsing handles valid and unknown values`() {
        assertEquals(ScheduleRepeat.WEEKLY, parseScheduledRepeat("WEEKLY"))
        assertNull(parseScheduledRepeat("UNKNOWN_FUTURE_VALUE"))
        assertNull(parseScheduledRepeat(null))
    }

    @Test
    fun `media share filename sanitization removes traversal and unsafe chars`() {
        assertEquals("photo.jpg", MediaViewerActivity.sanitizeShareFileName("/storage/emulated/0/DCIM/photo.jpg"))
        assertEquals("evil.png", MediaViewerActivity.sanitizeShareFileName("..\\..\\evil.png"))
        assertEquals("media", MediaViewerActivity.sanitizeShareFileName(".."))
        assertEquals("a_b_c.jpg", MediaViewerActivity.sanitizeShareFileName("a:b?c.jpg"))
        assertEquals(80, MediaViewerActivity.sanitizeShareFileName("a".repeat(200) + ".jpg").length)
        assertEquals("media", MediaViewerActivity.sanitizeShareFileName(""))
    }
}
