package com.babapps.netlane.core.model

/** What a server does for an app, shown as one of the logo's colours. */
enum class Lane {
    /** Blocks ads. */
    Ads,

    /** Blocks malware or adult sites. */
    Safe,

    /** Answers everything. */
    Open,

    /** No server of its own, or a server nobody can vouch for (the network's, or one the user added). */
    None,
}

fun laneOf(serverId: String): Lane = when (BuiltInServers.filterOf(serverId)) {
    BuiltInServers.Filter.Ads -> Lane.Ads
    BuiltInServers.Filter.Malware, BuiltInServers.Filter.Family -> Lane.Safe
    BuiltInServers.Filter.None -> Lane.Open
    null -> Lane.None
}

fun laneOf(choice: AppChoice): Lane = if (choice is AppChoice.UseProfile) laneOf(choice.profileId) else Lane.None
