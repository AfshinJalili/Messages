package com.afsh.messages.helpers

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.annotation.StyleRes
import com.afsh.messages.R

/** The app's two sets of colors and drawings; the launcher icon picks between them. */
enum class AppPalette { BLUE, CORAL }

/**
 * The launcher icons to choose from in Settings → Appearance, in the order shown there. Each is an
 * `activity-alias` of MainActivity in AndroidManifest.xml ([alias]); exactly one is enabled, and that
 * is the icon the home screen shows. The icon also decides the [palette], so the app matches it.
 *
 * Names are stored in preferences: do not rename an entry.
 */
enum class AppIcon(
    val palette: AppPalette,
    private val alias: String,
    @DrawableRes val image: Int,
    @StringRes val label: Int,
) {
    BLUE(AppPalette.BLUE, "IconBlue", R.mipmap.ic_launcher, R.string.app_icon_blue),
    RED(AppPalette.CORAL, "IconRed", R.mipmap.ic_launcher_red, R.string.app_icon_red),
    SINGLE(AppPalette.CORAL, "IconSingle", R.mipmap.ic_launcher_single, R.string.app_icon_single),
    WHITE(AppPalette.CORAL, "IconWhite", R.mipmap.ic_launcher_white, R.string.app_icon_white),
    ;

    /** The splash with this icon; none for the default, whose splash is the manifest's own theme. */
    private val splashTheme
        @StyleRes get() = when (this) {
            BLUE -> 0
            RED -> R.style.Theme_Afsh_Splash_Red
            SINGLE -> R.style.Theme_Afsh_Splash_Single
            WHITE -> R.style.Theme_Afsh_Splash_White
        }

    /** The alias turned [on] or off, by its manifest state where that says the same. */
    private fun state(on: Boolean) = when {
        on == (this == DEFAULT) -> PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        on -> PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        else -> PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    }

    /**
     * What the launcher starts. The class name is absolute, because the application id of debug and
     * nightly builds has a suffix that class names do not.
     */
    fun component(context: Context) = ComponentName(context.packageName, "$ALIAS_PACKAGE.$alias")

    /**
     * Puts this icon on the home screen and on the splash. The new alias is enabled before the others go,
     * so the app never lacks a launcher entry, and the app keeps running.
     */
    fun show(activity: Activity) {
        fun turn(icon: AppIcon, on: Boolean) = activity.packageManager
            .setComponentEnabledSetting(icon.component(activity), icon.state(on), PackageManager.DONT_KILL_APP)
        turn(this, on = true)
        moveShortcuts(activity)
        (entries - this).forEach { turn(it, on = false) }
        // The system draws the splash before the app runs, and remembers this choice across updates.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) activity.splashScreen.setSplashScreenTheme(splashTheme)
    }

    /** Android disables a shortcut whose launcher entry is gone, so conversations move to this one first. */
    private fun moveShortcuts(context: Context) {
        val shortcuts = context.getSystemService(ShortcutManager::class.java) ?: return
        // An update changes only the fields it sets.
        val moves = shortcuts.dynamicShortcuts.map {
            ShortcutInfo.Builder(context, it.id).setActivity(component(context)).build()
        }
        if (moves.isNotEmpty()) shortcuts.updateShortcuts(moves)
    }

    companion object {
        /** Its alias is the one enabled in the manifest. */
        val DEFAULT = BLUE

        private const val ALIAS_PACKAGE = "com.afsh.messages.activities"

        /** The icon the home screen shows now. It outlives the app's data: clearing data does not reset it. */
        fun shown(context: Context): AppIcon = entries.firstOrNull {
            it != DEFAULT && context.packageManager.getComponentEnabledSetting(it.component(context)) ==
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } ?: DEFAULT
    }
}
