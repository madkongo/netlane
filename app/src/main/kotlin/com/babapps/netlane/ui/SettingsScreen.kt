package com.babapps.netlane.ui

import com.babapps.netlane.core.model.ThemeMode
import com.babapps.netlane.core.model.Lane
import com.babapps.netlane.core.model.laneOf
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import com.babapps.netlane.core.model.BuiltInServers
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.babapps.netlane.R
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.LockedAction
import com.babapps.netlane.data.AppGraph
import com.babapps.netlane.update.UpdateSettings

/** [guard]: what switching it needs from the parent lock; null = nothing. */
internal data class Setting(
    @StringRes val title: Int,
    @StringRes val subtitle: Int,
    val value: (AppConfig) -> Boolean,
    val set: (AppConfig, Boolean) -> AppConfig,
    val guard: (Boolean) -> LockedAction? = { LockedAction.Change },
)

/** Switching it off weakens protection, so that also needs the turn-off PIN. */
private val offNeedsTurnOffPin: (Boolean) -> LockedAction = { on -> if (on) LockedAction.Change else LockedAction.TurnOffOrChange }

private val CONNECTION_SWITCHES = listOf(
    Setting(R.string.settings_start_with_phone, R.string.settings_start_with_phone_sub, { it.startOnBoot }, { c, v -> c.copy(startOnBoot = v) }, offNeedsTurnOffPin),
    Setting(R.string.settings_auto_restart, R.string.settings_auto_restart_sub, { it.autoRestart }, { c, v -> c.copy(autoRestart = v) }, offNeedsTurnOffPin),
)
private val PRIVACY_SWITCHES = listOf(
    Setting(R.string.settings_keep_log, R.string.settings_keep_log_sub, { it.logQueries }, { c, v -> c.copy(logQueries = v) }),
)
private val PHONE_COLOURS = Setting(R.string.settings_phone_colours, R.string.settings_phone_colours_sub, { it.useDynamicColor }, { c, v -> c.copy(useDynamicColor = v) }, { null })
private val hasPhoneColours = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
fun SettingsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    var about by rememberSaveable { mutableStateOf<AboutPage?>(null) }
    val scroll = rememberScrollState() // kept while an About page is open, so Back returns to the same place
    about?.let { page ->
        AboutPageScreen(page, onBack = { about = null }, modifier = modifier)
        return
    }
    BackHandler(onBack = onBack)
    val config by AppGraph.config.config.collectAsStateWithLifecycle()
    Column(modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back)) }
            Text(stringResource(R.string.settings_title), fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        }
        SectionTitle(R.string.settings_section_look, isFirst = true)
        AppearanceRows(config)

        SectionTitle(R.string.settings_section_connection)
        SwitchRows(CONNECTION_SWITCHES, config)
        BackupServerRow(config)
        NoVpnRow(config)
        Text(
            stringResource(R.string.settings_one_vpn),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
        )

        SectionTitle(R.string.settings_section_privacy)
        SwitchRows(PRIVACY_SWITCHES, config)
        ParentLockRow(config)

        SectionTitle(R.string.settings_section_file)
        SettingsFileRows()

        UpdateSettings()

        SectionTitle(R.string.settings_section_about)
        AboutRows(onOpen = { about = it })
        Spacer(Modifier.height(24.dp))
    }
}

/** The name of a group of settings. */
@Composable
internal fun SectionTitle(@StringRes title: Int, isFirst: Boolean = false) = Text(
    stringResource(title),
    Modifier.padding(start = 16.dp, top = if (isFirst) 4.dp else 28.dp, bottom = 8.dp).semantics { heading() },
    fontSize = 14.sp,
    fontWeight = FontWeight.SemiBold,
    color = MaterialTheme.colorScheme.primary,
)

/** One rounded group of on/off settings. */
@Composable
internal fun SwitchRows(settings: List<Setting>, config: AppConfig, first: Int = 0, count: Int = settings.size) {
    val gate = LocalPinGate.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        settings.forEachIndexed { i, s ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 72.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainer, groupShape(first + i, count))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(s.title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text(stringResource(s.subtitle), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = s.value(config), onCheckedChange = { v ->
                    val change = { AppGraph.config.update { s.set(it, v) } }
                    s.guard(v)?.let { gate.check(it, change) } ?: change()
                })
            }
        }
    }
}

/** Language, theme and (Android 12+) the phone's own colours. Anyone may change these: not behind the parent lock. */
@Composable
private fun AppearanceRows(config: AppConfig) {
    var pickingLanguage by rememberSaveable { mutableStateOf(false) }
    var pickingTheme by rememberSaveable { mutableStateOf(false) }
    val count = if (hasPhoneColours) 3 else 2
    val themes = listOf(
        ThemeMode.System to stringResource(R.string.settings_theme_system),
        ThemeMode.Light to stringResource(R.string.settings_theme_light),
        ThemeMode.Dark to stringResource(R.string.settings_theme_dark),
    )
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        GroupRow(0, count, onClick = { pickingLanguage = true }) {
            Text(stringResource(R.string.common_language), Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Label(currentLanguageLabel(), LabelKind.Default)
        }
        GroupRow(1, count, onClick = { pickingTheme = true }) {
            Text(stringResource(R.string.settings_theme), Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Label(themes.first { it.first == config.theme }.second, LabelKind.Default)
        }
        if (hasPhoneColours) SwitchRows(listOf(PHONE_COLOURS), config, first = 2, count = count)
    }
    if (pickingLanguage) LanguageDialog(onDismiss = { pickingLanguage = false })
    if (pickingTheme) {
        ChoiceDialog(
            title = stringResource(R.string.settings_theme),
            choices = themes.map { (mode, name) -> Choice(mode, name) },
            selected = config.theme,
            onPick = { mode -> AppGraph.config.update { it.copy(theme = mode) }; pickingTheme = false },
            onDismiss = { pickingTheme = false },
        )
    }
}

/** The server used while the chosen one isn't answering. */
@Composable
private fun BackupServerRow(config: AppConfig) {
    var picking by remember { mutableStateOf(false) }
    val gate = LocalPinGate.current
    val current = config.backupProfileId
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 72.dp)
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(20.dp))
            .clickable { gate.check(LockedAction.Change) { picking = true } }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(R.string.settings_backup_server), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            MutedText(stringResource(R.string.settings_backup_server_sub))
        }
        val res = LocalResources.current
        Label(current?.let { profileName(res, config, it) } ?: stringResource(R.string.settings_backup_none), if (current == null) LabelKind.Default else LabelKind.Server, lane = current?.let(::laneOf) ?: Lane.None)
    }
    if (picking) {
        val res = LocalResources.current
        ChoiceDialog(
            title = stringResource(R.string.settings_backup_server),
            choices = listOf(
                Choice<String?>(null, stringResource(R.string.settings_backup_none), ""),
                Choice<String?>(BuiltInServers.AUTO_BACKUP, stringResource(R.string.common_automatic), stringResource(R.string.settings_backup_auto_sub)),
            ) + config.allProfiles.map { serverChoice<String?>(res, it.id, it) },
            selected = current,
            onPick = { id -> AppGraph.config.update { it.copy(backupProfileId = id) }; picking = false },
            onDismiss = { picking = false },
        )
    }
}
