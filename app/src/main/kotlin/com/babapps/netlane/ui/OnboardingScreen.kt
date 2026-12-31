package com.babapps.netlane.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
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
                PrimaryButton(stringResource(R.string.onboarding_get_started)) { step = 2 }
                LanguageButton(Modifier.fillMaxWidth().height(48.dp))
            }
            2 -> {
                PrimaryButton(stringResource(R.string.onboarding_agree_continue)) {
                    AppGraph.config.update { it.copy(vpnDisclosureAccepted = true) }
                    onAgreeVpn { step = 3 }
                }
                SecondaryButton(stringResource(R.string.common_not_now)) { step = 3 }
            }
            3 -> PrimaryButton(stringResource(R.string.onboarding_continue)) { step = 4 }
            else -> {
                PrimaryButton(stringResource(R.string.onboarding_choose_apps)) { onFinish(true) }
                SecondaryButton(stringResource(R.string.onboarding_done)) { onFinish(false) }
            }
        }
    }
}

@Composable
private fun StepProgress(step: Int) {
    val description = stringResource(R.string.onboarding_step_of, step, STEPS)
    Row(Modifier.fillMaxWidth().semantics { contentDescription = description }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(STEPS) { i ->
            Box(
                Modifier.weight(1f).height(6.dp).background(
                    if (i < step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                    RoundedCornerShape(3.dp),
                ),
            )
        }
    }
}

@Composable
private fun Title(text: String) = Text(text, fontSize = 32.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))

@Composable
private fun Body(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun PrimaryButton(text: String, onClick: () -> Unit) =
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }

@Composable
private fun SecondaryButton(text: String, onClick: () -> Unit) =
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }

@Composable
private fun WelcomeStep() {
    PatchIllustration()
    Title(stringResource(R.string.onboarding_welcome_title))
    Body(stringResource(R.string.onboarding_welcome_body))
}

/** Three apps, each wired to its own server. */
@Composable
private fun PatchIllustration() {
    val colors = MaterialTheme.colorScheme
    val appColors = listOf(Color(0xFF4A7BC0), Color(0xFFC27A3A), Color(0xFF6E5AA8))
    val serverColors = listOf(colors.primary, colors.onSecondaryContainer, colors.outline)
    // Apps on the reading side, servers on the far side: mirrored for right-to-left languages.
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(
        Modifier.fillMaxWidth().height(220.dp).background(colors.secondaryContainer, RoundedCornerShape(32.dp))
            .graphicsLayer { if (isRtl) scaleX = -1f },
    ) {
        val tile = 48.dp.toPx()
        val gap = 20.dp.toPx()
        val top = (size.height - (3 * tile + 2 * gap)) / 2
        val left = size.width / 2 - 100.dp.toPx()
        val right = size.width / 2 + 100.dp.toPx() - tile
        val wires = listOf(0 to 0, 1 to 2, 2 to 1)
        wires.forEach { (from, to) ->
            val y1 = top + from * (tile + gap) + tile / 2
            val y2 = top + to * (tile + gap) + tile / 2
            val x1 = left + tile
            val x2 = right
            val mid = (x1 + x2) / 2
            val path = Path().apply { moveTo(x1, y1); cubicTo(mid, y1, mid, y2, x2, y2) }
            drawPath(path, colors.onSecondaryContainer, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
        }
        repeat(3) { i ->
            val y = top + i * (tile + gap)
            drawRoundRect(appColors[i], Offset(left, y), Size(tile, tile), CornerRadius(14.dp.toPx()))
            drawCircle(serverColors[i], tile / 2, Offset(right + tile / 2, y + tile / 2))
        }
    }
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
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        facts.forEachIndexed { i, (title, text) ->
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, groupShape(i, facts.size)).padding(16.dp)) {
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
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        servers.forEachIndexed { i, server ->
            val isSelected = server.id == current
            Row(
                Modifier.fillMaxWidth().heightIn(min = 68.dp)
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        groupShape(i, servers.size),
                    )
                    .clickable {
                        current = server.id
                        AppGraph.config.update { it.copy(defaultProfileId = server.id) }
                    }
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = isSelected, onClick = null, modifier = Modifier.padding(horizontal = 8.dp))
                Column {
                    Text(serverName(res, server), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(serverNote(res, server), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    Spacer(Modifier.size(8.dp))
}
