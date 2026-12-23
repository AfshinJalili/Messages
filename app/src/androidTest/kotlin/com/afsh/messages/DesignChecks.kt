package com.afsh.messages

import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.view.ContextThemeWrapper
import androidx.core.graphics.ColorUtils
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.graphics.toArgb
import com.afsh.commons.extensions.getProperPrimaryColor
import com.afsh.commons.extensions.getThemeId
import com.afsh.messages.activities.MainActivity
import com.afsh.messages.helpers.AppIcon
import com.afsh.messages.helpers.AppPalette
import com.afsh.messages.helpers.Config
import com.afsh.messages.helpers.afshPalette
import com.afsh.messages.helpers.afshXmlTheme
import com.afsh.messages.helpers.primaryRoleColor
import com.afsh.messages.ui.afshColorScheme
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DesignChecks {
    private val target = InstrumentationRegistry.getInstrumentation().targetContext

    private fun withIsolatedPreferences(block: (Context, Config) -> Unit) =
        IsolatedPreferences("design-checks").use { block(it.context, it.config) }

    /** The surface role as a stored background, which is what picks light or dark. */
    private fun Context.surface(dark: Boolean) = afshColorScheme(dark).surface.toArgb()

    @Test
    fun anOlderStoredAccentMovesToThePrimaryRole() = withIsolatedPreferences { context, config ->
        // Any accent an older version stored; it must give way to the role.
        val older = 0xFF303F9F.toInt() // former Material indigo, not a GM3 token
        config.primaryColor = older
        config.accentColor = older
        config.isSystemThemeEnabled = false
        config.backgroundColor = context.surface(dark = false)
        config.applyThemeDefaults()
        val role = context.afshColorScheme(dark = false).primary.toArgb()
        check(context.getProperPrimaryColor() == role) { "Commons accent is not the light primary role" }
        check(config.accentColor == role)
        check(context.afshXmlTheme() == R.style.AppTheme_Afsh_Light)
    }

    @Test
    fun switchingToDarkMovesTheAccentToTheDarkRole() = withIsolatedPreferences { context, config ->
        config.isSystemThemeEnabled = false
        config.backgroundColor = context.surface(dark = false)
        config.applyThemeDefaults()
        config.backgroundColor = context.surface(dark = true)
        config.syncAccentWithTheme()
        val role = context.afshColorScheme(dark = true).primary.toArgb()
        check(context.getProperPrimaryColor() == role) { "Commons accent is not the dark primary role" }
        check(context.primaryRoleColor() == role)
        check(context.afshXmlTheme() == R.style.AppTheme_Afsh_Dark)
    }

    @Test
    fun xmlThemesMirrorTheComposeRoles() {
        for ((style, dark, palette) in listOf(
            Triple(R.style.AppTheme_Afsh_Light, false, AppPalette.BLUE),
            Triple(R.style.AppTheme_Afsh_Dark, true, AppPalette.BLUE),
            Triple(R.style.AppTheme_Afsh_Coral_Light, false, AppPalette.CORAL),
            Triple(R.style.AppTheme_Afsh_Coral_Dark, true, AppPalette.CORAL),
        )) {
            val context = ContextThemeWrapper(target, style)
            val scheme = context.afshColorScheme(dark, palette)
            fun attr(id: Int): Int = TypedValue().also { check(context.theme.resolveAttribute(id, it, true)) }.data
            for ((attrId, role) in listOf(
                androidx.appcompat.R.attr.colorPrimary to scheme.primary,
                com.google.android.material.R.attr.colorOnPrimary to scheme.onPrimary,
                com.google.android.material.R.attr.colorPrimaryContainer to scheme.primaryContainer,
                com.google.android.material.R.attr.colorOnPrimaryContainer to scheme.onPrimaryContainer,
                com.google.android.material.R.attr.colorSecondaryContainer to scheme.secondaryContainer,
                com.google.android.material.R.attr.colorOnSecondaryContainer to scheme.onSecondaryContainer,
                com.google.android.material.R.attr.colorSurface to scheme.surface,
                com.google.android.material.R.attr.colorOnSurface to scheme.onSurface,
            )) {
                check(attr(attrId) == role.toArgb()) {
                    "${context.resources.getResourceEntryName(attrId)} in $palette ${if (dark) "dark" else "light"} is not its Compose role"
                }
            }
        }
    }

    @Test
    fun textIsReadableInEveryPalette() {
        for (palette in AppPalette.entries) for (dark in listOf(false, true)) {
            val scheme = target.afshColorScheme(dark, palette)
            for ((name, text, behind) in listOf(
                Triple("onPrimary", scheme.onPrimary, scheme.primary),
                Triple("onPrimaryContainer", scheme.onPrimaryContainer, scheme.primaryContainer),
                Triple("onSecondary", scheme.onSecondary, scheme.secondary),
                Triple("onSecondaryContainer", scheme.onSecondaryContainer, scheme.secondaryContainer),
                Triple("onTertiary", scheme.onTertiary, scheme.tertiary),
                Triple("onTertiaryContainer", scheme.onTertiaryContainer, scheme.tertiaryContainer),
                Triple("onError", scheme.onError, scheme.error),
                Triple("onErrorContainer", scheme.onErrorContainer, scheme.errorContainer),
                Triple("primary", scheme.primary, scheme.surface),
                Triple("error", scheme.error, scheme.surface),
                Triple("onSurfaceVariant", scheme.onSurfaceVariant, scheme.surfaceContainerHighest),
                Triple("onSurface", scheme.onSurface, scheme.surfaceContainerHighest),
                Triple("inversePrimary", scheme.inversePrimary, scheme.inverseSurface),
            )) {
                val contrast = ColorUtils.calculateContrast(text.toArgb(), behind.toArgb())
                check(contrast >= 4.5) { "$name in $palette ${if (dark) "dark" else "light"} has a contrast of $contrast" }
            }
        }
    }

    @Test
    fun theIconPicksThePalette() = withIsolatedPreferences { context, config ->
        config.isSystemThemeEnabled = false
        config.backgroundColor = context.surface(dark = false)
        config.applyThemeDefaults()
        check(config.appIcon == AppIcon.DEFAULT && context.afshPalette() == AppPalette.BLUE)
        for (icon in AppIcon.entries) {
            config.appIcon = icon
            config.syncAccentWithTheme()
            val role = context.afshColorScheme(dark = false, icon.palette).primary.toArgb()
            check(context.primaryRoleColor() == role && context.getProperPrimaryColor() == role) { "$icon is not in its palette" }
            val coral = icon.palette == AppPalette.CORAL
            check(context.afshXmlTheme() == if (coral) R.style.AppTheme_Afsh_Coral_Light else R.style.AppTheme_Afsh_Light)
        }
    }

    @Test
    fun appAndCommonsScreensUseTheThemeRoles() {
        ActivityScenario.launch<MainActivity>(Intent(target, MainActivity::class.java)).use { scenario ->
            scenario.onActivity { activity ->
                val primary = TypedValue().also {
                    activity.theme.resolveAttribute(androidx.appcompat.R.attr.colorPrimary, it, true)
                }.data
                check(primary == activity.primaryRoleColor()) { "XML widgets are not on the primary role" }
                check(activity.getProperPrimaryColor() == primary) { "Commons accent and XML widgets disagree" }
                // App lock and every other Commons screen pick their theme through getThemeId.
                check(activity.getThemeId(showTransparentTop = true) == activity.afshXmlTheme()) { "Commons screens use their own palette" }
            }
        }
    }
}
