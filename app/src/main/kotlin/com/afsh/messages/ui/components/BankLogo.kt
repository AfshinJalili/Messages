package com.afsh.messages.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.afsh.messages.helpers.Bank

/** Beside a bank's name on the accounts page. */
val BankLogoSize = 40.dp

/** Beside what one SMS says, where the logo only marks whose it is. */
val SmallBankLogoSize = 32.dp

/** [bank]'s logo, or the plain bank icon when it is not known. The name or the SMS beside it says which bank it is. */
@Composable
fun BankLogo(bank: Bank?, size: Dp, modifier: Modifier = Modifier) {
    if (bank == null) {
        Icon(
            AfshIcon.Bank.painter(),
            contentDescription = null,
            modifier = modifier.size(size),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Image(
            painterResource(bank.logo),
            contentDescription = null,
            modifier = modifier.size(size).clip(MaterialTheme.shapes.small),
        )
    }
}
