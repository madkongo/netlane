package com.babapps.netlane.ui

import com.babapps.netlane.core.model.Lane
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.babapps.netlane.R

/** Where a tip can go. Each opens in the browser, so no payment code is in the app. */
private enum class SupportOption(@param:StringRes val label: Int, @param:DrawableRes val icon: Int, val url: String, val colour: Lane) {
    KoFi(R.string.support_kofi, R.drawable.ic_support_heart, "https://ko-fi.com/madkongo", Lane.Ads),
    PayPal(R.string.support_paypal, R.drawable.ic_support_card, "https://paypal.me/MadKongo", Lane.Open),
    BuyMeACoffee(R.string.support_buymeacoffee, R.drawable.ic_support_coffee, "https://buymeacoffee.com/madkongo", Lane.Safe),
}

@Composable
fun SupportDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    BabaDialog(title = stringResource(R.string.support_title), onDismiss = onDismiss, dismissText = stringResource(R.string.common_not_now)) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            MutedText(stringResource(R.string.support_body))
            Spacer(Modifier.height(16.dp))
            SupportOption.entries.forEach { option ->
                LaneRow(option.colour, Modifier.padding(bottom = CARD_GAP), onClick = {
                    onDismiss()
                    openPage(context, option.url)
                }) {
                    Icon(painterResource(option.icon), contentDescription = null, Modifier.size(24.dp), tint = laneColors(option.colour).icon)
                    Column(Modifier.weight(1f).padding(start = 16.dp)) {
                        Text(stringResource(option.label), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        MutedText(stringResource(R.string.support_opens_in_browser))
                    }
                }
            }
        }
    }
}

internal fun openPage(context: Context, url: String) {
    ExternalTrip.start() // a short trip: the parent lock stays open, as for the other outside screens
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, url, Toast.LENGTH_LONG).show() // no browser: at least show the address
    }
}
