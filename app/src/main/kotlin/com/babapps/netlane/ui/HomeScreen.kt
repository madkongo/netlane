package com.babapps.netlane.ui

import com.babapps.netlane.core.model.Transport
import com.babapps.netlane.core.model.BuiltInServers
import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.babapps.netlane.R
import com.babapps.netlane.core.model.AppChoice
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.CurrentNetwork
import com.babapps.netlane.core.model.LockedAction
import com.babapps.netlane.core.model.NetworkMatch
import com.babapps.netlane.core.model.autoStartActive
import com.babapps.netlane.core.model.defaultFor
import com.babapps.netlane.core.model.isPaused
import com.babapps.netlane.data.AppGraph
import com.babapps.netlane.update.UpdateCard
import com.babapps.netlane.update.UpdatePrompt
import com.babapps.netlane.vpn.ForegroundApp
import com.babapps.netlane.vpn.PrivateDnsCheck
import com.babapps.netlane.vpn.TunnelControl
import com.babapps.netlane.vpn.VpnAccess
import com.babapps.netlane.vpn.TunnelStatus
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(
    onToggle: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenApps: () -> Unit,
    mayOfferUpdate: Boolean,
    modifier: Modifier = Modifier,
) {
    val config by AppGraph.config.config.collectAsStateWithLifecycle()
    val status by TunnelControl.status.collectAsStateWithLifecycle()
    val stats by AppGraph.log.stats.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val strictHost by produceState<String?>(null) {
        while (true) {
            value = PrivateDnsCheck.strictHost(context)
            delay(PRIVATE_DNS_POLL_MS)
        }
    }
    val gate = LocalPinGate.current
    var pickDefault by remember { mutableStateOf(false) }
    var showSupport by rememberSaveable { mutableStateOf(false) }
    var editSlot by remember { mutableStateOf<Pair<NetworkMatch, Int>?>(null) }
    val running = status is TunnelStatus.Running
    val paused = config.isPaused(System.currentTimeMillis()) && !running

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.app_name), fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                TitleButtons(onSupport = { showSupport = true }, Modifier.weight(1f).padding(start = 10.dp))
                IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.home_settings)) }
            }
            PowerButton(running, paused, connecting = config.enabled && status is TunnelStatus.Stopped && !paused, onToggle = onToggle)
            StatusLine(status, stats.total, stats.identifiedPercent, pausedUntilMs = if (paused) config.pausedUntilMs else null, privateDns = strictHost != null, isWaiting = config.autoStartActive)
            strictHost?.let { host ->
                if (config.enabled || config.autoStartActive) {
                    Spacer(Modifier.height(16.dp))
                    PrivateDnsWarning(host) { ExternalTrip.start(); context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
                } else {
                    PrivateDnsNote(host)
                }
            }
            val down by AppGraph.health.down.collectAsStateWithLifecycle()
            if (running) BackupNote(config, down)
            UpdateCard()
            Spacer(Modifier.height(20.dp))
            val network by AppGraph.networks.network.collectAsStateWithLifecycle()
            val slot = activeSlot(config, network)
            DefaultServerCard(
                serverName = profileName(LocalResources.current, config, config.defaultFor(network)),
                subtitle = stringResource(slot?.second ?: R.string.home_default_used_by_all),
            ) { gate.check(LockedAction.Change) { if (slot != null) editSlot = slot else pickDefault = true } }
            OwnServerApps(config, onOpenApps)
            FilledTonalButton(onClick = onOpenApps, modifier = Modifier.padding(top = 12.dp).height(48.dp)) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(stringResource(R.string.home_add_app), Modifier.padding(start = 8.dp), fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    editSlot?.let { (match, _) -> NetworkServerDialog(config, match, stringResource(slotTitle(match))) { editSlot = null } }
    // Only here, where the card shows the download, and never on top of another window.
    if (mayOfferUpdate && !showSupport && !pickDefault && editSlot == null) UpdatePrompt()
    if (showSupport) SupportDialog(onDismiss = { showSupport = false })
    if (pickDefault) {
        val res = LocalResources.current
        ChoiceDialog(
            title = stringResource(R.string.home_default_server),
            choices = config.allProfiles.map { serverChoice(res, it.id, it) },
            selected = config.defaultProfileId,
            onPick = { id -> AppGraph.config.update { it.copy(defaultProfileId = id) }; pickDefault = false },
            onDismiss = { pickDefault = false },
        )
    }
}

/**
 * While on, the scalloped edge turns
 * once every [SPIN_MS] and the icon stays upright. While Netlane is
 * thin arc spins around the button ("Connecting"): switched on, tunnel not up yet.
 */
@Composable
private fun PowerButton(running: Boolean, paused: Boolean, connecting: Boolean, onToggle: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    // Turns only while on; switching off leaves the edge where it stopped, and it resumes from there.
    // Stepped at SPIN_FPS instead of every frame: at 20°/s it looks the same and costs a third of the GPU work.
    var angle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(running) {
        if (running) {
            while (true) {
                delay(SPIN_STEP_MS)
                angle = (angle + FULL_TURN * SPIN_STEP_MS / SPIN_MS) % FULL_TURN
            }
        }
    }
    val container by animateColorAsState(
        when {
            running -> colors.primary
            connecting -> colors.primary.copy(alpha = 0.45f).compositeOver(colors.surfaceContainerHighest)
            else -> colors.surfaceContainerHighest
        },
        tween(COLOR_MS),
        label = "container",
    )
    val content by animateColorAsState(if (running || connecting) colors.onPrimary else colors.onSurfaceVariant, tween(COLOR_MS), label = "content")
    val arcColor = colors.primary
    val powerDescription = stringResource(
        when {
            running -> R.string.home_power_on_desc
            paused -> R.string.home_power_paused_desc
            else -> R.string.home_power_off_desc
        },
    )

    Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(184.dp), contentAlignment = Alignment.Center) {
            Surface(
                onClick = { onToggle(!running) },
                shape = CookieShape(),
                color = container,
                contentColor = content,
                modifier = Modifier.size(168.dp).graphicsLayer { rotationZ = angle }.semantics {
                    contentDescription = powerDescription
                },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painterResource(R.drawable.ic_power),
                        contentDescription = null,
                        modifier = Modifier.size(56.dp).graphicsLayer { rotationZ = -angle },
                    )
                }
            }
            if (connecting && !running) ConnectingArc(arcColor)
        }
        Text(
            stringResource(
                when {
                    running -> R.string.home_state_on
                    paused -> R.string.home_state_paused
                    connecting -> R.string.home_state_connecting
                    else -> R.string.home_state_off
                },
            ),
            fontSize = 36.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** Thin arc running round the button while the tunnel starts. */
@Composable
private fun ConnectingArc(color: androidx.compose.ui.graphics.Color) {
    val spin = rememberInfiniteTransition(label = "connecting")
    val start by spin.animateFloat(0f, FULL_TURN, infiniteRepeatable(tween(ARC_MS, easing = LinearEasing)), label = "arc")
    Canvas(Modifier.size(184.dp)) {
        val stroke = 4.dp.toPx()
        drawArc(
            color,
            startAngle = start,
            sweepAngle = ARC_SWEEP,
            useCenter = false,
            topLeft = Offset(stroke / 2, stroke / 2),
            size = Size(size.width - stroke, size.height - stroke),
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun StatusLine(status: TunnelStatus, total: Int, identifiedPercent: Int, pausedUntilMs: Long?, privateDns: Boolean = false, isWaiting: Boolean = false) {
    val context = LocalContext.current
    val res = LocalResources.current
    val left by produceState(0L, pausedUntilMs) {
        while (pausedUntilMs != null) {
            value = (pausedUntilMs - System.currentTimeMillis()).coerceAtLeast(0)
            delay(COUNTDOWN_TICK_MS)
        }
    }
    val autoStart by produceState("", isWaiting) {
        while (isWaiting) {
            value = withContext(Dispatchers.Default) { res.getString(autoStartText(context)) }
            delay(PRIVATE_DNS_POLL_MS)
        }
    }
    val text = if (pausedUntilMs != null) {
        stringResource(R.string.home_paused_left, countdown(left))
    } else when (status) {
        is TunnelStatus.Running ->
            if (total == 0) stringResource(R.string.home_waiting_first_lookup)
            else pluralStringResource(R.plurals.home_lookups_since_on, total, total, identifiedPercent)
        is TunnelStatus.Failed -> stringResource(status.message)
        TunnelStatus.Stopped -> when {
            isWaiting -> autoStart
            privateDns -> stringResource(R.string.home_apps_use_private_dns)
            else -> stringResource(R.string.home_apps_use_network_dns)
        }
    }
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = if (status is TunnelStatus.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, start = 16.dp, end = 16.dp),
    )
}

@androidx.annotation.StringRes
private fun autoStartText(context: android.content.Context): Int = when {
    !ForegroundApp.isAllowed(context) -> R.string.home_autostart_needs_usage
    !VpnAccess.isApproved(context) -> R.string.home_autostart_needs_vpn
    else -> R.string.common_turns_on_with_app
}

@Composable
private fun DefaultServerCard(serverName: String, subtitle: String, onChange: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(28.dp))
            .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.home_default_server), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(serverName, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FilledTonalButton(onClick = onChange) { Text(stringResource(R.string.home_change)) }
    }
}

@Composable
private fun OwnServerApps(config: AppConfig, onOpenApps: () -> Unit) {
    val rules = config.appRules.entries.sortedBy { AppGraph.catalog.label(it.key).lowercase() }
    Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 8.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.common_apps_own_server), Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        if (rules.size > MAX_HOME_RULES) TextButton(onClick = onOpenApps) { Text(stringResource(R.string.home_see_all, rules.size)) }
    }
    if (rules.isEmpty()) {
        Text(
            stringResource(R.string.home_none_yet),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        return
    }
    val shown = rules.take(MAX_HOME_RULES)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        shown.forEachIndexed { i, (pkg, choice) ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow, groupShape(i, shown.size))
                    .clickable(onClick = onOpenApps)
                    .padding(start = 16.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(pkg, Modifier.size(40.dp))
                Text(
                    AppGraph.catalog.label(pkg),
                    Modifier.weight(1f).padding(horizontal = 14.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
                ChoiceLabel(config, choice)
            }
        }
    }
}


