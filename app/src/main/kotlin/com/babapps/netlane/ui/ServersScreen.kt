package com.babapps.netlane.ui

import com.babapps.netlane.core.model.Lane
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.babapps.netlane.core.dns.DnsWire
import com.babapps.netlane.core.model.AppChoice
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.NetworkMatch
import com.babapps.netlane.core.model.NetworkRule
import androidx.compose.ui.unit.sp
import com.babapps.netlane.core.model.BuiltInServers
import com.babapps.netlane.core.model.NextDns
import com.babapps.netlane.core.model.ServerAddress
import com.babapps.netlane.core.model.ServerProfile
import com.babapps.netlane.core.model.laneOf
import com.babapps.netlane.core.model.LockedAction
import com.babapps.netlane.data.AppGraph
import com.babapps.netlane.core.engine.Speed
import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.babapps.netlane.vpn.TunnelControl
import com.babapps.netlane.vpn.TunnelStatus
import com.babapps.netlane.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.UUID
import kotlin.random.Random

@Composable
fun ServersScreen(modifier: Modifier = Modifier) {
    val config by AppGraph.config.config.collectAsStateWithLifecycle()
    val results = remember { mutableStateMapOf<String, TestResult>() }
    val scope = rememberCoroutineScope()
    var testingAll by remember { mutableStateOf(false) }
    var fastest by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var adding by remember { mutableStateOf(false) }
    val gate = LocalPinGate.current
    var deleting by remember { mutableStateOf<ServerProfile?>(null) }
    val builtInIds = remember { BuiltInServers.all.map { it.id }.toSet() }
    val profiles = config.allProfiles
    val status by TunnelControl.status.collectAsStateWithLifecycle()
    val running = status is TunnelStatus.Running

    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        ScreenHeader(stringResource(R.string.servers_title), stringResource(R.string.servers_subtitle)) {
            FilledTonalButton(onClick = { gate.check(LockedAction.Change) { adding = true } }) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.servers_add), Modifier.padding(start = 6.dp), fontWeight = FontWeight.SemiBold)
            }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
            item { NetworkRules(config) }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle(stringResource(R.string.servers_all), Modifier.weight(1f))
                    OutlinedButton(
                        onClick = {
                            testingAll = true
                            fastest = null
                            scope.launch {
                                fastest = testAll(profiles) { id, text -> results[id] = text }
                                testingAll = false
                            }
                        },
                        enabled = !testingAll,
                        modifier = Modifier.padding(top = 12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                    ) { Text(stringResource(if (testingAll) R.string.servers_testing else R.string.servers_test_all)) }
                }
            }
            fastest?.let { (id, ms) ->
                item { FastestCard(profileName(LocalResources.current, config, id), ms, laneOf(id), isDefault = id == config.defaultProfileId) {
                    gate.check(LockedAction.Change) { AppGraph.config.update { it.copy(defaultProfileId = id) } }
                } }
            }
            item { LaneKey(Modifier.padding(start = 4.dp, top = if (fastest == null) 0.dp else 12.dp, bottom = 12.dp)) }
            items(profiles, key = { it.id }) { profile ->
                ServerRow(
                    profile = profile,
                    isDefault = profile.id == config.defaultProfileId,
                    result = results[profile.id],
                    canDelete = profile.id !in builtInIds,
                    isLit = running,
                    onTest = {
                        results[profile.id] = TestResult.Testing
                        scope.launch { results[profile.id] = test(profile.id) }
                    },
                    onDelete = { gate.check(LockedAction.Change) { deleting = profile } },
                )
            }
        }
    }
    if (adding) AddServerDialog(onDismiss = { adding = false }) { profile ->
        AppGraph.config.update { it.copy(customProfiles = it.customProfiles + profile) }
        adding = false
    }
    deleting?.let { profile ->
        BabaDialog(
            title = stringResource(R.string.servers_delete_title, profile.name),
            onDismiss = { deleting = null },
            confirmText = stringResource(R.string.servers_delete),
            onConfirm = { delete(profile.id); deleting = null },
            destructive = true,
        ) { MutedText(stringResource(R.string.servers_delete_body)) }
    }
}

/** A server test's outcome, shown as a small label. */
private sealed interface TestResult {
    data object Testing : TestResult
    data class Ms(val ms: Long) : TestResult
    data class Failed(@StringRes val text: Int, val code: Int = 0) : TestResult
}

private sealed interface TryResult {
    data class Ok(val ms: Long) : TryResult
    data class Failed(val result: TestResult.Failed) : TryResult
}

@Composable
private fun testText(result: TestResult): String = when (result) {
    TestResult.Testing -> stringResource(R.string.servers_testing)
    is TestResult.Ms -> stringResource(R.string.servers_ms, result.ms)
    is TestResult.Failed -> stringResource(result.text, result.code)
}

