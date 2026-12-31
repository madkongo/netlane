package com.babapps.netlane.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.babapps.netlane.R

/**
 * Google Play "prominent disclosure" dialogs. Each one is shown on its own, before the matching
 * system prompt or data access. Back or tapping outside counts as "Not now", and agreeing is the only
 * way past, so the dialog comes back next time after a decline.
 */
@Composable
fun VpnDisclosureDialog(onAgree: () -> Unit, onDecline: () -> Unit) = DisclosureDialog(
    title = stringResource(R.string.disclosure_vpn_title),
    paragraphs = listOf(
        stringResource(R.string.disclosure_vpn_p1),
        stringResource(R.string.disclosure_vpn_p2),
        stringResource(R.string.disclosure_vpn_p3),
        stringResource(R.string.disclosure_vpn_p4),
        stringResource(R.string.disclosure_vpn_p5),
    ),
    onAgree = onAgree,
    onDecline = onDecline,
)

@Composable
fun AppListDisclosureDialog(onAgree: () -> Unit, onDecline: () -> Unit) = DisclosureDialog(
    title = stringResource(R.string.disclosure_apps_title),
    paragraphs = listOf(
        stringResource(R.string.disclosure_apps_p1),
        stringResource(R.string.disclosure_apps_p2),
    ),
    onAgree = onAgree,
    onDecline = onDecline,
)

@Composable
fun UsageDisclosureDialog(onAgree: () -> Unit, onDecline: () -> Unit) = DisclosureDialog(
    title = stringResource(R.string.disclosure_usage_title),
    paragraphs = listOf(
        stringResource(R.string.disclosure_usage_p1),
        stringResource(R.string.disclosure_usage_p2),
        stringResource(R.string.disclosure_usage_p3),
        stringResource(R.string.disclosure_usage_p4),
    ),
    onAgree = onAgree,
    onDecline = onDecline,
)

@Composable
private fun DisclosureDialog(title: String, paragraphs: List<String>, onAgree: () -> Unit, onDecline: () -> Unit) {
    BabaDialog(
        title = title,
        onDismiss = onDecline,
        confirmText = stringResource(R.string.disclosure_agree),
        onConfirm = onAgree,
        dismissText = stringResource(R.string.common_not_now),
        dismissOnOutside = false,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            paragraphs.forEach {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}
