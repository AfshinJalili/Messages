package com.afsh.messages.ui.settings

import android.content.Context
import androidx.appcompat.content.res.AppCompatResources
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.afsh.messages.R
import com.afsh.messages.helpers.AppIcon
import com.afsh.messages.ui.Afsh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val IconSize = 52.dp

/** The launcher icons side by side; the chosen one also gives the app its colors and drawings. */
@Composable
internal fun AppIconPicker(chosen: AppIcon, onChoose: (AppIcon) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.xs),
    ) {
        AppIcon.entries.forEach { icon ->
            AppIconCard(icon, selected = icon == chosen, onClick = { onChoose(icon) }, Modifier.weight(1f))
        }
    }
    Text(
        stringResource(R.string.settings_app_icon_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Afsh.spacing.sm),
    )
}

@Composable
private fun AppIconCard(icon: AppIcon, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxHeight()
            .clip(MaterialTheme.shapes.medium)
            .background(if (selected) colors.secondaryContainer else colors.surface)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = Afsh.spacing.md, horizontal = Afsh.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LauncherIcon(icon)
        Text(
            stringResource(icon.label),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) colors.onSecondaryContainer else colors.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

/** The icon as the home screen shows it, in the phone's own icon shape. Decoded off the main thread. */
@Composable
private fun LauncherIcon(icon: AppIcon) {
    val context = LocalContext.current
    val pixels = with(LocalDensity.current) { IconSize.roundToPx() }
    val picture by produceState<ImageBitmap?>(initialValue = null, context, icon, pixels) {
        value = withContext(Dispatchers.Default) { launcherIcon(context, icon, pixels) }
    }
    Box(Modifier.size(IconSize)) {
        picture?.let { Image(it, contentDescription = null, Modifier.size(IconSize)) }
    }
}

private fun launcherIcon(context: Context, icon: AppIcon, pixels: Int): ImageBitmap? =
    AppCompatResources.getDrawable(context, icon.image)?.toBitmap(pixels, pixels)?.asImageBitmap()
