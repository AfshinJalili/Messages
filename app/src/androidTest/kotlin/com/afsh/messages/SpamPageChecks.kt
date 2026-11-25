package com.afsh.messages

import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.onRoot
import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performScrollTo
import com.afsh.messages.helpers.PHRASE_SUGGESTIONS
import com.afsh.messages.helpers.PhraseTopic
import com.afsh.messages.helpers.SpamPatternGroup
import com.afsh.messages.helpers.SpamPatterns
import com.afsh.messages.helpers.featuredPhraseSuggestions
import com.afsh.messages.models.SpamReviewMessage
import com.afsh.messages.ui.AfshTheme
import com.afsh.messages.ui.components.PageNavigation
import com.afsh.messages.ui.components.TopDestination
import com.afsh.messages.ui.spam.AddRuleScreen
import com.afsh.messages.ui.spam.AddRuleUiState
import com.afsh.messages.ui.spam.BlockRulesEvent
import com.afsh.messages.ui.spam.BlockRulesScreen
import com.afsh.messages.ui.spam.BlockRulesUiState
import com.afsh.messages.ui.spam.BlockedPhrasesScreen
import com.afsh.messages.ui.spam.BlockedNumbersScreen
import com.afsh.messages.ui.spam.BlockedNumbersUiState
import com.afsh.messages.ui.spam.BlockedSender
import com.afsh.messages.ui.spam.FilterSenderKind
import com.afsh.messages.ui.spam.MoveRulesScreen
import com.afsh.messages.ui.spam.RuleKind
import com.afsh.messages.ui.spam.SpamEvent
import com.afsh.messages.ui.spam.SpamScreen
import com.afsh.messages.ui.spam.SpamPatternGroupScreen
import com.afsh.messages.ui.spam.SpamPatternsEvent
import com.afsh.messages.ui.spam.SpamPatternsScreen
import com.afsh.messages.ui.spam.SpamPatternsUiState
import com.afsh.messages.ui.spam.SpamUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Calendar

