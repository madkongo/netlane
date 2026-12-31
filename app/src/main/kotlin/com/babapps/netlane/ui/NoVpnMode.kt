package com.babapps.netlane.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.babapps.netlane.R
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.LockedAction
import com.babapps.netlane.core.model.PrivateDnsName
import com.babapps.netlane.data.AppGraph
import com.babapps.netlane.vpn.TunnelControl

/**
 * No-VPN mode: Android's own Private DNS sends the whole phone to one encrypted server, so it works next to another
 * VPN. Apps can't change that setting, so Netlane copies the server's name and opens the settings page.
 */
@Composable
fun NoVpnRow(config: AppConfig) {
    var picking by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val gate = LocalPinGate.current
    Column(Modifier.padding(top = 12.dp)) {
        GroupRow(0, 1, onClick = { gate.check(LockedAction.TurnOff) { picking = true } }) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_no_vpn), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                MutedText(stringResource(R.string.settings_no_vpn_sub))
            }
        }
    }
    if (picking) {
        val usable = config.allProfiles.mapNotNull { p -> PrivateDnsName.of(p)?.let { p to it } }
        val res = LocalResources.current
        ChoiceDialog(
            title = stringResource(R.string.settings_no_vpn),
            choices = usable.map { (p, host) -> serverChoice(res, host, p) },
            selected = "",
            note = stringResource(R.string.settings_no_vpn_note),
            onPick = { host -> picking = false; switchToPrivateDns(context, host) },
            onDismiss = { picking = false },
        )
    }
}

private fun switchToPrivateDns(context: Context, host: String) {
    AppGraph.config.update { it.copy(enabled = false) }
    TunnelControl.stop(context)
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Private DNS", host))
    Toast.makeText(context, context.getString(R.string.settings_no_vpn_copied, ltr(host)), Toast.LENGTH_LONG).show()
    ExternalTrip.start()
    context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
}

/** Home, while Netlane is off and Private DNS is set: say what the phone uses instead. */
@Composable
fun PrivateDnsNote(host: String) {
    Text(
        stringResource(R.string.home_private_dns_note, privateDnsHostText(host)),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(20.dp))
            .padding(16.dp),
    )
}
