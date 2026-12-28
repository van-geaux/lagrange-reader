package com.vangeaux.lagrange

internal const val RECENT_SEARCH_HISTORY_LIMIT = 8

internal fun normalizeRecentSearches(searches: Iterable<String>): List<String> = buildList {
    searches.forEach { raw ->
        val search = raw.trim()
        if (search.isNotEmpty() && none { it.equals(search, ignoreCase = true) }) {
            add(search)
            if (size == RECENT_SEARCH_HISTORY_LIMIT) return@buildList
        }
    }
}

internal fun recordRecentSearch(searches: List<String>, query: String): List<String> {
    val normalizedQuery = query.trim()
    if (normalizedQuery.isEmpty()) return normalizeRecentSearches(searches)
    return normalizeRecentSearches(listOf(normalizedQuery) + searches)
}

internal fun removeRecentSearch(searches: List<String>, query: String): List<String> =
    normalizeRecentSearches(searches.filterNot { it.trim().equals(query.trim(), ignoreCase = true) })
