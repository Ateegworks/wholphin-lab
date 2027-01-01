package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.services.hilt.AuthOkHttpClient
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.MediaStream
import timber.log.Timber
import java.util.Locale
import java.util.MissingResourceException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** What Jellyfin 12 calls "original language" in a user's preferred audio language */
const val ORIGINAL_LANGUAGE = "OriginalLanguage"

/**
 * What the server knows about a title's original sound
 *
 * @property language ISO 639-2/T code, null if the server does not know it
 * @property originalIndexes the audio tracks the file itself flags as original
 */
data class OriginalAudio(
    val language: String? = null,
    val originalIndexes: Set<Int> = emptySet(),
)

/**
 * Sahra: looks up the original language of a title. The Jellyfin SDK in use does not have these fields yet,
 * so the item is read directly.
 */
@Singleton
class OriginalAudioService
    @Inject
    constructor(
        @param:AuthOkHttpClient private val okHttpClient: OkHttpClient,
        private val api: ApiClient,
    ) {
        private val client by lazy { okHttpClient.newBuilder().callTimeout(5, TimeUnit.SECONDS).build() }
        private val languages = ConcurrentHashMap<UUID, String>()

        suspend fun get(
            item: BaseItemDto,
            sourceId: String?,
        ): OriginalAudio =
            withContext(WholphinDispatchers.IO) {
                try {
                    val json = fetch(item.id)
                    val language =
                        json.originalLanguage()
                            // Like the server: an episode without its own takes the one of its series
                            ?: item.seriesId?.let { id ->
                                languages[id] ?: fetch(id).originalLanguage()?.also { languages[id] = it }
                            }
                    OriginalAudio(language, json.originalAudioIndexes(sourceId))
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Could not get the original language of %s", item.id)
                    OriginalAudio()
                }
            }

        private fun fetch(itemId: UUID): JsonObject {
            val url = api.baseUrl?.trimEnd('/') ?: throw IllegalStateException("No server")
            return client.newCall(Request.Builder().url("$url/Items/$itemId").build()).execute().use {
                check(it.isSuccessful) { "HTTP ${it.code}" }
                Json.parseToJsonElement(it.body.string()) as JsonObject
            }
        }
    }

internal fun JsonObject.originalLanguage(): String? = normalizeLanguage((get("OriginalLanguage") as? JsonPrimitive)?.contentOrNull)

internal fun JsonObject.originalAudioIndexes(sourceId: String?): Set<Int> {
    val sources = (get("MediaSources") as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
    val source =
        sources.firstOrNull { (it["Id"] as? JsonPrimitive)?.contentOrNull == sourceId }
            ?: sources.singleOrNull()
    return (source?.get("MediaStreams") as? JsonArray)
        ?.filterIsInstance<JsonObject>()
        ?.filter {
            (it["Type"] as? JsonPrimitive)?.contentOrNull == "Audio" &&
                (it["IsOriginal"] as? JsonPrimitive)?.booleanOrNull == true
        }?.mapNotNull { (it["Index"] as? JsonPrimitive)?.intOrNull }
        ?.toSet()
        .orEmpty()
}

/** Languages with two ISO 639-2 codes, plus codes TMDB and files use for the same spoken language */
private val languageAliases =
    mapOf(
        "alb" to "sqi",
        "arm" to "hye",
        "baq" to "eus",
        "bur" to "mya",
        "chi" to "zho",
        "cmn" to "zho",
        "yue" to "zho",
        "cn" to "zho",
        "cze" to "ces",
        "dut" to "nld",
        "fre" to "fra",
        "geo" to "kat",
        "ger" to "deu",
        "gre" to "ell",
        "ice" to "isl",
        "mac" to "mkd",
        "may" to "msa",
        "per" to "fas",
        "rum" to "ron",
        "slo" to "slk",
        "wel" to "cym",
        "nb" to "nor",
        "nn" to "nor",
        "nob" to "nor",
        "nno" to "nor",
        "fil" to "tgl",
    )

/** "ja", "ja-JP", "JPN" and "jpn" are all "jpn"; null when it is not a real language */
internal fun normalizeLanguage(code: String?): String? {
    val base =
        code
            ?.trim()
            ?.lowercase(Locale.ROOT)
            ?.substringBefore('-')
            ?.substringBefore('_')
            ?: return null
    languageAliases[base]?.let { return it }
    return when {
        base in setOf("und", "mul", "zxx", "mis", "xx") -> {
            null
        }

        base.length == 3 -> {
            base
        }

        base.length == 2 -> {
            try {
                Locale.forLanguageTag(base).isO3Language.takeIf { it.length == 3 }
            } catch (_: MissingResourceException) {
                null
            }
        }

        else -> {
            null
        }
    }
}

private val extraTrackTitle = Regex("comment|descri|isolated score|music only", RegexOption.IGNORE_CASE)

/**
 * The track in the title's original language, or the file's own default when that is unknown or missing.
 * Commentary and audio description are only used when there is nothing else.
 */
internal fun chooseOriginalAudio(
    candidates: List<MediaStream>,
    original: OriginalAudio,
): MediaStream? {
    val inOriginal =
        if (original.language != null) {
            candidates.filter { normalizeLanguage(it.language) == original.language }
        } else {
            candidates.filter { it.index in original.originalIndexes }
        }
    val pool = inOriginal.ifEmpty { candidates }
    val regular = pool.filterNot { it.title?.contains(extraTrackTitle) == true }.ifEmpty { pool }
    return if (inOriginal.isEmpty()) {
        regular.firstOrNull { it.isDefault } ?: regular.firstOrNull()
    } else {
        regular.sortedWith(compareByDescending<MediaStream> { it.isDefault }.thenByDescending { it.channels ?: 0 }).firstOrNull()
    }
}
