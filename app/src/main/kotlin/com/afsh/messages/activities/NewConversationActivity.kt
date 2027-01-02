package com.afsh.messages.activities

import android.content.ClipData
import android.content.Intent
import android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import com.afsh.messages.extensions.config
import com.google.gson.Gson
import com.afsh.commons.extensions.getMyContactsCursor
import com.afsh.commons.extensions.hasPermission
import com.afsh.commons.extensions.hideKeyboard
import com.afsh.commons.helpers.MyContactsContentProvider
import com.afsh.commons.helpers.PERMISSION_READ_CONTACTS
import com.afsh.commons.helpers.SimpleContactsHelper
import com.afsh.commons.helpers.ensureBackgroundThread
import com.afsh.messages.extensions.getSuggestedContacts
import com.afsh.messages.extensions.toPickerPerson
import com.afsh.messages.extensions.getThreadId
import com.afsh.messages.helpers.SmsIntentParser
import com.afsh.messages.helpers.THREAD_ATTACHMENT_URI
import com.afsh.messages.helpers.THREAD_ATTACHMENT_URIS
import com.afsh.messages.helpers.THREAD_ID
import com.afsh.messages.helpers.THREAD_NUMBER
import com.afsh.messages.helpers.THREAD_TEXT
import com.afsh.messages.helpers.THREAD_TITLE
import com.afsh.messages.ui.newmessage.NewMessageEvent
import com.afsh.messages.ui.newmessage.NewMessageScreen
import com.afsh.messages.ui.newmessage.NewMessageUiState
import com.afsh.messages.ui.newmessage.Recipient
import java.net.URLDecoder

/**
 * 05, 16 and 42: choose who to write to. Also the target of share and sms: links, which go
 * straight to the thread when they already name a recipient.
 */
class NewConversationActivity : ComposePageActivity() {
    private var state by mutableStateOf(NewMessageUiState())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (openFromSmsLink()) return
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        // Contacts are optional: without them the page still takes a typed number.
        handlePermission(PERMISSION_READ_CONTACTS) { granted -> onContactsPermission(granted) }
    }

    @Composable
    override fun Page() = NewMessageScreen(state, ::onEvent)

    private fun onEvent(event: NewMessageEvent) {
        when (event) {
            NewMessageEvent.Close -> finish()
            is NewMessageEvent.Write -> write(event.recipients)
            NewMessageEvent.AllowContacts -> handlePermission(PERMISSION_READ_CONTACTS) { granted -> onContactsPermission(granted) }
        }
    }

    private fun onContactsPermission(granted: Boolean) {
        state = state.copy(canReadContacts = granted || hasPermission(PERMISSION_READ_CONTACTS))
        if (state.canReadContacts) loadContacts()
    }

    private fun loadContacts() {
        ensureBackgroundThread {
            val privateCursor = getMyContactsCursor(false, true)
            val privateContacts = MyContactsContentProvider.getSimpleContacts(this, privateCursor)
            val suggested =
                getSuggestedContacts(privateContacts).map { it.toPickerPerson(resources, config::defaultNumber) }
            runOnUiThread { if (!isDestroyed) state = state.copy(suggested = suggested) }
            SimpleContactsHelper(this).getAvailableContacts(false) { contacts ->
                val all = (contacts + privateContacts)
                    .sorted()
                    .map { it.toPickerPerson(resources, config::defaultNumber) }
                    .filter { it.phones.isNotEmpty() }
                runOnUiThread { if (!isDestroyed) state = state.copy(contacts = all) }
            }
        }
    }

    /** An sms: link or share with a recipient goes straight to its thread. */
    private fun openFromSmsLink(): Boolean {
        val (body, recipients) = SmsIntentParser.parse(intent) ?: return false
        if (body.isEmpty() && recipients.isEmpty()) return false
        val decoded = runCatching {
            URLDecoder.decode(recipients.replace("+", "%2b").trim(), Charsets.UTF_8.name())
        }.getOrElse {
            return false
        }
        if (decoded.isBlank()) {
            // Keep pre-filled body and let the user pick a recipient instead of opening an empty-number thread.
            if (body.isNotEmpty()) intent.putExtra(Intent.EXTRA_TEXT, body)
            return false
        }
        launchThread(decoded, name = "", body = body, closeAfter = true)
        return true
    }

    private fun write(recipients: List<Recipient>) {
        if (recipients.isEmpty()) return
        launchThread(
            phoneNumber = recipients.joinToString(";") { it.number },
            name = recipients.joinToString(", ") { it.name },
        )
    }

    private fun launchThread(phoneNumber: String, name: String, body: String = "", closeAfter: Boolean = false) {
        hideKeyboard()
        val numbers = phoneNumber.split(";").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        if (numbers.isEmpty()) return
        val number = if (numbers.size == 1) numbers.first() else Gson().toJson(numbers)
        val text = body.ifEmpty { intent.getStringExtra(Intent.EXTRA_TEXT) }
        val action = intent.action
        val sharedUris = extractSharedUris(action)
        val app = applicationContext
        ensureBackgroundThread {
            val threadId = app.getThreadId(numbers)
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                startActivity(buildThreadIntent(threadId, name, text, number, action, sharedUris))
                if (closeAfter) finish()
            }
        }
    }

    private fun extractSharedUris(action: String?): List<Uri> {
        if (intent.extras?.containsKey(Intent.EXTRA_STREAM) != true) return emptyList()
        val raw = when (action) {
            Intent.ACTION_SEND -> listOfNotNull(
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java),
            )
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(
                intent,
                Intent.EXTRA_STREAM,
                Uri::class.java,
            ).orEmpty()
            else -> emptyList()
        }
        return raw.filter { isAllowedSharedStreamUri(it.scheme, it.authority, packageName) }
    }

    private fun buildThreadIntent(
        threadId: Long,
        name: String,
        text: String?,
        number: String,
        action: String?,
        sharedUris: List<Uri>,
    ): Intent = Intent(this, ThreadActivity::class.java).apply {
        putExtra(THREAD_ID, threadId)
        putExtra(THREAD_TITLE, name)
        putExtra(THREAD_TEXT, text)
        putExtra(THREAD_NUMBER, number)
        if (sharedUris.isEmpty()) return@apply
        when (action) {
            Intent.ACTION_SEND -> putExtra(THREAD_ATTACHMENT_URI, sharedUris.first().toString())
            Intent.ACTION_SEND_MULTIPLE ->
                putParcelableArrayListExtra(THREAD_ATTACHMENT_URIS, ArrayList(sharedUris))
        }
        clipData = ClipData.newUri(contentResolver, "shared_attachment", sharedUris.first()).apply {
            sharedUris.drop(1).forEach { addItem(ClipData.Item(it)) }
        }
        addFlags(FLAG_GRANT_READ_URI_PERMISSION)
    }

    companion object {
        /** Rejects file:// and own FileProvider/package authorities so share intents cannot exfiltrate app files. */
        internal fun isAllowedSharedStreamUri(scheme: String?, authority: String?, ownPackageName: String): Boolean {
            if (!scheme.equals("content", ignoreCase = true)) return false
            val host = authority?.substringAfterLast('@')?.substringBefore(':')?.lowercase().orEmpty()
            if (host.isEmpty()) return false
            val own = ownPackageName.lowercase()
            return host != own && host != "$own.provider" && !host.startsWith("$own.")
        }
    }
}
