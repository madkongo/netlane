package com.babapps.netlane.ui

import android.content.Context
import android.net.Uri
import com.babapps.netlane.diag.AppLog
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import com.babapps.netlane.R
import com.babapps.netlane.core.model.SettingsFile
import com.babapps.netlane.core.model.LockedAction
import com.babapps.netlane.data.AppGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** "Save settings" and "Load settings": the user's servers and choices as a file they keep. */
@Composable
fun SettingsFileRows(modifier: Modifier = Modifier) {
    val gate = LocalPinGate.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch { toast(context, if (write(context, uri)) R.string.settings_saved else R.string.settings_save_failed) }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch { toast(context, if (read(context, uri)) R.string.settings_loaded else R.string.settings_load_failed) }
    }
    Column(modifier) {
        GroupRow(0, 2, onClick = { ExternalTrip.start(); save.launch("netlane-settings.json") }) {
            Row(stringResource(R.string.settings_save), stringResource(R.string.settings_save_sub))
        }
        GroupRow(1, 2, onClick = { gate.check(LockedAction.TurnOffOrChange) { ExternalTrip.start(); load.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) } }) {
            Row(stringResource(R.string.settings_load), stringResource(R.string.settings_load_sub))
        }
    }
}

@Composable
private fun Row(title: String, subtitle: String) = Column {
    Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
    MutedText(subtitle)
}

private suspend fun write(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
    try {
        val text = SettingsFile.write(AppGraph.config.config.value)
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) } != null
    } catch (e: IOException) {
        AppLog.w("Netlane", "saving settings failed", e)
        false
    } catch (e: SecurityException) {
        AppLog.w("Netlane", "saving settings failed", e)
        false
    }
}

private suspend fun read(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
    val text = try {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes().takeIf { b -> b.size <= MAX_FILE }?.decodeToString() }
    } catch (e: IOException) {
        AppLog.w("Netlane", "loading settings failed", e)
        null
    } catch (e: SecurityException) {
        AppLog.w("Netlane", "loading settings failed", e)
        null
    }
    if (text == null) {
        AppLog.w("Netlane", "loading settings: nothing to read, or too big")
        return@withContext false
    }
    val loaded = SettingsFile.read(text, AppGraph.config.config.value)
    if (loaded == null) {
        AppLog.w("Netlane", "loading settings: not a Netlane settings file, ${text.length} characters")
        return@withContext false
    }
    AppLog.i("Netlane", "settings loaded from a file")
    AppGraph.config.update { here -> SettingsFile.read(text, here) ?: loaded }
    true
}

private fun toast(context: Context, @StringRes text: Int) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

/** Settings files are a few KB; refuse anything absurd rather than read it into memory. */
private const val MAX_FILE = 1_000_000
