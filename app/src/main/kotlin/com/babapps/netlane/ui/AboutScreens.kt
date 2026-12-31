package com.babapps.netlane.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.babapps.netlane.BuildConfig
import com.babapps.netlane.R

/** The pages opened from Settings › About. */
enum class AboutPage { Help, DebugLog, Licences }

internal const val SUPPORT_EMAIL = "supportbabapps@gmail.com"

/** What ships inside the app. Every one is Apache 2.0 except the last, which okhttp carries as a data file. */
private val LIBRARIES = listOf(
    "AndroidX and Jetpack Compose" to "The Android Open Source Project · Apache 2.0",
    "Kotlin, kotlinx.coroutines, kotlinx.serialization" to "JetBrains and contributors · Apache 2.0",
    "OkHttp and Okio" to "Square, Inc. · Apache 2.0",
    "Guava ListenableFuture" to "The Guava Authors · Apache 2.0",
    "JSpecify" to "The JSpecify Authors · Apache 2.0",
    "Public Suffix List" to "Mozilla Foundation and contributors · MPL 2.0 · publicsuffix.org · mozilla.org/MPL/2.0",
)

@Composable
fun AboutRows(onOpen: (AboutPage) -> Unit) = Column {
    val context = LocalContext.current
    var support by rememberSaveable { mutableStateOf(false) }
    GroupRow(0, 6, onClick = { onOpen(AboutPage.Help) }) { RowTitle(stringResource(R.string.help_title)) }
    GroupRow(1, 6, onClick = { support = true }) { RowTitle(stringResource(R.string.support_title)) }
    GroupRow(2, 6, onClick = { openPage(context, GROUP_PAGE) }) { RowTitle(stringResource(R.string.group_title)) }
    GroupRow(3, 6, onClick = { onOpen(AboutPage.DebugLog) }) { RowTitle(stringResource(R.string.debug_title)) }
    GroupRow(4, 6, onClick = { onOpen(AboutPage.Licences) }) { RowTitle(stringResource(R.string.licences_title)) }
    GroupRow(5, 6) {
        RowTitle(stringResource(R.string.app_name), Modifier.weight(1f))
        MutedText(ltr(BuildConfig.VERSION_NAME))
    }
    if (support) SupportDialog(onDismiss = { support = false })
}

@Composable
fun AboutPageScreen(page: AboutPage, onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)
    val title = when (page) {
        AboutPage.Help -> R.string.help_title
        AboutPage.DebugLog -> R.string.debug_title
        AboutPage.Licences -> R.string.licences_title
    }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back)) }
            Text(stringResource(title), fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        }
        when (page) {
            AboutPage.Help -> Help()
            AboutPage.DebugLog -> DebugLogPage()
            AboutPage.Licences -> Licences()
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Help() {
    val context = LocalContext.current
    // The answers name tabs and settings with their real, translated labels.
    val topics = listOf(
        stringResource(R.string.help_q_server) to stringResource(R.string.help_a_server),
        stringResource(R.string.help_q_sites) to stringResource(R.string.help_a_sites, stringResource(R.string.settings_backup_server)),
        stringResource(R.string.help_q_stops) to stringResource(R.string.help_a_stops, stringResource(R.string.settings_auto_restart)),
        stringResource(R.string.help_q_vpn) to stringResource(R.string.help_a_vpn, stringResource(R.string.settings_no_vpn)),
    )
    topics.forEachIndexed { i, (question, answer) ->
        GroupRow(i, topics.size) {
            Column {
                RowTitle(question)
                MutedText(answer)
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    GroupRow(0, 1, onClick = { sendEmail(context) }) {
        Column {
            RowTitle(stringResource(R.string.help_email))
            MutedText(ltr(SUPPORT_EMAIL))
        }
    }
}

@Composable
private fun Licences() {
    LIBRARIES.forEachIndexed { i, (name, licence) ->
        GroupRow(i, LIBRARIES.size) {
            Column {
                RowTitle(ltr(name))
                MutedText(ltr(licence))
            }
        }
    }
    val res = LocalResources.current
    val apache = remember { unwrapped(res.openRawResource(R.raw.apache_2_0).bufferedReader().use { it.readText() }) }
    Text(
        apache,
        Modifier.padding(top = 20.dp),
        // Legal text, in English only: always left to right.
        style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** The licence file is broken into lines for a wide page; let each paragraph fill the phone's own width instead. */
private fun unwrapped(text: String): String =
    text.trim().split(Regex("\\n\\s*\\n")).joinToString("\n\n") { p -> p.lines().joinToString(" ") { it.trim() } }

@Composable
private fun RowTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)

private fun sendEmail(context: Context) {
    ExternalTrip.start() // a short trip: the parent lock stays open, as for the other outside screens
    try {
        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$SUPPORT_EMAIL")))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, SUPPORT_EMAIL, Toast.LENGTH_LONG).show() // no email app: at least show the address
    }
}
