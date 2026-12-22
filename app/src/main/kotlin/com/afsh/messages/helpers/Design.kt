package com.afsh.messages.helpers

import android.content.Context
import android.content.res.Resources
import android.util.TypedValue
import androidx.annotation.DimenRes
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.afsh.commons.extensions.getProperBackgroundColor
import com.afsh.commons.extensions.getProperTextColor
import com.afsh.commons.extensions.adjustAlpha
import com.afsh.messages.R
import com.afsh.messages.extensions.config
import com.afsh.messages.ui.afshColorScheme
import com.afsh.messages.ui.afshDark

/** Float resources work on API 26 too, unlike Resources.getFloat(). */
fun Resources.designFloat(@DimenRes token: Int): Float =
    TypedValue().also { getValue(token, it, true) }.float

/** The palette of the chosen launcher icon. */
fun Context.afshPalette(): AppPalette = config.appIcon.palette

/** The theme's primary role, for what cannot read Compose: Commons' stored accent, notifications. */
fun Context.primaryRoleColor(dark: Boolean = afshDark()): Int = afshColorScheme(dark).primary.toArgb()

fun Context.tonalSurfaceColor(): Int = ColorUtils.compositeColors(
    getProperTextColor().adjustAlpha(resources.designFloat(R.dimen.opacity_surface_tint)),
    getProperBackgroundColor()
)

/**
 * The XML theme for the current palette and light or dark choice; it mirrors the Compose roles.
 * [root] picks the task-root variant without window enter/exit animations (launcher open).
 */
fun Context.afshXmlTheme(root: Boolean = false): Int = when (afshPalette()) {
    AppPalette.BLUE -> when {
        root && afshDark() -> R.style.AppTheme_Afsh_Root_Dark
        root -> R.style.AppTheme_Afsh_Root_Light
        afshDark() -> R.style.AppTheme_Afsh_Dark
        else -> R.style.AppTheme_Afsh_Light
    }
    AppPalette.CORAL -> when {
        root && afshDark() -> R.style.AppTheme_Afsh_Coral_Root_Dark
        root -> R.style.AppTheme_Afsh_Coral_Root_Light
        afshDark() -> R.style.AppTheme_Afsh_Coral_Dark
        else -> R.style.AppTheme_Afsh_Coral_Light
    }
}
