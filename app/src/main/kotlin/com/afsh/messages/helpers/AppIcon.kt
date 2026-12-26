package com.afsh.messages.helpers

import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.annotation.StyleRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import com.afsh.messages.R
import com.afsh.messages.extensions.config

private const val OPAQUE_ALPHA = 255

/** The app's two sets of colors and drawings; the launcher icon picks between them. */
enum class AppPalette { BLUE, CORAL }

/**
 * Single source of truth for the app's launcher icon and its coupled visual surfaces (home screen
 * `activity-alias`, Android 12+ splash screen, Recents / App Switcher `TaskDescription`, dynamic
 * shortcuts, and [palette]).
 *
 * Each entry maps 1:1 to an `activity-alias` of `MainActivity` in `AndroidManifest.xml` ([alias]);
 * exactly one is enabled at any time.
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
     * Applies this icon everywhere Android allows at runtime: persists the choice, switches the
     * launcher alias, re-binds dynamic shortcuts, updates the Android 12+ splash screen theme, and
     * updates the Recents / App Switcher task icon immediately.
     */
    fun show(activity: Activity) {
        activity.config.appIcon = this
        activity.config.syncAccentWithTheme()
        fun turn(icon: AppIcon, on: Boolean) = activity.packageManager
            .setComponentEnabledSetting(icon.component(activity), icon.state(on), PackageManager.DONT_KILL_APP)
        turn(this, on = true)
        moveShortcuts(activity)
        (entries - this).forEach { turn(it, on = false) }
        applySplash(activity)
        applyTaskDescription(activity)
    }

    /** Keeps Android 12+'s system splash screen synced with this icon (survives updates/restarts). */
    fun applySplash(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            activity.splashScreen.setSplashScreenTheme(splashTheme)
        }
    }

    /**
     * Keeps Recents / App Switcher / Split-screen / Pop-up headers showing this icon instead of
     * falling back to the manifest's static `<application android:icon>` (e.g. the nightly icon).
     */
    fun applyTaskDescription(activity: Activity) {
        val title = activity.getString(R.string.app_launcher_name)
        val color = ColorUtils.setAlphaComponent(activity.primaryRoleColor(), OPAQUE_ALPHA)
        val description = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                ActivityManager.TaskDescription.Builder()
                    .setLabel(title)
                    .setIcon(image)
                    .setPrimaryColor(color)
                    .build()
            }

            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> {
                @Suppress("DEPRECATION")
                ActivityManager.TaskDescription(title, image, color)
            }

            else -> {
                val bitmap = AppCompatResources.getDrawable(activity, image)?.toBitmap()
                @Suppress("DEPRECATION")
                ActivityManager.TaskDescription(title, bitmap, color)
            }
        }
        activity.setTaskDescription(description)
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

        /** Single source of truth for the currently selected app icon. */
        fun current(context: Context): AppIcon = context.config.appIcon

        /** The icon the home screen shows now. It outlives the app's data: clearing data does not reset it. */
        fun shown(context: Context): AppIcon = entries.firstOrNull {
            it != DEFAULT && context.packageManager.getComponentEnabledSetting(it.component(context)) ==
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } ?: DEFAULT
    }
}