/** Shown while a server isn't answering, e.g. "Cloudflare isn't answering. Using Quad9." */
@Composable
private fun BackupNote(config: AppConfig, down: Set<String>) {
    val inUse = (config.appRules.values.mapNotNull { (it as? AppChoice.UseProfile)?.profileId } +
        config.networkRules.map { it.profileId } + config.defaultProfileId).toSet()
    val failing = inUse.filter { it in down }
    if (failing.isEmpty()) return
    val candidates = when (val b = config.backupProfileId) {
        null -> emptyList()
        BuiltInServers.AUTO_BACKUP -> config.allProfiles.filter { it.transport is Transport.Doh || it.transport is Transport.Dot }.map { it.id }
        else -> listOf(b)
    }
    val backup = candidates.firstOrNull { it !in down && it !in failing }
    val res = LocalResources.current
    val names = failing.joinToString(", ") { profileName(res, config, it) }
    val text = if (backup != null) stringResource(R.string.home_not_answering_using, names, profileName(res, config, backup))
    else stringResource(R.string.home_not_answering, names)
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(20.dp))
            .padding(16.dp),
    )
}

@Composable
private fun PrivateDnsWarning(host: String, onOpenSettings: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(20.dp))
            .padding(16.dp),
    ) {
        Text(stringResource(R.string.home_private_dns_blocking), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
        Text(
            stringResource(R.string.home_private_dns_fix, privateDnsHostText(host)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
        )
        TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.home_open_network_settings)) }
    }
}

