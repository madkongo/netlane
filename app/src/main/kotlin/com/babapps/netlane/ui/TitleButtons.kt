package com.babapps.netlane.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.babapps.netlane.R
import com.babapps.netlane.core.model.Lane

internal const val GROUP_PAGE = "https://t.me/+5SfVVLHAC6g0MTY0"

// Compact on purpose: both words fit beside the title on a 360 dp wide phone.
private val GAP = 6.dp
private val SIDE = 10.dp
private val ICON = 14.dp
private val ICON_GAP = 4.dp

/**
 * Support and the Telegram group, right of the title on Home. Where both words don't fit (a narrow phone, a long
 * language, big text) Telegram becomes its icon, and then Support too: a cut-off word helps nobody.
 */
@Composable
fun TitleButtons(onSupport: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val support = stringResource(R.string.support_button)
    val telegram = stringResource(R.string.group_button)
    val style = pillText()
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val room = maxWidth
        val density = LocalDensity.current
        fun wide(label: String) = with(density) { measurer.measure(label, style, maxLines = 1).size.width.toDp() } + SIDE * 2 + ICON + ICON_GAP
        val iconOnly = 48.dp // the smallest a button may be
        val bothWords = wide(support) + GAP + wide(telegram) <= room
        val supportWord = bothWords || wide(support) + GAP + iconOnly <= room
        Row(horizontalArrangement = Arrangement.spacedBy(GAP), verticalAlignment = Alignment.CenterVertically) {
            Pill(R.drawable.ic_support_heart, Lane.Ads, support, supportWord, onSupport)
            // Tiny screen with huge text: no room for a second button. Settings › About still has the group.
            if (iconOnly * 2 + GAP <= room) Pill(R.drawable.ic_group, Lane.Open, telegram, bothWords) { openPage(context, GROUP_PAGE) }
        }
    }
}

@Composable
private fun pillText() = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp)

@Composable
private fun Pill(@DrawableRes icon: Int, colour: Lane, label: String, showLabel: Boolean, onClick: () -> Unit) {
    val colors = laneColors(colour)
    Surface(onClick = onClick, shape = CircleShape, color = colors.fill, contentColor = colors.text) {
        Row(Modifier.padding(horizontal = SIDE, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), contentDescription = label.takeUnless { showLabel }, Modifier.size(ICON), tint = colors.icon)
            if (showLabel) {
                Text(label, Modifier.padding(start = ICON_GAP), style = pillText(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
