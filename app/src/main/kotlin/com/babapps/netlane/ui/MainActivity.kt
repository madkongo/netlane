package com.babapps.netlane.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.babapps.netlane.BuildConfig
import com.babapps.netlane.core.model.Lane
import com.babapps.netlane.core.model.LockedAction
import com.babapps.netlane.data.AppGraph
import com.babapps.netlane.diag.AppLog
import com.babapps.netlane.update.Updates
import com.babapps.netlane.vpn.TunnelControl

/** AppCompatActivity so a language picked in Netlane applies on Android 11 and 12 too (AppCompat's per-app language). */
class MainActivity : AppCompatActivity() {
    private companion object {
        const val KEY_UNLOCKED = "unlocked"
    }

    private val vpnApproval = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val onboarding = afterOnboardingPrompts
        if (onboarding != null) {
            afterOnboardingPrompts = null
            onboarding()
        } else if (result.resultCode == Activity.RESULT_OK) {
            startTunnel()
        } else {
            AppLog.i("Netlane", "Android's VPN question was not accepted")
            AppGraph.config.update { it.copy(enabled = false) }
        }
    }
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (afterOnboardingPrompts != null) askVpnApproval() else discloseThenAskVpn()
    }

    /** Set while onboarding asks for permissions: called when Android's prompts are done, whatever the answer. */
    private var afterOnboardingPrompts: (() -> Unit)? = null

    private val showVpnDisclosure = mutableStateOf(false)

    /** Parent lock: the PIN was entered since Netlane last came to the front. */
    private val unlocked = mutableStateOf(false)

    /** Bumped whenever the app locks again, so dialogs opened with the PIN don't stay open for the next person. */
    private val lockEpoch = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Turning the phone keeps the unlock; onStop never clears it then (see below), so this can't carry it further.
        unlocked.value = savedInstanceState?.getBoolean(KEY_UNLOCKED) == true
        enableEdgeToEdge()
        setContent {
            BabaTheme {
                val config by AppGraph.config.config.collectAsStateWithLifecycle()
                val openAppsTab = remember { mutableStateOf(false) }
                val supportPending = rememberSaveable { mutableStateOf(false) }
                val asksToOpen = config.parentLock?.asksFor(LockedAction.Open) == true && !unlocked.value
                if (!config.onboardingDone && !asksToOpen) {
                    Scaffold { padding ->
                        OnboardingScreen(
                            onAgreeVpn = ::onboardingPrompts,
                            onFinish = { openApps -> finishOnboarding(); openAppsTab.value = openApps },
                            modifier = Modifier.padding(padding),
                        )
                    }
                } else if (asksToOpen) {
                    Scaffold { padding ->
                        androidx.compose.foundation.layout.Box(Modifier.padding(padding)) {
                            LockScreen(config.parentLock!!, onUnlock = { unlocked.value = true })
                        }
                    }
                } else {
                    var waiting by remember { mutableStateOf<(() -> Unit)?>(null) }
                    val gate = remember {
                        object : PinGate {
                            override fun check(action: LockedAction, run: () -> Unit) {
                                val lock = AppGraph.config.config.value.parentLock
                                if (lock == null || unlocked.value || !lock.asksFor(action)) run() else waiting = run
                            }

                            override fun unlock() {
                                unlocked.value = true
                            }
                        }
                    }
                    key(lockEpoch.intValue) {
                        CompositionLocalProvider(LocalPinGate provides gate) {
                            MainScreen(
                                onToggle = { on -> if (on) toggle(true) else gate.check(LockedAction.TurnOff) { toggle(false) } },
                                startOnApps = openAppsTab,
                                mayOfferUpdate = !hasAfterUpdate(config, supportPending) && !showVpnDisclosure.value && waiting == null,
                            )
                            AfterUpdate(config, supportPending)
                        }
                    }
                    val lock = config.parentLock
                    if (lock == null) waiting = null // the lock was removed: nothing waits for a PIN any more
                    val run = waiting
                    if (lock != null && run != null) {
                        PinDialog(lock, onUnlock = { unlocked.value = true; waiting = null; run() }, onDismiss = { waiting = null })
                    }
                }
                if (showVpnDisclosure.value) {
                    VpnDisclosureDialog(
                        onAgree = {
                            showVpnDisclosure.value = false
                            AppGraph.config.update { it.copy(vpnDisclosureAccepted = true) }
                            askVpnApproval()
                        },
                        onDecline = {
                            showVpnDisclosure.value = false
                            AppGraph.config.update { it.copy(enabled = false) }
                        },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        AppGraph.log.dropOld()
        Updates.onAppOpened()
        // Back from a screen Netlane opened (file picker, Android settings): lock now if that took too long.
        if (unlocked.value && tripStarted && !ExternalTrip.endedInTime()) relock()
        tripStarted = false
    }

    override fun onStop() {
        super.onStop()
        when {
            isChangingConfigurations -> Unit // turning the phone: same person
            ExternalTrip.isLeaving() -> tripStarted = true // to a screen Netlane opened; onStart decides
            else -> relock() // locked again whenever Netlane leaves the screen
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_UNLOCKED, unlocked.value && isChangingConfigurations)
    }

    private var tripStarted = false

    private fun relock() {
        if (AppGraph.config.config.value.parentLock == null) return
        unlocked.value = false
        lockEpoch.intValue++
    }

    override fun onResume() {
        super.onResume()
        TunnelControl.recoverIfLeftOn(this)
        TunnelControl.resumeIfPauseOver(this)
        TunnelControl.syncAutoStart(this)
    }

    private fun toggle(on: Boolean) {
        if (!on) {
            AppGraph.config.update { it.copy(enabled = false) }
            TunnelControl.stop(this)
            return
        }
        val needsNotificationPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsNotificationPermission) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) else discloseThenAskVpn()
    }

    /** Play requires our own explanation, and the user's agreement, before Android's VPN prompt. */
    private fun discloseThenAskVpn() {
        val approved = VpnService.prepare(this) == null
        if (approved || AppGraph.config.config.value.vpnDisclosureAccepted) askVpnApproval() else showVpnDisclosure.value = true
    }

    private fun askVpnApproval() {
        val intent = VpnService.prepare(this)
        when {
            intent != null -> vpnApproval.launch(intent)
            afterOnboardingPrompts != null -> afterOnboardingPrompts?.also { afterOnboardingPrompts = null }?.invoke()
            else -> startTunnel()
        }
    }

    private fun onboardingPrompts(onDone: () -> Unit) {
        afterOnboardingPrompts = onDone
        val needsNotificationPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsNotificationPermission) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            askVpnApproval()
        }
    }

    /** Onboarding is over: switch Netlane on if Android allowed the VPN. */
    private fun finishOnboarding() {
        AppGraph.config.update { it.copy(onboardingDone = true, notesSeenFor = BuildConfig.VERSION_CODE) }
        if (VpnService.prepare(this) == null) startTunnel()
    }

    private fun startTunnel() {
        AppGraph.config.update { it.copy(enabled = true) }
        TunnelControl.start(this)
    }
}

