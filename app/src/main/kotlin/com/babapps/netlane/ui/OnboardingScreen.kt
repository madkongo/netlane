package com.babapps.netlane.ui

import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.babapps.netlane.core.model.Lane
import com.babapps.netlane.core.model.laneOf
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.babapps.netlane.R
import com.babapps.netlane.core.model.BuiltInServers
import com.babapps.netlane.data.AppGraph

private const val STEPS = 4
// Network DNS (the router or carrier) first: "keep what I have, and pick servers only for some apps" is a common setup.
private val SUGGESTED_DEFAULTS = listOf(BuiltInServers.NETWORK_ID, "cloudflare", "quad9", "cloudflare-family", "adguard")

/**
 * First run: welcome, the VPN explanation Play requires (its "Agree" leads to Android's prompts),
 * the default server, then an optional first app. [onAgreeVpn] asks for notifications and the VPN
 * and reports back; [onFinish] gets whether to open the Apps tab.
 */
@Composable
fun OnboardingScreen(onAgreeVpn: (onDone: () -> Unit) -> Unit, onFinish: (openApps: Boolean) -> Unit, modifier: Modifier = Modifier) {
    var step by rememberSaveable { mutableIntStateOf(1) }
    BackHandler(enabled = step > 1) { step-- }
    Column(modifier.fillMaxSize().padding(horizontal = 24.dp).padding(top = 24.dp, bottom = 16.dp)) {
        StepProgress(step)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when (step) {
                1 -> WelcomeStep()
                2 -> VpnStep()
                3 -> DefaultServerStep()
                else -> FirstAppStep()
            }
        }
        when (step) {
            1 -> {
                LightButton(stringResource(R.string.onboarding_get_started)) { step = 2 }
                LanguageButton(Modifier.fillMaxWidth().height(48.dp))
            }
            2 -> {
                LightButton(stringResource(R.string.onboarding_agree_continue)) {
                    AppGraph.config.update { it.copy(vpnDisclosureAccepted = true) }
                    onAgreeVpn { step = 3 }
                }
                SecondaryButton(stringResource(R.string.common_not_now)) { step = 3 }
            }
            3 -> LightButton(stringResource(R.string.onboarding_continue)) { step = 4 }
            else -> {
                LightButton(stringResource(R.string.onboarding_choose_apps)) { onFinish(true) }
                SecondaryButton(stringResource(R.string.onboarding_done)) { onFinish(false) }
            }
        }
    }
}

@Composable
private fun StepProgress(step: Int) {
    val description = stringResource(R.string.onboarding_step_of, step, STEPS)
    val light = progressLight()
    val rest = MaterialTheme.colorScheme.surfaceContainerHighest
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // One stretch of light behind all the steps: each finished step shows its own part of it.
    Spacer(
        Modifier.fillMaxWidth().height(6.dp).semantics { contentDescription = description }.drawBehind {
            val gap = 6.dp.toPx()
            val wide = (size.width - gap * (STEPS - 1)) / STEPS
            val lit = Brush.horizontalGradient(*light, startX = 0f, endX = size.width)
            repeat(STEPS) { i ->
                val place = if (isRtl) STEPS - 1 - i else i
                val brush = if (i < step) lit else SolidColor(rest)
                drawRoundRect(brush, Offset(place * (wide + gap), 0f), Size(wide, size.height), CornerRadius(size.height / 2))
            }
        },
    )
}

@Composable
private fun Title(text: String) = Text(text, fontSize = 32.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))

@Composable
private fun Body(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun SecondaryButton(text: String, onClick: () -> Unit) =
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }

@Composable
private fun WelcomeStep() {
    LanesPicture()
    Title(stringResource(R.string.onboarding_welcome_title))
    Body(stringResource(R.string.onboarding_welcome_body))
}

@Composable
private fun VpnStep() {
    Title(stringResource(R.string.onboarding_vpn_title))
    Body(stringResource(R.string.onboarding_vpn_body))
    val facts = listOf(
        stringResource(R.string.onboarding_vpn_fact1_title) to stringResource(R.string.onboarding_vpn_fact1_text),
        stringResource(R.string.onboarding_vpn_fact2_title) to stringResource(R.string.onboarding_vpn_fact2_text),
        stringResource(R.string.onboarding_vpn_fact3_title) to stringResource(R.string.onboarding_vpn_fact3_text),
    )
    Column(Modifier.fillMaxWidth().lightRim(CARD_CORNER).background(MaterialTheme.colorScheme.surfaceContainer)) {
        facts.forEachIndexed { i, (title, text) ->
            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Text(stringResource(R.string.onboarding_vpn_android_asks), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun DefaultServerStep() {
    var showAll by rememberSaveable { mutableStateOf(false) }
    val selected = AppGraph.config.config.collectAsState().value.defaultProfileId
    var current by rememberSaveable { mutableStateOf(selected) }
    val servers = BuiltInServers.all.filter { showAll || it.id in SUGGESTED_DEFAULTS }
    val res = LocalResources.current
    Title(stringResource(R.string.onboarding_server_title))
    Body(stringResource(R.string.onboarding_server_body))
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(CARD_GAP)) {
        servers.forEach { server ->
            val isSelected = server.id == current
            val lane = laneOf(server.id)
            val colors = laneColors(lane)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 68.dp)
                    .laneCard(lane, isLit = isSelected)
                    .background(if (isSelected) colors.fill else Color.Transparent)
                    .selectable(selected = isSelected, role = Role.RadioButton) {
                        current = server.id
                        AppGraph.config.update { it.copy(defaultProfileId = server.id) }
                    }
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = isSelected,
                    onClick = null,
                    modifier = Modifier.padding(horizontal = 8.dp),
                    colors = RadioButtonDefaults.colors(selectedColor = colors.text),
                )
                Column {
                    val text = if (isSelected) colors.text else MaterialTheme.colorScheme.onSurface
                    Text(serverName(res, server), color = text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        serverNote(res, server),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isSelected) colors.text else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    if (!showAll) TextButton(onClick = { showAll = true }) { Text(stringResource(R.string.onboarding_see_all_servers)) }
}

@Composable
private fun FirstAppStep() {
    Title(stringResource(R.string.onboarding_first_app_title))
    Body(stringResource(R.string.onboarding_first_app_body))
    AutoStartNote()
}

/** Auto-start exists and is optional; it is set up later, in the Apps tab. */
@Composable
private fun AutoStartNote() {
    val colors = laneColors(Lane.Safe)
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).lightRim(24.dp).background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            BoltIcon,
            contentDescription = null,
            tint = colors.icon,
            modifier = Modifier.size(36.dp).background(colors.fill, CircleShape).padding(8.dp),
        )
        Column(Modifier.padding(start = 12.dp)) {
            Text(stringResource(R.string.autostart_title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            MutedText(stringResource(R.string.onboarding_autostart))
        }
    }
}
