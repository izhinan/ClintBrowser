package com.jhaiian.clint.browser.miniprograms

/**
 * Single owner of all mini-program in-memory cache.
 *
 * Components only report events (opened, refreshed, default category
 * changed, position changed) and ask for cached data. This manager alone
 * decides what is kept, what is dropped, and when. A cache miss returns
 * null and the caller fetches fresh data.
 *
 * Everything here lives in process memory: killing the browser clears it,
 * and the next open starts from the default (or first) category, page one.
 */
internal object MiniProgramCacheManager {

    data class Entry(
        val items: List<MiniProgramItem>,
        val page: Int,
        val endReached: Boolean,
        val firstPage: Int = 1
    )

    data class UiState(
        val categoryValue: String?,
        val scrollIndex: Int,
        val scrollOffset: Int,
        val searchKeyword: String?,
        val defaultValue: String? = null
    )

    private val entries = mutableMapOf<String, Entry>()
    private val prefetched = mutableMapOf<String, List<MiniProgramItem>>()
    private val prefetchInFlight = mutableSetOf<String>()
    private val uiStates = mutableMapOf<String, UiState>()
    private val pendingDefaultReset = mutableSetOf<String>()
    private val exitedPrograms = mutableSetOf<String>()

    // ---- list cache ----

    fun getList(key: String): Entry? = entries[key]

    fun putList(key: String, entry: Entry) {
        if (entry.items.isNotEmpty()) entries[key] = entry
    }

    // ---- prefetch cache ----

    /** Returns true when the caller should start prefetching this page. */
    fun beginPrefetch(key: String, page: Int): Boolean {
        val pendingKey = "$key|$page"
        if (pendingKey in prefetched) return false
        return prefetchInFlight.add(pendingKey)
    }

    fun finishPrefetch(key: String, page: Int, items: List<MiniProgramItem>?) {
        val pendingKey = "$key|$page"
        prefetchInFlight.remove(pendingKey)
        if (items != null) prefetched[pendingKey] = items
    }

    /** Takes a prefetched page out of the cache, or null on a miss. */
    fun takePrefetched(key: String, page: Int): List<MiniProgramItem>? =
        prefetched.remove("$key|$page")

    // ---- events ----

    /** Pull-to-refresh: prefetched pages for this list are stale. */
    fun onRefresh(key: String) {
        prefetched.keys.removeAll { it.startsWith("$key|") }
    }

    /** New default category: next open starts there, position reset. */
    fun onDefaultCategoryChanged(programId: String) {
        pendingDefaultReset.add(programId)
        uiStates.remove(programId)
    }

    /** Exited the program: next open starts at the default category. */
    fun onProgramExited(programId: String) {
        uiStates.remove(programId)
        exitedPrograms.add(programId)
    }

    /** Program deleted or rule replaced: drop everything for it. */
    fun clearProgram(programId: String) {
        uiStates.remove(programId)
        pendingDefaultReset.remove(programId)
        entries.keys.removeAll { it.startsWith("$programId|") }
        prefetched.keys.removeAll { it.startsWith("$programId|") }
        prefetchInFlight.removeAll { it.startsWith("$programId|") }
    }

    // ---- position / UI state ----

    /**
     * Position to restore on open, or null for a fresh start at the
     * default (or first) category. Consumes a pending default reset.
     */
    fun restoreUiState(programId: String): UiState? {
        exitedPrograms.remove(programId)
        if (programId in pendingDefaultReset) {
            pendingDefaultReset.remove(programId)
            return null
        }
        return uiStates[programId]
    }

    fun saveUiState(programId: String, state: UiState) {
        // While a default reset is pending, ordinary scrolling must not
        // recreate the position record that would override the default.
        if (programId in pendingDefaultReset) return
        if (programId in exitedPrograms) return
        uiStates[programId] = state
    }
}
