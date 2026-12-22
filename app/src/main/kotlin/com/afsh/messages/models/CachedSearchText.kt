package com.afsh.messages.models

/** What search reads of a cached message: a row of [com.afsh.messages.interfaces.MessagesDao.getSearchTexts]. */
data class CachedSearchText(val id: Long, val body: String, val attachment: MessageAttachment?)
