package com.afsh.messages.ui.firstrun

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.afsh.messages.R
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.components.AfshButton
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.AfshIllustration
import com.afsh.messages.ui.components.AfshIllustrationImage
import com.afsh.messages.ui.components.PageContentPadding
import com.afsh.messages.ui.components.PageScaffold
import com.afsh.messages.ui.components.ScreenStack
import com.afsh.messages.ui.components.TextAction
import kotlinx.coroutines.launch

private val OnboardingIllustrationSize = 216.dp
private val OnboardingSlideMinHeight = 368.dp
private val ActiveDotWidth = 24.dp
private val InactiveDotWidth = 8.dp
private val DotHeight = 6.dp
private val DotTouchHeight = 48.dp
private val DotTouchMinWidth = 28.dp
private val PermissionTileSize = 48.dp
private val PermissionIconSize = 24.dp

/** One slide in the first-run onboarding tour (see `docs/illustrations.md`). */
@Immutable
internal data class OnboardingPage(
    val illustration: AfshIllustration,
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int,
)

internal val OnboardingPages = listOf(
    OnboardingPage(
        illustration = AfshIllustration.OnboardingWelcome,
        titleRes = R.string.welcome_statement,
        bodyRes = R.string.welcome_text,
    ),
    OnboardingPage(
        illustration = AfshIllustration.OnboardingSpam,
        titleRes = R.string.onboarding_spam_title,
        bodyRes = R.string.onboarding_spam_text,
    ),
    OnboardingPage(
        illustration = AfshIllustration.OnboardingCalendar,
        titleRes = R.string.onboarding_calendar_title,
        bodyRes = R.string.onboarding_calendar_text,
    ),
    OnboardingPage(
        illustration = AfshIllustration.OnboardingPrivacy,
        titleRes = R.string.onboarding_privacy_title,
        bodyRes = R.string.onboarding_privacy_text,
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
            FirstRunStep.DEFAULT_APP -> DefaultAppPage(restrictedSettings, onEvent, Modifier)
            FirstRunStep.PERMISSIONS -> PermissionsPage(onEvent, Modifier)
        }
    }
}

@Composable
private fun DefaultAppPage(
    restrictedSettings: RestrictedSettingsUiState,
    onEvent: (FirstRunEvent) -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val pagerState = rememberPagerState(pageCount = { OnboardingPages.size })
    val scope = rememberCoroutineScope()
    var showGuideSheet by rememberSaveable { mutableStateOf(false) }

    PageScaffold(
        title = stringResource(R.string.welcome_title),
        modifier = modifier,
    ) {
        PageColumn {
            Card(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = colors.surfaceContainerLow,
                    contentColor = colors.onSurface,
                ),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = Afsh.spacing.xxl, bottom = Afsh.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    HorizontalPager(
                        state = pagerState,
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier.fillMaxWidth(),
                    ) { index ->
                        val page = OnboardingPages[index]
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = OnboardingSlideMinHeight)
                                .padding(horizontal = Afsh.spacing.xl),
                            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            AfshIllustrationImage(
                                illustration = page.illustration,
                                modifier = Modifier.size(OnboardingIllustrationSize),
                            )
                            Spacer(Modifier.height(Afsh.spacing.md))
                            Text(
                                stringResource(page.titleRes),
                                style = MaterialTheme.typography.headlineSmall,
                                color = colors.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { heading() },
                            )
                            Text(
                                stringResource(page.bodyRes),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.xxs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OnboardingPages.indices.forEach { index ->
                            val isSelected = pagerState.currentPage == index
                            val dotWidth by animateDpAsState(
                                targetValue = if (isSelected) ActiveDotWidth else InactiveDotWidth,
                                label = "onboarding_dot_width",
                            )
                            val slideLabel = stringResource(
                                R.string.onboarding_slide_description,
                                index + 1,
                                OnboardingPages.size,
                            )
                            Box(
                                modifier = Modifier
                                    .height(DotTouchHeight)
                                    .widthIn(min = DotTouchMinWidth)
                                    .clip(CircleShape)
                                    .semantics {
                                        contentDescription = slideLabel
                                        selected = isSelected
                                    }
                                    .clickable(role = Role.Tab) {
                                        scope.launch { pagerState.animateScrollToPage(index) }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .height(DotHeight)
                                        .width(dotWidth),
                                    shape = CircleShape,
                                    color = if (isSelected) colors.primary else colors.outlineVariant,
                                ) {}
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = restrictedSettings.showGuide && restrictedSettings.attemptFailed) {
                RestrictedSettingsNudge(onOpenGuide = { showGuideSheet = true })
            }

            AfshButton(
                stringResource(R.string.set_as_default_sms_app),
                onClick = { onEvent(FirstRunEvent.BecomeDefault) },
                modifier = Modifier.fillMaxWidth(),
            )

            if (restrictedSettings.showGuide) {
                TextAction(
                    label = stringResource(R.string.restricted_settings_help_link),
                    onClick = { showGuideSheet = true },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Text(
                stringResource(R.string.why_default_sms_app),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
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
private fun PermissionsPage(onEvent: (FirstRunEvent) -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    PageScaffold(
        title = stringResource(R.string.make_it_work),
        subtitle = stringResource(R.string.make_it_work_subtitle),
        onBack = { onEvent(FirstRunEvent.Back) },
        modifier = modifier,
    ) {
        PageColumn {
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
            AfshButton(
                stringResource(R.string.continue_action),
                onClick = { onEvent(FirstRunEvent.Continue) },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                stringResource(R.string.permissions_later),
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

@Composable
private fun PageColumn(content: @Composable () -> Unit) {
    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(PageContentPadding),
        verticalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
    ) { content() }
}
