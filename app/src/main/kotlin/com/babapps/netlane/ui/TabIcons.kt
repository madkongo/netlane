package com.babapps.netlane.ui

import androidx.annotation.DrawableRes
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItemColors
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import com.babapps.netlane.core.model.Lane

/** A bottom-bar icon in its lane's colour; Home ([colour] null), where the lanes meet, gets all three. */
@Composable
fun TabIcon(@DrawableRes icon: Int, colour: Lane?) {
    if (colour != null) {
        Icon(painterResource(icon), contentDescription = null, tint = laneColors(colour).icon)
        return
    }
    val lanes = listOf(Lane.Ads, Lane.Safe, Lane.Open).map { laneColors(it).icon }
    Icon(
        painterResource(icon),
        contentDescription = null,
        tint = Color.Black, // only its shape counts: the colours are painted into it
        modifier = Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
            val light = Brush.verticalGradient(lanes)
            onDrawWithContent {
                drawContent()
                drawRect(light, blendMode = BlendMode.SrcIn)
            }
        },
    )
}

@Composable
fun tabColors(colour: Lane?): NavigationBarItemColors {
    val scheme = MaterialTheme.colorScheme
    val lane = colour?.let { laneColors(it) }
    return NavigationBarItemDefaults.colors(
        selectedTextColor = lane?.text ?: scheme.onSurface,
        indicatorColor = lane?.fill ?: scheme.surfaceContainerHighest,
    )
}
