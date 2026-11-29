package com.afsh.messages

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.afsh.messages.ui.components.AfshListRow
import com.afsh.messages.ui.components.ListRowTokens
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import kotlin.math.abs
import com.afsh.commons.helpers.DATE_FORMAT_ONE
import com.afsh.messages.helpers.SenderFilter
import com.afsh.messages.helpers.SenderStanding
import com.afsh.messages.helpers.SwipeAction
import com.afsh.messages.ui.AfshTheme
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.BarAction
import com.afsh.messages.ui.components.Choice
import com.afsh.messages.ui.components.ChoiceDialog
import com.afsh.messages.ui.components.PageNavigation
import com.afsh.messages.ui.components.SelectionBar
import com.afsh.messages.ui.components.TopDestination
import com.afsh.messages.ui.details.ConversationDetailsScreen
import com.afsh.messages.ui.details.ConversationDetailsUiState
import com.afsh.messages.ui.details.Member
import com.afsh.messages.ui.details.SimChoice
import com.afsh.messages.ui.inbox.LibraryDestination
import com.afsh.messages.ui.library.LibraryScreen
import com.afsh.messages.ui.media.MediaItem
import com.afsh.messages.ui.media.MediaViewerScreen
import com.afsh.messages.ui.message.DeliveryMark
import com.afsh.messages.ui.message.MessageFacts
import com.afsh.messages.ui.schedule.ScheduleTarget
import com.afsh.messages.ui.schedule.ScheduledMessageScreen
import com.afsh.messages.ui.settings.ImportReview
import com.afsh.messages.ui.settings.SettingsPage
import com.afsh.messages.ui.settings.SettingsScreen
import com.afsh.messages.ui.settings.SettingsUiState
import com.afsh.messages.ui.settings.ThemeChoice
import com.afsh.messages.ui.spam.BlockRulesScreen
import com.afsh.messages.ui.spam.BlockRulesUiState
import com.afsh.messages.ui.spam.SpamAndBlockingSheet
import com.afsh.messages.ui.thread.ComposerState
import com.afsh.messages.ui.thread.ThreadComposer
import com.afsh.messages.ui.thread.ThreadHeaderState
import com.afsh.messages.ui.thread.ThreadMenuAction
import com.afsh.messages.ui.thread.ThreadTopBar
import com.afsh.messages.ui.thread.ThreadUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Calendar

/**
 * Captures every menu, setting, library, sheet, dialog, and overflow surface touched by the
 * menu & list alignment unification across normal, large-font (1.5x), and Persian RTL variants.
 */
@RunWith(AndroidJUnit4::class)
class MenuAlignmentChecks {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun text(id: Int) = compose.activity.getString(id)
    private val settingsNav = PageNavigation(TopDestination.SETTINGS, {})

    private val settingsSample = SettingsUiState(
        theme = ThemeChoice.SYSTEM,
        fontSize = 1,
        language = "English",
        languagePicker = true,
        dateFormat = DATE_FORMAT_ONE,
        sendOnEnter = false,
        characterCounter = true,
        deliveryReports = true,
        mmsLimit = 0,
        swipeLeft = SwipeAction.DELETE,
        swipeRight = SwipeAction.ARCHIVE,
        keepArchived = true,
        useRecycleBin = true,
        recycleBinMessages = 4,
        recentSearches = 3,
        exportName = "messages_2026_10_27",
        review = ImportReview("messages_2026_09_01.json", conversations = 42, sms = 1_204, mms = 86, restoreSms = true, restoreMms = true),
        version = "1.8.0",
    )

    private val detailsSample = ConversationDetailsUiState(
        title = "Mina Farahani",
        members = listOf(Member("Mina Farahani", "555 0142", "")),
        canDial = true,
        sims = listOf(SimChoice(1, "SIM 1 · Hamrah"), SimChoice(2, "SIM 2 · Irancell")),
        spam = SenderStanding(SenderFilter.AUTOMATIC, blockedOnPhone = false),
        loading = false,
    )

