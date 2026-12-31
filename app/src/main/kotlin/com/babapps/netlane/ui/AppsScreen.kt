package com.babapps.netlane.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.babapps.netlane.core.model.AutoStartMode
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import com.babapps.netlane.core.store.AppGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.res.Resources
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.babapps.netlane.BuildConfig
import com.babapps.netlane.vpn.TunnelControl
import com.babapps.netlane.vpn.TunnelStatus
import com.babapps.netlane.R
import com.babapps.netlane.core.engine.AppActivity
import com.babapps.netlane.core.engine.appActivity
import com.babapps.netlane.core.model.AppChoice
import com.babapps.netlane.core.model.AutoRules
import com.babapps.netlane.core.model.choiceFor
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.laneOf
import com.babapps.netlane.core.model.LockedAction
import com.babapps.netlane.core.model.OwnSecureDns
import com.babapps.netlane.core.model.defaultFor
import com.babapps.netlane.data.AppGraph
import com.babapps.netlane.data.InstalledApp

@Composable
fun AppsScreen(modifier: Modifier = Modifier) {
    val config by AppGraph.config.config.collectAsStateWithLifecycle()
    if (config.appListDisclosureAccepted) AppsList(config, modifier) else AppListConsent(modifier)
}

/** Nothing reads the installed-apps list until the user agrees (Play User Data policy). */
@Composable
private fun AppListConsent(modifier: Modifier) {
    var asking by remember { mutableStateOf(true) }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenHeader(stringResource(R.string.apps_title))
        Column(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(28.dp)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.apps_consent_title), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            MutedText(stringResource(R.string.apps_consent_body))
            Button(onClick = { asking = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.apps_show_my_apps), fontWeight = FontWeight.SemiBold) }
        }
    }
    if (asking) {
        AppListDisclosureDialog(
            onAgree = { asking = false; AppGraph.config.update { it.copy(appListDisclosureAccepted = true) } },
            onDecline = { asking = false },
        )
    }
}

