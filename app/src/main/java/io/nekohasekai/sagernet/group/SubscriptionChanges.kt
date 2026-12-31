package io.nekohasekai.sagernet.group

internal enum class UpdateDecision { APPLY, PREVIEW, BLOCK }

/** The exact names shown before committing. A pure reordering is a change too. */
internal data class SubscriptionChanges(
    val removal: SubscriptionRemoval,
    val added: List<String>,
    val modified: List<String>,
    val reordered: Boolean
) {
    val removed get() = removal.removed.values
    val newCount get() = removal.originalCount + added.size - removed.size
    val changeCount get() = added.size + modified.size + removed.size
    val hasChanges get() = changeCount > 0 || reordered

    fun decision(byUser: Boolean, previousUpdate: Int): UpdateDecision = when {
        !byUser && removal.needsConfirmation -> UpdateDecision.BLOCK
        byUser && hasChanges && (removal.originalCount > 0 || previousUpdate > 0) -> UpdateDecision.PREVIEW
        else -> UpdateDecision.APPLY
    }
}

internal fun planChanges(
    existing: List<Pair<Long, String>>,
    incoming: Set<String>,
    modified: (Long, String) -> Boolean
): SubscriptionChanges {
    val removal = planRemoval(existing, incoming)
    val retained = existing.filterNot { it.first in removal.removed }
        .associate { (id, name) -> name to id }
    val added = incoming.filterNot(retained::containsKey)
    val changed = incoming.filter { name ->
        retained[name]?.let { id -> modified(id, name) } == true
    }
    val reordered = retained.keys.toList() != incoming.filter(retained::containsKey)
    return SubscriptionChanges(removal, added, changed, reordered)
}
