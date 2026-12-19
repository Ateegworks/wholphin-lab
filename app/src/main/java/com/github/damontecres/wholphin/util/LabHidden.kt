package com.github.damontecres.wholphin.util

import android.content.Context
import android.content.SharedPreferences
import com.github.damontecres.wholphin.data.model.DiscoverItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

/**
 * Wholphin Lab: titles you chose to hide. They never show in home rows,
 * suggestions or browse rows, only when you search for them.
 * Keys: "tmdb:<id>" for any title, "jf:<uuid>" for library items.
 */
object LabHidden {
    private var prefs: SharedPreferences? = null
    private val _keys = MutableStateFlow<Set<String>>(emptySet())
    val keys: StateFlow<Set<String>> = _keys

    fun init(context: Context) {
        val p = context.getSharedPreferences("lab_hidden", Context.MODE_PRIVATE)
        prefs = p
        _keys.value = p.getStringSet("keys", emptySet()).orEmpty().toSet()
    }

    private fun save(newKeys: Set<String>) {
        _keys.value = newKeys
        prefs?.edit()?.putStringSet("keys", newKeys)?.apply()
    }

    fun keysFor(
        tmdbId: Int?,
        jellyfinId: UUID?,
    ): Set<String> = setOfNotNull(tmdbId?.let { "tmdb:$it" }, jellyfinId?.let { "jf:${it.toString().replace("-", "")}" })

    fun isHidden(
        tmdbId: Int?,
        jellyfinId: UUID?,
    ): Boolean = keysFor(tmdbId, jellyfinId).any { it in _keys.value }

    fun isHidden(item: DiscoverItem): Boolean = isHidden(item.id, item.jellyfinItemId)

    /** Jellyfin JSON ids come without dashes. */
    fun isHiddenJellyfinId(id: String?): Boolean = id != null && "jf:${id.replace("-", "").lowercase()}" in _keys.value

    fun hide(
        tmdbId: Int?,
        jellyfinId: UUID?,
    ) = save(_keys.value + keysFor(tmdbId, jellyfinId))

    fun unhide(
        tmdbId: Int?,
        jellyfinId: UUID?,
    ) = save(_keys.value - keysFor(tmdbId, jellyfinId))

    fun clear() = save(emptySet())

    val count: Int get() = _keys.value.count { it.startsWith("tmdb:") || it.startsWith("jf:") }
}
