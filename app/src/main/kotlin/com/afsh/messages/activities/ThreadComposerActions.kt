package com.afsh.messages.activities

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
import android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
import android.net.Uri
import android.provider.ContactsContract
import android.provider.MediaStore
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import com.afsh.commons.extensions.getFilenameFromUri
import com.afsh.commons.extensions.getMyFileUri
import com.afsh.commons.extensions.hideKeyboard
import com.afsh.commons.extensions.showErrorToast
import com.afsh.commons.extensions.toast
import com.afsh.commons.helpers.ContactsHelper
import com.afsh.commons.helpers.ensureBackgroundThread
import com.afsh.messages.R
import com.afsh.messages.extensions.config
import com.afsh.messages.extensions.fileSize
import com.afsh.messages.extensions.isGifMimeType
import com.afsh.messages.extensions.isImageMimeType
import com.afsh.messages.helpers.CAPTURE_AUDIO_INTENT
import com.afsh.messages.helpers.CAPTURE_PHOTO_INTENT
import com.afsh.messages.helpers.CAPTURE_VIDEO_INTENT
import com.afsh.messages.helpers.DraftsRepository
import com.afsh.messages.helpers.FILE_SIZE_NONE
import com.afsh.messages.helpers.ImageCompressor
import com.afsh.messages.helpers.MessageSendCoordinator
import com.afsh.messages.helpers.PICK_CONTACT_INTENT
import com.afsh.messages.helpers.PICK_DOCUMENT_INTENT
import com.afsh.messages.helpers.PICK_PHOTO_INTENT
import com.afsh.messages.helpers.PICK_SAVE_DIR_INTENT
import com.afsh.messages.helpers.PICK_SAVE_FILE_INTENT
import com.afsh.messages.helpers.PICK_VIDEO_INTENT
import com.afsh.messages.helpers.ScheduleRepeat
import com.afsh.messages.helpers.THREAD_ATTACHMENT_URI
import com.afsh.messages.helpers.THREAD_ATTACHMENT_URIS
import com.afsh.messages.helpers.THREAD_TEXT
import com.afsh.messages.helpers.contactAsText
import com.afsh.messages.helpers.insertBlock
import com.afsh.messages.helpers.repeatOf
import com.afsh.messages.models.Attachment
import com.afsh.messages.models.AttachmentSelection
import com.afsh.messages.models.Message
import com.afsh.messages.ui.components.showQuickReplies
import com.afsh.messages.ui.components.upcomingDayAndTime
import com.afsh.messages.ui.isolate
import com.afsh.messages.ui.schedule.ScheduleTarget
import com.afsh.messages.ui.thread.AttachOption
import com.afsh.messages.ui.thread.PendingSend
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The composer's platform side: its draft, attachments from pickers and the camera (compressed for MMS),
 * contacts as text, dictation, the send time, sending, scheduled messages, and saving attachments to files.
 * The composer's state lives in [ThreadVisit.holder]; sending goes through [ThreadVisit.sender].
 */
internal class ThreadComposerActions(private val visit: ThreadVisit) {
    private val activity get() = visit.activity
    private val holder get() = visit.holder
    private val sender get() = visit.sender
    private val imageCompressor by lazy { ImageCompressor(activity) }
    private val drafts by lazy { DraftsRepository.from(activity) }

    /** Where the camera writes the photo being taken. The activity keeps it across a recreation. */
    var capturedImageUri: Uri? = null

    // region Draft

    /** Text and attachments from before a recreation win over the intent's. */
    fun restore(text: String?, attachments: List<Uri>) {
        if (text != null) {
            holder.setText(text)
            attachments.forEach(::addAttachment)
            return
        }
        val intent = activity.intent
        intent.getStringExtra(THREAD_TEXT)?.let { holder.setText(it) }
        val singleAttachment = intent.getStringExtra(THREAD_ATTACHMENT_URI)?.takeIf { it.isNotEmpty() }
        if (singleAttachment != null) {
            addAttachment(singleAttachment.toUri())
        } else if (intent.extras?.containsKey(THREAD_ATTACHMENT_URIS) == true) {
            @Suppress("UNCHECKED_CAST", "DEPRECATION")
            (intent.getSerializableExtra(THREAD_ATTACHMENT_URIS) as? ArrayList<Uri>)?.forEach(::addAttachment)
        }
    }

    /** The draft is read once per visit; after that the composer holds it and [saveDraft] keeps it. */
    private var draftLoaded = false