@Composable
private fun AppsList(config: AppConfig, modifier: Modifier) {
    val gate = LocalPinGate.current
    LaunchedEffect(Unit) { AppGraph.catalog.refreshApps() }
    val allApps by AppGraph.catalog.apps.collectAsStateWithLifecycle()
    val apps = remember(allApps) { allApps?.filter { it.packageName != BuildConfig.APPLICATION_ID } }
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf(AppTab.User) }
    var editing by remember { mutableStateOf<InstalledApp?>(null) }
    var group by remember { mutableStateOf<AppGroup?>(null) }
    var settingAll by remember { mutableStateOf<List<InstalledApp>?>(null) }
    val events by AppGraph.log.events.collectAsStateWithLifecycle()
    val activity = remember(events) { appActivity(events) }

    val status by TunnelControl.status.collectAsStateWithLifecycle()
    val running = status is TunnelStatus.Running

    val res = LocalResources.current
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        ScreenHeader(stringResource(R.string.apps_title), stringResource(R.string.apps_subtitle))
        SearchField(query, { query = it }, stringResource(R.string.common_search_apps))
        val list = apps
        if (list == null) {
            MutedText(stringResource(R.string.apps_finding), Modifier.padding(top = 16.dp, start = 4.dp))
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            return@Column
        }
        val userCount = list.count { !it.isSystem }
        val systemCount = list.size - userCount
        val withRule = list.count { it.packageName in config.appRules }
        PillSwitcher(
            listOf(
                AppTab.User to stringResource(R.string.apps_tab_user, userCount),
                AppTab.System to stringResource(R.string.apps_tab_system, systemCount),
            ),
            tab,
            { tab = it },
            Modifier.padding(top = 12.dp),
        )
        GroupChips(list, group) { group = it }
        val filtered = query.isNotBlank() || group != null
        val shown = list
            // A search or a group looks in both tabs: people don't know which apps Android counts as "system".
            .filter { if (filtered) true else it.isSystem == (tab == AppTab.System) }
            .filter { group == null || it.group == group }
            .filter { query.isBlank() || it.label.contains(query, true) || it.packageName.contains(query, true) }
            .sortedByDescending { it.packageName in config.appRules || config.isMarkedForAutoStart(it.packageName) }
        // The card comes and goes with a search; without this the list stays anchored below it, card out of view.
        val listState = rememberLazyListState()
        LaunchedEffect(filtered) { listState.scrollToItem(0) }
        LazyColumn(Modifier.padding(top = 12.dp), state = listState, contentPadding = PaddingValues(bottom = 16.dp)) {
            item(key = LANE_KEY) { LaneKey(Modifier.padding(start = 4.dp, bottom = 12.dp)) }
            // Scrolls away with the list; hidden while searching, when the list is the point.
            if (!filtered) item(key = AUTO_START_CARD_KEY) { AutoStartCard(config) }
            item(key = COUNT_ROW_KEY) {
                Row(Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    MutedText(
                        if (filtered) pluralStringResource(R.plurals.apps_shown, shown.size, shown.size)
                        else pluralStringResource(R.plurals.apps_on_phone, list.size, list.size, withRule),
                        Modifier.weight(1f),
                    )
                    if (filtered && shown.isNotEmpty()) TextButton(onClick = { gate.check(LockedAction.Change) { settingAll = shown } }) { Text(stringResource(R.string.apps_set_all)) }
                }
                if (shown.isEmpty()) MutedText(stringResource(R.string.apps_no_match, query), Modifier.padding(4.dp))
            }
            items(shown, key = { it.packageName }) { app ->
                AppRow(app, config, config.choiceFor(app.packageName), activity[app.packageName], isLit = running) { gate.check(LockedAction.Change) { editing = app } }
            }
        }
    }

    settingAll?.let { apps ->
        ChoiceDialog(
            title = pluralStringResource(R.plurals.apps_set_all_title, apps.size, apps.size),
            // Nothing pre-selected: the apps may differ.
            choices = appChoices(res, config).map { Choice<AppChoice?>(it.value, it.title, it.subtitle) },
            selected = null,
            onPick = { choice -> if (choice != null) gate.check(guardFor(choice)) { setRules(apps.map { it.packageName }, choice) }; settingAll = null },
            onDismiss = { settingAll = null },
        )
    }
    editing?.let { app ->
        val current = config.choiceFor(app.packageName)
        ChoiceDialog(
            title = app.label,
            choices = appChoices(res, config),
            selected = current,
            onPick = { choice -> gate.check(guardFor(choice)) { setRule(app.packageName, choice) }; editing = null },
            onDismiss = { editing = null },
            note = listOfNotNull(
                res.getString(R.string.apps_android_auto_note)
                    .takeIf { app.packageName == AutoRules.ANDROID_AUTO },
                activityNote(res, config, activity[app.packageName]).takeIf { current != AppChoice.Bypass },
                OwnSecureDns.settingFor(app.packageName)?.let { where ->
                    res.getString(R.string.apps_own_dns_note, app.label, ownSecureDnsPath(res, where))
                },
            ).joinToString("\n\n").ifEmpty { null },
            // One place per app: its server and whether it turns Netlane on.
            footer = if (config.autoStart == AutoStartMode.Picked && current != AppChoice.Bypass) {
                { AutoStartSwitch(app.label, app.packageName, config) }
            } else {
                null
            },
        )
    }
}

/** Not a package name, so it can never clash with an app's key in the list. */
private const val AUTO_START_CARD_KEY = "auto start card"
private const val LANE_KEY = "what the colours mean"
private const val COUNT_ROW_KEY = "count row"

private enum class AppTab { User, System }

private fun appChoices(res: Resources, config: AppConfig): List<Choice<AppChoice>> =
    listOf(
        Choice<AppChoice>(
            AppChoice.Default,
            res.getString(R.string.common_default),
            profileName(res, config, config.defaultFor(AppGraph.networks.network.value)),
        ),
    ) +
        config.allProfiles.map { serverChoice<AppChoice>(res, AppChoice.UseProfile(it.id), it) } +
        Choice<AppChoice>(AppChoice.Bypass, res.getString(R.string.common_not_routed), res.getString(R.string.apps_not_routed_note)) +
        Choice<AppChoice>(AppChoice.Block, res.getString(R.string.apps_block), res.getString(R.string.apps_block_note))

