package com.babapps.netlane.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import com.babapps.netlane.R
import com.babapps.netlane.core.model.AppChoice
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.AutoStartMode
import com.babapps.netlane.core.model.LockedAction
import com.babapps.netlane.core.model.choiceFor
import com.babapps.netlane.data.AppGraph
import com.babapps.netlane.vpn.ForegroundApp
import com.babapps.netlane.vpn.TunnelControl
import com.babapps.netlane.vpn.VpnAccess
import kotlinx.coroutines.delay

/**
 * Experimental auto-start, on the Apps page: one switch, a one-line note and an "i" for the details, plus the two
 * things Android must allow. Which apps count is marked per app, in the app's own sheet (see [AutoStartSwitch]).
 */
@Composable
fun AutoStartCard(config: AppConfig, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val gate = LocalPinGate.current
    var asking by remember { mutableStateOf<AutoStartMode?>(null) }
    var showInfo by remember { mutableStateOf(false) }
    val isOn = config.autoStart != AutoStartMode.Off
    Column(
        modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(24.dp))
            .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                BoltIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape).padding(8.dp),
            )
            Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.autostart_title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = { showInfo = true }, modifier = Modifier.size(INFO_BUTTON_SIZE)) {
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = stringResource(R.string.common_more_info),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                MutedText(stringResource(if (isOn) R.string.autostart_marked_sub else R.string.autostart_row_sub), maxLines = 2)
            }
            Switch(checked = isOn, onCheckedChange = { on ->
                // Turning it off stops Netlane turning on for an app, so it also needs the turn-off PIN.
                gate.check(if (on) LockedAction.Change else LockedAction.TurnOffOrChange) {
                    val mode = if (on) AutoStartMode.Picked else AutoStartMode.Off
                    if (!on || config.usageDisclosureAccepted) setMode(context, mode) else asking = mode
                }
            })
        }
        if (isOn) MissingAccess(config)
    }
    if (showInfo) {
        BabaDialog(
            title = stringResource(R.string.autostart_title),
            onDismiss = { showInfo = false },
            confirmText = stringResource(R.string.lock_ok),
            onConfirm = { showInfo = false },
            dismissText = null,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MutedText(stringResource(R.string.autostart_intro))
                MutedText(stringResource(R.string.autostart_delay_note))
            }
        }
    }
    asking?.let { mode ->
        UsageDisclosureDialog(
            onAgree = {
                asking = null
                AppGraph.config.update { it.copy(usageDisclosureAccepted = true) }
                setMode(context, mode)
                if (!ForegroundApp.isAllowed(context)) openUsageAccess(context)
            },
            onDecline = { asking = null },
        )
    }
}

private val INFO_BUTTON_SIZE = 40.dp

/** Is this app one that turns Netlane on? Only in the "chosen apps" mode, and never for an app that skips Netlane. */
fun AppConfig.isMarkedForAutoStart(pkg: String): Boolean =
    autoStart == AutoStartMode.Picked && pkg in autoStartApps && choiceFor(pkg) != AppChoice.Bypass

/** Bottom of an app's sheet on the Apps page: this app turns Netlane on when it opens. */
@Composable
fun AutoStartSwitch(appLabel: String, pkg: String, config: AppConfig) {
    val gate = LocalPinGate.current
    val isPicked = pkg in config.autoStartApps
    val toggle = { gate.check(pickGuard(isPicked)) { togglePicked(pkg) } }
    Column {
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .toggleable(value = isPicked, role = Role.Switch, onValueChange = { toggle() }).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(BoltIcon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(stringResource(R.string.autostart_title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                MutedText(stringResource(R.string.autostart_app_sub, appLabel))
            }
            Switch(checked = isPicked, onCheckedChange = null)
        }
    }
}

/** What Android still has to allow before auto-start can work, each with its button. */
@Composable
private fun MissingAccess(config: AppConfig) {
    val context = LocalContext.current
    var showVpnDisclosure by remember { mutableStateOf(false) }
    var showUsageDisclosure by remember { mutableStateOf(false) }
    val hasUsage by produceState(ForegroundApp.isAllowed(context)) {
        while (true) { value = ForegroundApp.isAllowed(context); delay(ACCESS_POLL_MS) }
    }
    val hasVpn by produceState(VpnAccess.isApproved(context)) {
        while (true) { value = VpnAccess.isApproved(context); delay(ACCESS_POLL_MS) }
    }
    LaunchedEffect(hasUsage, hasVpn) { TunnelControl.syncAutoStart(context) }
    val approval = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { TunnelControl.syncAutoStart(context) }
    val askVpn = { VpnService.prepare(context)?.let(approval::launch) ?: TunnelControl.syncAutoStart(context) }
    if (!hasUsage) {
        AccessCard(stringResource(R.string.autostart_needs_usage), stringResource(R.string.autostart_needs_usage_text)) {
            // A mode carried over from an older version may never have shown the notice: show it before asking.
            if (config.usageDisclosureAccepted) openUsageAccess(context) else showUsageDisclosure = true
        }
    }
    if (showUsageDisclosure) {
        UsageDisclosureDialog(
            onAgree = {
                showUsageDisclosure = false
                AppGraph.config.update { it.copy(usageDisclosureAccepted = true) }
                openUsageAccess(context)
            },
            onDecline = { showUsageDisclosure = false },
        )
    }
    if (!hasVpn) AccessCard(stringResource(R.string.autostart_needs_vpn), stringResource(R.string.autostart_needs_vpn_text)) {
        if (config.vpnDisclosureAccepted) askVpn() else showVpnDisclosure = true
    }
    if (config.enabled) {
        MutedText(stringResource(R.string.autostart_already_on), Modifier.padding(start = 4.dp, top = 12.dp))
    }
    if (showVpnDisclosure) {
        VpnDisclosureDialog(
            onAgree = {
                showVpnDisclosure = false
                AppGraph.config.update { it.copy(vpnDisclosureAccepted = true) }
                askVpn()
            },
            onDecline = { showVpnDisclosure = false },
        )
    }
}

@Composable
private fun AccessCard(title: String, text: String, onAllow: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp)
            .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(20.dp)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onErrorContainer)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
        }
        FilledTonalButton(onClick = onAllow) { Text(stringResource(R.string.autostart_allow)) }
    }
}

private fun setMode(context: Context, mode: AutoStartMode) {
    AppGraph.config.update { it.copy(autoStart = mode) }
    TunnelControl.syncAutoStart(context)
}

/** Unpicking an app stops Netlane turning on for it, so it also needs the turn-off PIN. */
private fun pickGuard(isPicked: Boolean) = if (isPicked) LockedAction.TurnOffOrChange else LockedAction.Change

private fun togglePicked(pkg: String) = AppGraph.config.update {
    it.copy(autoStartApps = if (pkg in it.autoStartApps) it.autoStartApps - pkg else it.autoStartApps + pkg)
}

private fun openUsageAccess(context: Context) {
    ExternalTrip.start()
    val direct = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    try {
        context.startActivity(direct)
    } catch (e: android.content.ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) // some phones only have the full list
    }
}

private const val ACCESS_POLL_MS = 1_000L
