package com.afsh.messages.ui.firstrun

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.afsh.messages.R
import com.afsh.messages.helpers.CalendarSystem
import com.afsh.messages.helpers.formatShortDateWithYear
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.components.AfshButton
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.AfshIllustration
import com.afsh.messages.ui.components.AfshIllustrationImage
import com.afsh.messages.ui.components.ScreenStack
import com.afsh.messages.ui.components.TextAction
import com.afsh.messages.ui.components.appLocale
import com.afsh.messages.ui.tabular
import kotlinx.coroutines.launch

private val OnboardingHeadlineMaxWidth = 320.dp
private val ActiveDotWidth = 24.dp
private val InactiveDotWidth = 8.dp
private val DotHeight = 6.dp
private val DotTouchHeight = 48.dp
private val DotTouchMinWidth = 48.dp
private val FeatureIconSize = 24.dp
private val PermissionTileSize = 48.dp
private val PermissionIconSize = 24.dp
private val SelectedBorderWidth = 2.dp
private val UnselectedBorderWidth = 1.dp

/** The four Stitch onboarding tour slides, in exact walkthrough order. */
internal enum class OnboardingSlideKind { WELCOME, PRIVACY, SPAM, CALENDAR }

/** One slide in the first-run onboarding tour (see `docs/illustrations.md`). */
@Immutable
internal data class OnboardingPage(
    val kind: OnboardingSlideKind,
    val illustration: AfshIllustration,
    @StringRes val titleRes: Int,
)

internal val OnboardingPages = listOf(
    OnboardingPage(
        kind = OnboardingSlideKind.WELCOME,
        illustration = AfshIllustration.OnboardingWelcome,
        titleRes = R.string.welcome_statement,
    ),
    OnboardingPage(
        kind = OnboardingSlideKind.PRIVACY,
        illustration = AfshIllustration.OnboardingPrivacy,
        titleRes = R.string.onboarding_privacy_title,
    ),
    OnboardingPage(
        kind = OnboardingSlideKind.SPAM,
        illustration = AfshIllustration.OnboardingSpam,
        titleRes = R.string.onboarding_spam_title,
    ),
    OnboardingPage(
        kind = OnboardingSlideKind.CALENDAR,
        illustration = AfshIllustration.OnboardingCalendar,
        titleRes = R.string.onboarding_calendar_title,
    ),
)

/** 32, then 33: becoming the SMS app, then the optional permissions. */
enum class FirstRunStep { DEFAULT_APP, PERMISSIONS }

/**
 * 32 until the app is the default SMS app; 33 while SMS access is still missing (Android 8 and 9);
 * null once only the system prompts remain, since Android 10+ grants SMS access with the SMS role.
 */
fun firstRunStep(isDefaultSmsApp: Boolean, smsPermissionsHeld: Boolean): FirstRunStep? = when {
    !isDefaultSmsApp -> FirstRunStep.DEFAULT_APP
    !smsPermissionsHeld -> FirstRunStep.PERMISSIONS
    else -> null
}

sealed interface FirstRunEvent {
    data object BecomeDefault : FirstRunEvent
    data object OpenAppInfo : FirstRunEvent
    data class SetSpamFilter(val enabled: Boolean) : FirstRunEvent
    data class SetCalendar(val calendar: CalendarSystem) : FirstRunEvent
    data object Continue : FirstRunEvent
    data object Back : FirstRunEvent
}

/** 32 · First run / default SMS and 33 · First run / permissions. Both lead into Android's own prompts. */
@Composable
fun FirstRunScreen(
    step: FirstRunStep,
    onEvent: (FirstRunEvent) -> Unit,
    modifier: Modifier = Modifier,
    restrictedSettings: RestrictedSettingsUiState = RestrictedSettingsUiState(),
    spamFilterEnabled: Boolean = true,
    calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN,
) {
    BackHandler(enabled = step == FirstRunStep.DEFAULT_APP) { onEvent(FirstRunEvent.Back) }
    ScreenStack(
        screen = step,
        depth = when (step) {
            FirstRunStep.DEFAULT_APP -> 1
            FirstRunStep.PERMISSIONS -> 2
        },
        previous = when (step) {
            FirstRunStep.DEFAULT_APP -> null
            FirstRunStep.PERMISSIONS -> FirstRunStep.DEFAULT_APP
        },
        onPop = when (step) {
            FirstRunStep.DEFAULT_APP -> null
            FirstRunStep.PERMISSIONS -> ({ onEvent(FirstRunEvent.Back) })
        },
        modifier = modifier,
    ) { current ->
        when (current) {
            FirstRunStep.DEFAULT_APP -> OnboardingTourPage(
                restrictedSettings = restrictedSettings,
                spamFilterEnabled = spamFilterEnabled,
                calendarSystem = calendarSystem,
                onEvent = onEvent,
            )
            FirstRunStep.PERMISSIONS -> PermissionsPage(onEvent)
        }
    }
}

