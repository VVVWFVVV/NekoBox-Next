package io.nekohasekai.sagernet.bg

// WorkManager accepts periodic requests at intervals of at least 15 minutes.
internal fun updateIntervalMinutes(minutes: Int) = minutes.toLong().coerceAtLeast(15L)

internal fun secondsUntilUpdate(now: Long, lastUpdated: Int, intervalMinutes: Int): Long {
    if (lastUpdated <= 0 || lastUpdated > now) return 0
    return (updateIntervalMinutes(intervalMinutes) * 60 - (now - lastUpdated)).coerceAtLeast(0)
}
