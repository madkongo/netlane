package com.babapps.netlane.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.babapps.netlane.R
import com.babapps.netlane.core.store.DebugLog
import com.babapps.netlane.data.AppGraph
import com.babapps.netlane.diag.AppLog
import com.babapps.netlane.diag.DebugReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

private const val SHOWN_ENTRIES = 200
private const val REPORT_NAME = "netlane-debug.txt"

private val DEBUG_LOG = Setting(R.string.debug_title, R.string.debug_switch_sub, { it.debugLog }, { c, v -> c.copy(debugLog = v) }, { null })

/** Settings › About › Debug log: switch it on, repeat the problem, share the report. The newest lines are shown below. */
@Composable
fun DebugLogPage() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val config by AppGraph.config.config.collectAsStateWithLifecycle()
    var shown by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload, config.debugLog) { shown = withContext(Dispatchers.IO) { newestLines() } }
    // Back from repeating the problem: show what was written meanwhile.
    LifecycleResumeEffect(Unit) {
        reload++
        onPauseOrDispose {}
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) { saveReport(context, uri) }
            Toast.makeText(context, if (saved) R.string.debug_saved else R.string.settings_save_failed, Toast.LENGTH_SHORT).show()
        }
    }

    SwitchRows(listOf(DEBUG_LOG), config)
    MutedText(stringResource(R.string.debug_privacy), Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
    ActionRow(0, R.string.debug_share) {
        scope.launch {
            val file = withContext(Dispatchers.IO) { writeReport(context) }
            if (file != null) share(context, file) else Toast.makeText(context, R.string.settings_save_failed, Toast.LENGTH_SHORT).show()
        }
    }
    ActionRow(1, R.string.debug_save) { ExternalTrip.start(); save.launch(REPORT_NAME) }
    ActionRow(2, R.string.debug_delete) {
        scope.launch {
            withContext(Dispatchers.IO) {
                AppLog.clear()
                reports(context).deleteRecursively() // the copy made for sharing
            }
            reload++
        }
    }
    Spacer(Modifier.height(16.dp))
    when (val text = shown) {
        null -> Unit // still reading
        "" -> MutedText(stringResource(R.string.debug_empty), Modifier.padding(horizontal = 16.dp))
        else -> Text(
            text,
            Modifier.padding(horizontal = 16.dp),
            // Always English and left to right, like the report itself.
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val ACTIONS = 3

@Composable
private fun ActionRow(index: Int, @androidx.annotation.StringRes title: Int, onClick: () -> Unit) = Column {
    GroupRow(index, ACTIONS, onClick = onClick) {
        Text(stringResource(title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
    }
}

/** Newest first, so there is no scrolling to the end. */
private fun newestLines(): String =
    listOf(DebugLog.newestFirst(AppLog.read(), SHOWN_ENTRIES), AppLog.lastCrash().trimEnd()).filter { it.isNotBlank() }.joinToString("\n")

private fun reports(context: Context) = File(context.cacheDir, "reports")

/** A copy for the share sheet, in the one folder other apps can be given files from (see xml/shared_files.xml). */
private fun writeReport(context: Context): File? = try {
    File(reports(context).apply { mkdirs() }, REPORT_NAME).apply { writeText(DebugReport.build(context)) }
} catch (e: IOException) {
    AppLog.w("Netlane", "could not write the report", e)
    null
}

private fun saveReport(context: Context, uri: Uri): Boolean = try {
    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(DebugReport.build(context).toByteArray()) } != null
} catch (e: IOException) {
    AppLog.w("Netlane", "saving the report failed", e)
    false
} catch (e: SecurityException) {
    AppLog.w("Netlane", "saving the report failed", e)
    false
}

private fun share(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_EMAIL, arrayOf(SUPPORT_EMAIL))
        .putExtra(Intent.EXTRA_SUBJECT, "Netlane debug log")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri) // the share sheet needs the read permission too
    ExternalTrip.start()
    context.startActivity(Intent.createChooser(send, null))
}
