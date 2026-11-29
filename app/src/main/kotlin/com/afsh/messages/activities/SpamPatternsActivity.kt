package com.afsh.messages.activities

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.afsh.messages.R
import com.afsh.messages.extensions.config
import com.afsh.messages.helpers.SpamPatternGroup
import com.afsh.messages.helpers.SpamPatterns
import com.afsh.messages.helpers.SpamRecheck
import com.afsh.messages.ui.components.ScreenStack
import com.afsh.messages.ui.spam.SpamPatternGroupScreen
import com.afsh.messages.ui.spam.SpamPatternsEvent
import com.afsh.messages.ui.spam.SpamPatternsScreen
import com.afsh.messages.ui.spam.SpamPatternsUiState

private const val OPEN_GROUP = "open_group"

/**
 * Detection rules: test a message, see what each pattern group does, edit one group's patterns on its own page,
 * and recheck Spam with them.
 */
class SpamPatternsActivity : ComposePageActivity() {
    private var state by mutableStateOf(SpamPatternsUiState())
    private var openGroup by mutableStateOf<SpamPatternGroup?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val saved = savedInstanceState?.getString(OPEN_GROUP)
        openGroup = SpamPatternGroup.entries.firstOrNull { it.key == saved }
        super.onCreate(savedInstanceState)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(OPEN_GROUP, openGroup?.key)
    }

    override fun onBackPressedCompat(): Boolean {
        if (openGroup == null) return false
        openGroup = null
        return true
    }

    @Composable
    override fun Page() {
        val group = openGroup
        ScreenStack(
            screen = group ?: Overview,
            depth = if (group == null) 1 else 2,
            previous = if (group == null) null else Overview,
            onPop = { openGroup = null },
        ) { page ->
            if (page is SpamPatternGroup) {
                SpamPatternGroupScreen(page, state.patterns[page], settingsNavigation(), onBack = { openGroup = null }, onEvent = ::onEvent)
            } else {
                SpamPatternsScreen(state, settingsNavigation(), snackbarHost, ::onEvent)
            }
        }
    }

    /** The overview's key in the screen stack, beside the groups. */
    private object Overview

    override fun onResume() {
        super.onResume()
        reload()
    }

    override fun reload() {
        state = state.copy(patterns = config.spamPatterns, filterEnabled = config.ruleFilterEnabled)
    }

    private fun onEvent(event: SpamPatternsEvent) {
        when (event) {
            SpamPatternsEvent.Back -> finish()
            is SpamPatternsEvent.OpenGroup -> openGroup = event.group
            is SpamPatternsEvent.ResetGroup -> update(event.group) { SpamPatterns.DEFAULT[event.group] }
            is SpamPatternsEvent.Save -> if (SpamPatterns.problem(event.pattern) == null) {
                update(event.group) { list ->
                    if (event.index == null) list + event.pattern else list.toMutableList().apply { set(event.index, event.pattern) }
                }
            }

            is SpamPatternsEvent.Remove -> update(event.group) { list -> list.filterIndexed { index, _ -> index != event.index } }
            SpamPatternsEvent.Reset -> save(SpamPatterns.DEFAULT)
            SpamPatternsEvent.Recheck -> recheck()
        }
    }

    private fun update(group: SpamPatternGroup, change: (List<String>) -> List<String>) {
        save(state.patterns.with(group, change(state.patterns[group])))
    }

    private fun save(patterns: SpamPatterns) {
        config.spamPatterns = patterns
        state = state.copy(patterns = patterns)
    }

    private fun recheck() {
        state = state.copy(rechecking = true)
        lifecycleScope.launch {
            val moved = withContext(Dispatchers.IO) { runCatching { SpamRecheck.run(applicationContext) }.getOrDefault(0) }
            state = state.copy(rechecking = false)
            snackbarHost.showSnackbar(resources.getQuantityString(R.plurals.spam_patterns_rechecked, moved, moved))
        }
    }
}
