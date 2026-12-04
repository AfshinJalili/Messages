package com.afsh.messages.ui.firstrun

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.afsh.messages.R
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.components.AfshButton
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.AfshSheet
import com.afsh.messages.ui.components.TextAction
import kotlinx.coroutines.launch

private const val MENU_REVEAL_MS = 400
private const val PIN_DOT_COUNT = 4
private const val PIN_DOT_FILLED = 3

private val BrandTabMinHeight = 40.dp
private val DiagramMinHeight = 144.dp
private val StepPageMinHeight = 316.dp
private val AppBadgeSize = 40.dp
private val AppBadgeIconSize = 20.dp
private val PickerBadgeSize = 36.dp
private val DiagramIconSize = 24.dp
private val UnlockCircleSize = 56.dp
private val UnlockIconSize = 28.dp
private val PinDotSize = 10.dp
private val ToggleTrackWidth = 34.dp
private val ToggleTrackHeight = 20.dp
private val ToggleKnobSize = 14.dp
private val RadioOuterSize = 22.dp
private val RadioInnerSize = 11.dp
private val DotActiveWidth = 24.dp
private val DotInactiveSize = 8.dp
private val DotTouchHeight = 48.dp
private val DotTouchMinWidth = 28.dp
private val BorderThin = 1.dp
private val RingWidth = 2.dp

/** Ordered steps in the Android 13+ Restricted Settings unlock walkthrough. */
private enum class GuideStep {
    APP_INFO,
    CONFIRM,
    SELECT_DEFAULT,
}

/**
 * Minimal 3-step bottom sheet helping Android 13+ users unlock Restricted Settings for sideloaded
 * installs so they can set Messages as the default SMS app.
 */
@Composable
fun RestrictedSettingsGuideSheet(
    initialBrand: RestrictedSettingsBrand,
    onOpenAppInfo: () -> Unit,
    onBecomeDefault: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val spacing = Afsh.spacing
    val steps = GuideStep.entries
    var selectedBrand by rememberSaveable(initialBrand) { mutableStateOf(initialBrand) }
    var showMissingMenuHint by rememberSaveable { mutableStateOf(false) }
    val pagerState = rememberPagerState(pageCount = { steps.size })
    val scope = rememberCoroutineScope()
    val currentStep = steps[pagerState.currentPage]

    AfshSheet(
        title = stringResource(R.string.restricted_settings_sheet_title),
        onDismiss = onDismiss,
        modifier = modifier,
    ) {
        val sheet = this

        BrandSegmentedTabs(
            selected = selectedBrand,
            onSelect = {
                selectedBrand = it
                showMissingMenuHint = false
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.xxl),
        )

        Spacer(Modifier.height(spacing.xl))

        HorizontalPager(
            state = pagerState,
            verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            GuideStepPage(
                brand = selectedBrand,
                step = steps[page],
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StepPageMinHeight)
                    .padding(horizontal = spacing.xxl),
            )
        }

        Spacer(Modifier.height(spacing.md))

        PagerControls(
            currentPage = pagerState.currentPage,
            pageCount = steps.size,
            onSelectPage = { target -> scope.launch { pagerState.animateScrollToPage(target) } },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.lg),
        )

        Spacer(Modifier.height(spacing.md))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            val isFinalStep = currentStep == GuideStep.SELECT_DEFAULT
            AfshButton(
                label = stringResource(
                    if (isFinalStep) R.string.set_as_default_sms_app else R.string.restricted_settings_open_app_info,
                ),
                onClick = {
                    if (isFinalStep) {
                        sheet.dismissThen(onBecomeDefault)
                    } else {
                        onOpenAppInfo()
                        val next = (pagerState.currentPage + 1).coerceAtMost(steps.lastIndex)
                        scope.launch { pagerState.animateScrollToPage(next) }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            TextAction(
                label = stringResource(R.string.restricted_settings_missing_menu_link),
                onClick = { showMissingMenuHint = !showMissingMenuHint },
                modifier = Modifier.fillMaxWidth(),
            )

            AnimatedVisibility(visible = showMissingMenuHint) {
                Surface(
                    color = colors.secondaryContainer,
                    contentColor = colors.onSecondaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.restricted_settings_missing_menu_hint),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.md),
                    )
                }
            }
        }
    }
}

