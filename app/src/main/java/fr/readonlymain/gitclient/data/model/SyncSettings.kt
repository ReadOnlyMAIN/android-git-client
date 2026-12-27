package fr.readonlymain.gitclient.data.model

enum class FetchInterval(val hours: Long) { OFF(0), HOURLY(1), SIX_HOURS(6), DAILY(24) }

/** Automatic synchronization only fetches: it never merges, pulls or pushes. */
data class SyncSettings(
    val fetchOnOpen: Boolean = false,
    val interval: FetchInterval = FetchInterval.OFF,
    val unmeteredOnly: Boolean = true
)
