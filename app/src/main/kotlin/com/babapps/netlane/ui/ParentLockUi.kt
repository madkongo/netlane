package com.babapps.netlane.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextFieldDefaults
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import com.babapps.netlane.R
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.LockedAction
import com.babapps.netlane.core.model.ParentLock
import com.babapps.netlane.data.AppGraph
import com.babapps.netlane.vpn.TunnelNotifications
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Wrong PINs in a row before a wait, and how long the wait is. */
private const val TRIES_BEFORE_WAIT = 5
private const val WAIT_MS = 30_000L

@Composable
private fun PinField(value: String, onChange: (String) -> Unit, label: String, isError: Boolean = false) = OutlinedTextField(
    value = value,
    onValueChange = { onChange(it.filter(Char::isDigit).take(8)) },
    label = { Text(label) },
    singleLine = true,
    isError = isError,
    visualTransformation = PasswordVisualTransformation(),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
    shape = RoundedCornerShape(14.dp),
    colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
)

/** Shown instead of the app while the parent lock guards opening it and the PIN hasn't been entered. */
@Composable
fun LockScreen(lock: ParentLock, onUnlock: () -> Unit) {
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.widthIn(max = 360.dp).lightRim(28.dp).background(MaterialTheme.colorScheme.surfaceContainer).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.lock_locked_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            MutedText(stringResource(R.string.lock_enter_pin))
            PinEntry(lock, onUnlock, buttonText = stringResource(R.string.lock_unlock))
        }
    }
}

/** PIN field and button, with the wait after too many wrong tries. Used by the lock screen and the PIN dialog. */
@Composable
fun PinEntry(lock: ParentLock, onUnlock: () -> Unit, buttonText: String) {
    val context = LocalContext.current
    // Kept outside the screen's memory so closing or rotating the app doesn't reset the wait. Never backed up.
    val prefs = remember { context.getSharedPreferences("parent_lock", android.content.Context.MODE_PRIVATE) }
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableIntStateOf(prefs.getInt("wrong", 0)) }
    var waitUntil by remember { mutableLongStateOf(prefs.getLong("waitUntil", 0L)) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var checking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(waitUntil) {
        while (System.currentTimeMillis() < waitUntil) { now = System.currentTimeMillis(); delay(1_000) }
        now = System.currentTimeMillis()
    }
    val waiting = now < waitUntil
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PinField(pin, { pin = it }, stringResource(R.string.lock_pin), isError = wrong > 0 && pin.isEmpty())
            when {
                waiting -> MutedText(stringResource(R.string.lock_wait, (waitUntil - now + 999) / 1000))
                wrong > 0 -> Text(stringResource(R.string.lock_wrong_pin), color = MaterialTheme.colorScheme.error)
            }
            LightButton(
                buttonText,
                isEnabled = ParentLock.isValidPin(pin) && !waiting && !checking,
                onClick = {
                    checking = true
                    scope.launch {
                        val ok = withContext(Dispatchers.Default) { lock.opens(pin) }
                        checking = false
                        if (ok) {
                            prefs.edit().clear().apply()
                            onUnlock()
                            return@launch
                        }
                        wrong++
                        pin = ""
                        if (wrong % TRIES_BEFORE_WAIT == 0) waitUntil = System.currentTimeMillis() + WAIT_MS
                        prefs.edit().putInt("wrong", wrong).putLong("waitUntil", waitUntil).apply()
                    }
                },
            )
    }
}

/** Settings row: turn the parent lock on (choose a PIN) or off. */
@Composable
fun ParentLockRow(config: AppConfig) {
    var setting by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val gate = LocalPinGate.current
    val lock = config.parentLock
    val rows = if (lock == null) 2 else 2 + LOCK_CHOICES.size
    Column(Modifier.padding(top = 12.dp)) {
        val turnOff = {
            gate.check(LockedAction.LockSettings) {
                AppGraph.config.update { it.copy(parentLock = null) }
                TunnelNotifications.refreshRunning(context)
            }
        }
        GroupRow(0, rows, onClick = { if (lock == null) setting = true else turnOff() }) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(stringResource(R.string.lock_parent_lock), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                MutedText(stringResource(R.string.lock_parent_lock_sub))
            }
            Switch(
                checked = lock != null,
                onCheckedChange = { on -> if (on) setting = true else turnOff() },
            )
        }
        if (lock != null) {
            LOCK_CHOICES.forEachIndexed { i, choice ->
                val isOn = choice.value(lock)
                // At least one stays on; otherwise the lock guards nothing.
                val isLast = isOn && LOCK_CHOICES.count { it.value(lock) } == 1
                val flip = {
                    if (!isLast) gate.check(LockedAction.LockSettings) {
                        // The model refuses to switch off the last choice, even if two taps land in one frame.
                        AppGraph.config.update { c -> c.copy(parentLock = c.parentLock?.with(choice.action, !isOn)) }
                        TunnelNotifications.refreshRunning(context)
                    }
                }
                GroupRow(1 + i, rows, onClick = flip) {
                    Text(stringResource(choice.title), Modifier.weight(1f).padding(start = 8.dp, end = 12.dp), style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = isOn, enabled = !isLast, onCheckedChange = { flip() })
                }
            }
        }
        GroupRow(rows - 1, rows, onClick = { ExternalTrip.start(); context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS)) }) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.lock_always_on), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                MutedText(stringResource(R.string.lock_always_on_sub))
            }
        }
    }
    if (setting) SetPinDialog(onLocked = gate::unlock, onDone = { setting = false })
}

@Composable
private fun SetPinDialog(onLocked: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val mismatch = again.length >= pin.length && again.isNotEmpty() && again != pin
    BabaDialog(
        title = stringResource(R.string.lock_choose_pin),
        onDismiss = onDone,
        confirmText = stringResource(R.string.lock_lock),
        confirmEnabled = ParentLock.isValidPin(pin) && pin == again,
        onConfirm = {
            val lock = ParentLock.create(pin)
            if (lock != null) {
                AppGraph.config.update { it.copy(parentLock = lock) }
                onLocked() // the parent just typed it twice; don't lock them out of the choices below
            }
            TunnelNotifications.refreshRunning(context)
            onDone()
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MutedText(stringResource(R.string.lock_choose_pin_body))
            PinField(pin, { pin = it }, stringResource(R.string.lock_pin))
            PinField(again, { again = it }, stringResource(R.string.lock_pin_again), isError = mismatch)
        }
    }
}

private class LockChoice(@StringRes val title: Int, val action: LockedAction) {
    fun value(lock: ParentLock) = lock.asksFor(action)
}

private val LOCK_CHOICES = listOf(
    LockChoice(R.string.lock_ask_open, LockedAction.Open),
    LockChoice(R.string.lock_ask_turn_off, LockedAction.TurnOff),
    LockChoice(R.string.lock_ask_change, LockedAction.Change),
)
