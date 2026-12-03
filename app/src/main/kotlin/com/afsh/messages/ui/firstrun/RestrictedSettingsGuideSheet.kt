package com.afsh.messages.ui.firstrun

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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

private const val STEP_COUNT = 3
private const val STEP_APP_INFO = 0
private const val STEP_CONFIRM = 1
private const val STEP_SELECT_DEFAULT = 2

private val StageHeight = 196.dp
private val MacroCardWidth = 256.dp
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
private val BorderThin = 1.dp
private val RadioBorderWidth = 2.dp
private val CardElevation = 4.dp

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
    var selectedBrand by rememberSaveable(initialBrand) { mutableStateOf(initialBrand) }
    var showMissingMenuHint by rememberSaveable { mutableStateOf(false) }
    val pagerState = rememberPagerState(pageCount = { STEP_COUNT })
    val scope = rememberCoroutineScope()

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
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            GuideStepPage(
                brand = selectedBrand,
                step = page,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.xxl),
            )
        }

        Spacer(Modifier.height(spacing.md))

        PagerControls(
            currentPage = pagerState.currentPage,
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
            val isFinalStep = pagerState.currentPage == STEP_SELECT_DEFAULT
            AfshButton(
                label = stringResource(
                    if (isFinalStep) R.string.set_as_default_sms_app else R.string.restricted_settings_open_app_info,
                ),
                onClick = {
                    if (isFinalStep) {
                        sheet.dismissThen(onBecomeDefault)
                    } else {
                        onOpenAppInfo()
                        val next = (pagerState.currentPage + 1).coerceAtMost(STEP_SELECT_DEFAULT)
                        scope.launch { pagerState.animateScrollToPage(next) }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            if (pagerState.currentPage == STEP_APP_INFO) {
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
    step: Int,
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
                    STEP_APP_INFO -> AppInfoMacroVisual(brand)
                    STEP_CONFIRM -> BiometricConfirmVisual()
                    else -> DefaultSmsPickerVisual()
                }
            }
        }

        Text(
            text = stringResource(stepHeadingRes(brand, step)),
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
        )

        Text(
            text = stringResource(stepBodyRes(brand, step)),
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
    val transition = rememberInfiniteTransition(label = "app_info_visual")
    val pulseScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.38f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1400), RepeatMode.Restart),
        label = "pulse_scale",
    )
    val pulseAlpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1400), RepeatMode.Restart),
        label = "pulse_alpha",
    )
    val menuProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1800), RepeatMode.Reverse),
        label = "menu_progress",
    )

    Box(modifier = Modifier.width(MacroCardWidth)) {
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
                        Box(contentAlignment = Alignment.Center) {
                            Surface(
                                shape = CircleShape,
                                color = Afsh.colors.transparent,
                                border = BorderStroke(RadioBorderWidth, colors.primary),
                                modifier = Modifier
                                    .size(MacroDotsSize)
                                    .graphicsLayer {
                                        scaleX = pulseScale
                                        scaleY = pulseScale
                                        alpha = pulseAlpha
                                    },
                            ) {}
                            Surface(
                                shape = CircleShape,
                                color = Afsh.colors.selected.container,
                                contentColor = Afsh.colors.selected.content,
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
                                maxLines = 1,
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
                            Box(
                                modifier = Modifier
                                    .width(GhostLineLong)
                                    .height(GhostLineHeight)
                                    .clip(CircleShape)
                                    .background(colors.outlineVariant),
                            )
                            Box(
                                modifier = Modifier
                                    .width(GhostLineShort)
                                    .height(GhostLineHeight)
                                    .clip(CircleShape)
                                    .background(colors.surfaceContainerHigh),
                            )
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
                    .padding(top = spacing.xxxl, end = spacing.sm)
                    .graphicsLayer {
                        val settled = (menuProgress * 2f).coerceIn(0f, 1f)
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
    val transition = rememberInfiniteTransition(label = "unlock_visual")
    val scale by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1200), RepeatMode.Reverse),
        label = "unlock_scale",
    )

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
                    scaleX = scale
                    scaleY = scale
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
    val transition = rememberInfiniteTransition(label = "picker_visual")
    val dotScale by transition.animateFloat(
        initialValue = 0.65f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1000), RepeatMode.Reverse),
        label = "radio_scale",
    )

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
                                        scaleX = dotScale
                                        scaleY = dotScale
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
            modifier = Modifier.padding(horizontal = spacing.md),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(STEP_COUNT) { index ->
                val selected = index == currentPage
                val width by animateDpAsState(
                    targetValue = if (selected) DotActiveWidth else DotInactiveSize,
                    label = "pager_dot_width",
                )
                Box(
                    modifier = Modifier
                        .height(DotInactiveSize)
                        .width(width)
                        .clip(CircleShape)
                        .background(if (selected) colors.primary else colors.outlineVariant)
                        .clickable(role = Role.Tab) { onSelectPage(index) },
                )
            }
        }

        IconButton(
            onClick = { onSelectPage(currentPage + 1) },
            enabled = currentPage < STEP_COUNT - 1,
        ) {
            Icon(
                painter = AfshIcon.ChevronForward.painter(),
                contentDescription = stringResource(R.string.restricted_settings_next_step),
            )
        }
    }
}

private fun RestrictedSettingsBrand.labelRes(): Int = when (this) {
    RestrictedSettingsBrand.SAMSUNG -> R.string.restricted_settings_brand_samsung
    RestrictedSettingsBrand.XIAOMI -> R.string.restricted_settings_brand_xiaomi
    RestrictedSettingsBrand.OTHER -> R.string.restricted_settings_brand_other
}

private fun stepHeadingRes(brand: RestrictedSettingsBrand, step: Int): Int = when (step) {
    STEP_APP_INFO -> when (brand) {
        RestrictedSettingsBrand.SAMSUNG -> R.string.restricted_settings_step1_samsung_title
        RestrictedSettingsBrand.XIAOMI -> R.string.restricted_settings_step1_xiaomi_title
        RestrictedSettingsBrand.OTHER -> R.string.restricted_settings_step1_other_title
    }
    STEP_CONFIRM -> R.string.restricted_settings_step2_title
    else -> R.string.restricted_settings_step3_title
}

private fun stepBodyRes(brand: RestrictedSettingsBrand, step: Int): Int = when (step) {
    STEP_APP_INFO -> when (brand) {
        RestrictedSettingsBrand.SAMSUNG -> R.string.restricted_settings_step1_samsung_body
        RestrictedSettingsBrand.XIAOMI -> R.string.restricted_settings_step1_xiaomi_body
        RestrictedSettingsBrand.OTHER -> R.string.restricted_settings_step1_other_body
    }
    STEP_CONFIRM -> R.string.restricted_settings_step2_body
    else -> R.string.restricted_settings_step3_body
}
