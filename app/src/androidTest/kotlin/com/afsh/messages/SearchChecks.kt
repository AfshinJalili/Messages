package com.afsh.messages

import android.provider.Telephony
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.activity.ComponentActivity
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import com.afsh.messages.helpers.BLOCK_REASON_KEYWORD
import com.afsh.messages.helpers.ImportProgress
import com.afsh.messages.models.Attachment
import com.afsh.messages.models.CONVERSATION_SEARCH_RESULT_ID
import com.afsh.messages.models.MessageAttachment
import com.afsh.messages.models.RecycleBinMessage
import com.afsh.messages.models.SearchMatch
import com.afsh.messages.models.SearchResult
import com.afsh.messages.models.SpamMessage
import com.afsh.messages.ui.AfshTheme
import com.afsh.messages.ui.isolate
import com.afsh.messages.ui.inbox.InboxUiState
import com.afsh.messages.ui.search.SearchContent
import com.afsh.messages.ui.search.SearchFilter
import com.afsh.messages.ui.search.SearchInput
import com.afsh.messages.ui.search.SearchUiState
import com.afsh.messages.ui.search.searchExcerpt
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Search checks use only synthetic fixtures and a test-only Compose activity. */
@RunWith(AndroidJUnit4::class)
class SearchChecks {
    private val targetContext = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun text(id: Int) = compose.activity.getString(id)

    private fun result(
        id: Long,
        title: String,
        snippet: String,
        threadId: Long = id,
    ) = SearchResult(id, title, snippet, "fixture date", threadId, "")

    private fun searchMessage(id: Long, threadId: Long, body: String, attachment: MessageAttachment? = null, isMms: Boolean = false) =
        fixtureMessage(id, body, threadId = threadId, date = 1, isMms = isMms, attachment = attachment, address = "fixture-address", senderName = "Search fixture")

    private fun searchConversation(threadId: Long, title: String) =
        fixtureConversation(threadId, title, snippet = "synthetic preview", phone = "fixture-address-$threadId", messageCount = 1)

    private fun fixtureAttachment(id: Long, filename: String, mimetype: String) = MessageAttachment(
        id = id,
        text = "",
        attachments = arrayListOf(Attachment(null, id, "content://fixture/$id", mimetype, 10, 10, filename)),
    )

    @Test
    fun repositoryMatchesWildcardsLiterallyAndExcludesRecycledAndSpamRows() = withInMemoryDatabase { database ->
        val query = "wild%card_under"
        val literalBody = "synthetic body with $query token"
        val liveThread = 8_101L
        val decoyThread = 8_102L
        val recycledThread = 8_103L
        val spamThread = 8_104L
        val messages = database.MessagesDao()
        val conversations = database.ConversationsDao()

        messages.insertOrUpdate(searchMessage(81_011, liveThread, literalBody))
        conversations.insertOrUpdate(searchConversation(liveThread, "Fixture $query"))
        conversations.updatePreview(liveThread, literalBody, null, allSpam = false)

        messages.insertOrUpdate(searchMessage(81_021, decoyThread, "synthetic wildXcard_under token"))
        conversations.insertOrUpdate(searchConversation(decoyThread, "Fixture wildXcard_under"))
        conversations.updatePreview(decoyThread, "synthetic wildXcard_under token", null, allSpam = false)

        val matchingMmsId = 81_081L
        val irrelevantMmsId = 81_082L
        messages.insertOrUpdate(searchMessage(matchingMmsId, 8_108, literalBody, isMms = true))
        messages.insertOrUpdate(searchMessage(irrelevantMmsId, 8_109, "synthetic wildXcard_under token", isMms = true))

        messages.insertOrUpdate(searchMessage(81_031, recycledThread, literalBody))
        messages.insertRecycleBinEntry(RecycleBinMessage(81_031, isMMS = false, deletedTS = 1))
        conversations.insertOrUpdate(searchConversation(recycledThread, "Fixture $query recycled"))
        // Recycled-only: no visible preview, so people search must omit the thread.
        conversations.updatePreview(recycledThread, null, null, allSpam = false)

        messages.insertOrUpdate(searchMessage(81_041, spamThread, literalBody))
        messages.insertSpamMarker(SpamMessage(81_041, spamThread, BLOCK_REASON_KEYWORD))
        conversations.insertOrUpdate(searchConversation(spamThread, "Fixture $query spam"))
        conversations.updatePreview(spamThread, null, null, allSpam = true)

        val photoName = "photo-$query.jpg"
        messages.insertOrUpdate(searchMessage(81_051, 8_105, "synthetic caption", fixtureAttachment(81_051, photoName, "image/jpeg")))
        messages.insertOrUpdate(
            searchMessage(81_061, 8_106, "synthetic caption", fixtureAttachment(81_061, "photo-wildXcard_under.jpg", "image/jpeg"))
        )
        messages.insertOrUpdate(
            searchMessage(81_071, 8_107, "synthetic caption", fixtureAttachment(81_071, "clip-$query.mp4", "video/mp4"))
        )

        val matches = runBlocking { cachedSearch(database).search(query).matches }
        val people = matches.filter { it.person }
        val messageMatches = matches.filterNot { it.person }
        check(people.map { it.result.threadId } == listOf(liveThread)) {
            "People search must take wildcards literally and ignore recycled or spam-only threads"
        }
        check(messageMatches.map { it.result.messageId }.toSet() == setOf(81_011L, matchingMmsId, 81_051L, 81_071L)) {
            "Message search must match literal wildcards and omit decoy, recycled, spam, and irrelevant MMS rows"
        }
        val photo = messageMatches.single { it.result.messageId == 81_051L }
        check(photo.media && photo.photo && photo.result.snippet == photoName) {
            "Attachment filename results must retain their media and photo metadata"
        }
        val video = messageMatches.single { it.result.messageId == 81_071L }
        check(video.media && !video.photo) { "Non-photo attachments must remain media without becoming photos" }

        val mediaEntry = runBlocking { cachedSearch(database).search("").matches }.filterNot { it.person }
        check(mediaEntry.map { it.result.messageId }.toSet() == setOf(81_051L, 81_061L)) {
            "Blank Photos search must return image attachments and exclude nonimages"
        }
    }

