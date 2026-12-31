package io.nekohasekai.sagernet.group

/** Match the first old row with each incoming name, including when old names repeat. */
internal data class SubscriptionRemoval(
    val originalCount: Int,
    val removed: Map<Long, String>
) {
    val needsConfirmation get() = removed.isNotEmpty() && removed.size * 2L >= originalCount
}

internal fun planRemoval(
    existing: List<Pair<Long, String>>,
    incoming: Set<String>
): SubscriptionRemoval {
    require(incoming.isNotEmpty())
    val remaining = incoming.toMutableSet()
    val removed = linkedMapOf<Long, String>()
    for ((id, name) in existing) {
        if (!remaining.remove(name)) removed[id] = name
    }
    return SubscriptionRemoval(existing.size, removed)
}
