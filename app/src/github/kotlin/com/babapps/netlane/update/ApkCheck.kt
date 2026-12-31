package com.babapps.netlane.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import java.io.File

/** Checks a downloaded APK before Android's installer sees it: it must be Netlane, newer, and signed with the same key as this one. */
object ApkCheck {
    enum class Refusal { Unreadable, OtherApp, NotNewer, OtherKey }

    fun refusal(context: Context, apk: File): Refusal? {
        val pm = context.packageManager
        val new = pm.getPackageArchiveInfo(apk.path, PackageManager.GET_SIGNING_CERTIFICATES) ?: return Refusal.Unreadable
        val here = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        return when {
            new.packageName != context.packageName -> Refusal.OtherApp
            new.longVersionCode <= here.longVersionCode -> Refusal.NotNewer
            signers(new).isEmpty() || signers(new) != signers(here) -> Refusal.OtherKey
            else -> null
        }
    }

    private fun signers(info: PackageInfo): Set<String> =
        info.signingInfo?.apkContentsSigners.orEmpty().map { it.toCharsString() }.toSet()
}
