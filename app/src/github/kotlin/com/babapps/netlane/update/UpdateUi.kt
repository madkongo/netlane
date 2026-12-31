package com.babapps.netlane.update

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.babapps.netlane.R
import com.babapps.netlane.core.update.Release
import com.babapps.netlane.data.AppGraph
import com.babapps.netlane.ui.BabaDialog
import com.babapps.netlane.ui.GroupRow
import com.babapps.netlane.ui.MutedText
import com.babapps.netlane.ui.SectionTitle
import com.babapps.netlane.ui.Setting
import com.babapps.netlane.ui.SwitchRows
import com.babapps.netlane.ui.ltr

private val CHECK = Setting(R.string.update_check, R.string.update_check_sub, { it.checkUpdates }, { c, v -> c.copy(checkUpdates = v) }, { null })

/** Settings › Updates: the daily check, and a check right now. */
@Composable
fun UpdateSettings() {
    val config by AppGraph.config.config.collectAsStateWithLifecycle()
    val state by Updates.state.collectAsStateWithLifecycle()
    SectionTitle(R.string.update_section)
    SwitchRows(listOf(CHECK), config, first = 0, count = 2)
    val release = releaseOf(state)
    GroupRow(1, 2, Modifier.padding(top = 2.dp), onClick = if (release == null && state != UpdateState.Checking) Updates::checkNow else null) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                if (release == null) stringResource(R.string.update_check_now) else stringResource(R.string.update_available, ltr(release.version)),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            statusText(state)?.let { MutedText(it) }
        }
        UpdateButton(state)
    }
}

/** On Home, only while there is a newer version. */
@Composable
fun UpdateCard() {
    val state by Updates.state.collectAsStateWithLifecycle()
    val release = releaseOf(state) ?: return
    Row(
        Modifier.fillMaxWidth().padding(top = 16.dp)
            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(20.dp))
            .heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                stringResource(R.string.update_available, ltr(release.version)),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            statusText(state)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer) }
        }
        UpdateButton(state)
    }
}

/** Offers a new version in a pop-up, once per version. */
@Composable
fun UpdatePrompt() {
    val state by Updates.state.collectAsStateWithLifecycle()
    val release = (state as? UpdateState.Available)?.takeUnless { it.failed }?.release ?: return
    var offered by remember(release.version) { mutableStateOf(Updates.wasOffered(release.version)) }
    if (offered) return
    val close = {
        Updates.markOffered(release.version)
        offered = true
    }
    BabaDialog(
        title = stringResource(R.string.update_available, ltr(release.version)),
        onDismiss = close,
        confirmText = stringResource(R.string.update_button),
        onConfirm = {
            close()
            Updates.install(release)
        },
        dismissText = stringResource(R.string.common_not_now),
        dismissOnOutside = false,
    ) { Text(stringResource(R.string.update_prompt_text)) }
}

@Composable
private fun UpdateButton(state: UpdateState) {
    if (state is UpdateState.Available) Button(onClick = { Updates.install(state.release) }) { Text(stringResource(R.string.update_button)) }
}

private fun releaseOf(state: UpdateState): Release? = when (state) {
    is UpdateState.Available -> state.release
    is UpdateState.Downloading -> state.release
    is UpdateState.Installing -> state.release
    else -> null
}

@Composable
private fun statusText(state: UpdateState): String? = when (state) {
    UpdateState.Idle -> null
    UpdateState.Checking -> stringResource(R.string.update_checking)
    UpdateState.UpToDate -> stringResource(R.string.update_up_to_date)
    UpdateState.CheckFailed -> stringResource(R.string.update_check_failed)
    is UpdateState.Available -> if (state.failed) stringResource(R.string.update_failed) else null
    is UpdateState.Downloading -> stringResource(R.string.update_downloading, ltr("${state.percent}%"))
    is UpdateState.Installing -> stringResource(R.string.update_installing)
}
