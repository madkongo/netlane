package com.babapps.netlane.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.babapps.netlane.BuildConfig
import com.babapps.netlane.R
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.update.WhatsNew
import com.babapps.netlane.data.AppGraph

private const val RELEASES_PAGE = "https://github.com/madkongo/netlane/releases"

private class ReleaseNote(val code: Int, val version: String, @param:StringRes val lines: List<Int>)

/** Add each release at the top. A release without an entry shows nothing after the update. */
private val NOTES = listOf(
    ReleaseNote(21, "1.0.1", listOf(R.string.whatsnew_101)),
    ReleaseNote(20, "1.0", listOf(R.string.whatsnew_100)),
)

private fun dueNotes(config: AppConfig) = WhatsNew.due(NOTES.map { it.code }, config.notesSeenFor, BuildConfig.VERSION_CODE)

/** Whether [AfterUpdate] has a window on screen: other pop-ups wait for it. */
fun hasAfterUpdate(config: AppConfig, supportPending: MutableState<Boolean>) = supportPending.value || dueNotes(config).isNotEmpty()

/** After an update: what changed, once per version, and then the support window. [supportPending] must outlive the parent lock. */
@Composable
fun AfterUpdate(config: AppConfig, supportPending: MutableState<Boolean>) {
    val due = dueNotes(config)
    if (due.isNotEmpty()) {
        WhatsNewDialog(NOTES.filter { it.code in due }) {
            supportPending.value = true
            AppGraph.config.update { it.copy(notesSeenFor = BuildConfig.VERSION_CODE) }
        }
    } else if (supportPending.value) {
        SupportDialog(onDismiss = { supportPending.value = false })
    }
}

@Composable
private fun WhatsNewDialog(notes: List<ReleaseNote>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    BabaDialog(
        title = stringResource(R.string.whatsnew_title),
        onDismiss = onDismiss,
        confirmText = stringResource(R.string.whatsnew_ok),
        onConfirm = onDismiss,
        dismissText = null,
        dismissOnOutside = false,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            notes.forEach { note ->
                Text(ltr(note.version), Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                note.lines.forEach { line ->
                    Row(Modifier.padding(top = 6.dp)) {
                        Text("•", Modifier.padding(end = 8.dp))
                        Text(stringResource(line), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            TextButton(onClick = { openPage(context, RELEASES_PAGE) }, Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.whatsnew_all)) }
        }
    }
}