@Composable
private fun BrandSegmentedTabs(
    selected: RestrictedSettingsBrand,
    onSelect: (RestrictedSettingsBrand) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val spacing = Afsh.spacing
    Surface(
        color = colors.surfaceContainerLow,
        shape = CircleShape,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RestrictedSettingsBrand.entries.forEach { brand ->
                val isSelected = brand == selected
                Surface(
                    color = if (isSelected) colors.secondaryContainer else Afsh.colors.transparent,
                    contentColor = if (isSelected) colors.onSecondaryContainer else colors.onSurfaceVariant,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = BrandTabMinHeight)
                        .clip(CircleShape)
                        .semantics { this.selected = isSelected }
                        .clickable(role = Role.Tab) { onSelect(brand) },
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.sm),
                    ) {
                        Text(
                            text = stringResource(brand.labelRes()),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideStepPage(
    brand: RestrictedSettingsBrand,
    step: GuideStep,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val spacing = Afsh.spacing
    val fixedDiagramDensity = Density(density = LocalDensity.current.density, fontScale = 1f)
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.xxl),
    ) {
        // Lock fontScale to 1f inside the visual mockups so they hold exact illustration
        // proportions at every user font-size setting while still respecting theme and RTL.
        CompositionLocalProvider(LocalDensity provides fixedDiagramDensity) {
            Surface(
                color = colors.surfaceContainerLow,
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = DiagramMinHeight),
            ) {
                when (step) {
                    GuideStep.APP_INFO -> AppInfoFlatDiagram(brand)
                    GuideStep.CONFIRM -> BiometricFlatDiagram()
                    GuideStep.SELECT_DEFAULT -> DefaultSmsFlatDiagram()
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Text(
                text = stringResource(step.headingRes(brand)),
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(step.bodyRes(brand)),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun AppInfoFlatDiagram(brand: RestrictedSettingsBrand) {
    val colors = MaterialTheme.colorScheme
    val spacing = Afsh.spacing
    // Finite one-shot reveal so the visual settles with zero ongoing frame clock (check_battery.py).
    val reveal = remember(brand) { Animatable(0f) }
    LaunchedEffect(brand) {
        reveal.animateTo(1f, tween(durationMillis = MENU_REVEAL_MS))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = AfshIcon.ArrowBack.painter(),
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(DiagramIconSize),
                )
                Text(
                    text = stringResource(R.string.restricted_settings_visual_app_info),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(spacing.sm))
            if (brand == RestrictedSettingsBrand.XIAOMI) {
                Icon(
                    painter = AfshIcon.More.painter(),
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(DiagramIconSize),
                )
            } else {
                Surface(
                    shape = CircleShape,
                    color = Afsh.colors.selected.container,
                    contentColor = colors.primary,
                    border = BorderStroke(RingWidth, colors.primary),
                    modifier = Modifier.size(AppBadgeSize),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = AfshIcon.More.painter(),
                            contentDescription = null,
                            modifier = Modifier.size(DiagramIconSize),
                        )
                    }
                }
            }
        }

        if (brand == RestrictedSettingsBrand.XIAOMI) {
            Surface(
                color = colors.surfaceContainerHighest,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(BorderThin, colors.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = spacing.xs),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.sm),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.restricted_settings_visual_allow),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(spacing.sm))
                    Surface(
                        shape = CircleShape,
                        color = colors.primary,
                        modifier = Modifier
                            .width(ToggleTrackWidth)
                            .height(ToggleTrackHeight),
                    ) {
                        Box(
                            contentAlignment = Alignment.CenterEnd,
                            modifier = Modifier.padding(spacing.xxs),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = colors.onPrimary,
                                modifier = Modifier.size(ToggleKnobSize),
                            ) {}
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                // Place the 3-dot popup menu aligned under the overflow icon above the app row
                // so long app titles ("Messages Nightly") and the menu item never crowd each other.
                Surface(
                    color = colors.surfaceContainerHighest,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(BorderThin, colors.outlineVariant),
                    modifier = Modifier
                        .align(Alignment.End)
                        .graphicsLayer {
                            val settled = reveal.value
                            alpha = settled
                            scaleX = 0.94f + (0.06f * settled)
                            scaleY = 0.94f + (0.06f * settled)
                        },
                ) {
                    Text(
                        text = stringResource(R.string.restricted_settings_visual_allow),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.sm),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.primary,
                        contentColor = colors.onPrimary,
                        modifier = Modifier.size(AppBadgeSize),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = AfshIcon.Conversations.painter(),
                                contentDescription = null,
                                modifier = Modifier.size(AppBadgeIconSize),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_launcher_name),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.restricted_settings_visual_installed),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BiometricFlatDiagram() {
    val colors = MaterialTheme.colorScheme
    val spacing = Afsh.spacing
    val scale = remember { Animatable(0.92f) }
    LaunchedEffect(Unit) {
        scale.animateTo(
            1f,
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Surface(
            shape = CircleShape,
            color = Afsh.colors.selected.container,
            contentColor = colors.primary,
            modifier = Modifier
                .size(UnlockCircleSize)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = AfshIcon.Lock.painter(),
                    contentDescription = null,
                    modifier = Modifier.size(UnlockIconSize),
                )
            }
        }
        Text(
            text = stringResource(R.string.restricted_settings_visual_biometric),
            style = MaterialTheme.typography.titleSmall,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier.padding(top = spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(PIN_DOT_COUNT) { index ->
                Surface(
                    shape = CircleShape,
                    color = if (index < PIN_DOT_FILLED) colors.primary else colors.outlineVariant,
                    modifier = Modifier.size(PinDotSize),
                ) {}
            }
        }
    }
}

@Composable
private fun DefaultSmsFlatDiagram() {
    val colors = MaterialTheme.colorScheme
    val spacing = Afsh.spacing
    val dotScale = remember { Animatable(0.5f) }
    LaunchedEffect(Unit) {
        dotScale.animateTo(
            1f,
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        Surface(
            color = colors.secondaryContainer,
            contentColor = colors.onSecondaryContainer,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.lg, vertical = spacing.md),
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.primary,
                        contentColor = colors.onPrimary,
                        modifier = Modifier.size(PickerBadgeSize),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = AfshIcon.Conversations.painter(),
                                contentDescription = null,
                                modifier = Modifier.size(AppBadgeIconSize),
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.app_launcher_name),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = Afsh.colors.transparent,
                    border = BorderStroke(RingWidth, colors.primary),
                    modifier = Modifier.size(RadioOuterSize),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Surface(
                            shape = CircleShape,
                            color = colors.primary,
                            modifier = Modifier
                                .size(RadioInnerSize)
                                .graphicsLayer {
                                    scaleX = dotScale.value
                                    scaleY = dotScale.value
                                },
                        ) {}
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.lg, vertical = spacing.md),
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.surfaceContainerHigh,
                    contentColor = colors.onSurfaceVariant,
                    modifier = Modifier.size(PickerBadgeSize),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = AfshIcon.Message.painter(),
                            contentDescription = null,
                            modifier = Modifier.size(AppBadgeIconSize),
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.restricted_settings_visual_other_sms),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                shape = CircleShape,
                color = Afsh.colors.transparent,
                border = BorderStroke(RingWidth, colors.outline),
                modifier = Modifier.size(RadioOuterSize),
            ) {}
        }
    }
}

