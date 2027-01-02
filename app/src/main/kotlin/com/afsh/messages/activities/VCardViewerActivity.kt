package com.afsh.messages.activities

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import ezvcard.property.Email
import ezvcard.property.Organization
import ezvcard.property.Telephone
import com.afsh.commons.extensions.launchActivityIntent
import com.afsh.commons.extensions.normalizePhoneNumber
import com.afsh.messages.R
import com.afsh.messages.extensions.dialNumber
import com.afsh.commons.extensions.sendEmailIntent
import com.afsh.messages.helpers.EXTRA_VCARD_URI
import com.afsh.messages.helpers.parseVCardFromUri
import com.afsh.messages.models.VCardWrapper
import com.afsh.messages.ui.message.CardField
import com.afsh.messages.ui.message.ContactCard
import com.afsh.messages.ui.message.ContactCardScreen
import com.afsh.messages.ui.message.ContactCardUiState
import com.afsh.messages.ui.message.FieldAction

/**
 * 14 · Contact card / viewer for a vCard shared in a message. [EXTRA_VCARD_SOURCE] is the optional
 * "Shared by Mina · today" line.
 */
class VCardViewerActivity : ComposePageActivity() {
    private var state by mutableStateOf(ContactCardUiState())
    private val uri by lazy { IntentCompat.getParcelableExtra(intent, EXTRA_VCARD_URI, Uri::class.java) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        state = state.copy(source = intent.getStringExtra(EXTRA_VCARD_SOURCE).orEmpty())
        val uri = uri ?: return finish()
        parseVCardFromUri(this, uri) { vCards ->
            val cards = vCards.map { card(VCardWrapper.from(this, it)) }
            runOnUiThread {
                if (!isDestroyed && !isFinishing) state = state.copy(cards = cards)
            }
        }
    }

    @Composable
    override fun Page() = ContactCardScreen(state, onBack = ::finish, onField = ::open, onSave = ::save)

    private fun card(wrapper: VCardWrapper) = ContactCard(
        name = wrapper.fullName.orEmpty(),
        fields = wrapper.properties.filter { it.value.isNotEmpty() }.map { property ->
            when (property.property) {
                is Telephone -> CardField(property.type.ifEmpty { getString(R.string.phone_number) }, property.value, FieldAction.DIAL)
                is Email -> CardField(property.type.ifEmpty { getString(com.afsh.commons.R.string.email) }, property.value, FieldAction.EMAIL)
                is Organization -> CardField(getString(R.string.company), property.value)
                else -> CardField(property.type, property.value)
            }
        },
    )

    private fun open(field: CardField) {
        when (field.action) {
            FieldAction.DIAL -> dialNumber(field.value.normalizePhoneNumber())
            FieldAction.EMAIL -> sendEmailIntent(field.value)
            null -> Unit
        }
    }

    private fun save() {
        val uri = uri ?: return
        val mimeType = try {
            contentResolver.getType(uri)?.lowercase()
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            launchActivityIntent(this)
        }
    }

    companion object {
        const val EXTRA_VCARD_SOURCE = "vcard_source"
    }
}