private enum class Tab(@androidx.annotation.StringRes val label: Int, val icon: Int, val colour: Lane?) {
    Home(com.babapps.netlane.R.string.tab_home, com.babapps.netlane.R.drawable.ic_tab_home, null),
    Apps(com.babapps.netlane.R.string.tab_apps, com.babapps.netlane.R.drawable.ic_tab_apps, Lane.Ads),
    Servers(com.babapps.netlane.R.string.tab_servers, com.babapps.netlane.R.drawable.ic_tab_servers, Lane.Open),
    Log(com.babapps.netlane.R.string.tab_log, com.babapps.netlane.R.drawable.ic_tab_log, Lane.Safe),
}

@androidx.compose.runtime.Composable
private fun MainScreen(onToggle: (Boolean) -> Unit, startOnApps: androidx.compose.runtime.MutableState<Boolean>, mayOfferUpdate: Boolean) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var settings by rememberSaveable { mutableStateOf(false) }
    if (startOnApps.value) {
        tab = Tab.Apps.ordinal
        startOnApps.value = false
    }
    if (settings) {
        Scaffold { padding -> SettingsScreen(onBack = { settings = false }, modifier = Modifier.padding(padding)) }
        return
    }
    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                Tab.entries.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { TabIcon(t.icon, t.colour) },
                        colors = tabColors(t.colour),
                        label = { Text(androidx.compose.ui.res.stringResource(t.label), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) },
                    )
                }
            }
        },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (Tab.entries[tab]) {
            Tab.Home -> HomeScreen(onToggle, onOpenSettings = { settings = true }, onOpenApps = { tab = Tab.Apps.ordinal }, mayOfferUpdate = mayOfferUpdate, modifier = modifier)
            Tab.Apps -> AppsScreen(modifier)
            Tab.Servers -> ServersScreen(modifier)
            Tab.Log -> LogScreen(modifier)
        }
    }
}
