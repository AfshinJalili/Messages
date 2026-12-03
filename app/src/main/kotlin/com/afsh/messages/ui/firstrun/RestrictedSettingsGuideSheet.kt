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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.afsh.messages.R
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.components.AfshButton
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.AfshSheet
import com.afsh.messages.ui.components.TextAction
import kotlinx.coroutines.launch

private const val MENU_REVEAL_MS = 450

private val StageHeight = 212.dp
private val StepPageMinHeight = 328.dp
private val FooterHintSlotMinHeight = 48.dp
private val MacroCardWidth = 280.dp
private val MacroVisualMinHeight = 148.dp
private val MacroDotsSize = 32.dp
private val MacroIconSize = 18.dp
private val MacroAvatarSize = 34.dp
private val GhostLineHeight = 7.dp
private val GhostLineLong = 112.dp
private val GhostLineShort = 68.dp
private val ToggleTrackWidth = 34.dp
private val ToggleTrackHeight = 20.dp
private val ToggleKnobSize = 14.dp
private val UnlockCircleSize = 76.dp
private val UnlockIconSize = 34.dp
private val RadioOuterSize = 18.dp
private val RadioInnerSize = 9.dp
private val DotActiveWidth = 22.dp
private val DotInactiveSize = 7.dp
private val DotTouchHeight = 48.dp
private val DotTouchMinWidth = 28.dp
private val BorderThin = 1.dp
private val RadioBorderWidth = 2.dp
private val CardElevation = 4.dp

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
        BrandTabs(
            selected = selectedBrand,
            onSelect = {
                selectedBrand = it
                showMissingMenuHint = false
            },
        )

        Spacer(Modifier.height(spacing.lg))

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
                .padding(horizontal = spacing.xxl),
        )

        Spacer(Modifier.height(spacing.lg))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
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

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = FooterHintSlotMinHeight),
                contentAlignment = Alignment.TopCenter,
            ) {
                if (currentStep == GuideStep.APP_INFO) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        TextAction(
                            label = stringResource(R.string.restricted_settings_missing_menu_link),
                            onClick = { showMissingMenuHint = !showMissingMenuHint },
                        )
                        AnimatedVisibility(visible = showMissingMenuHint) {
                            Text(
                                text = stringResource(R.string.restricted_settings_missing_menu_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrandTabs(
    selected: RestrictedSettingsBrand,
    onSelect: (RestrictedSettingsBrand) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val brands = RestrictedSettingsBrand.entries
    TabRow(
        selectedTabIndex = brands.indexOf(selected),
        containerColor = colors.surfaceContainer,
        contentColor = colors.primary,
        divider = { HorizontalDivider(color = colors.outlineVariant) },
    ) {
        brands.forEach { brand ->
            Tab(
                selected = brand == selected,
                onClick = { onSelect(brand) },
                text = {
                    Text(
                        text = stringResource(brand.labelRes()),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                selectedContentColor = colors.primary,
                unselectedContentColor = colors.onSurfaceVariant,
            )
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
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Surface(
            color = colors.surfaceContainerHigh,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier
                .fillMaxWidth()
                .height(StageHeight),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(spacing.lg)) {
                when (step) {
                    GuideStep.APP_INFO -> AppInfoMacroVisual(brand)
                    GuideStep.CONFIRM -> BiometricConfirmVisual()
                    GuideStep.SELECT_DEFAULT -> DefaultSmsPickerVisual()
                }
            }
        }

        Text(
            text = stringResource(step.headingRes(brand)),
            style = MaterialTheme.typography.titleMedium,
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

@Composable
private fun AppInfoMacroVisual(brand: RestrictedSettingsBrand) {
    val colors = MaterialTheme.colorScheme
    val spacing = Afsh.spacing
    // Finite one-shot reveal so the visual settles with zero ongoing frame clock (check_battery.py).
    val reveal = remember(brand) { Animatable(0f) }
    LaunchedEffect(brand) {
        reveal.animateTo(1f, tween(durationMillis = MENU_REVEAL_MS))
    }

    val boxModifier = if (brand == RestrictedSettingsBrand.XIAOMI) {
        Modifier.width(MacroCardWidth)
    } else {
        Modifier
            .width(MacroCardWidth)
            .heightIn(min = MacroVisualMinHeight)
    }

    Box(modifier = boxModifier, contentAlignment = Alignment.TopCenter) {
        Surface(
            color = colors.surface,
            shape = MaterialTheme.shapes.medium,
            shadowElevation = CardElevation,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(spacing.lg),
                verticalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.restricted_settings_visual_app_info),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurface,
                    )
                    if (brand == RestrictedSettingsBrand.XIAOMI) {
                        Icon(
                            painter = AfshIcon.More.painter(),
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(MacroIconSize),
                        )
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = Afsh.colors.selected.container,
                            contentColor = Afsh.colors.selected.content,
                            border = BorderStroke(RadioBorderWidth, colors.primary),
                            modifier = Modifier.size(MacroDotsSize),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = AfshIcon.More.painter(),
                                    contentDescription = null,
                                    modifier = Modifier.size(MacroIconSize),
                                )
                            }
                        }
                    }
                }

                if (brand == RestrictedSettingsBrand.XIAOMI) {
                    Surface(
                        color = Afsh.colors.selected.container,
                        contentColor = Afsh.colors.selected.content,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.md),
                    ) {
                        Surface(
                            color = colors.secondaryContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.size(MacroAvatarSize),
                        ) {}
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                            Surface(
                                color = colors.outlineVariant,
                                shape = CircleShape,
                                modifier = Modifier
                                    .width(GhostLineLong)
                                    .height(GhostLineHeight),
                            ) {}
                            Surface(
                                color = colors.surfaceContainerHigh,
                                shape = CircleShape,
                                modifier = Modifier
                                    .width(GhostLineShort)
                                    .height(GhostLineHeight),
                            ) {}
                        }
                    }
                }
            }
        }

        if (brand != RestrictedSettingsBrand.XIAOMI) {
            Surface(
                color = colors.surface,
                shape = MaterialTheme.shapes.small,
                shadowElevation = CardElevation,
                border = BorderStroke(BorderThin, colors.outlineVariant),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = spacing.sm)
                    .graphicsLayer {
                        val settled = reveal.value
                        alpha = settled
                        scaleX = 0.94f + (0.06f * settled)
                        scaleY = 0.94f + (0.06f * settled)
                    },
            ) {
                Surface(
                    color = Afsh.colors.selected.container,
                    contentColor = Afsh.colors.selected.content,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.padding(spacing.xs),
                ) {
                    Text(
                        text = stringResource(R.string.restricted_settings_visual_allow),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.sm),
                    )
                }
            }
        }
    }
}

