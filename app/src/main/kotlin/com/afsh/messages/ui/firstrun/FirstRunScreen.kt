package com.afsh.messages.ui.firstrun

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
import kotlinx.coroutines.launch

private val OnboardingIllustrationSize = 216.dp
private val ActiveDotWidth = 22.dp
private val DotHeight = 8.dp
private val PermissionIconSize = 25.dp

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
    data object Continue : FirstRunEvent
    data object Back : FirstRunEvent
}

/** 32 · First run / default SMS and 33 · First run / permissions. Both lead into Android's own prompts. */
@Composable
fun FirstRunScreen(step: FirstRunStep, onEvent: (FirstRunEvent) -> Unit, modifier: Modifier = Modifier) {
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
            FirstRunStep.DEFAULT_APP -> DefaultAppPage(onEvent, Modifier)
            FirstRunStep.PERMISSIONS -> PermissionsPage(onEvent, Modifier)
        }
    }
}

@Composable
private fun DefaultAppPage(onEvent: (FirstRunEvent) -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val pagerState = rememberPagerState(pageCount = { OnboardingPages.size })
    val scope = rememberCoroutineScope()
    PageScaffold(
        title = stringResource(R.string.welcome_title),
        modifier = modifier,
    ) {
        PageColumn {
            Card(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(
                    containerColor = colors.secondaryContainer,
                    contentColor = colors.onSecondaryContainer,
                ),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = Afsh.spacing.xl),
                    verticalArrangement = Arrangement.spacedBy(Afsh.spacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxWidth(),
                    ) { index ->
                        val page = OnboardingPages[index]
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Afsh.spacing.xl),
                            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            AfshIllustrationImage(
                                illustration = page.illustration,
                                modifier = Modifier.size(OnboardingIllustrationSize),
                            )
                            Text(
                                stringResource(page.titleRes),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = MaterialTheme.typography.headlineSmall.fontSize,
                                    fontWeight = FontWeight.ExtraBold,
                                ),
                                color = colors.onSecondaryContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { heading() },
                            )
                            Text(
                                stringResource(page.bodyRes),
                                style = MaterialTheme.typography.bodyMedium,
                                color = Afsh.colors.onSecondaryContainerVariant,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OnboardingPages.indices.forEach { index ->
                            val selected = pagerState.currentPage == index
                            Surface(
                                modifier = Modifier
                                    .size(width = if (selected) ActiveDotWidth else DotHeight, height = DotHeight)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Tab) {
                                        scope.launch { pagerState.animateScrollToPage(index) }
                                    },
                                shape = CircleShape,
                                color = if (selected) colors.primary else colors.outlineVariant,
                            ) {}
                        }
                    }
                }
            }
            AfshButton(
                stringResource(R.string.set_as_default_sms_app),
                onClick = { onEvent(FirstRunEvent.BecomeDefault) },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(stringResource(R.string.why_default_sms_app), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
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
            PermissionCard(AfshIcon.Contact, stringResource(R.string.contacts), stringResource(R.string.contacts_permission_text))
            PermissionCard(
                AfshIcon.Notifications,
                stringResource(com.afsh.commons.R.string.notifications),
                stringResource(R.string.notifications_permission_text),
            )
            AfshButton(
                stringResource(R.string.continue_action),
                onClick = { onEvent(FirstRunEvent.Continue) },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(stringResource(R.string.permissions_later), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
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
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer, contentColor = colors.onSurface),
    ) {
        Column(
            Modifier.padding(Afsh.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
        ) {
            Icon(icon.painter(), contentDescription = null, tint = colors.primary, modifier = Modifier.size(PermissionIconSize))
            Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = colors.onSurface)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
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