    private val tomorrowNine = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, 1)
        set(Calendar.HOUR_OF_DAY, 9)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun samplePhoto(): String {
        val bitmap = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawRect(0f, 0f, 800f, 600f, Paint().apply {
            shader = LinearGradient(0f, 0f, 800f, 600f, 0xFF1F5A4E.toInt(), 0xFFDDF26B.toInt(), Shader.TileMode.CLAMP)
        })
        val file = File(compose.activity.cacheDir, "menu_alignment_sample.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file.toURI().toString()
    }

    @Composable
    private fun VariantSurface(
        dark: Boolean = false,
        rtl: Boolean = false,
        textScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        if (rtl) {
            DesignVariantContent(DesignVariant.PERSIAN) {
                AfshTheme(dark = dark, textScale = textScale) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface, content = content)
                }
            }
        } else {
            AfshTheme(dark = dark, textScale = textScale) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface, content = content)
            }
        }
    }

    @Test
    fun captureAllMenusAndLists() {
        var page by mutableIntStateOf(0)
        var textScale by mutableStateOf(1f)
        var rtl by mutableStateOf(false)
        val photoUri = samplePhoto()
        val media = listOf(
            MediaItem(
                photoUri, "image/png", "album.png", "Dad", "Yesterday · 18:05", "Old family album",
                MessageFacts("Old family album", "18:05", DeliveryMark.NONE, listOf("Type" to "MMS")),
            ),
        )
        val threadHeader = ThreadHeaderState(
            title = "Mina Farahani",
            subtitle = "+98 912 000 0000",
            canDial = true,
            actions = listOf(
                ThreadMenuAction.SEARCH,
                ThreadMenuAction.DETAILS,
                ThreadMenuAction.SPAM_AND_BLOCKING,
                ThreadMenuAction.DELETE,
            ),
        )

        compose.setContent {
            VariantSurface(rtl = rtl, textScale = textScale) {
                when (page) {
                    0 -> SettingsScreen(settingsSample, SettingsPage.OVERVIEW, settingsNav, remember { SnackbarHostState() }, {}, {})
                    1 -> SettingsScreen(settingsSample, SettingsPage.WRITING, settingsNav, remember { SnackbarHostState() }, {}, {})
                    2 -> SettingsScreen(settingsSample, SettingsPage.INTERACTIONS, settingsNav, remember { SnackbarHostState() }, {}, {})
                    3 -> SettingsScreen(settingsSample, SettingsPage.BACKUP, settingsNav, remember { SnackbarHostState() }, {}, {})
                    4 -> SettingsScreen(settingsSample, SettingsPage.ABOUT, settingsNav, remember { SnackbarHostState() }, {}, {})
                    5 -> BlockRulesScreen(BlockRulesUiState(alwaysSpamCount = 3, phrases = listOf("Free prize")), settingsNav, {})
                    6 -> LibraryScreen(LibraryDestination.entries, unreadSpam = 3, onOpen = {})
                    7 -> Box(Modifier.fillMaxSize()) {
                        SpamAndBlockingSheet(
                            who = "Mina Farahani",
                            standing = SenderStanding(SenderFilter.AUTOMATIC, blockedOnPhone = false),
                            canBlock = true,
                            onFilter = {},
                            onBlock = {},
                            onOpenRules = {},
                            onDismiss = {},
                        )
                    }
                    8 -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                        ThreadComposer(
                            composer = ComposerState(),
                            firstName = "Mina",
                            text = TextFieldValue(""),
                            sendOnEnter = false,
                            onTextChange = {},
                            onEvent = {},
                        )
                    }
                    9 -> Box(Modifier.fillMaxSize()) {
                        ChoiceDialog(
                            title = text(R.string.text_size),
                            choices = listOf(
                                Choice(0, text(com.afsh.commons.R.string.small)),
                                Choice(1, text(com.afsh.commons.R.string.medium)),
                                Choice(2, text(com.afsh.commons.R.string.large)),
                                Choice(3, text(com.afsh.commons.R.string.extra_large)),
                            ),
                            selected = 1,
                            dismissLabel = text(com.afsh.commons.R.string.cancel),
                            onChoose = {},
                            onDismiss = {},
                        )
                    }
                    10 -> ConversationDetailsScreen(detailsSample, {})
                    11 -> ScheduledMessageScreen(
                        target = ScheduleTarget("I’ll send you the details tomorrow.", "To Mina Farahani · SIM 1"),
                        millis = tomorrowNine,
                        timeChanged = false,
                        onEvent = {},
                    )
                    12 -> Scaffold(topBar = { ThreadTopBar(ThreadUiState(header = threadHeader), {}) }) { pad ->
                        Box(Modifier.fillMaxSize().padding(pad))
                    }
                    13 -> Scaffold(
                        bottomBar = {
                            SelectionBar(
                                actions = listOf(
                                    BarAction(text(R.string.archive), AfshIcon.Archive) {},
                                    BarAction(text(R.string.mark_as_unread), AfshIcon.Mail) {},
                                    BarAction(text(com.afsh.commons.R.string.delete), AfshIcon.Delete, destructive = true) {},
                                ),
                                overflow = listOf(
                                    BarAction(text(R.string.pin_conversation), AfshIcon.Pin) {},
                                    BarAction(text(R.string.filter_rules), AfshIcon.SpamShield) {},
                                    BarAction(text(R.string.conversation_details), AfshIcon.Info) {},
                                ),
                            )
                        },
                    ) { pad -> Box(Modifier.fillMaxSize().padding(pad)) }
                    14 -> AfshTheme(dark = true, textScale = textScale) {
                        MediaViewerScreen(media, 0, {})
                    }
                }
            }
        }

        fun snap(name: String, targetPage: Int, waitText: String? = null, scale: Float = 1f, isRtl: Boolean = false) {
            page = targetPage
            textScale = scale
            rtl = isRtl
            compose.waitForIdle()
            if (waitText != null) {
                compose.waitUntil(5_000) {
                    runCatching { compose.onNodeWithText(waitText, substring = true).assertIsDisplayed(); true }.getOrDefault(false)
                }
            }
            compose.waitForIdle()
            Screenshots.capture(name)
        }

        snap("01-settings-overview", 0, waitText = text(R.string.settings_appearance))
        snap("01b-settings-overview-xl", 0, waitText = text(R.string.settings_appearance), scale = 1.5f)
        snap("01c-settings-overview-fa", 0, scale = 1.3f, isRtl = true)
        snap("02-settings-writing", 1, waitText = text(R.string.send_on_enter))
        snap("03-settings-interactions-xl", 2, waitText = text(R.string.keep_conversations_archived), scale = 1.5f)
        snap("04-settings-backup", 3, waitText = text(R.string.export_messages))
        snap("05-settings-about", 4, waitText = text(R.string.check_for_updates))
        snap("06-spam-rules", 5, waitText = text(R.string.filter_obvious_spam))
        snap("07-library", 6, waitText = text(R.string.starred_messages))
        snap("07b-library-xl", 6, waitText = text(R.string.starred_messages), scale = 1.5f)
        snap("10-choice-dialog", 9, waitText = text(R.string.text_size))
        snap("11-conversation-details", 10, waitText = text(R.string.conversation_name))
        snap("12-scheduled-edit", 11, waitText = text(R.string.send_now))

        // 13: Open ThreadTopBar overflow menu.
        page = 12; textScale = 1f; rtl = false
        compose.waitForIdle()
        compose.onNodeWithContentDescription(text(com.afsh.commons.R.string.more_options)).performClick()
        compose.waitUntil(5_000) {
            runCatching { compose.onNodeWithText(text(R.string.search_in_conversation)).assertIsDisplayed(); true }.getOrDefault(false)
        }
        compose.waitForIdle()
        Screenshots.capture("13-menu-thread-overflow")

        // 14: Open SelectionBar overflow menu.
        page = 13; textScale = 1f; rtl = false
        compose.waitForIdle()
        compose.onNodeWithContentDescription(text(com.afsh.commons.R.string.more_options)).performClick()
        compose.waitUntil(5_000) {
            runCatching { compose.onNodeWithText(text(R.string.pin_conversation)).assertIsDisplayed(); true }.getOrDefault(false)
        }
        compose.waitForIdle()
        Screenshots.capture("14-menu-selection-overflow")

        // 15: Open MediaViewer overflow menu.
        page = 14; textScale = 1f; rtl = false
        compose.waitForIdle()
        compose.onNodeWithContentDescription(text(com.afsh.commons.R.string.more_options)).performClick()
        compose.waitUntil(5_000) {
            runCatching { compose.onNodeWithText(text(R.string.open_in_another_app)).assertIsDisplayed(); true }.getOrDefault(false)
        }
        compose.waitForIdle()
        Screenshots.capture("15-menu-media-overflow")
    }

    @Test
    fun captureSpamAndBlockingSheet() {
        compose.setContent {
            VariantSurface {
                Box(Modifier.fillMaxSize()) {
                    SpamAndBlockingSheet(
                        who = "Mina Farahani",
                        standing = SenderStanding(SenderFilter.AUTOMATIC, blockedOnPhone = false),
                        canBlock = true,
                        onFilter = {},
                        onBlock = {},
                        onOpenRules = {},
                        onDismiss = {},
                    )
                }
            }
        }
        compose.waitUntil(5_000) {
            runCatching { compose.onNodeWithText(text(R.string.sender_filter_automatic)).assertIsDisplayed(); true }.getOrDefault(false)
        }
        compose.waitForIdle()
        val labels = listOf(
            R.string.sender_filter_automatic,
            R.string.sender_filter_always,
            R.string.sender_filter_never,
            R.string.block_on_phone_switch,
            R.string.spam_rules_link,
        )
        val firstLeft = compose.onNodeWithText(text(labels.first())).getUnclippedBoundsInRoot().left
        labels.drop(1).forEach { id ->
            val left = compose.onNodeWithText(text(id)).getUnclippedBoundsInRoot().left
            check(abs((left - firstLeft).value) <= 2f) {
                "Sheet row '${text(id)}' left=$left drifted from '${text(labels.first())}' left=$firstLeft"
            }
        }
        Screenshots.capture("08-spam-blocking-sheet")
    }

    @Test
    fun choiceDialogOptionsAlignFlushWithTitle() {
        compose.setContent {
            VariantSurface {
                ChoiceDialog(
                    title = text(R.string.text_size),
                    choices = listOf(
                        Choice(0, text(com.afsh.commons.R.string.small)),
                        Choice(1, text(com.afsh.commons.R.string.medium)),
                    ),
                    selected = 1,
                    dismissLabel = text(com.afsh.commons.R.string.cancel),
                    onChoose = {},
                    onDismiss = {},
                )
            }
        }
        compose.waitForIdle()
        val titleLeft = compose.onNodeWithText(text(R.string.text_size), useUnmergedTree = true).getUnclippedBoundsInRoot().left
        val optionLeft = compose.onNodeWithText(text(com.afsh.commons.R.string.small), useUnmergedTree = true).getUnclippedBoundsInRoot().left
        check(abs((optionLeft - titleLeft).value) <= 2f) {
            "ChoiceDialog option left=$optionLeft does not align flush with title left=$titleLeft"
        }
    }

    @Test
    fun captureAttachSheet() {
        compose.setContent {
            VariantSurface {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    ThreadComposer(
                        composer = ComposerState(),
                        firstName = "Mina",
                        text = TextFieldValue(""),
                        sendOnEnter = false,
                        onTextChange = {},
                        onEvent = {},
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription(text(R.string.attachment)).performClick()
        compose.waitUntil(5_000) {
            runCatching {
                compose.onNodeWithText(text(R.string.attach_title)).assertIsDisplayed()
                compose.onNodeWithText(text(R.string.attach_photos)).assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        compose.waitForIdle()
        // ModalBottomSheet opens a separate dialog window; give SurfaceFlinger a beat to composite it before screenshot.
        Thread.sleep(300)
        Screenshots.capture("09-attach-sheet")
    }

    @Test
    fun multiLineListRowAnchorsIconToHeadlineFirstLineAndCentersTrailing() {
        compose.setContent {
            VariantSurface(textScale = 1.5f) {
                Box(Modifier.width(360.dp)) {
                    AfshListRow(
                        headline = { Text("Keep conversations archived", Modifier.testTag("headline")) },
                        supporting = { Text("On · New messages stay in Archive until you move them back to your inbox.") },
                        leading = {
                            Icon(
                                AfshIcon.Archive.painter(),
                                contentDescription = null,
                                modifier = Modifier.size(ListRowTokens.IconSize).testTag("icon"),
                            )
                        },
                        trailing = { Switch(checked = true, onCheckedChange = null, modifier = Modifier.testTag("trailing")) },
                        modifier = Modifier.testTag("row"),
                    )
                }
            }
        }
        compose.waitForIdle()
        val row = compose.onNodeWithTag("row").getUnclippedBoundsInRoot()
        val icon = compose.onNodeWithTag("icon").getUnclippedBoundsInRoot()
        val headline = compose.onNodeWithTag("headline").getUnclippedBoundsInRoot()
        val trailing = compose.onNodeWithTag("trailing").getUnclippedBoundsInRoot()

        // Icon must stay near the top half (first line of headline), never drifting to the vertical midpoint of the 4+ line row.
        val iconCenter = (icon.top + icon.bottom) / 2f
        val rowCenter = (row.top + row.bottom) / 2f
        check(icon.top > headline.top) { "Icon should sit below headline line-box top at 1.5x (optical center), icon.top=${icon.top}, headline.top=${headline.top}" }
        check(iconCenter < rowCenter) { "Icon center ($iconCenter) drifted to or below multi-line row center ($rowCenter)" }

        // Trailing switch stays centered in the row (not snapped to the top corner).
        val trailingCenter = (trailing.top + trailing.bottom) / 2f
        check(abs((trailingCenter - rowCenter).value) <= 2f) {
            "Trailing control center ($trailingCenter) is not vertically centered in row ($rowCenter)"
        }
    }
}
