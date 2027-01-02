package com.afsh.messages.messaging

import android.telephony.SmsManager
import android.util.Log
import com.klinker.android.send_message.Settings
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "AfshSmsManager"
private val smsManagers = ConcurrentHashMap<Int, SmsManager>()

@Suppress("DEPRECATION")
fun getSmsManager(subId: Int): SmsManager {
    if (subId == Settings.DEFAULT_SUBSCRIPTION_ID) {
        return SmsManager.getDefault()
    }
    smsManagers[subId]?.let { return it }
    return try {
        SmsManager.getSmsManagerForSubscriptionId(subId)?.also { smsManagers[subId] = it }
            ?: SmsManager.getDefault()
    } catch (e: Exception) {
        Log.w(TAG, "Falling back to default SmsManager for subId=$subId", e)
        SmsManager.getDefault()
    }
}
