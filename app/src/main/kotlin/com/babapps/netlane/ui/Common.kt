package com.babapps.netlane.ui

import com.babapps.netlane.core.model.AppChoice
import com.babapps.netlane.core.model.BuiltInServers
import com.babapps.netlane.core.engine.RuleBook
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.laneOf
import com.babapps.netlane.core.model.ServerProfile
import com.babapps.netlane.core.model.Transport
import com.babapps.netlane.data.AppGraph
import kotlinx.coroutines.Dispatchers
import android.content.res.Resources
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.babapps.netlane.R
import kotlinx.coroutines.withContext

/** One option in a pick-one dialog. */
data class Choice<T>(val value: T, val title: String, val subtitle: String = "")

@Composable
fun <T> ChoiceDialog(
    title: String,
    choices: List<Choice<T>>,
    selected: T,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
    note: String? = null,
    /** Pinned under the choices; tapping in it does not close the dialog. */
    footer: (@Composable () -> Unit)? = null,
) {
    BabaDialog(title = title, onDismiss = onDismiss, closeIcon = true) {
        // The footer stays put under the scrolling choices, so it is seen without scrolling.
        androidx.compose.foundation.layout.Column {
        LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = if (footer == null) CHOICES_MAX_HEIGHT else CHOICES_WITH_FOOTER_MAX_HEIGHT)) {
            if (note != null) {
                item {
                    Text(
                        note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                            .background(MaterialTheme.colorScheme.secondaryContainer, androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                            .padding(12.dp),
                    )
                }
            }
            items(choices.size) { i ->
                val c = choices[i]
                val isSelected = c.value == selected
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                            androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                        )
                        .clickable { onPick(c.value) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = isSelected, onClick = null, modifier = Modifier.padding(horizontal = 12.dp))
                    Column {
                        Text(c.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        if (c.subtitle.isNotEmpty()) MutedText(c.subtitle)
                    }
                }
            }
        }
        footer?.invoke()
        }
    }
}

private val CHOICES_MAX_HEIGHT = 440.dp
private val CHOICES_WITH_FOOTER_MAX_HEIGHT = 380.dp

fun profileName(res: Resources, config: AppConfig, id: String): String = when (id) {
    RuleBook.BLOCKED -> res.getString(R.string.common_blocked)
    BuiltInServers.AUTO_BACKUP -> res.getString(R.string.common_automatic)
    else -> config.allProfiles.firstOrNull { it.id == id }?.let { serverName(res, it) } ?: id
}

/** The small label for what an app uses. */
@Composable
fun ChoiceLabel(config: AppConfig, choice: AppChoice) = when (choice) {
    is AppChoice.UseProfile -> Label(profileName(LocalResources.current, config, choice.profileId), LabelKind.Server, lane = laneOf(choice))
    AppChoice.Bypass -> Label(stringResource(R.string.common_not_routed), LabelKind.Bypass)
    AppChoice.Block -> Label(stringResource(R.string.common_blocked), LabelKind.Bad)
    AppChoice.Default -> Label(stringResource(R.string.common_default), LabelKind.Default)
}

/** "DoH · dns.google/dns-query": how a server is reached. The address part always reads left to right. */
fun describe(res: Resources, profile: ServerProfile): String = when (val t = profile.transport) {
    is Transport.Doh -> "DoH · " + ltr(t.url.removePrefix("https://"))
    is Transport.Dot -> "DoT · " + ltr(t.host + if (t.port != 853) ":${t.port}" else "")
    is Transport.Plain -> res.getString(R.string.servers_plain_dns, ltr(t.servers.joinToString(", ")))
    Transport.Network -> res.getString(
        R.string.servers_plain_dns,
        AppGraph.networks.dnsServers.value.joinToString(", ").let { if (it.isEmpty()) res.getString(R.string.servers_no_network) else ltr(it) },
    )
}

@Composable
fun AppIcon(packageName: String, modifier: Modifier = Modifier) {
    val bitmap by produceState<ImageBitmap?>(null, packageName) {
        value = withContext(Dispatchers.IO) {
            AppGraph.catalog.icon(packageName)?.toBitmap(ICON_PX, ICON_PX)?.asImageBitmap()
        }
    }
    Box(modifier.size(40.dp)) {
        bitmap?.let { Image(it, contentDescription = null, modifier = Modifier.size(40.dp)) }
    }
}

private const val ICON_PX = 96

/** Material 3 Expressive grouped list: big outer corners, tight inner ones. */
fun groupShape(index: Int, count: Int): androidx.compose.foundation.shape.RoundedCornerShape {
    val outer = 20.dp
    val inner = 6.dp
    return when {
        count == 1 -> androidx.compose.foundation.shape.RoundedCornerShape(outer)
        index == 0 -> androidx.compose.foundation.shape.RoundedCornerShape(outer, outer, inner, inner)
        index == count - 1 -> androidx.compose.foundation.shape.RoundedCornerShape(inner, inner, outer, outer)
        else -> androidx.compose.foundation.shape.RoundedCornerShape(inner)
    }
}
