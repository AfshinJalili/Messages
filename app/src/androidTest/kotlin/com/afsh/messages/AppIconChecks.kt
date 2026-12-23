package com.afsh.messages

import android.content.Context
import android.content.Intent
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afsh.messages.activities.MainActivity
import com.afsh.messages.helpers.AppIcon
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

/** The launcher icon on a real package manager. Every test puts the default icon back. */
@RunWith(AndroidJUnit4::class)
class AppIconChecks {
    private val target: Context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun show(icon: AppIcon) =
        ActivityScenario.launch<MainActivity>(Intent(target, MainActivity::class.java)).use { scenario ->
            scenario.onActivity { icon.show(it) }
        }

    private fun launcherEntries() = target.packageManager
        .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(target.packageName), 0)
        .map { it.activityInfo }

    @After
    fun putTheDefaultBack() {
        ShortcutManagerCompat.removeDynamicShortcuts(target, listOf(SHORTCUT))
        show(AppIcon.DEFAULT)
    }

    @Test
    fun eachIconIsTheOnlyLauncherEntryOnceShown() {
        for (icon in AppIcon.entries.reversed() + AppIcon.RED) {
            show(icon)
            val entry = launcherEntries().single()
            check(entry.name == icon.component(target).className) { "$icon shows ${entry.name}" }
            check(entry.icon == icon.image) { "$icon has another picture" }
            check(AppIcon.shown(target) == icon)
            check(target.packageManager.getLaunchIntentForPackage(target.packageName)?.component == icon.component(target))
        }
    }

    @Test
    fun everyIconHasLayersForTheLauncherAndAThemedSilhouette() {
        for (icon in AppIcon.entries) {
            val drawable = target.getDrawable(icon.image) as AdaptiveIconDrawable
            check(drawable.foreground != null && drawable.background != null) { "$icon lacks a layer" }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                check(drawable.monochrome != null) { "$icon cannot be themed" }
            }
        }
    }

    /** Android disables a shortcut whose launcher entry goes away, so a conversation's moves to the new icon first. */
    @Test
    fun aShortcutMovesToTheNewIcon() {
        val intent = Intent(target, MainActivity::class.java).setAction(Intent.ACTION_VIEW)
        ActivityScenario.launch<MainActivity>(Intent(target, MainActivity::class.java)).use { scenario ->
            scenario.onActivity { AppIcon.DEFAULT.show(it) }
            ShortcutManagerCompat.pushDynamicShortcut(
                target,
                ShortcutInfoCompat.Builder(target, SHORTCUT).setShortLabel("Sample").setIntent(intent).build(),
            )
            scenario.onActivity { AppIcon.WHITE.show(it) }
            scenario.awaitUntil("The shortcut must belong to the new icon and still work") {
                val shortcut = ShortcutManagerCompat.getDynamicShortcuts(target).firstOrNull { it.id == SHORTCUT }
                shortcut != null && shortcut.isEnabled && shortcut.activity == AppIcon.WHITE.component(target)
            }
        }
    }

    private companion object {
        const val SHORTCUT = "app-icon-check"
    }
}