@Composable
private fun PagerControls(
    currentPage: Int,
    pageCount: Int,
    onSelectPage: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val spacing = Afsh.spacing
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = { onSelectPage(currentPage - 1) },
            enabled = currentPage > 0,
        ) {
            Icon(
                painter = AfshIcon.ChevronBack.painter(),
                contentDescription = stringResource(R.string.restricted_settings_prev_step),
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(pageCount) { index ->
                val isSelected = index == currentPage
                val width by animateDpAsState(
                    targetValue = if (isSelected) DotActiveWidth else DotInactiveSize,
                    label = "pager_dot_width",
                )
                val stepLabel = stringResource(
                    R.string.restricted_settings_step_description,
                    index + 1,
                    pageCount,
                )
                Box(
                    modifier = Modifier
                        .height(DotTouchHeight)
                        .widthIn(min = DotTouchMinWidth)
                        .clip(CircleShape)
                        .semantics {
                            contentDescription = stepLabel
                            selected = isSelected
                        }
                        .clickable(role = Role.Tab) { onSelectPage(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        modifier = Modifier
                            .height(DotInactiveSize)
                            .width(width),
                        shape = CircleShape,
                        color = if (isSelected) colors.primary else colors.outlineVariant,
                    ) {}
                }
            }
        }

        IconButton(
            onClick = { onSelectPage(currentPage + 1) },
            enabled = currentPage < pageCount - 1,
        ) {
            Icon(
                painter = AfshIcon.ChevronForward.painter(),
                contentDescription = stringResource(R.string.restricted_settings_next_step),
            )
        }
    }
}

@StringRes
private fun RestrictedSettingsBrand.labelRes(): Int = when (this) {
    RestrictedSettingsBrand.SAMSUNG -> R.string.restricted_settings_brand_samsung
    RestrictedSettingsBrand.XIAOMI -> R.string.restricted_settings_brand_xiaomi
    RestrictedSettingsBrand.OTHER -> R.string.restricted_settings_brand_other
}

@StringRes
private fun GuideStep.headingRes(brand: RestrictedSettingsBrand): Int = when (this) {
    GuideStep.APP_INFO -> when (brand) {
        RestrictedSettingsBrand.SAMSUNG -> R.string.restricted_settings_step1_samsung_title
        RestrictedSettingsBrand.XIAOMI -> R.string.restricted_settings_step1_xiaomi_title
        RestrictedSettingsBrand.OTHER -> R.string.restricted_settings_step1_other_title
    }
    GuideStep.CONFIRM -> R.string.restricted_settings_step2_title
    GuideStep.SELECT_DEFAULT -> R.string.restricted_settings_step3_title
}

@StringRes
private fun GuideStep.bodyRes(brand: RestrictedSettingsBrand): Int = when (this) {
    GuideStep.APP_INFO -> when (brand) {
        RestrictedSettingsBrand.SAMSUNG -> R.string.restricted_settings_step1_samsung_body
        RestrictedSettingsBrand.XIAOMI -> R.string.restricted_settings_step1_xiaomi_body
        RestrictedSettingsBrand.OTHER -> R.string.restricted_settings_step1_other_body
    }
    GuideStep.CONFIRM -> R.string.restricted_settings_step2_body
    GuideStep.SELECT_DEFAULT -> R.string.restricted_settings_step3_body
}
