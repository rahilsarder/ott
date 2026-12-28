package com.ott.tv.ui.search

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

private const val MAX_RECENT = 5
private const val SEPARATOR = "\n"

/** Newest first, no repeats (ignoring case), capped. Too short to have been searched: ignored. */
fun addRecent(current: List<String>, query: String): List<String> {
    val cleaned = query.trim()
    if (cleaned.length < 2) return current
    return (listOf(cleaned) + current.filterNot { it.equals(cleaned, ignoreCase = true) }).take(MAX_RECENT)
}

/** The last few searches that led somewhere, kept on this box only. */
class RecentSearches @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("search", Context.MODE_PRIVATE)

    fun all(): List<String> = prefs.getString("recent", "").orEmpty().split(SEPARATOR).filter { it.isNotBlank() }

    fun add(query: String) {
        prefs.edit().putString("recent", addRecent(all(), query).joinToString(SEPARATOR)).apply()
    }
}
