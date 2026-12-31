package com.babapps.netlane.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.babapps.netlane.R
import com.babapps.netlane.i18n.AppLanguages
import com.babapps.netlane.vpn.TunnelNotifications

/** What the language control shows: the chosen language in its own words, or "System default". */
@Composable
fun currentLanguageLabel(): String {
    val tag = AppLanguages.matching(AppLanguages.current())
    return if (tag.isEmpty()) stringResource(R.string.common_language_system) else AppLanguages.nativeName(tag)
}

/** Pick-one list of the languages that ship, plus "System default". Not behind the parent lock. */
@Composable
fun LanguageDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val tags = remember(context) { AppLanguages.available(context) }
    val choices = listOf(Choice("", stringResource(R.string.common_language_system))) +
        tags.map { Choice(it, AppLanguages.nativeName(it)) }
    ChoiceDialog(
        title = stringResource(R.string.common_language),
        choices = choices,
        selected = AppLanguages.matching(AppLanguages.current()),
        onPick = { tag ->
            onDismiss()
            if (tag != AppLanguages.matching(AppLanguages.current())) {
                AppLanguages.choose(context, tag)
                TunnelNotifications.refreshLanguage(context)
            }
        },
        onDismiss = onDismiss,
    )
}

/** Onboarding's quiet language control: a globe and the current language. */
@Composable
fun LanguageButton(modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { open = true }, modifier = modifier) {
        Icon(painterResource(R.drawable.ic_language), contentDescription = null, modifier = Modifier.size(18.dp))
        Text(currentLanguageLabel(), Modifier.padding(start = 6.dp), fontWeight = FontWeight.SemiBold)
    }
    if (open) LanguageDialog(onDismiss = { open = false })
}
