package io.nekohasekai.sagernet.group

import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.database.SubscriptionEvent
import io.nekohasekai.sagernet.database.UpdateOutcome
import io.nekohasekai.sagernet.ktx.app
import java.text.DateFormat
import java.util.Date

internal fun SubscriptionChanges.previewMessage(group: String, duplicate: List<String>) = buildString {
    if (removal.needsConfirmation) {
        append(app.getString(R.string.subscription_confirm_removal, group, removal.originalCount, removed.size, newCount))
    } else {
        append(app.getString(R.string.sub_preview_count, group, removal.originalCount, newCount))
    }
    if (reordered) append("\n").append(app.getString(R.string.sub_reordered))
    fun section(label: Int, names: Collection<String>) {
        if (names.isEmpty()) return
        append("\n\n").append(app.getString(label, names.size))
        for (name in names) append("\n• ").append(name.replace('\n', ' ').replace('\r', ' '))
    }
    section(R.string.sub_added, added)
    section(R.string.sub_modified, modified)
    section(R.string.sub_deleted, removed)
    section(R.string.sub_ignored, duplicate)
}

internal fun UpdateOutcome.messageId(): Int = when (this) {
    UpdateOutcome.NETWORK -> R.string.sub_network
    UpdateOutcome.FILE -> R.string.sub_file
    UpdateOutcome.EMPTY -> R.string.no_proxies_found_in_subscription
    UpdateOutcome.INVALID -> R.string.sub_invalid
    UpdateOutcome.CHANGED -> R.string.subscription_changed_retry
    UpdateOutcome.STORAGE -> R.string.sub_storage
    UpdateOutcome.OFFLINE -> R.string.sub_offline
    UpdateOutcome.BUSY -> R.string.sub_busy
    UpdateOutcome.SUCCESS -> R.string.sub_success
    UpdateOutcome.PROTECTED -> R.string.sub_protected
}

internal fun localTime(time: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(Date(time))

internal fun List<SubscriptionEvent>.historyMessage(): String {
    if (isEmpty()) return app.getString(R.string.sub_history_none)
    val last = first().lastSuccess?.let(::localTime) ?: app.getString(R.string.sub_never)
    return buildString {
        append(app.getString(R.string.sub_last_success, last))
        for (event in this@historyMessage) {
            append("\n\n").append(localTime(event.time)).append('\n')
            append(when (event.outcome) {
                UpdateOutcome.SUCCESS -> {
                    val summary = app.getString(R.string.sub_success, event.added, event.changed, event.removed)
                    if (event.reordered) summary + " · " + app.getString(R.string.sub_sorted) else summary
                }
                UpdateOutcome.PROTECTED -> app.getString(R.string.sub_protected, event.original, event.removed)
                else -> app.getString(event.outcome.messageId())
            })
        }
    }
}
