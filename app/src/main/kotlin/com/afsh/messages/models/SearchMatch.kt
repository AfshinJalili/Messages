package com.afsh.messages.models

const val CONVERSATION_SEARCH_RESULT_ID = -1L

data class SearchMatch(val result: SearchResult, val media: Boolean = false, val photo: Boolean = false) {
    val person get() = result.messageId == CONVERSATION_SEARCH_RESULT_ID
    val key get() = when {
        result.contactNumber != null -> "contact:${result.contactNumber}:${result.title}"
        person -> "person:${result.threadId}"
        else -> "message:${result.isMms}:${result.messageId}"
    }
}