    @Test
    fun peopleSearchFindsThreadsWhoseMessagesAreNotImportedYet() = withInMemoryDatabase { database ->
        val notImported = 8_201L
        val recycledOnly = 8_202L
        val conversations = database.ConversationsDao()
        conversations.insertOrUpdate(searchConversation(notImported, "Fixture unopened person"))
        conversations.insertOrUpdate(searchConversation(recycledOnly, "Fixture unopened recycled"))
        database.MessagesDao().insertOrUpdate(searchMessage(82_021, recycledOnly, "synthetic body"))
        database.MessagesDao().insertRecycleBinEntry(RecycleBinMessage(82_021, isMMS = false, deletedTS = 1))

        val people = runBlocking { cachedSearch(database).search("unopened").matches }
            .filter { it.person }
        check(people.map { it.result.threadId } == listOf(notImported)) {
            "People search must find a thread with no cached messages and still hide one whose cached messages are all recycled"
        }
    }

    @Test
    fun someoneTheUserWritesToComesBeforeANewerAdvert() = withInMemoryDatabase { database ->
        val father = 8_301L
        val advert = 8_302L
        val quiet = 8_303L
        val now = (System.currentTimeMillis() / 1000).toInt()
        val day = 24 * 60 * 60
        val messages = database.MessagesDao()
        fun conversation(threadId: Long, title: String, date: Int, previewDate: Int? = null) =
            database.ConversationsDao().insertOrUpdate(
                fixtureConversation(threadId, title, date = date, phone = "+1555010$threadId").copy(previewSnippet = "hi", previewDate = previewDate),
            )
        conversation(father, "Baba", date = now - 3 * day)
        conversation(advert, "Ali Baba", date = now)
        // Its newest message is hidden spam: the row shows the older date, and the order must follow it.
        conversation(quiet, "Vali Baba", date = now, previewDate = now - 90 * day)
        repeat(5) { index ->
            messages.insertOrUpdate(
                fixtureMessage(83_010L + index, "on my way", father, date = now - 3 * day - index, type = Telephony.Sms.MESSAGE_TYPE_SENT),
            )
            messages.insertOrUpdate(fixtureMessage(83_020L + index, "Baba sale", advert, date = now - index))
        }
        messages.insertOrUpdate(fixtureMessage(83_031, "call Baba", father, date = now - 9 * day))

        fun search(query: String, pinned: Set<String> = emptySet()) =
            runBlocking { cachedSearch(database, pinned = pinned).search(query).matches }
        fun people(query: String, pinned: Set<String> = emptySet()) =
            search(query, pinned).filter { it.person }.map { it.result.threadId }

        check(people("baba") == listOf(father, advert, quiet)) { "Got ${people("baba")}" }
        check(people("ali") == listOf(advert, quiet)) { "The advert is first when the query names it: ${people("ali")}" }
        check(people("baba", pinned = setOf("$quiet")) == listOf(father, quiet, advert)) { "A pin brings a conversation closer" }
        val threads = search("baba").filterNot { it.person }.map { it.result.threadId }
        check(threads == listOf(father) + List(5) { advert }) { "Messages follow the same order, by conversation: $threads" }
    }

