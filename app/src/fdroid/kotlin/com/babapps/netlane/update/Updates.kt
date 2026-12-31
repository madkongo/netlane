package com.babapps.netlane.update

import android.content.Context
import androidx.compose.runtime.Composable

/** The F-Droid build has no updater: F-Droid installs its updates. Same functions as in the GitHub build. */
object Updates {
    fun start(context: Context) = Unit

    fun onAppOpened() = Unit
}

@Composable
fun UpdateSettings() = Unit

@Composable
fun UpdateCard() = Unit

@Composable
fun UpdatePrompt() = Unit
