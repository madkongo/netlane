package com.babapps.netlane.ui

import com.babapps.netlane.core.model.laneOf
import android.content.res.Resources
import androidx.annotation.StringRes
import com.babapps.netlane.R
import com.babapps.netlane.core.model.BuiltInServers
import com.babapps.netlane.core.model.ServerProfile
import com.babapps.netlane.core.store.AppGroup

/*
 * Words that :core (pure JVM, no Android resources) keeps in English, shown in the phone's language here. Built-in
 * servers are matched by id; servers and names the user typed stay exactly as typed.
 */

@StringRes
private fun builtInNote(id: String): Int? = when (id) {
    BuiltInServers.NETWORK_ID -> R.string.servers_note_network
    "cloudflare", "google", "controld" -> R.string.servers_note_no_filtering
    "cloudflare-family" -> R.string.servers_note_malware_adult
    "quad9" -> R.string.servers_note_malware
    "adguard" -> R.string.lane_ads
    "adguard-family", "cleanbrowsing-family" -> R.string.servers_note_family
    else -> null
}

/** A server's name: "Network DNS" is a description, the rest are brand names or what the user typed. */
fun serverName(res: Resources, profile: ServerProfile): String =
    if (profile.id == BuiltInServers.NETWORK_ID) res.getString(R.string.servers_name_network) else profile.name

/** The one-line note under a server's name ("No filtering"); a custom server's own note as it was saved. */
fun serverNote(res: Resources, profile: ServerProfile): String = builtInNote(profile.id)?.let(res::getString) ?: profile.description

/** [serverNote] for a narrow row: one or two words. */
fun shortServerNote(res: Resources, profile: ServerProfile): String =
    if (BuiltInServers.filterOf(profile.id) == BuiltInServers.Filter.Family) res.getString(R.string.servers_note_family) else serverNote(res, profile)

/** A pick-one row for a server. */
fun <T> serverChoice(res: Resources, value: T, profile: ServerProfile) = Choice(value, serverName(res, profile), serverNote(res, profile), laneOf(profile.id))

@StringRes
fun groupLabel(group: AppGroup): Int = when (group) {
    AppGroup.Browsers -> R.string.apps_group_browsers
    AppGroup.Games -> R.string.apps_group_games
    AppGroup.Social -> R.string.apps_group_social
    AppGroup.Video -> R.string.apps_group_video
    AppGroup.Music -> R.string.apps_group_music
    AppGroup.News -> R.string.apps_group_news
    AppGroup.Maps -> R.string.apps_group_maps
    AppGroup.Photos -> R.string.apps_group_photos
    AppGroup.Work -> R.string.apps_group_work
}

/** Where a browser keeps its own secure-DNS setting, in the words that browser uses (core's English as fallback). */
fun ownSecureDnsPath(res: Resources, english: String): String = when (english) {
    "Settings › Privacy and security › Use secure DNS" -> res.getString(R.string.apps_own_dns_path_chrome)
    "Settings › Secure DNS" -> res.getString(R.string.apps_own_dns_path_opera)
    "Settings › Privacy › Secure DNS" -> res.getString(R.string.apps_own_dns_path_samsung)
    "Settings › Privacy and security › DNS over HTTPS" -> res.getString(R.string.apps_own_dns_path_firefox)
    else -> english
}

/**
 * Keeps an address, host name or other machine text left-to-right inside a sentence, so "1.1.1.1" or
 * "dns.google:853" is not reordered in Arabic, Persian or Hebrew (Unicode left-to-right isolate).
 */
fun ltr(text: String): String = "\u2066$text\u2069"
