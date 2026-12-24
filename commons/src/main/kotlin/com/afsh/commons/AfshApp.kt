package com.afsh.commons

import android.app.Activity
import android.app.Application
import android.content.Context
import android.widget.Toast
import androidx.lifecycle.ProcessLifecycleOwner
import com.afsh.commons.extensions.appLockManager
import com.afsh.commons.extensions.checkUseEnglish

open class AfshApp : Application() {

    open val isAppLockFeatureAvailable = false

    /** The app's own theme for Commons screens such as app lock, or null for Commons' palette themes. */
    open fun themeId(activity: Activity): Int? = null

    /** Says [message] for a moment. The app says it in its own screens; this is Android's toast. */
    open fun say(message: String, length: Int) = Toast.makeText(this, message, length).show()

    companion object {
        /**
         * Fills of the letter avatars Commons draws for notifications and shortcuts, in the theme of the given
         * context, light or dark. The app sets it when it starts.
         */
        lateinit var avatarFills: (Context, Boolean) -> List<Int>
    }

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