@Composable
private fun OnboardingTourPage(
    restrictedSettings: RestrictedSettingsUiState,
    spamFilterEnabled: Boolean,
    calendarSystem: CalendarSystem,
    onEvent: (FirstRunEvent) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val pagerState = rememberPagerState(pageCount = { OnboardingPages.size })
    val scope = rememberCoroutineScope()
    var showGuideSheet by rememberSaveable { mutableStateOf(false) }
    val currentPage = pagerState.currentPage
    val isLastPage = currentPage == OnboardingPages.lastIndex

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = Afsh.spacing.lg, vertical = Afsh.spacing.lg),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        OnboardingStepHeader(
            currentPage = currentPage,
            pageCount = OnboardingPages.size,
            onSelectPage = { target -> scope.launch { pagerState.animateScrollToPage(target) } },
            onSkip = { scope.launch { pagerState.animateScrollToPage(OnboardingPages.lastIndex) } },
        )

        HorizontalPager(
            state = pagerState,
            verticalAlignment = Alignment.Top,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) { index ->
            val page = OnboardingPages[index]
            OnboardingAnchoredStage(
                illustration = page.illustration,
                title = stringResource(page.titleRes),
            ) {
                when (page.kind) {
                    OnboardingSlideKind.WELCOME -> WelcomeHighlightsCard()
                    OnboardingSlideKind.PRIVACY -> Text(
                        text = stringResource(R.string.onboarding_privacy_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = OnboardingHeadlineMaxWidth),
                    )
                    OnboardingSlideKind.SPAM -> SpamFilterToggleCard(
                        enabled = spamFilterEnabled,
                        onToggle = { onEvent(FirstRunEvent.SetSpamFilter(it)) },
                    )
                    OnboardingSlideKind.CALENDAR -> CalendarPickerRow(
                        selected = calendarSystem,
                        onSelect = { onEvent(FirstRunEvent.SetCalendar(it)) },
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Afsh.spacing.md),
            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
        ) {
            if (isLastPage) {
                AnimatedVisibility(visible = restrictedSettings.showGuide && restrictedSettings.attemptFailed) {
                    RestrictedSettingsNudge(onOpenGuide = { showGuideSheet = true })
                }
                AfshButton(
                    label = stringResource(R.string.set_as_default_sms_app),
                    onClick = { onEvent(FirstRunEvent.BecomeDefault) },
                    modifier = Modifier.fillMaxWidth(),
                    pill = true,
                )
                if (restrictedSettings.showGuide) {
                    TextAction(
                        label = stringResource(R.string.restricted_settings_help_link),
                        onClick = { showGuideSheet = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                AfshButton(
                    label = stringResource(R.string.continue_action),
                    onClick = { scope.launch { pagerState.animateScrollToPage(currentPage + 1) } },
                    modifier = Modifier.fillMaxWidth(),
                    pill = true,
                )
            }
        }
    }

    if (showGuideSheet) {
        RestrictedSettingsGuideSheet(
            initialBrand = restrictedSettings.detectedBrand,
            onOpenAppInfo = { onEvent(FirstRunEvent.OpenAppInfo) },
            onBecomeDefault = { onEvent(FirstRunEvent.BecomeDefault) },
            onDismiss = { showGuideSheet = false },
        )
    }
}

/**
 * Bottom-anchored onboarding layout: pins the headline and [supportingContent] at a fixed comfortable
 * gap above the primary button while centering the full-presence [illustration] in the open stage above,
 * and scrolls safely on short screens or large font scales.
 */
@Composable
private fun OnboardingAnchoredStage(
    illustration: AfshIllustration,
    title: String,
    supportingContent: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewportHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = viewportHeight)
                .padding(bottom = Afsh.spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Spacer(Modifier)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Afsh.spacing.sm),
                contentAlignment = Alignment.Center,
            ) {
                AfshIllustrationImage(illustration)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Afsh.spacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
            ) {
                Box(
                    modifier = Modifier.widthIn(max = OnboardingHeadlineMaxWidth),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { heading() },
                    )
                }
                supportingContent()
            }
        }
    }
}

