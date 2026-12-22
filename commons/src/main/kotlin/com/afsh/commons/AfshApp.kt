package com.afsh.commons

import android.app.Activity
import android.app.Application
import androidx.lifecycle.ProcessLifecycleOwner
import com.afsh.commons.extensions.appLockManager
import com.afsh.commons.extensions.checkUseEnglish

open class AfshApp : Application() {

    open val isAppLockFeatureAvailable = false

    /** The app's own theme for Commons screens such as app lock, or null for Commons' palette themes. */
    open fun themeId(activity: Activity): Int? = null

    /** Fills of the letter avatars Commons draws for notifications and shortcuts, from the app's theme. */
    open fun avatarFills(dark: Boolean): List<Int> = emptyList()

    override fun onCreate() {
        super.onCreate()
        checkUseEnglish()
        setupAppLockManager()
    }

    private fun setupAppLockManager() {
        if (isAppLockFeatureAvailable) {
            ProcessLifecycleOwner.get().lifecycle.addObserver(appLockManager)
        }
    }
}
