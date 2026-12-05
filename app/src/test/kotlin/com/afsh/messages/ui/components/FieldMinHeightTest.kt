package com.afsh.messages.ui.components

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.afsh.messages.ui.lineHeightSp
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [fieldMinHeightFor] is the natural one-line OutlinedTextField height: line box + Material's
 * unlabeled vertical content padding (16+16), floored at 56.dp. Font scale grows only the line
 * box, not the padding, so multi-line fields keep no wasted bottom slack.
 */
class FieldMinHeightTest {

    @Test
    fun `height is line box plus padding above the floor`() {
        // 18sp at 1.45em and 2x font scale: a 52.2dp line box.
        assertEquals(84.2.dp, fieldMinHeightFor(lineHeight = 52.2.dp, verticalPadding = 32.dp))
    }

    @Test
    fun `floor holds when the line box is shorter than 56dp`() {
        assertEquals(56.dp, fieldMinHeightFor(lineHeight = 20.dp, verticalPadding = 32.dp))
        assertEquals(60.dp, fieldMinHeightFor(lineHeight = 28.dp, verticalPadding = 32.dp))
    }

    @Test
    fun `em line height converts through font size never as raw em`() {
        assertEquals(26.1.sp, TextStyle(fontSize = 18.sp, lineHeight = 1.45.em).lineHeightSp())
        assertEquals(30.6.sp, TextStyle(fontSize = 18.sp, lineHeight = 1.7.em).lineHeightSp())
        assertEquals(20.sp, TextStyle(fontSize = 18.sp, lineHeight = 20.sp).lineHeightSp())
        assertEquals(18.sp, TextStyle(fontSize = 18.sp).lineHeightSp())
    }
}