/** The network rule in force right now, with its label ("On mobile data"), or null when the main server applies. */
private fun activeSlot(config: AppConfig, network: CurrentNetwork): Pair<NetworkMatch, Int>? {
    val match = when (network.kind) {
        CurrentNetwork.Kind.WIFI -> NetworkMatch.AnyWifi
        CurrentNetwork.Kind.MOBILE -> NetworkMatch.Mobile
        CurrentNetwork.Kind.OTHER -> return null
    }
    if (config.networkRules.none { it.match == match }) return null
    return match to if (match == NetworkMatch.Mobile) R.string.home_default_on_mobile else R.string.home_default_on_wifi
}

private const val PRIVATE_DNS_POLL_MS = 3_000L
private const val MAX_HOME_RULES = 5
private const val COUNTDOWN_TICK_MS = 1_000L
private const val SPIN_MS = 18_000
private const val SPIN_STEP_MS = 50L // 20 fps

/** 14:32, or 1:02:05 for an hour or more. */
private fun countdown(ms: Long): String {
    val total = (ms + 999) / 1000
    val h = total / 3600
    val m = total % 3600 / 60
    val sec = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
private const val ARC_MS = 1_000
private const val ARC_SWEEP = 90f
private const val FULL_TURN = 360f
private const val COLOR_MS = 450

/** The Private DNS host to show: left to right, or "a custom server" when Android didn't say which. */
@Composable
fun privateDnsHostText(host: String): String =
    if (host == PrivateDnsCheck.UNKNOWN_HOST) stringResource(R.string.home_private_dns_custom) else ltr(host)
