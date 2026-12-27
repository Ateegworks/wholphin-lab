package com.github.damontecres.wholphin.ui.lab

import android.content.Context
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.ui.cards.formatLabRuntime
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.minutes

/** Rating and runtime of a title from TMDB (via Seerr), for cards that lack them. */
data class LabTitleInfo(
    val rating: Double?,
    val runtimeMinutes: Int?,
)

/**
 * Wholphin Lab: small in-memory cache of TMDB details, used to fill in
 * missing ratings (common for anime and series in Jellyfin) and runtimes
 * on suggestion cards. One request per title per app start.
 */
object LabTitleInfoCache {
    private val cache = ConcurrentHashMap<Pair<SeerrItemType, Int>, LabTitleInfo>()
    private val lock = Mutex()

    fun peek(
        type: SeerrItemType,
        tmdbId: Int,
    ): LabTitleInfo? = cache[type to tmdbId]

    suspend fun get(
        context: Context,
        type: SeerrItemType,
        tmdbId: Int,
    ): LabTitleInfo? {
        cache[type to tmdbId]?.let { return it }
        return lock.withLock {
            cache[type to tmdbId]?.let { return@withLock it }
            try {
                val seerr = EntryPointAccessors.fromApplication(context.applicationContext, LabEntryPoint::class.java).seerrService()
                if (kotlinx.coroutines.withTimeoutOrNull(3_000) { seerr.active.first { it } } != true) return@withLock null
                val info =
                    if (type == SeerrItemType.TV) {
                        val tv = seerr.api.tvApi.tvTvIdGet(tvId = tmdbId)
                        LabTitleInfo(
                            rating = (tv.voteAverage as? Number)?.toDouble()?.takeIf { it > 0 },
                            runtimeMinutes = tv.episodeRunTime?.firstOrNull { it > 0 },
                        )
                    } else {
                        val movie = seerr.api.moviesApi.movieMovieIdGet(movieId = tmdbId)
                        LabTitleInfo(
                            rating = (movie.voteAverage as? Number)?.toDouble()?.takeIf { it > 0 },
                            runtimeMinutes = movie.runtime?.toInt()?.takeIf { it > 0 },
                        )
                    }
                cache[type to tmdbId] = info
                info
            } catch (ex: Exception) {
                Timber.v(ex, "LabTitleInfo failed for %s", tmdbId)
                null
            }
        }
    }
}

fun formatLabRating(value: Double?): String? = value?.takeIf { it > 0 }?.let { String.format(Locale.US, "%.1f", it) }

/** Suggestion (Seerr) card in the Lab style: rating, runtime, year and availability. */
@Composable
fun LabDiscoverCard(
    item: DiscoverItem?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = LabDimens.posterWidth,
    interactionSource: MutableInteractionSource? = null,
) {
    val context = LocalContext.current
    var info by remember(item?.type, item?.id) { mutableStateOf(item?.let { LabTitleInfoCache.peek(it.type, it.id) }) }
    if (item != null && info == null && (item.type == SeerrItemType.MOVIE || item.type == SeerrItemType.TV)) {
        LaunchedEffect(item.type, item.id) { info = LabTitleInfoCache.get(context, item.type, item.id) }
    }
    val model =
        remember(item, info) {
            if (item == null) {
                LabCardModel(title = "", meta = null, imageUrl = null, sourceLabel = null)
            } else {
                val runtime =
                    info?.runtimeMinutes?.minutes?.let(::formatLabRuntime)?.let {
                        if (item.type == SeerrItemType.TV) "~$it/ep" else it
                    }
                LabCardModel(
                    title = item.title ?: "",
                    meta = item.releaseDate?.year?.toString(),
                    imageUrl = item.posterUrl,
                    rating = formatLabRating(item.voteAverage ?: info?.rating),
                    runtime = runtime,
                    sourceLabel =
                        when (item.availability) {
                            SeerrAvailability.AVAILABLE -> "In library"
                            SeerrAvailability.PARTIALLY_AVAILABLE -> "Partly in library"
                            SeerrAvailability.PENDING, SeerrAvailability.PROCESSING -> "Requested"
                            else -> null
                        },
                )
            }
        }
    LabPosterCard(
        model = model,
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        width = if (width == Dp.Unspecified) LabDimens.posterWidth else width,
        height = if (width == Dp.Unspecified) LabDimens.posterHeight else width * 1.5f,
        fillAspectRatio = if (width == Dp.Unspecified) 2f / 3f else null,
        interactionSource = interactionSource,
    )
}
