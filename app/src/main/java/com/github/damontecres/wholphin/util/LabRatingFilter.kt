package com.github.damontecres.wholphin.util

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import timber.log.Timber

/**
 * Sahra: the "rated 6 and up" default for Discover and the home suggestions.
 *
 * It never applies to your own Jellyfin library: everything there is shown,
 * rated or not. On Jellyfin requests this only drops the titles you hid
 * yourself ([LabHidden]) from browse rows and recently added. Searches,
 * favorites, specific ids and person (cast) pages are left alone.
 */
object LabRatingFilter : Interceptor {
    const val MIN_RATING = 6.0

    /** Read by Discover and the home suggestions, not by [intercept] */
    @Volatile
    var enabled: Boolean = true

    private val skipParams = setOf("searchterm", "ids", "isfavorite", "personids", "person")
    private val json = Json { ignoreUnknownKeys = true }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.method != "GET" || LabHidden.keys.value.isEmpty()) return chain.proceed(request)
        val url = request.url
        val segments = url.pathSegments.filter { it.isNotEmpty() }.map { it.lowercase() }
        val last = segments.lastOrNull() ?: return chain.proceed(request)
        if (url.queryParameterNames.any { it.lowercase() in skipParams }) return chain.proceed(request)
        return when {
            last == "items" && segments.size <= 3 -> filterBody(chain.proceed(request), ::withoutHiddenItems)
            last == "latest" && segments.getOrNull(segments.size - 2) == "items" -> filterBody(chain.proceed(request), ::withoutHiddenLatest)
            else -> chain.proceed(request)
        }
    }

    /** [transform] returns null to leave the response as it is. */
    private fun filterBody(
        response: Response,
        transform: (JsonElement) -> JsonElement?,
    ): Response {
        if (!response.isSuccessful) return response
        val contentType = response.body.contentType()
        val text = response.body.string()
        val filtered =
            try {
                transform(json.parseToJsonElement(text))?.toString()
            } catch (ex: Exception) {
                Timber.w(ex, "LabRatingFilter: could not filter hidden items")
                null
            }
        return response.newBuilder().body((filtered ?: text).toResponseBody(contentType)).build()
    }

    private fun isHidden(element: JsonElement): Boolean = LabHidden.isHiddenJellyfinId((element as? JsonObject)?.get("Id")?.jsonPrimitive?.contentOrNull)

    /** /Items: {"Items": [...], "TotalRecordCount": n} */
    private fun withoutHiddenItems(body: JsonElement): JsonElement? {
        val obj = body as? JsonObject ?: return null
        val items = obj["Items"] as? JsonArray ?: return null
        val kept = items.filterNot(::isHidden)
        if (kept.size == items.size) return null
        val changed = mutableMapOf<String, JsonElement>("Items" to JsonArray(kept))
        // Everything came in one page: keep the count right, or the row ends in empty cards
        if (obj["TotalRecordCount"]?.jsonPrimitive?.intOrNull == items.size) {
            changed["TotalRecordCount"] = JsonPrimitive(kept.size)
        }
        return JsonObject(obj + changed)
    }

    /** /Items/Latest: [...] */
    private fun withoutHiddenLatest(body: JsonElement): JsonElement? = (body as? JsonArray)?.let { JsonArray(it.filterNot(::isHidden)) }
}
