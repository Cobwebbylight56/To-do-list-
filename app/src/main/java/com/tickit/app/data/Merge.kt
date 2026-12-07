package com.tickit.app.data

/**
 * Merges two copies of the data (e.g. from two phones).
 * Every task and list has a stable id; for each id the most recently edited copy wins.
 * Deletions are kept as tombstones so they also travel across.
 * Merging is idempotent and order-independent, so syncing twice is harmless.
 */
object Merge {
    fun merge(a: TodoData, b: TodoData): TodoData = TodoData(
        lists = mergeById(a.lists, b.lists, { it.id }, { it.updatedAt }),
        tasks = mergeById(a.tasks, b.tasks, { it.id }, { it.updatedAt }),
        version = maxOf(a.version, b.version),
    )

    private fun <T> mergeById(
        a: List<T>, b: List<T>, id: (T) -> String, stamp: (T) -> Long,
    ): List<T> {
        val out = LinkedHashMap<String, T>()
        for (item in a) out[id(item)] = item
        for (item in b) {
            val existing = out[id(item)]
            if (existing == null || stamp(item) > stamp(existing) ||
                // Tie-break deterministically so both phones end up identical.
                (stamp(item) == stamp(existing) && item.hashCode() > existing.hashCode())
            ) {
                out[id(item)] = item
            }
        }
        return out.values.toList()
    }
}
