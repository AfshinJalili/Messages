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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.afsh.messages.helpers.SenderFilter
import com.afsh.messages.helpers.SenderStanding
import com.afsh.messages.ui.AfshTheme
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.AfshListRow
import com.afsh.messages.ui.components.BarAction
import com.afsh.messages.ui.components.Choice
import com.afsh.messages.ui.components.ChoiceDialog
import com.afsh.messages.ui.components.ListRowTokens
import com.afsh.messages.ui.components.SelectionBar
import com.afsh.messages.ui.media.MediaEvent
import com.afsh.messages.ui.media.MediaItem
import com.afsh.messages.ui.media.MediaViewerScreen
import com.afsh.messages.ui.message.DeliveryMark
import com.afsh.messages.ui.message.MessageFacts
import com.afsh.messages.ui.spam.SpamAndBlockingSheet
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * Menu, sheet, dialog and list-row alignment, and the overflow menus no other check opens. Settings, library and
 * conversation pages are captured by their own page checks.
 */
@RunWith(AndroidJUnit4::class)
class MenuAlignmentChecks {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun text(id: Int) = compose.activity.getString(id)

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
    private fun VariantSurface(textScale: Float = 1f, content: @Composable () -> Unit) {
        AfshTheme(dark = false, textScale = textScale) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface, content = content)
        }
    }

    /** The selection bar's More options opens a menu that holds every overflow action, and each one acts. */
    @Test
    fun selectionBarOverflowListsItsActions() {
        val clicked = mutableListOf<String>()
        val overflow = listOf(R.string.mute_conversation, R.string.filter_rules, R.string.conversation_details).map { id ->
            BarAction(text(id), AfshIcon.Check) { clicked += text(id) }
        }
        compose.setContent {
            VariantSurface {
                Scaffold(
                    bottomBar = {
                        SelectionBar(
                            actions = listOf(
                                BarAction(text(R.string.archive), AfshIcon.Archive) {},
                                BarAction(text(com.afsh.commons.R.string.delete), AfshIcon.Delete, destructive = true) {},
                            ),
                            overflow = overflow,
                        )
                    },
                ) { pad -> Box(Modifier.fillMaxSize().padding(pad)) }
            }
        }
        overflow.forEach { compose.onNodeWithText(it.label).assertDoesNotExist() }
        compose.onNodeWithContentDescription(text(com.afsh.commons.R.string.more_options)).performClick()
        overflow.forEach { compose.onNodeWithText(it.label).assertIsDisplayed() }
        compose.onNodeWithText(text(R.string.conversation_details)).performClick()
        check(clicked == listOf(text(R.string.conversation_details))) { "Clicked $clicked" }
    }

    /** The media viewer's More options offers Open in another app, which acts on the current item and closes the menu. */
    @Test
    fun mediaViewerOverflowOpensElsewhere() {
        val events = mutableListOf<MediaEvent>()
        val media = listOf(
            MediaItem(
                samplePhoto(), "image/png", "album.png", "Dad", "Yesterday · 18:05", "Old family album",
                MessageFacts("Old family album", "18:05", DeliveryMark.NONE, listOf("Type" to "MMS")),
            ),
        )
        compose.setContent { AfshTheme(dark = true) { MediaViewerScreen(media, 0, { events += it }) } }
        val openElsewhere = text(R.string.open_in_another_app)
        compose.onNodeWithText(openElsewhere).assertDoesNotExist()
        compose.onNodeWithContentDescription(text(com.afsh.commons.R.string.more_options)).performClick()
        compose.onNodeWithText(openElsewhere).assertIsDisplayed().performClick()
        check(events == listOf<MediaEvent>(MediaEvent.OpenElsewhere(media.single()))) { "Events $events" }
        compose.onNodeWithText(openElsewhere).assertDoesNotExist()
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