private suspend fun tryOnce(profileId: String): TryResult = withContext(Dispatchers.IO) {
    val upstream = AppGraph.upstreams.get(profileId) ?: return@withContext TryResult.Failed(TestResult.Failed(R.string.servers_test_unknown))
    val query = DnsWire.buildQuery("example.com", DnsWire.TYPE_A, Random.nextInt(0x10000))
    val started = System.nanoTime()
    try {
        val answer = withTimeout(TEST_TIMEOUT_MS) { upstream.exchange(query) }
        val ms = (System.nanoTime() - started) / 1_000_000
        com.babapps.netlane.diag.AppLog.i("Netlane", "test ${AppGraph.serverForLog(profileId)}: $ms ms rcode=${DnsWire.rcode(answer)}")
        if (DnsWire.rcode(answer) == DnsWire.RCODE_NOERROR) TryResult.Ok(ms) else TryResult.Failed(TestResult.Failed(R.string.servers_test_error, DnsWire.rcode(answer)))
    } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
        com.babapps.netlane.diag.AppLog.w("Netlane", "test ${AppGraph.serverForLog(profileId)}: no answer")
        TryResult.Failed(TestResult.Failed(R.string.servers_test_no_answer))
    } catch (e: Exception) {
        com.babapps.netlane.diag.AppLog.w("Netlane", "test ${AppGraph.serverForLog(profileId)} failed", e)
        TryResult.Failed(TestResult.Failed(R.string.servers_test_cant_connect))
    }
}

/** One server, up to [Speed.TRIES] lookups in a row; the median time. Stops at the first failure, so a dead server costs one wait. */
private suspend fun test(profileId: String): TestResult {
    val times = ArrayList<Long?>()
    repeat(Speed.TRIES) {
        when (val r = tryOnce(profileId)) {
            is TryResult.Ok -> times += r.ms
            is TryResult.Failed -> return r.result
        }
    }
    return Speed.typical(times)?.let { TestResult.Ms(it) } ?: TestResult.Failed(R.string.servers_test_no_answer)
}

/** Tests every server at once and returns the fastest encrypted one with its time. */
private suspend fun testAll(profiles: List<ServerProfile>, show: (String, TestResult) -> Unit): Pair<String, Long>? = coroutineScope {
    profiles.forEach { show(it.id, TestResult.Testing) }
    val typical = profiles.map { p ->
        async {
            val result = test(p.id)
            show(p.id, result)
            p.id to (result as? TestResult.Ms)?.ms
        }
    }.awaitAll().toMap()
    Speed.fastest(profiles, typical)?.let { it to typical.getValue(it)!! }
}

@Composable
private fun FastestCard(name: String, ms: Long, lane: Lane, isDefault: Boolean, onUse: () -> Unit) {
    GroupRow(0, 1, onClick = null) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.servers_fastest), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.servers_fastest_value, name, ms), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        if (isDefault) Label(stringResource(R.string.common_default), LabelKind.Server, lane = lane)
        else FilledTonalButton(onClick = onUse) { Text(stringResource(R.string.servers_use_it), fontWeight = FontWeight.SemiBold) }
    }
}

/** Removes a custom server; apps that used it go back to Default, and so does the default itself. */
private fun delete(id: String) = AppGraph.config.update { c ->
    c.copy(
        customProfiles = c.customProfiles.filterNot { it.id == id },
        appRules = c.appRules.filterValues { it != AppChoice.UseProfile(id) },
        defaultProfileId = if (c.defaultProfileId == id) BuiltInServers.DEFAULT_ID else c.defaultProfileId,
        backupProfileId = c.backupProfileId.takeIf { it != id },
    )
}

