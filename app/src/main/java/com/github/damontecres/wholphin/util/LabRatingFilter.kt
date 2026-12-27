package com.github.damontecres.wholphin.util

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import timber.log.Timber

/**
 * Wholphin Lab: hides movies and series rated under [MIN_RATING] (or without a
 * rating) from browse rows, by changing Jellyfin requests on their way out.
 *
 * - `/Items` queries limited to movies and/or series get `minCommunityRating`,
 *   so the server does the filtering and paging/counts stay right.
 * - `/Items/Latest` (recently added) has no such parameter, so its JSON array
 *   is filtered in place.
 *
 * Searches, favorites, specific ids and person (cast) pages are left alone.
 */
object LabRatingFilter : Interceptor {
    const val MIN_RATING = 6.0

    @Volatile
    var enabled: Boolean = true

    private val browseTypes = setOf("movie", "series")
    private val skipParams = setOf("searchterm", "ids", "isfavorite", "personids", "person", "mincommunityrating")
    private val json = Json { ignoreUnknownKeys = true }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.method != "GET") return chain.proceed(request)
        if (!enabled) return hiddenOnly(chain)
        val url = request.url
        val segments = url.pathSegments.filter { it.isNotEmpty() }.map { it.lowercase() }
        val last = segments.lastOrNull() ?: return chain.proceed(request)
        val paramNames = url.queryParameterNames.map { it.lowercase() }.toSet()
        if (paramNames.any { it in skipParams }) return chain.proceed(request)

        val types =
            url.queryParameterNames
                .filter { it.equals("includeItemTypes", ignoreCase = true) }
                .flatMap { url.queryParameterValues(it) }
                .filterNotNull()
                .flatMap { it.split(',') }
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() }

        return when {
            // Series (anime especially) often have no rating in Jellyfin: keep unrated
            // series, drop only those rated under 6, in the response itself
            last == "items" && types.isNotEmpty() && types.all { it in browseTypes } && "series" in types -> {
                filterHiddenItems(filterRatedItems(chain.proceed(request)))
            }

            last == "items" && types.isNotEmpty() && types.all { it in browseTypes } -> {
                val newUrl =
                    url
                        .newBuilder()
                        .addQueryParameter("minCommunityRating", MIN_RATING.toString())
                        .build()
                filterHiddenItems(chain.proceed(request.newBuilder().url(newUrl).build()))
            }

            last == "latest" && segments.getOrNull(segments.size - 2) == "items" -> {
                filterLatest(chain.proceed(request))
            }

            else -> {
                chain.proceed(request)
            }
        }
    }

    /** Rating filter off: still drop titles you hid (browse + recently added). */
    private fun hiddenOnly(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (LabHidden.keys.value.isEmpty()) return chain.proceed(request)
        val url = request.url
        val segments = url.pathSegments.filter { it.isNotEmpty() }.map { it.lowercase() }
        val last = segments.lastOrNull() ?: return chain.proceed(request)
        val paramNames = url.queryParameterNames.map { it.lowercase() }.toSet()
        if (paramNames.any { it in skipParams }) return chain.proceed(request)
        return when {
            last == "items" && segments.size <= 3 -> filterHiddenItems(chain.proceed(request))
            last == "latest" && segments.getOrNull(segments.size - 2) == "items" -> filterLatest(chain.proceed(request), ratingCheck = false)
            else -> chain.proceed(request)
        }
    }

    /** Drops movies/series rated under 6 (unrated movies too; unrated series are kept). */
    private fun filterRatedItems(response: Response): Response {
        if (!response.isSuccessful) return response
        val contentType = response.body.contentType()
        val text = response.body.string()
        val filtered =
            try {
                val obj = json.parseToJsonElement(text) as? JsonObject
                val items = obj?.get("Items") as? JsonArray
                if (obj == null || items == null) {
                    null
                } else {
                    val kept =
                        items.filter { el ->
                            val o = el as? JsonObject ?: return@filter true
                            val type = o["Type"]?.jsonPrimitive?.contentOrNull?.lowercase()
                            if (type !in browseTypes) return@filter true
                            val rating = o["CommunityRating"]?.jsonPrimitive?.doubleOrNull
                            if (rating == null) type == "series" else rating >= MIN_RATING
                        }
                    if (kept.size == items.size) null else JsonObject(obj + ("Items" to JsonArray(kept))).toString()
                }
            } catch (ex: Exception) {
                Timber.w(ex, "LabRatingFilter: could not filter rated items")
                null
            }
        return response.newBuilder().body((filtered ?: text).toResponseBody(contentType)).build()
    }

    /** Removes hidden titles from an /Items result ({"Items": [...]}). */
    private fun filterHiddenItems(response: Response): Response {
        if (!response.isSuccessful || LabHidden.keys.value.isEmpty()) return response
        val contentType = response.body.contentType()
        val text = response.body.string()
        val filtered =
            try {
                val obj = json.parseToJsonElement(text) as? JsonObject
                val items = obj?.get("Items") as? JsonArray
                if (obj == null || items == null) {
                    null
                } else {
                    val kept = items.filterNot { el -> LabHidden.isHiddenJellyfinId((el as? JsonObject)?.get("Id")?.jsonPrimitive?.contentOrNull) }
                    if (kept.size == items.size) null else JsonObject(obj + ("Items" to JsonArray(kept))).toString()
                }
            } catch (ex: Exception) {
                Timber.w(ex, "LabRatingFilter: could not filter hidden items")
                null
            }
        return response.newBuilder().body((filtered ?: text).toResponseBody(contentType)).build()
    }

    private fun filterLatest(
        response: Response,
        ratingCheck: Boolean = true,
    ): Response {
        if (!response.isSuccessful) return response
        val contentType = response.body.contentType()
        val text = response.body.string()
        val filtered =
            try {
                val array = json.parseToJsonElement(text) as? JsonArray
                array
                    ?.filter { el ->
                        val obj = el as? JsonObject ?: return@filter true
                        if (LabHidden.isHiddenJellyfinId(obj["Id"]?.jsonPrimitive?.contentOrNull)) return@filter false
                        if (!ratingCheck) return@filter true
                        val type = obj["Type"]?.jsonPrimitive?.contentOrNull?.lowercase()
                        if (type !in browseTypes) return@filter true
                        val rating = obj["CommunityRating"]?.jsonPrimitive?.doubleOrNull
                        if (rating == null) type == "series" else rating >= MIN_RATING
                    }?.let { JsonArray(it).toString() }
            } catch (ex: Exception) {
                Timber.w(ex, "LabRatingFilter: could not filter latest items")
                null
            }
        return response.newBuilder().body((filtered ?: text).toResponseBody(contentType)).build()
    }
}