@Composable
private fun BiometricConfirmVisual() {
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
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DefaultSmsPickerVisual() {
    val colors = MaterialTheme.colorScheme
    val spacing = Afsh.spacing
    val dotScale = remember { Animatable(0.5f) }
    LaunchedEffect(Unit) {
        dotScale.animateTo(
            1f,
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        )
    }

    Surface(
        color = colors.surface,
        shape = MaterialTheme.shapes.medium,
        shadowElevation = CardElevation,
        modifier = Modifier.width(MacroCardWidth),
    ) {
        Column(
            modifier = Modifier.padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Surface(
                color = Afsh.colors.selected.container,
                contentColor = Afsh.colors.selected.content,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.sm),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.app_launcher_name),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Surface(
                        shape = CircleShape,
                        color = Afsh.colors.transparent,
                        border = BorderStroke(RadioBorderWidth, colors.primary),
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
                    .padding(horizontal = spacing.md, vertical = spacing.sm),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.restricted_settings_visual_other_sms),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Surface(
                    shape = CircleShape,
                    color = Afsh.colors.transparent,
                    border = BorderStroke(RadioBorderWidth, colors.outlineVariant),
                    modifier = Modifier.size(RadioOuterSize),
                ) {}
            }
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
        horizontalArrangement = Arrangement.Center,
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
            modifier = Modifier.padding(horizontal = spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(spacing.xxs),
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
