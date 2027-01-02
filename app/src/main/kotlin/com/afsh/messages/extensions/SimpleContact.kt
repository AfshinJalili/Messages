package com.afsh.messages.extensions

import android.content.Context
import android.content.res.Resources
import android.provider.ContactsContract.CommonDataKinds.Phone
import com.afsh.commons.models.PhoneNumber
import com.afsh.messages.ui.newmessage.PhoneChoice
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract
import android.text.TextUtils
import androidx.core.app.Person
import androidx.core.graphics.drawable.IconCompat
import com.afsh.commons.helpers.SimpleContactsHelper
import com.afsh.commons.models.SimpleContact
import androidx.core.net.toUri

fun ArrayList<SimpleContact>.getThreadTitle(): String {
    return TextUtils.join(", ", map { it.name }.toTypedArray()).orEmpty()
}

fun ArrayList<SimpleContact>.getAddresses(): List<String> {
    return flatMap { it.phoneNumbers }.map { it.normalizedNumber }
}

fun SimpleContact.toPerson(context: Context? = null): Person {
    val uri =
        Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, contactId.toString())
    val iconCompat = if (context != null) {
        loadIcon(context)
    } else {
        IconCompat.createWithContentUri(photoUri)
    }

    return Person.Builder()
        .setName(name)
        .setUri(uri.toString())
        .setIcon(iconCompat)
        .setKey(uri.toString())
        .build()
}

private const val MAX_CONTACT_ICON_PX = 256

fun SimpleContact.loadIcon(context: Context): IconCompat {
    try {
        if (photoUri.isNotBlank()) {
            val uri = photoUri.toUri()
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > MAX_CONTACT_ICON_PX * 2 ||
                bounds.outHeight / sampleSize > MAX_CONTACT_ICON_PX * 2
            ) {
                sampleSize *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }
            if (bitmap != null) {
                return IconCompat.createWithAdaptiveBitmap(bitmap)
            }
        }
    } catch (_: Exception) {
    }
    return IconCompat.createWithAdaptiveBitmap(
        SimpleContactsHelper(context).getContactLetterIcon(name)
    )
}


/** The contact as the people picker shows it: one row per person, each distinct number labelled "Mobile", "Work"…. */
fun SimpleContact.toPickerPerson(
    resources: Resources,
    defaultNumber: (List<String>) -> String? = { null },
) = com.afsh.messages.ui.newmessage.Person(
    name = name,
    photoUri = photoUri,
    phones = phoneNumbers.distinctBy { it.normalizedNumber }.map { phone ->
        PhoneChoice(phone.normalizedNumber.ifEmpty { phone.value }, phone.kind(resources))
    },
    defaultNumber = defaultNumber(phoneNumbers.map { it.normalizedNumber.ifEmpty { it.value } }),
)

/** "Mobile", "Work" or the person's own label; empty when the number has none, which Android would call "Custom". */
private fun PhoneNumber.kind(resources: Resources): String =
    if (type == Phone.TYPE_CUSTOM && label.isBlank()) "" else Phone.getTypeLabel(resources, type, label).toString()
