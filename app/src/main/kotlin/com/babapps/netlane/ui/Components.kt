package com.babapps.netlane.ui

import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.res.stringResource
import com.babapps.netlane.R
import com.babapps.netlane.core.model.Lane

/** Top of every main screen: big title and optional actions at the end (the right, or the left in RTL). */
@Composable
fun ScreenHeader(title: String, subtitle: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            actions()
        }
        subtitle?.let { MutedText(it, Modifier.padding(horizontal = 4.dp)) }
    }
}

@Composable
fun MutedText(text: String, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) = Text(
    text,
    modifier,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
)

/** One card of its own, framed in the colour of [lane]. */
@Composable
fun LaneRow(lane: Lane, modifier: Modifier = Modifier, isLit: Boolean = true, onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp)
            .laneCard(lane, isLit)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** One row of a grouped list: white tile whose corners depend on its place in the group. */
@Composable
fun GroupRow(
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = groupShape(index, count)
    val color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp)
            .padding(bottom = if (index < count - 1) 2.dp else 0.dp)
            .background(color, shape)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

enum class LabelKind { Server, Default, Bypass, Good, Bad }

/** Small rounded label: which server an app uses, a test result, "Default", ... */
@Composable
fun Label(text: String, kind: LabelKind, modifier: Modifier = Modifier, lane: Lane = Lane.None) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    val (bg, fg) = when (kind) {
        LabelKind.Server -> laneColors(lane).let { it.fill to it.text }
        LabelKind.Default -> c.tertiaryContainer to c.onTertiaryContainer
        LabelKind.Bypass -> Color.Transparent to c.onSurfaceVariant
        LabelKind.Good -> c.secondaryContainer to c.onSecondaryContainer
        LabelKind.Bad -> c.errorContainer to c.onErrorContainer
    }
    Text(
        text,
        modifier
            .widthIn(max = 150.dp)
            .background(bg, shape)
            .let { if (kind == LabelKind.Bypass) it.border(1.dp, c.outline, shape) else it }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        color = fg,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
    )
}

/** Pill-shaped search box with a clear button. */
@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    TextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (value.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.common_clear_search)) }
        },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
    )
}

/** Text input used in dialogs: rounded outline in the brand blue when focused. */
@Composable
fun BabaTextField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    supportingText: String? = null,
    keyboardOptions: androidx.compose.foundation.text.KeyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = isError,
        supportingText = supportingText?.let { { Text(it) } },
        keyboardOptions = keyboardOptions,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Two or more pill toggles, one selected; used in place of tabs inside a screen. */
@Composable
fun <T> PillSwitcher(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().selectableGroup().background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(24.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (value, text) ->
            val isSelected = value == selected
            Box(
                Modifier.weight(1f).heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (isSelected) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent)
                    .let { if (isSelected) it.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(20.dp)) else it }
                    .selectable(selected = isSelected, role = Role.Tab) { onSelect(value) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text,
                    fontSize = 14.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }
    }
}

private val DIALOG_CORNER = 28.dp

/**
 * Every pop-up in Netlane: rounded sheet framed in the lanes' light, bold title, the main button and a quiet second one.
 * [dismissOnOutside] false is for the Play disclosures, which must be answered.
 */
@Composable
fun BabaDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmText: String? = null,
    onConfirm: () -> Unit = {},
    confirmEnabled: Boolean = true,
    dismissText: String? = stringResource(R.string.common_cancel),
    dismissOnOutside: Boolean = true,
    destructive: Boolean = false,
    content: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.lightRim(DIALOG_CORNER),
        properties = DialogProperties(dismissOnClickOutside = dismissOnOutside),
        shape = RoundedCornerShape(DIALOG_CORNER),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { DialogTitle(title) },
        text = content,
        confirmButton = {
            if (confirmText != null) {
                LightButton(confirmText, isWide = false, isEnabled = confirmEnabled, isDanger = destructive, onClick = onConfirm)
            }
        },
        dismissButton = dismissText?.let { { TextButton(onClick = onDismiss) { Text(it, fontWeight = FontWeight.SemiBold) } } },
    )
}

@Composable
private fun DialogTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)

/** The pick-one pop-ups: an X at the top corner closes them, so there is no row of buttons at the bottom. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickDialog(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    BasicAlertDialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.lightRim(DIALOG_CORNER).background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp),
        ) {
            Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                DialogTitle(title, Modifier.weight(1f))
                IconButton(onClick = onDismiss, modifier = Modifier.offset(x = 12.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.common_cancel))
                }
            }
            content()
        }
    }
}

/** The auto-start mark: a lightning bolt (material-icons-core has none). */
val BoltIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    androidx.compose.ui.graphics.vector.ImageVector.Builder("Bolt", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            androidx.compose.ui.graphics.vector.PathBuilder().apply {
                moveTo(13f, 2f); lineTo(4f, 14f); horizontalLineTo(11f); lineTo(10f, 22f); lineTo(19f, 10f); horizontalLineTo(12f); close()
            }.nodes,
            fill = androidx.compose.ui.graphics.SolidColor(Color.Black),
        )
    }.build()
}