    fun loadDraft() {
        if (draftLoaded) return
        draftLoaded = true
        DraftsRepository.inOrder {
            val draft = drafts.get(visit.threadId)
            if (draft.isEmpty()) return@inOrder
            activity.runOnUiThread {
                if (activity.isDestroyed) return@runOnUiThread
                val text = DraftsRepository.withDraft(holder.text, draft)
                if (text != holder.text) holder.setText(text)
            }
        }
    }

    fun saveDraft() {
        val text = holder.text
        val hasAttachments = holder.attachments.isNotEmpty()
        DraftsRepository.inOrder { drafts.store(visit.threadId, text, hasAttachments) }
    }

    // endregion

    // region Attachments

    fun attach(option: AttachOption) = when (option) {
        AttachOption.PHOTO -> launchGetContent(arrayOf("image/*"), PICK_PHOTO_INTENT, several = true)
        AttachOption.CAMERA -> launchCapturePhoto()
        AttachOption.VIDEO -> launchGetContent(arrayOf("video/*"), PICK_VIDEO_INTENT)
        AttachOption.RECORD_VIDEO -> launchForResult(Intent(MediaStore.ACTION_VIDEO_CAPTURE), CAPTURE_VIDEO_INTENT)
        AttachOption.AUDIO -> launchForResult(Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION), CAPTURE_AUDIO_INTENT)
        AttachOption.FILE -> launchGetContent(arrayOf("*/*"), PICK_DOCUMENT_INTENT)
        AttachOption.CONTACT ->
            launchForResult(Intent(Intent.ACTION_PICK).setType(ContactsContract.Contacts.CONTENT_TYPE), PICK_CONTACT_INTENT)
        AttachOption.SEND_LATER -> launchScheduleSendDialog(holder.scheduledMillis)
        AttachOption.QUICK_REPLY -> activity.showQuickReplies { holder.insertAtCursor(it) }
    }

    /** A result from a picker, the camera or a save location. */
    fun onResult(requestCode: Int, resultCode: Int, resultData: Intent?) {
        if (resultCode != Activity.RESULT_OK) return
        val data = resultData?.data
        val several = resultData?.clipData
        if (requestCode == CAPTURE_PHOTO_INTENT && capturedImageUri != null) {
            addAttachment(capturedImageUri!!)
        } else if (requestCode == PICK_PHOTO_INTENT && several != null) {
            repeat(several.itemCount) { addAttachment(several.getItemAt(it).uri) }
        } else if (data != null) {
            when (requestCode) {
                CAPTURE_VIDEO_INTENT, PICK_DOCUMENT_INTENT, CAPTURE_AUDIO_INTENT, PICK_PHOTO_INTENT, PICK_VIDEO_INTENT -> addAttachment(data)
                PICK_CONTACT_INTENT -> addContactAsText(data)
                PICK_SAVE_FILE_INTENT, PICK_SAVE_DIR_INTENT -> saveAttachmentsTo(data)
            }
        }
    }

    private fun launchForResult(intent: Intent, requestCode: Int, @StringRes error: Int = com.afsh.commons.R.string.no_app_found) {
        activity.hideKeyboard()
        try {
            @Suppress("DEPRECATION")
            activity.startActivityForResult(intent, requestCode)
        } catch (_: ActivityNotFoundException) {
            activity.showErrorToast(activity.getString(error))
        } catch (e: Exception) {
            activity.showErrorToast(e)
        }
    }

    private fun launchCapturePhoto() {
        val imageFile = try {
            val dir = File(activity.cacheDir, "attachments").apply { if (!exists()) mkdirs() }
            File.createTempFile("attachment_", ".jpg", dir)
        } catch (e: IOException) {
            activity.showErrorToast(e)
            return
        }
        capturedImageUri = activity.getMyFileUri(imageFile)
        launchForResult(Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, capturedImageUri), CAPTURE_PHOTO_INTENT)
    }

    private fun launchGetContent(mimeTypes: Array<String>, requestCode: Int, several: Boolean = false) {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            // One type opens Android's photo picker on phones that have it; a list of types opens the file browser.
            type = mimeTypes.singleOrNull() ?: "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes)
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, several)
        }
        launchForResult(intent, requestCode)
    }

    /** A picked contact goes into the composer as plain text (name, then numbers), so it sends as SMS. */
    private fun addContactAsText(contactUri: Uri) {
        ensureBackgroundThread {
            val contact = ContactsHelper(activity).getContactFromUri(contactUri)
            val text = contact?.let { contactAsText(it.getNameToDisplay(), it.phoneNumbers) }
            activity.runOnUiThread {
                when {
                    contact == null -> activity.toast(com.afsh.commons.R.string.unknown_error_occurred)
                    text == null -> activity.toast(com.afsh.commons.R.string.no_phone_number_found)
                    else -> {
                        val at = holder.composerText.selection.min.coerceIn(0, holder.text.length)
                        val (value, cursor) = insertBlock(holder.text, at, text)
                        holder.replaceText(value, cursor)
                    }
                }
            }
        }
    }

    private fun addAttachment(uri: Uri) {
        val id = uri.toString()
        if (holder.hasAttachment(id)) {
            activity.toast(R.string.duplicate_item_warning)
            return
        }

        val mimeType = activity.contentResolver.getType(uri)
        if (mimeType == null) {
            activity.toast(com.afsh.commons.R.string.unknown_error_occurred)
            return
        }
        val isImage = mimeType.isImageMimeType()
        val isGif = mimeType.isGifMimeType()
        val mmsFileSizeLimit = activity.config.mmsFileSizeLimit
        if (isGif || !isImage) {
            // is it assumed that images will always be compressed below the max MMS size limit
            val fileSize = activity.contentResolver.fileSize(uri)
            if (mmsFileSizeLimit != FILE_SIZE_NONE && fileSize > mmsFileSizeLimit) {
                activity.toast(R.string.attachment_sized_exceeds_max_limit, length = Toast.LENGTH_LONG)
                return
            }
        }

        val compress = isImage && !isGif && mmsFileSizeLimit != FILE_SIZE_NONE
        val selection = AttachmentSelection(id, uri, mimeType, activity.getFilenameFromUri(uri), isPending = compress)
        holder.addAttachment(selection)
        if (!compress) return
        imageCompressor.compressImage(uri, mmsFileSizeLimit) { compressedUri ->
            activity.runOnUiThread {
                if (activity.isDestroyed) return@runOnUiThread
                if (holder.finishCompression(selection, compressedUri) && compressedUri == null) activity.toast(R.string.compress_error)
            }
        }
    }

    /** Save as: the person picks a file for one attachment, a folder for several. */
    fun saveAttachments(attachments: List<Attachment>) {
        val (intent, requestCode) = when (val request = sender.saveAttachments(attachments) ?: return) {
            is MessageSendCoordinator.SaveRequest.File -> Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                type = request.mimetype
                addCategory(Intent.CATEGORY_OPENABLE)
                putExtra(Intent.EXTRA_TITLE, request.title)
            } to PICK_SAVE_FILE_INTENT
            MessageSendCoordinator.SaveRequest.Folder ->
                Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addCategory(Intent.CATEGORY_DEFAULT) to PICK_SAVE_DIR_INTENT
        }
        launchForResult(intent, requestCode, error = com.afsh.commons.R.string.system_service_disabled)
    }

    private fun saveAttachmentsTo(destination: Uri) {
        // Some third-party document providers grant only temporary access; saveTo works with that too.
        try {
            activity.applicationContext.contentResolver.takePersistableUriPermission(
                destination,
                FLAG_GRANT_READ_URI_PERMISSION or FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        } catch (_: SecurityException) {
            // Not persistable: the temporary grant from the picker is enough for this save.
        }
        sender.saveTo(destination)
    }

    // endregion

    // region Dictation

    fun launchDictation() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        try {
            activity.dictate.launch(intent)
        } catch (_: ActivityNotFoundException) {
            activity.toast(com.afsh.commons.R.string.no_app_found)
        }
    }

    fun dictated(result: Intent?) {
        val spoken = result?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return
        // Insert, never auto-send: dictation is frequently wrong.
        holder.insertAtCursor(spoken)
    }

    // endregion

    // region Sending and scheduling

    private var simOffer: Job? = null

    /** A switched SIM sends the next message only; the snackbar offers to keep it for this conversation. */
    fun offerToKeepSim(subscriptionId: Int) {
        val sim = visit.people.simLabels[subscriptionId] ?: return
        simOffer?.cancel()
        simOffer = activity.lifecycleScope.launch {
            val result = activity.snackbarHost.showSnackbar(
                message = activity.getString(R.string.sim_for_next_message, sim),
                actionLabel = activity.getString(R.string.sim_always),
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) {
                visit.people.chooseSim(subscriptionId)
                holder.keepSim()
            }
        }
    }

    fun send() {
        // Also while an image is still compressing: the original may be over the MMS limit.
        if (!holder.composer.hasContent(holder.text)) return
        holder.scrollToBottom()
        val wait = activity.config.undoSendSeconds
        if (wait > 0 && holder.scheduledMillis == null) {
            sendAfter(wait)
        } else {
            sender.send(
                holder.text,
                holder.attachments,
                holder.sendSubscriptionId,
                holder.scheduledMillis,
                holder.scheduledRepeat,
            )
        }
    }

    /** What left the composer but has not gone: Undo puts it back, and leaving the conversation sends it. */
    private class Outgoing(val text: String, val attachments: List<AttachmentSelection>, val subscriptionId: Int?)

    private var outgoing: Outgoing? = null
    private var countdown: Job? = null

    private fun sendAfter(seconds: Int) {
        // One at a time: sending the next message lets the one before it go.
        finishPendingSend()
        val message = Outgoing(holder.text, holder.attachments, holder.sendSubscriptionId)
        outgoing = message
        holder.clearMessage()
        countdown = activity.lifecycleScope.launch {
            for (left in seconds downTo 1) {
                holder.showPendingSend(PendingSend(message.text, left))
                delay(1.seconds)
            }
            finishPendingSend()
        }
    }

    fun undoSend() {
        val message = outgoing ?: return
        stopCountdown()
        holder.takeBack(message.text, message.attachments)
    }

    /** Sends what is still waiting at once. */
    fun finishPendingSend() {
        val message = outgoing ?: return
        // Still set while it goes, so [sent] leaves alone what was written meanwhile.
        sender.send(message.text, message.attachments, message.subscriptionId, scheduledMillis = null)
        stopCountdown()
    }

    private fun stopCountdown() {
        outgoing = null
        holder.showPendingSend(null)
        countdown?.cancel()
        countdown = null
    }

    /** A message went: the composer is done with it, unless it had been cleared for a waiting one already. */
    fun sent() {
        if (outgoing == null) holder.clearMessage()
    }

    fun launchScheduleSendDialog(originalMillis: Long? = null) {
        sender.whenExactAlarmsAllowed {
            val subscriptionId = holder.sendSubscriptionId ?: -1
            val target = ScheduleTarget(holder.text.trim(), scheduleRecipient(subscriptionId))
            activity.sendLater.launch(SendLaterActivity.Request(target, originalMillis, holder.scheduledRepeat))
        }
    }

    /** 12 returned a time: with something written it is scheduled at once; otherwise the composer waits for it. */
    fun onSendTimeChosen(chosen: SendLaterActivity.Chosen) {
        val time = upcomingDayAndTime(activity, chosen.millis)
        val label = if (chosen.repeat == ScheduleRepeat.NEVER) {
            time
        } else {
            activity.getString(R.string.detail_pair, activity.getString(chosen.repeat.label), time)
        }
        holder.setSchedule(chosen.millis, label, chosen.repeat)
        if (holder.composer.hasContent(holder.text)) send()
    }

    fun editScheduled(message: Message) = activity.editScheduled.launch(
        ScheduledMessageActivity.Request(
            message.id,
            ScheduleTarget(message.body, scheduleRecipient(message.subscriptionId)),
            message.millis(),
            activity.config.repeatOf(message.id),
        ),
    )

    /** 47 decided: save the new text and time, send now, or cancel. */
    fun onScheduledDecision(messageId: Long, decision: ScheduledMessageActivity.Decision) {
        val message = visit.data.list.firstOrNull { it.id == messageId && it.isScheduled } ?: return
        when (decision) {
            is ScheduledMessageActivity.Decision.Save -> sender.updateScheduled(
                message,
                decision.text,
                decision.time,
                decision.repeat,
            )
            ScheduledMessageActivity.Decision.SendNow -> sendScheduledNow(message)
            ScheduledMessageActivity.Decision.Cancel -> visit.deletion.deleteMessages(listOf(message), toRecycleBin = false, fromRecycleBin = false)
        }
    }

    /** 84 · Send now: the scheduled message goes as it is, on its own SIM; the composer is left alone. */
    fun sendScheduledNow(message: Message) = sender.sendScheduledNow(message)

    /** "To Mina Farahani", with "· SIM 1" when the phone has two SIMs. */
    private fun scheduleRecipient(subscriptionId: Int): String {
        val people = visit.people
        val to = activity.getString(R.string.scheduled_to, isolate(people.scheduleName(visit.conversation?.title)))
        return people.simLabels[subscriptionId]
            ?.let { activity.getString(R.string.detail_pair, to, activity.getString(R.string.message_sim_label, it)) }
            ?: to
    }

    // endregion
}
