package com.afsh.messages.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class BackupType {
    @SerialName("sms")
    SMS,

    @SerialName("mms")
    MMS,

    /** Not a message: what the app itself keeps about them, see [AppBackup]. */
    @SerialName("app")
    APP,
}