@Composable
private fun OnboardingStepHeader(
    currentPage: Int,
    pageCount: Int,
    onSelectPage: (Int) -> Unit,
    onSkip: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.xxs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (index in 0 until pageCount) {
                val isSelected = index == currentPage
                val isCompletedOrCurrent = index <= currentPage
                val dotWidth by animateDpAsState(
                    targetValue = if (isSelected) ActiveDotWidth else InactiveDotWidth,
                    label = "onboarding_dot_width",
                )
                val slideLabel = stringResource(R.string.onboarding_step_label, index + 1, pageCount)
                Box(
                    modifier = Modifier
                        .height(DotTouchHeight)
                        .widthIn(min = DotTouchMinWidth)
                        .clip(CircleShape)
                        .semantics {
                            contentDescription = slideLabel
                            selected = isSelected
                        }
                        .clickable(role = Role.Tab) { onSelectPage(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        modifier = Modifier
                            .height(DotHeight)
                            .width(dotWidth),
                        shape = CircleShape,
                        color = if (isCompletedOrCurrent) colors.primary else colors.outlineVariant,
                    ) {}
                }
            }
        }

        if (currentPage < pageCount - 1) {
            TextAction(
                label = stringResource(R.string.onboarding_skip),
                onClick = onSkip,
            )
        } else {
            Text(
                text = stringResource(R.string.onboarding_step_label, currentPage + 1, pageCount),
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WelcomeHighlightsCard() {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceContainerLow,
        contentColor = colors.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Afsh.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
        ) {
            HighlightRow(AfshIcon.Lock, stringResource(R.string.onboarding_highlight_private))
            HighlightRow(AfshIcon.SpamShield, stringResource(R.string.onboarding_highlight_spam))
            HighlightRow(AfshIcon.Calendar, stringResource(R.string.onboarding_highlight_calendar))
        }
    }
}

@Composable
private fun HighlightRow(icon: AfshIcon, text: String) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = icon.painter(),
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(FeatureIconSize),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SpamFilterToggleCard(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceContainerLow,
        contentColor = colors.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Switch) { onToggle(!enabled) },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Afsh.spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xxs),
            ) {
                Text(
                    text = stringResource(R.string.filter_obvious_spam),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                )
                Text(
                    text = stringResource(R.string.filter_obvious_spam_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = null,
            )
        }
    }
}

@Composable
private fun CalendarPickerRow(
    selected: CalendarSystem,
    onSelect: (CalendarSystem) -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val locale = remember(context, configuration) { appLocale(context) }
    val nowMillis = remember { System.currentTimeMillis() }
    val options = remember(locale) {
        if (locale.language == "fa") {
            listOf(CalendarSystem.PERSIAN, CalendarSystem.GREGORIAN)
        } else {
            listOf(CalendarSystem.GREGORIAN, CalendarSystem.PERSIAN)
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
    ) {
        options.forEach { system ->
            val labelRes = if (system == CalendarSystem.PERSIAN) {
                R.string.onboarding_calendar_jalali
            } else {
                R.string.onboarding_calendar_gregorian
            }
            val sample = remember(system, locale, nowMillis) {
                formatShortDateWithYear(nowMillis, system, locale)
            }
            CalendarOptionCard(
                title = stringResource(labelRes),
                sample = sample,
                selected = selected == system,
                onClick = { onSelect(system) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CalendarOptionCard(
    title: String,
    sample: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) colors.secondaryContainer else colors.surfaceContainerLow,
        contentColor = if (selected) colors.onSecondaryContainer else colors.onSurface,
        border = BorderStroke(
            width = if (selected) SelectedBorderWidth else UnselectedBorderWidth,
            color = if (selected) colors.primary else colors.outlineVariant,
        ),
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Afsh.spacing.md),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xxs),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = sample,
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
                )
            }
            RadioButton(
                selected = selected,
                onClick = null,
                colors = RadioButtonDefaults.colors(
                    selectedColor = colors.primary,
                    unselectedColor = colors.outline,
                ),
            )
        }
    }
}

@Composable
private fun RestrictedSettingsNudge(onOpenGuide: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Afsh.spacing.lg, vertical = Afsh.spacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.restricted_settings_blocked_nudge),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurface,
                modifier = Modifier.weight(1f),
            )
            TextAction(
                label = stringResource(R.string.restricted_settings_blocked_action),
                onClick = onOpenGuide,
            )
        }
    }
}

@Composable
private fun PermissionsPage(onEvent: (FirstRunEvent) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = Afsh.spacing.lg, vertical = Afsh.spacing.lg),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { onEvent(FirstRunEvent.Back) }) {
                Icon(
                    painter = AfshIcon.ArrowBack.painter(),
                    contentDescription = stringResource(com.afsh.commons.R.string.back),
                    tint = colors.onSurface,
                )
            }
            Text(
                text = stringResource(R.string.onboarding_permissions_header),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            OnboardingAnchoredStage(
                illustration = AfshIllustration.OnboardingPermissions,
                title = stringResource(R.string.onboarding_permissions_title),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xxs),
                ) {
                    PermissionCard(
                        AfshIcon.Contact,
                        stringResource(R.string.contacts),
                        stringResource(R.string.contacts_permission_text),
                    )
                    PermissionCard(
                        AfshIcon.Notifications,
                        stringResource(com.afsh.commons.R.string.notifications),
                        stringResource(R.string.notifications_permission_text),
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Afsh.spacing.md),
            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AfshButton(
                label = stringResource(R.string.continue_action),
                onClick = { onEvent(FirstRunEvent.Continue) },
                modifier = Modifier.fillMaxWidth(),
                pill = true,
            )
            Text(
                text = stringResource(R.string.permissions_later),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PermissionCard(icon: AfshIcon, title: String, detail: String) {
    val colors = MaterialTheme.colorScheme
    Card(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow, contentColor = colors.onSurface),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Afsh.spacing.lg, vertical = Afsh.spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer,
                modifier = Modifier.size(PermissionTileSize),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        icon.painter(),
                        contentDescription = null,
                        modifier = Modifier.size(PermissionIconSize),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xxs),
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}