    @Test
    fun aConversationShowsOneMessageUntilTheRestAreAskedFor() {
        val messages = List(3) { SearchMatch(result(8_401L + it, "Fixture chatty", "needle $it", threadId = 8_401)) } +
            SearchMatch(result(8_410, "Fixture quiet", "needle elsewhere"))
        val person = SearchMatch(result(CONVERSATION_SEARCH_RESULT_ID, "Fixture sneedler", "fixture-address", threadId = 8_411))
        compose.setContent {
            AfshTheme(dark = false) {
                SearchContent(
                    state = SearchUiState(query = "needle", matches = messages + person),
                    onQuery = {},
                    onFilter = {},
                    onOpen = {},
                    onRetry = {},
                )
            }
        }

        compose.onNodeWithText("needle 0").assertExists()
        compose.onNodeWithText("needle 1").assertDoesNotExist()
        compose.onNodeWithText("needle elsewhere").assertExists()
        fun top(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot().top
        check(top("needle elsewhere") < top("Fixture sneedler")) { "The screen keeps the order it is given, messages first here" }

        compose.onNodeWithText(compose.activity.quantity(R.plurals.search_more_in_conversation, 2)).performClick()
        compose.onNodeWithText("needle 1").assertExists()
        compose.onNodeWithText("needle 2").assertExists()
        compose.onNodeWithText(compose.activity.quantity(R.plurals.search_more_in_conversation, 2)).assertDoesNotExist()
    }

    @Test
    fun importProgressShowsInSearch() {
        compose.setContent {
            AfshTheme(dark = false) {
                SearchContent(
                    state = SearchUiState(
                        open = true,
                        query = "fixture",
                        importProgress = ImportProgress(55),
                    ),
                    onQuery = {},
                    onFilter = {},
                    onOpen = {},
                    onRetry = {},
                )
            }
        }
        compose.onNodeWithText(text(R.string.import_progress_title)).assertExists()
        compose.onNodeWithText(compose.activity.getString(R.string.import_progress_percent, 55)).assertExists()
    }

    @Test
    fun attachmentSearchMatchesJsonEncodedSpecialCharactersInFilenames() = withInMemoryDatabase { database ->
        val fixtures = listOf(
            "\"" to (82_001L to "fixture quoted \" filename.pdf"),
            "\\" to (82_002L to "fixture back\\slash filename.pdf"),
            "<&>" to (82_003L to "fixture <&> filename.pdf"),
        )
        fixtures.forEach { (_, fixture) ->
            val (id, filename) = fixture
            database.MessagesDao().insertOrUpdate(
                searchMessage(id, id, "unmatched message body", fixtureAttachment(id, filename, "application/pdf"))
            )
        }
        val repository = cachedSearch(database)

        fixtures.forEach { (query, fixture) ->
            val (id, filename) = fixture
            val match = runBlocking { repository.search(query).matches }.single { !it.person }
            check(match.result.messageId == id && match.result.snippet == filename) {
                "Attachment search must match the decoded filename for query ${query.toCharArray().contentToString()}"
            }
        }
    }

    @Test
    fun historyShowsRecentQueriesAndReportsTheSelectedQuery() {
        var selectedQuery: String? = null
        compose.setContent {
            AfshTheme(dark = false) {
                SearchContent(
                    state = SearchUiState(recent = listOf("synthetic recent query")),
                    onQuery = { selectedQuery = it },
                    onFilter = {},
                    onOpen = {},
                    onRetry = {},
                )
            }
        }

        compose.onNodeWithText(text(R.string.recent_searches).uppercase()).assertExists()
        compose.onNodeWithText("synthetic recent query").performClick()
        check(selectedQuery == "synthetic recent query")
    }

    @Test
    fun emptyResultsShowTheQueryAndNoMatchesState() {
        compose.setContent {
            AfshTheme(dark = false) {
                SearchContent(
                    state = SearchUiState(query = "synthetic absent term"),
                    onQuery = {},
                    onFilter = {},
                    onOpen = {},
                    onRetry = {},
                )
            }
        }

        // The title names the query, isolated in its own direction as the screen writes it.
        compose.onNodeWithText(compose.activity.getString(R.string.search_nothing_for, isolate("synthetic absent term"))).assertExists()
        compose.onNodeWithText(text(R.string.search_empty_hint)).assertExists()
    }

    @Test
    fun peopleAndPhotoFilterChipsInvokeCallbacksAndFilterResults() {
        val person = SearchMatch(result(CONVERSATION_SEARCH_RESULT_ID, "Fixture person", "fixture-address", threadId = 9_101))
        val textMessage = SearchMatch(result(9_102, "Fixture text", "synthetic body"))
        val photo = SearchMatch(result(9_103, "Fixture photo", "photo name"), media = true, photo = true)
        val video = SearchMatch(result(9_104, "Fixture video", "video name"), media = true)
        val matches = listOf(person, textMessage, photo, video)
        var state by mutableStateOf(SearchUiState(matches = matches))
        val filters = mutableListOf<SearchFilter>()

        compose.setContent {
            AfshTheme(dark = false) {
                SearchContent(
                    state = state,
                    onQuery = {},
                    onFilter = { filter ->
                        filters += filter
                        state = state.copy(filter = filter)
                    },
                    onOpen = {},
                    onRetry = {},
                )
            }
        }

        compose.onNode(hasText(text(SearchFilter.PEOPLE.label)) and hasClickAction()).performClick()
        compose.onNodeWithText("Fixture person").assertExists()
        compose.onNodeWithText("Fixture photo").assertDoesNotExist()
        check(filters.lastOrNull() == SearchFilter.PEOPLE)

        compose.onNode(hasText(text(R.string.search_photos)) and hasClickAction()).performClick()
        compose.onNodeWithText("Fixture photo").assertExists()
        compose.onNodeWithText("Fixture video").assertDoesNotExist()
        compose.onNodeWithText("Fixture person").assertDoesNotExist()
        check(filters.lastOrNull() == SearchFilter.MEDIA)
    }

    @Test
    fun resultRowsHighlightLongExcerptsAndOpenTheSelectedResult() {
        val query = "needle"
        val snippet = "context ".repeat(10) + "NEEDLE" + " after".repeat(10)
        val searchResult = result(9_201, "Fixture contact", snippet, threadId = 9_202)
        var opened: SearchResult? = null

        compose.setContent {
            AfshTheme(dark = false) {
                SearchContent(
                    state = SearchUiState(query = query, matches = listOf(SearchMatch(searchResult))),
                    onQuery = {},
                    onFilter = {},
                    onOpen = { opened = it },
                    onRetry = {},
                )
            }
        }

        val excerpt = searchExcerpt(snippet, query)
        val textNode = compose.onNodeWithText(excerpt, useUnmergedTree = true).fetchSemanticsNode()
        val annotated = textNode.config[SemanticsProperties.Text].single()
        val highlightStart = excerpt.indexOf("NEEDLE", ignoreCase = true)
        check(
            annotated.spanStyles.any { range ->
                range.start <= highlightStart && range.end >= highlightStart + query.length &&
                    range.item.fontWeight == androidx.compose.ui.text.font.FontWeight.Bold
            }
        ) { "The matching text must be highlighted in the long excerpt" }

        compose.onNodeWithText("Fixture contact").performClick()
        check(opened == searchResult)
    }

    @Test
    fun existingResultsStayVisibleWhileLoadingAndAfterRefreshFails() {
        val match = SearchMatch(result(9_301, "Fixture retained contact", "needle remains visible"))
        var state by mutableStateOf(SearchUiState(query = "needle", matches = listOf(match)))
        var retryCount = 0

        compose.setContent {
            AfshTheme(dark = false) {
                SearchContent(
                    state = state,
                    onQuery = {},
                    onFilter = {},
                    onOpen = {},
                    onRetry = { retryCount++ },
                )
            }
        }

        state = state.copy(loading = true)
        compose.waitForIdle()
        compose.onNodeWithText("Fixture retained contact").assertExists()

        state = state.copy(loading = false, failed = true)
        compose.waitForIdle()
        compose.onNodeWithText("Fixture retained contact").assertExists()
        compose.onNodeWithText(text(R.string.search_error)).assertExists()
        compose.onNodeWithText(text(R.string.search_retry)).performClick()
        check(retryCount == 1)
    }

    @Test
    fun reachingTheEndAsksForMoreAndAContactOpensByItsNumber() {
        val messages = List(40) { SearchMatch(result(9_400L + it, "Fixture sender $it", "needle $it")) }
        val contact = SearchMatch(
            SearchResult(CONVERSATION_SEARCH_RESULT_ID, "Needle Contact", "+15550100", "", 0, "", contactNumber = "+15550100"),
        )
        var asked = 0
        var opened: SearchResult? = null
        compose.setContent {
            AfshTheme(dark = false) {
                SearchContent(
                    state = SearchUiState(query = "needle", matches = listOf(contact) + messages, more = true),
                    onQuery = {},
                    onFilter = {},
                    onOpen = { opened = it },
                    onRetry = {},
                    onMore = { asked++ },
                )
            }
        }
        compose.onNodeWithText(compose.activity.getString(R.string.search_result_count_more, 41, 40).uppercase()).assertExists()
        compose.onNodeWithText("Needle Contact").performClick()
        check(opened?.contactNumber == "+15550100")
        check(asked == 0) { "More results must wait until the end of the list is in view" }

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Fixture sender 39"))
        compose.onNode(hasScrollToNodeAction()).performTouchInput { swipeUp() }
        compose.waitForIdle()
        check(asked == 1) { "Reaching the end must ask for more once, not $asked times" }
    }

    @Test
    fun matchesFoldedOutOfSightDoNotLoadTheWholeMailbox() {
        fun page(count: Int) = List(count) { SearchMatch(result(9_500L + it, "Fixture chatty", "needle $it", threadId = 9_500)) }
        var state by mutableStateOf(SearchUiState(query = "needle", matches = page(10), more = true))
        var asked = 0
        compose.setContent {
            AfshTheme(dark = false) {
                SearchContent(
                    state = state,
                    onQuery = {},
                    onFilter = {},
                    onOpen = {},
                    onRetry = {},
                    onMore = {
                        asked++
                        state = state.copy(matches = page(10 + asked * 10), more = asked < 50)
                    },
                )
            }
        }
        compose.waitForIdle()
        check(asked == 1) { "A page that added no row must not bring the next one by itself: asked $asked times" }
        compose.onNodeWithText(text(R.string.search_older)).performClick()
        compose.waitForIdle()
        check(asked == 2) { "Older results come when asked for, not $asked times" }
    }

    @Test
    fun scrollingSearchDoesNotCollapseTheInboxHeader() {
        val recent = (1..40).map { "synthetic recent query $it" }
        var search by mutableStateOf(SearchUiState())

        compose.setContent {
            AfshTheme(dark = false) {
                TestInbox(
                    InboxUiState(),
                    search = search,
                    onSearch = { search = SearchUiState(open = true, recent = recent) },
                    onSearchBack = { search = search.copy(open = false) },
                )
            }
        }

        val title = compose.onNodeWithText(text(R.string.messages)).getUnclippedBoundsInRoot().top
        compose.onNodeWithText(text(R.string.inbox_search_hint)).performClick()
        compose.onNodeWithText(recent.first()).performTouchInput { swipeUp() }
        compose.waitForIdle()
        compose.onNodeWithContentDescription(text(R.string.search_back)).performClick()
        compose.waitForIdle()

        val titleAfterSearch = compose.onNodeWithText(text(R.string.messages)).getUnclippedBoundsInRoot().top
        check(kotlin.math.abs((titleAfterSearch - title).value) < 1f) {
            "Scrolling search results must not change the inbox header's collapsed state"
        }
    }

    @Test
    fun clearButtonReportsAnEmptyQuery() {
        var query by mutableStateOf("synthetic clear query")
        var reportedQuery: String? = null
        compose.setContent {
            AfshTheme(dark = false) {
                SearchInput(
                    query = query,
                    onQuery = {
                        query = it
                        reportedQuery = it
                    },
                    onBack = {},
                )
            }
        }

        compose.onNodeWithContentDescription(text(R.string.search_clear)).performClick()
        compose.waitForIdle()
        check(query.isEmpty() && reportedQuery == "")
    }
}
