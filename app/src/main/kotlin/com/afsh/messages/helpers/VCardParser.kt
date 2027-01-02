package com.afsh.messages.helpers

import android.content.Context
import android.net.Uri
import ezvcard.Ezvcard
import ezvcard.VCard
import com.afsh.commons.helpers.ensureBackgroundThread

fun parseVCardFromUri(context: Context, uri: Uri, callback: (vCards: List<VCard>) -> Unit) {
    ensureBackgroundThread {
        val vCards = try {
            val inputStream = context.contentResolver.openInputStream(uri)
            if (inputStream == null) {
                emptyList()
            } else {
                inputStream.use { Ezvcard.parse(it).all() }
            }
        } catch (_: Exception) {
            emptyList()
        }
        callback(vCards)
    }
}

fun VCard?.parseNameFromVCard(): String? {
    if (this == null) return null
    var fullName = formattedName?.value
    if (fullName.isNullOrEmpty()) {
        val structured = structuredName ?: return null
        val nameComponents = arrayListOf<String?>().apply {
            addAll(structured.prefixes)
            add(structured.given)
            addAll(structured.additionalNames)
            add(structured.family)
            addAll(structured.suffixes)
        }
        fullName = nameComponents.filter { !it.isNullOrEmpty() }.joinToString(separator = " ")
    }
    return fullName
}
