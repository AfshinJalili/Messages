package com.afsh.messages.models

data class SearchResult(
    val messageId: Long,
    val title: String,
    val snippet: String,
    val date: String,
    val threadId: Long,
    var photoUri: String,
    val isMms: Boolean = false,
    /** Set for a contact without a conversation among the results: the number to open one with. */
    val contactNumber: String? = null,
    /** The last digits of the number, when the contact has a conversation on another one too. */
    val numberLabel: String? = null,
)
