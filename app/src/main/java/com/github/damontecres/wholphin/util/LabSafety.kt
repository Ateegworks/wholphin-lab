package com.github.damontecres.wholphin.util

import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.api.seerr.SearchApi
import timber.log.Timber

/**
 * Wholphin Lab: keeps explicit titles out of suggestions and browse.
 *
 * Three layers, because none is enough alone:
 * 1. TMDB keywords (hentai, ecchi, erotic...) are excluded in every Discover query.
 *    Their ids are looked up once from Seerr's keyword search.
 * 2. Titles flagged "adult" by TMDB are dropped.
 * 3. Titles whose name or summary contains explicit words are dropped
 *    (TMDB tagging of anime is incomplete, so this catches what 1 and 2 miss).
 * Known-works rule: browse queries require [MIN_VOTES] TMDB votes (~1,000+ IMDb votes).
 */
object LabSafety {
    const val MIN_VOTES = 150

    private val keywordQueries = listOf("hentai", "ecchi", "erotic", "erotica", "softcore", "pornography", "erotic movie", "sexploitation", "nudity")

    @Volatile
    private var keywordIds: List<Int> = emptyList()

    @Volatile
    private var loaded = false

    /** Words that mark explicit titles. Matched as whole words, case-insensitive. */
    private val blockedWords =
        Regex(
            "\\b(hentai|ecchi|porn\\w*|erotic\\w*|softcore|xxx|nsfw|uncensored|sexploitation|av idol|jav)\\b|エロ|変態|成人向け",
            RegexOption.IGNORE_CASE,
        )

    fun isBlockedText(vararg texts: String?): Boolean = texts.any { it != null && blockedWords.containsMatchIn(it) }

    fun isBlocked(item: DiscoverItem): Boolean = item.adult || isBlockedText(item.title, item.originalTitle, item.overview)

    fun excludeKeywords(extra: List<Int>?): String? =
        (keywordIds + extra.orEmpty())
            .distinct()
            .takeIf { it.isNotEmpty() }
            ?.joinToString(",")

    /** Looks up the keyword ids once per app start. Safe to call often. */
    suspend fun ensureKeywords(searchApi: SearchApi) {
        if (loaded) return
        val ids = mutableListOf<Int>()
        keywordQueries.forEach { q ->
            try {
                searchApi
                    .searchKeywordGet(query = q)
                    .results
                    .orEmpty()
                    .filter { k -> k.name.equals(q, ignoreCase = true) && k.id != null }
                    .forEach { k -> ids.add(k.id!!) }
            } catch (ex: Exception) {
                Timber.w(ex, "LabSafety: keyword lookup failed for %s", q)
            }
        }
        if (ids.isNotEmpty()) {
            keywordIds = ids.distinct()
            loaded = true
        }
    }
}