@Composable
private fun ServerRow(
    profile: ServerProfile,
    isDefault: Boolean,
    result: TestResult?,
    canDelete: Boolean,
    isLit: Boolean,
    onTest: () -> Unit,
    onDelete: () -> Unit,
) {
    val res = LocalResources.current
    LaneRow(laneOf(profile.id), Modifier.padding(bottom = CARD_GAP), isLit) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    serverName(res, profile),
                    Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (isDefault) Label(stringResource(R.string.common_default), LabelKind.Server, lane = laneOf(profile.id))
            }
            serverNote(res, profile).takeIf { it.isNotEmpty() }?.let { MutedText(it) }
            Text(
                describe(res, profile),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            result?.let {
                Label(testText(it), if (it is TestResult.Failed) LabelKind.Bad else LabelKind.Good, Modifier.padding(top = 6.dp))
            }
        }
        OutlinedButton(onClick = onTest, enabled = result != TestResult.Testing, contentPadding = PaddingValues(horizontal = 14.dp)) {
            Text(stringResource(R.string.servers_test))
        }
        if (canDelete) IconButton(onClick = onDelete) {
            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.servers_delete_desc, profile.name), tint = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun AddServerDialog(onDismiss: () -> Unit, onAdd: (ServerProfile) -> Unit) {
    var nextDns by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    val transport = if (nextDns) NextDns.transport(address) else ServerAddress.parse(address)
    val error = address.isNotBlank() && transport == null
    val noKeyboardFixes = KeyboardOptions(
        // Addresses, not words: no auto-capitalising "dns" to "DNS" or autocorrect.
        capitalization = KeyboardCapitalization.None,
        autoCorrectEnabled = false,
        keyboardType = KeyboardType.Uri,
    )
    BabaDialog(
        title = stringResource(R.string.servers_add_title),
        onDismiss = onDismiss,
        confirmText = stringResource(R.string.servers_add),
        confirmEnabled = transport != null,
        onConfirm = {
            val fallbackName = if (nextDns) "NextDNS ${NextDns.id(address)}" else hostOf(address)
            transport?.let { onAdd(ServerProfile("custom-" + UUID.randomUUID(), name.trim().ifBlank { fallbackName }, it)) }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PillSwitcher(listOf(false to stringResource(R.string.servers_address), true to "NextDNS"), nextDns, { nextDns = it; address = "" })
            BabaTextField(name, { name = it }, stringResource(R.string.servers_name_optional))
            if (nextDns) {
                BabaTextField(
                    address, { address = it },
                    label = stringResource(R.string.servers_nextdns_id),
                    isError = error,
                    supportingText = stringResource(if (error) R.string.servers_nextdns_error else R.string.servers_nextdns_hint),
                    keyboardOptions = noKeyboardFixes,
                )
            } else {
                BabaTextField(
                    address, { address = it },
                    label = stringResource(R.string.servers_address),
                    isError = error,
                    supportingText = stringResource(if (error) R.string.servers_address_error else R.string.servers_address_hint),
                    keyboardOptions = noKeyboardFixes,
                )
            }
        }
    }
}


/** "https://dns.example.org/dns-query" → "dns.example.org", used as the name when none is given. */
private fun hostOf(address: String): String =
    address.trim().substringAfter("://").substringBefore('/').substringBefore(':').ifBlank { address.trim() }
private const val TEST_TIMEOUT_MS = 5_000L

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)

private val NETWORK_SLOTS = listOf(NetworkMatch.AnyWifi, NetworkMatch.Mobile)

/** "Wi-Fi" or "Mobile data": a network slot's name, also its dialog's title. */
@StringRes
fun slotTitle(match: NetworkMatch): Int = if (match == NetworkMatch.Mobile) R.string.common_mobile_data else R.string.common_wifi

/** "By network": a different main server on Wi-Fi or mobile data. */
@Composable
private fun NetworkRules(config: AppConfig) {
    var editing by remember { mutableStateOf<NetworkMatch?>(null) }
    val gate = LocalPinGate.current
    val res = LocalResources.current
    SectionTitle(stringResource(R.string.servers_by_network))
    NETWORK_SLOTS.forEachIndexed { i, match ->
        val rule = config.networkRules.firstOrNull { it.match == match }
        GroupRow(i, NETWORK_SLOTS.size, onClick = { gate.check(LockedAction.Change) { editing = match } }) {
            Text(stringResource(slotTitle(match)), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            if (rule == null) Label(stringResource(R.string.servers_main_server), LabelKind.Default)
            else Label(profileName(res, config, rule.profileId), LabelKind.Server, lane = laneOf(rule.profileId))
        }
    }
    editing?.let { match ->
        NetworkServerDialog(config, match, stringResource(slotTitle(match))) { editing = null }
    }
}

/** Pick the server for one network slot; "Main server" removes the rule. */
@Composable
fun NetworkServerDialog(config: AppConfig, match: NetworkMatch, label: String, onDone: () -> Unit) {
    val current = config.networkRules.firstOrNull { it.match == match }?.profileId
    val res = LocalResources.current
    ChoiceDialog(
        title = label,
        choices = listOf(Choice<String?>(null, stringResource(R.string.servers_main_server), profileName(res, config, config.defaultProfileId))) +
            config.allProfiles.map { serverChoice<String?>(res, it.id, it) },
        selected = current,
        onPick = { id ->
            AppGraph.config.update { c ->
                val others = c.networkRules.filterNot { it.match == match }
                c.copy(networkRules = if (id == null) others else others + NetworkRule(match, id))
            }
            onDone()
        },
        onDismiss = onDone,
    )
}
