package org.zeustudy.app.domain

/**
 * "NEW" flags for content that a sync brought to this phone. Pure rules; the app keeps [State] in the store's meta.
 *
 * Ids are unit ids, and "pkg:<id>" for typed-block lesson packages, so the two kinds can never collide.
 * [State.known] is null until a baseline exists. The baseline is taken without flagging anything, so the first
 * content load after sign-in (or after installing this version) never marks the whole library as new.
 */
object NewContent {
    data class Item(val id: String, val subject: String, val chapter: String)
    data class State(val known: Set<String>?, val flags: Set<String>)

    fun pkgId(id: String) = "pkg:$id"

    /**
     * Compares what is installed now ([current]) with what was known before.
     * [baselineReady] is false while signed in but before the first successful sync after sign-in:
     * then nothing is recorded, so the content that first sync brings is not flagged.
     */
    fun reconcile(state: State, current: Set<String>, baselineReady: Boolean): State {
        val known = state.known
        if (known == null) return if (baselineReady) State(current, emptySet()) else State(null, emptySet())
        val flags = (state.flags intersect current) + (current - known)
        return State(current, flags)
    }

    /** Opening a unit clears its flag only. */
    fun clear(flags: Set<String>, id: String): Set<String> = flags - id

    /** A subject or chapter shows NEW while anything under it is still flagged. */
    fun subjectsWithNew(flags: Set<String>, items: Collection<Item>): Set<String> =
        items.filter { it.id in flags }.map { it.subject }.toSet()

    fun chaptersWithNew(flags: Set<String>, items: Collection<Item>): Set<String> =
        items.filter { it.id in flags }.map { it.chapter }.toSet()

    /** Flags that point at something the student can actually open (the Learn tab badge uses this). */
    fun visible(flags: Set<String>, items: Collection<Item>): Set<String> = items.map { it.id }.filter { it in flags }.toSet()

    /** The unit id a route opens, as a flag id; null for routes that open no unit. */
    fun idForRoute(route: String): String? {
        val parts = route.split('/')
        return when (parts[0]) {
            "lesson" -> parts.getOrNull(1)?.takeIf { it.isNotBlank() }
            "pkg" -> parts.drop(1).joinToString("/").takeIf { it.isNotBlank() }?.let(::pkgId)
            else -> null
        }
    }

    /** What one sync brought, one line per subject: subject id and number of new lessons, in [subjectOrder]. */
    fun summarize(before: Set<String>, after: Set<String>, items: Collection<Item>, subjectOrder: List<String> = emptyList()): List<Pair<String, Int>> {
        val arrived = after - before
        val counts = items.filter { it.id in arrived }.groupingBy { it.subject }.eachCount()
        val rank = subjectOrder.withIndex().associate { it.value to it.index }
        return counts.entries.sortedWith(compareBy({ rank[it.key] ?: Int.MAX_VALUE }, { it.key })).map { it.key to it.value }
    }

    // ---- storage format: one id per line (ids never contain a newline) ----
    fun encode(ids: Set<String>): String = ids.sorted().joinToString("\n")
    fun decode(text: String?): Set<String>? = text?.split('\n')?.filter { it.isNotBlank() }?.toSet()
}