/** 20, 21, 38, 50 and 51 on sample data: behavior, and captures of each variant. */
@RunWith(AndroidJUnit4::class)
class SpamPageChecks {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private fun text(id: Int, vararg args: Any) = compose.activity.getString(id, *args)
    private fun quantity(id: Int, count: Int) = compose.activity.quantity(id, count)
    private val library = PageNavigation(TopDestination.LIBRARY, {})
    private val settings = PageNavigation(TopDestination.SETTINGS, {})
    /** A time on today (or [daysAgo] days back), so the day pills never depend on when the test runs. */
    private fun at(hour: Int, minute: Int, daysAgo: Int = 0) = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, -daysAgo)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
    }.timeInMillis

    private fun spam(id: Long, thread: Long, sender: String, body: String, date: Long) =
        SpamReviewMessage(id, thread, sender, sender, "", body, date, read = true, reason = 0)

    private val messages = listOf(
        spam(1, 1, "0912 418 6630", "Special offer ending tonight", at(9, 18)),
        spam(2, 1, "0912 418 6630", "Last chance. Reply STOP to opt out.", at(9, 19)),
        spam(3, 2, "MCI offer", "50% extra data until midnight.", at(18, 2, daysAgo = 1)),
    )

    @Test
    fun timelineNamesEachSenderOnceAndSelectsMessagesForTheirActions() {
        val events = mutableListOf<SpamEvent>()
        compose.setContent {
            AfshTheme(dark = false) {
                SpamScreen(SpamUiState(loading = false, messages = messages), library, remember { SnackbarHostState() }, { events += it })
            }
        }
        compose.onNodeWithText(text(R.string.inbox_section_today)).assertExists()
        compose.onNodeWithText(text(R.string.inbox_section_yesterday)).assertExists()
        compose.onAllNodesWithText("0912 418 6630").assertCountEquals(1)

        compose.onNodeWithText("Last chance", substring = true).performClick()
        check(events.last() == SpamEvent.Open(messages[1])) { "Events $events" }

        // Long-press selects, as in a conversation; the icon-only bar acts on the selection and clears it.
        compose.onNodeWithText("Last chance", substring = true).performTouchInput { longClick() }
        compose.onNodeWithText(quantity(R.plurals.inbox_selected, 1)).assertExists()
        compose.onNodeWithText(text(R.string.not_spam_short)).assertDoesNotExist()
        compose.onNodeWithContentDescription(text(R.string.not_spam_short)).performClick()
        check(events.none { it is SpamEvent.NotSpam }) { "Not spam must open the sheet first: $events" }
        compose.onNodeWithText(text(R.string.not_spam_only)).performClick()
        // AfshSheet.dismissThen hides first, then fires — wait like SheetChecks.
        compose.waitUntil(5_000) { events.any { it is SpamEvent.NotSpam } }
        check(events.last() == SpamEvent.NotSpam(listOf(messages[1]), neverSpamSender = false)) { "Events $events" }
        compose.onNodeWithContentDescription(text(R.string.not_spam_short)).assertDoesNotExist()

        // While selecting, a tap adds to the selection instead of opening.
        compose.onNodeWithText("50% extra data", substring = true).performTouchInput { longClick() }
        compose.onNodeWithText("Last chance", substring = true).performClick()
        check(events.last() !is SpamEvent.Open) { "A tap while selecting must not open: $events" }
        compose.onNodeWithText(quantity(R.plurals.inbox_selected, 2)).assertExists()
        compose.onNodeWithContentDescription(quantity(R.plurals.always_spam, 2)).performClick()
        check(events.last() !is SpamEvent.BlockSender) { "Always spam must ask first" }
        compose.onNodeWithText(quantity(R.plurals.always_spam_title, 2)).assertExists()
        compose.onNodeWithText(quantity(R.plurals.always_spam, 2)).performClick()
        check(events.last() == SpamEvent.BlockSender(listOf(messages[1], messages[2]))) { "Events $events" }

        compose.onNodeWithText("Special offer", substring = true).performTouchInput { longClick() }
        compose.onNodeWithContentDescription(text(com.afsh.commons.R.string.delete)).performClick()
        check(events.last() !is SpamEvent.Delete) { "Delete must ask first" }
        compose.onNodeWithText(text(R.string.delete_forever)).performClick()
        check(events.last() == SpamEvent.Delete(listOf(messages[0]))) { "Events $events" }
        compose.onNodeWithContentDescription(text(R.string.not_spam_short)).assertDoesNotExist()
    }

    @Test
    fun rulesToggleTheFilterAndOpenPhrases() {
        val events = mutableListOf<BlockRulesEvent>()
        var state by mutableStateOf(
            BlockRulesUiState(alwaysSpamCount = 3, phrases = listOf("Claim your reward", "Free prize")),
        )
        compose.setContent {
            AfshTheme(dark = false) { BlockRulesScreen(state, settings, { events += it }) }
        }
        compose.onNodeWithText(text(R.string.your_rules).uppercase()).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.automatic_filter).uppercase()).assertIsDisplayed()
        compose.onNodeWithText(quantity(R.plurals.blocked_phrase_count, 2)).assertIsDisplayed()
        val filter = compose.onNodeWithText(text(R.string.filter_obvious_spam))
        filter.assertIsOn().performClick()
        check(events.last() == BlockRulesEvent.SetFilter(false)) { "Events $events" }
        state = state.copy(filterEnabled = false)
        filter.assertIsOff()
        // Turning the filter off says, in place, that phrases and senders still apply.
        compose.onNodeWithText(text(R.string.filter_obvious_spam_off_summary)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.spam_feature_summary)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.unknown_numbers_summary)).assertIsDisplayed()

        compose.onNodeWithText(text(R.string.blocked_phrases)).performClick()
        check(events.last() == BlockRulesEvent.OpenPhrases) { "Events $events" }
        compose.onNodeWithText(text(R.string.spam_patterns)).performClick()
        check(events.last() == BlockRulesEvent.OpenPatterns) { "Events $events" }
    }

    @Test
    fun phrasesRemoveAndAdd() {
        val events = mutableListOf<BlockRulesEvent>()
        compose.setContent {
            AfshTheme(dark = false) {
                BlockedPhrasesScreen(
                    listOf("Claim your reward", "Free prize"),
                    settings,
                    onBack = {},
                    onAdd = { events += BlockRulesEvent.AddPhrase(it) },
                    onAddAll = { events += BlockRulesEvent.AddPhrases(it) },
                    onEdit = { events += BlockRulesEvent.EditPhrase(it) },
                    onRemove = { events += BlockRulesEvent.RemovePhrase(it) },
                )
            }
        }
        compose.onNodeWithContentDescription(text(R.string.remove_phrase, "Free prize")).performClick()
        check(events.last() == BlockRulesEvent.RemovePhrase("Free prize")) { "Events $events" }
        compose.onNodeWithText("Claim your reward").performClick()
        check(events.last() == BlockRulesEvent.EditPhrase("Claim your reward")) { "Events $events" }
        compose.onNode(hasSetTextAction()).performTextInput("limited offer")
        compose.onNodeWithContentDescription(text(R.string.add_phrase)).performClick()
        check(events.last() == BlockRulesEvent.AddPhrase("limited offer")) { "Events $events" }
    }

    @Test
    fun phrasesEmptyStateShowsWhenNone() {
        compose.setContent {
            AfshTheme(dark = false) {
                BlockedPhrasesScreen(
                    emptyList(),
                    settings,
                    onBack = {},
                    onAdd = {},
                    onAddAll = {},
                    onEdit = {},
                    onRemove = {},
                )
            }
        }
        compose.onNodeWithText(text(R.string.no_blocked_phrases)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.no_blocked_phrases_text)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.add_phrase)).assertExists()
    }

    @Test
    fun suggestionsAddWithOneTapAndByTopic() {
        val events = mutableListOf<BlockRulesEvent>()
        compose.setContent {
            AfshTheme(dark = false) {
                BlockedPhrasesScreen(
                    listOf("Free prize"),
                    settings,
                    onBack = {},
                    onAdd = { events += BlockRulesEvent.AddPhrase(it) },
                    onAddAll = { events += BlockRulesEvent.AddPhrases(it) },
                    onEdit = {},
                    onRemove = {},
                )
            }
        }
        val featured = featuredPhraseSuggestions(PHRASE_SUGGESTIONS)
        compose.onNodeWithContentDescription(text(R.string.add_suggested_phrase, featured.first())).performClick()
        check(events.last() == BlockRulesEvent.AddPhrase(featured.first())) { "Events $events" }

        compose.onNodeWithText(text(R.string.more_phrase_suggestions)).performClick()
        compose.onNodeWithText(text(R.string.phrase_topic_loans)).assertExists()
        val sales = PHRASE_SUGGESTIONS.getValue(PhraseTopic.SALES)
        compose.onNodeWithText(quantity(R.plurals.add_all_phrases, sales.size)).performScrollTo().performClick()
        check(events.last() == BlockRulesEvent.AddPhrases(sales)) { "Events $events" }
    }

    @Test
    fun aLongPhraseListCanBeSearched() {
        val phrases = (1..11).map { "Offer $it" } + "Black Friday"
        compose.setContent {
            AfshTheme(dark = false) {
                BlockedPhrasesScreen(phrases, settings, onBack = {}, onAdd = {}, onAddAll = {}, onEdit = {}, onRemove = {})
            }
        }
        compose.onNodeWithText(text(R.string.search_phrases)).performTextInput("black-fri")
        compose.onNodeWithText("Black Friday").assertExists()
        compose.onNodeWithText("Offer 3").assertDoesNotExist()
    }

    @Test
    fun detectionRulesOpenAGroupAndEditIt() {
        val events = mutableListOf<SpamPatternsEvent>()
        var group by mutableStateOf<SpamPatternGroup?>(null)
        compose.setContent {
            AfshTheme(dark = false) {
                val open = group
                if (open == null) {
                    SpamPatternsScreen(SpamPatternsUiState(), settings, remember { SnackbarHostState() }, { events += it })
                } else {
                    SpamPatternGroupScreen(open, SpamPatterns.DEFAULT[open], settings, onBack = {}, onEvent = { events += it })
                }
            }
        }
        compose.onNodeWithText(text(R.string.detection_blocks_alone).uppercase()).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.spam_patterns_promo_strong)).performClick()
        check(events.last() == SpamPatternsEvent.OpenGroup(SpamPatternGroup.PROMO_STRONG)) { "Events $events" }
        // No regex on the overview: the code group shows a count instead of its pattern.
        compose.onNodeWithText(SpamPatterns.DEFAULT[SpamPatternGroup.CODE].single()).assertDoesNotExist()

        group = SpamPatternGroup.PROMO_STRONG
        // Read without formatting: the text has a literal "50%".
        compose.onNodeWithText(compose.activity.getString(R.string.spam_patterns_promo_strong_text)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.spam_patterns_reset_group)).assertIsNotEnabled()
        compose.onNodeWithContentDescription(text(R.string.spam_patterns_remove, "تخفیف")).performClick()
        check(events.last() == SpamPatternsEvent.Remove(SpamPatternGroup.PROMO_STRONG, 0)) { "Events $events" }
    }

    @Test
    fun blockedNumbersUnblockAndPhraseErrorsExplainThemselves() {
        val removed = mutableListOf<BlockedSender>()
        var page by mutableIntStateOf(0)
        val sender = BlockedSender("555 0183", null, FilterSenderKind.AlwaysSpam)
        compose.setContent {
            AfshTheme(dark = false) {
                if (page == 0) {
                    BlockedNumbersScreen(
                        BlockedNumbersUiState(loading = false, senders = listOf(sender)),
                        settings, onBack = {}, onRemove = { removed += it }, onBlockNumber = {},
                    )
                } else {
                    AddRuleScreen(
                        AddRuleUiState(RuleKind.PHRASE, value = "limited offer", error = R.string.phrase_already_blocked),
                        settings, onBack = {}, onValueChange = {}, onSave = {},
                    )
                }
            }
        }
        compose.onNodeWithText(text(com.afsh.commons.R.string.unblock)).performClick()
        check(removed == listOf(sender)) { "Removed $removed" }
        page = 1
        compose.onNodeWithText(text(R.string.phrase_already_blocked)).assertExists()
        compose.onNodeWithText(text(R.string.no_current_match)).assertExists()
    }

    @Test
    fun newSpamGetsTheDividerAndIsMarkedReadOnScreen() {
        val unread = messages.map { if (it.id == 2L) it.copy(read = false) else it }
        val events = mutableListOf<SpamEvent>()
        compose.setContent {
            AfshTheme(dark = false) {
                SpamScreen(SpamUiState(loading = false, messages = unread, newIds = setOf(2L)), library, remember { SnackbarHostState() }, { events += it })
            }
        }
        compose.onNodeWithText(text(R.string.new_messages)).assertExists()
        compose.waitForIdle()
        check(events.contains(SpamEvent.Seen(setOf(2L)))) { "Unread spam on screen must be reported seen: $events" }
    }

    @Test
    fun spamReadsOldestToNewestAndOpensAtTheNewest() {
        // Spread over three days and handed over newest first, as getSpamMessages returns them.
        val many = (1L..30L).map { spam(200 + it, it % 3, "Sender ${it % 3}", "Deal number $it", at(8, 0, daysAgo = 2) + it * 3_600_000) }
            .sortedByDescending { it.date }
        compose.setContent {
            AfshTheme(dark = false) {
                SpamScreen(SpamUiState(loading = false, messages = many), library, remember { SnackbarHostState() }, {})
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Deal number 30").assertIsDisplayed()
        fun top(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot().top
        check(top("Deal number 29") < top("Deal number 30")) { "Newer spam goes below older spam" }
    }

    @Test
    fun aDragBesideTheBubblesScrolls() {
        val many = (1L..40L).map { spam(100 + it, 9, "Sender", "Offer number $it", at(9, 0) + it * 60_000) }
        compose.setContent {
            AfshTheme(dark = false) {
                SpamScreen(SpamUiState(loading = false, messages = many), library, remember { SnackbarHostState() }, {})
            }
        }
        compose.waitForIdle()
        // The page opens at the newest, so drags go back toward older spam. A row near the end
        // stays on screen through both short drags.
        fun rowTop() = compose.onNodeWithText("Offer number 36", substring = false).getUnclippedBoundsInRoot().top
        fun dragAt(x: Float) = compose.onRoot().performTouchInput {
            swipe(Offset(x, centerY - 60f), Offset(x, centerY + 60f), durationMillis = 400)
        }
        val start = rowTop()
        // Control: on the bubbles the list scrolls.
        dragAt(compose.onRoot().fetchSemanticsNode().size.width / 4f)
        compose.waitForIdle()
        val afterBubbles = rowTop()
        check(afterBubbles > start) { "A drag on the bubbles scrolls: $start → $afterBubbles" }
        // Beside them, at the far end edge where no bubble reaches, it scrolls too.
        dragAt(compose.onRoot().fetchSemanticsNode().size.width - 8f)
        compose.waitForIdle()
        val afterEdge = rowTop()
        check(afterEdge > afterBubbles) { "A drag beside the bubbles scrolls: $afterBubbles → $afterEdge" }
    }

    @Test
    fun spamPagesAreCapturedInEveryVariant() {
        val senders = listOf(
            BlockedSender("555 0183", null, FilterSenderKind.AlwaysSpam),
            BlockedSender("+15550190", "Unknown marketing line", FilterSenderKind.NeverSpam),
            BlockedSender("555 0197", null, FilterSenderKind.AndroidBlocked),
        )
        val capture = VariantCapture(compose)
        capture.show { page ->
            when (page) {
                0 -> SpamScreen(SpamUiState(loading = false, messages = messages), library, remember { SnackbarHostState() }, {})
                1 -> BlockRulesScreen(
                    BlockRulesUiState(alwaysSpamCount = 3, phrases = listOf("Claim your reward", "Free prize")),
                    settings,
                    {},
                )
                2 -> BlockedNumbersScreen(BlockedNumbersUiState(false, senders), settings, {}, {}, {})
                3 -> AddRuleScreen(
                    AddRuleUiState(RuleKind.PHRASE, value = "limited offer", example = "A limited offer just for you"),
                    settings, {}, {}, {},
                )
                4 -> MoveRulesScreen(3, 2, 1, settings, remember { SnackbarHostState() }, {}, {}, {})
                5 -> BlockedPhrasesScreen(listOf("Claim your reward", "حراج"), settings, {}, {}, {}, {}, {})
                else -> SpamPatternsScreen(SpamPatternsUiState(), settings, remember { SnackbarHostState() }, {})
            }
        }
        capture.captureEach(
            listOf("20-spam", "21-filter-rules", "38-blocked-numbers", "50-add-phrase", "51-move-rules", "55-blocked-phrases", "56-detection-rules"),
        )
        // A selected message: checks beside the bubbles and the selection bar.
        capture.page = 0
        compose.onNodeWithText("50% extra data", substring = true).performTouchInput { longClick() }
        compose.waitForIdle()
        Screenshots.capture("20-spam-selected")
    }
}
