package com.babapps.netlane.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.babapps.netlane.core.engine.QueryEvent
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.LockedAction
import com.babapps.netlane.core.model.OwnSecureDns
import com.babapps.netlane.data.AppGraph
import android.content.res.Resources
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import com.babapps.netlane.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogScreen(modifier: Modifier = Modifier) {
    val events by AppGraph.log.events.collectAsStateWithLifecycle()
    val stats by AppGraph.log.stats.collectAsStateWithLifecycle()
    val config by AppGraph.config.config.collectAsStateWithLifecycle()
    val gate = LocalPinGate.current
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        ScreenHeader(stringResource(R.string.log_title), stringResource(R.string.log_subtitle)) {
            if (events.isNotEmpty()) TextButton(onClick = { gate.check(LockedAction.Change) { AppGraph.log.clear() } }) {
                Text(stringResource(R.string.log_clear), fontWeight = FontWeight.SemiBold) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(stringResource(R.string.log_stat_lookups), localNumber(stats.total), Modifier.weight(1f))
            StatTile(stringResource(R.string.log_stat_matched), stringResource(R.string.log_percent, stats.identifiedPercent), Modifier.weight(1f))
            StatTile(stringResource(R.string.log_stat_failed), localNumber(stats.failed), Modifier.weight(1f), alert = stats.failed > 0)
        }
        if (!config.logQueries) {
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp)
                    .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(20.dp))
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.log_off), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { AppGraph.config.update { it.copy(logQueries = true) } }) { Text(stringResource(R.string.log_turn_on), fontWeight = FontWeight.SemiBold) }
            }
        }
        SkippingApps(events)
        if (events.isEmpty() && config.logQueries) {
            MutedText(stringResource(R.string.log_empty), Modifier.padding(start = 4.dp, top = 16.dp))
        }
        LazyColumn(Modifier.padding(top = 12.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
            itemsIndexed(events) { i, e -> EventRow(e, config, timeFormat.format(Date(e.timeMs)), i, events.size) }
        }
    }
}

/** Apps seen looking up a secure-DNS service: their other lookups may never show up here. */
@Composable
private fun SkippingApps(events: List<QueryEvent>) {
    val apps = remember(events) { OwnSecureDns.appsThatMaySkip(events, System.currentTimeMillis()).take(MAX_SKIPPING_APPS) }
    if (apps.isEmpty()) return
    val res = LocalResources.current
    Text(
        apps.joinToString("\n") { pkg ->
            val label = AppGraph.catalog.label(pkg)
            OwnSecureDns.settingFor(pkg)?.let { res.getString(R.string.apps_own_dns_note, label, ownSecureDnsPath(res, it)) }
                ?: res.getString(R.string.log_skips_note, label)
        },
        Modifier.fillMaxWidth().padding(top = 12.dp)
            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
    )
}

private const val MAX_SKIPPING_APPS = 3

/** In the digits of the app's language, like the percentage next to it (Arabic, Persian and Bengali have their own). */
@Composable
private fun localNumber(n: Number): String = String.format(LocalConfiguration.current.locales[0], "%d", n)

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier, alert: Boolean = false) {
    Column(modifier.background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(
            value,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = if (alert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        MutedText(label, maxLines = 1)
    }
}

@Composable
private fun EventRow(e: QueryEvent, config: AppConfig, time: String, index: Int, count: Int) {
    val res = LocalResources.current
    GroupRow(index, count) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    AppGraph.catalog.labelForUid(res, e.uid),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(time, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                "${e.name}  ${typeName(res, e.type)}",
                // A domain name and a record type: always left to right, also in Arabic, Persian or Hebrew.
                style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr),
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val outcome = e.error?.let(::ltr) ?: rcodeName(res, e.rcode)
            val server = profileName(res, config, e.profileId)
            Text(
                listOfNotNull(
                    e.backupFor?.let { res.getString(R.string.log_backup_for, server, profileName(res, config, it)) } ?: server,
                    res.getString(R.string.servers_ms, e.latencyMs),
                    res.getString(R.string.log_cache).takeIf { e.fromCache },
                    outcome,
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = if (e.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun typeName(res: Resources, type: Int) = when (type) {
    1 -> "A"
    5 -> "CNAME"
    12 -> "PTR"
    16 -> "TXT"
    28 -> "AAAA"
    33 -> "SRV"
    65 -> "HTTPS"
    else -> res.getString(R.string.log_type_other, type)
}

private fun rcodeName(res: Resources, rcode: Int) = when (rcode) {
    0 -> res.getString(R.string.log_rcode_ok)
    2 -> res.getString(R.string.log_rcode_servfail)
    3 -> res.getString(R.string.log_rcode_nxdomain)
    5 -> res.getString(R.string.log_rcode_refused)
    else -> res.getString(R.string.log_rcode_other, rcode)
}