/** "Not routed" takes an app out of Netlane, much like turning it off, so it also needs the turn-off PIN. */
private fun guardFor(choice: AppChoice) = if (choice == AppChoice.Bypass) LockedAction.TurnOffOrChange else LockedAction.Change

/** Stores only choices that differ from what the app gets anyway, so Netlane's own defaults can still change. */
private fun setRule(pkg: String, choice: AppChoice) = setRules(listOf(pkg), choice)

private fun setRules(pkgs: List<String>, choice: AppChoice) = AppGraph.config.update { c ->
    val rules = pkgs.fold(c.appRules) { rules, pkg ->
        val automatic = AutoRules.defaults[pkg] ?: AppChoice.Default
        if (choice == automatic) rules - pkg else rules + (pkg to choice)
    }
    c.copy(appRules = rules)
}

@Composable
private fun AppRow(app: InstalledApp, config: AppConfig, choice: AppChoice, seen: AppActivity?, isLit: Boolean, onClick: () -> Unit) {
    val res = LocalResources.current
    LaneRow(laneOf(choice), Modifier.padding(bottom = CARD_GAP), isLit, onClick = onClick) {
        AppIcon(app.packageName)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(app.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            MutedText(seen?.let { res.getString(R.string.apps_row_activity, lookups(res, it.count), ago(res, it.lastMs)) } ?: app.packageName, maxLines = 1)
        }
        if (config.isMarkedForAutoStart(app.packageName)) {
            Icon(
                BoltIcon,
                contentDescription = stringResource(R.string.autostart_title),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = 6.dp).size(18.dp),
            )
        }
        ChoiceLabel(config, choice)
    }
}

private fun lookups(res: Resources, n: Int) = res.getQuantityString(R.plurals.common_lookups, n, n)

private fun ago(res: Resources, ms: Long): String {
    val now = System.currentTimeMillis()
    if (now - ms < android.text.format.DateUtils.MINUTE_IN_MILLIS) return res.getString(R.string.apps_just_now)
    return android.text.format.DateUtils.getRelativeTimeSpanString(ms, now, android.text.format.DateUtils.MINUTE_IN_MILLIS).toString()
}

/** "Last 24 h: 12 lookups via Quad9, 2 min ago." Nothing when the log is off. */
private fun activityNote(res: Resources, config: AppConfig, seen: AppActivity?): String? = when {
    !config.logQueries -> null
    seen == null -> res.getString(R.string.apps_no_lookups_24h)
    seen.failed > 0 -> res.getString(
        R.string.apps_activity_failed,
        lookups(res, seen.count), profileName(res, config, seen.lastServer), ago(res, seen.lastMs), seen.failed,
    )
    else -> res.getString(R.string.apps_activity, lookups(res, seen.count), profileName(res, config, seen.lastServer), ago(res, seen.lastMs))
}

/** "All", then one chip per group that has apps on this phone. */
@Composable
private fun GroupChips(apps: List<InstalledApp>, selected: AppGroup?, onSelect: (AppGroup?) -> Unit) {
    val present = remember(apps) { AppGroup.entries.filter { g -> apps.any { it.group == g } } }
    if (present.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val colors = FilterChipDefaults.filterChipColors(selectedContainerColor = scheme.primary, selectedLabelColor = scheme.onPrimary)
    LazyRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { FilterChip(selected == null, colors = colors, onClick = { onSelect(null) }, label = { Text(stringResource(R.string.apps_group_all)) }) }
        items(present) { g -> FilterChip(selected == g, colors = colors, onClick = { onSelect(if (selected == g) null else g) }, label = { Text(stringResource(groupLabel(g))) }) }
    }
}
