package com.github.damontecres.wholphin.ui.lab

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.api.seerr.model.WatchProviders
import com.github.damontecres.wholphin.api.seerr.model.Watchlist
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.ui.launchIO
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.sdk.model.api.BaseItemKind
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/** Region used for "Where to watch". */
const val LAB_REGION = "SA"

/**
 * Wholphin Lab: "Watch later" list. It is stored in Seerr's watchlist, so it
 * works for library titles and titles you don't have yet, and it is the same
 * list on the TV and in the Seerr web page. Separate from Jellyfin favorites.
 */
@Singleton
class LabWatchLaterService
    @Inject
    constructor(
        private val seerrService: SeerrService,
    ) {
        private val _ids = MutableStateFlow<Set<Int>>(emptySet())
        val ids: StateFlow<Set<Int>> = _ids

        /** Bumped on every change so the home row reloads. */
        val version = MutableStateFlow(0)

        private var loaded = false

        suspend fun isActive(): Boolean =
            withTimeoutOrNull(15_000) { seerrService.active.first { it } } ?: false

        /** Entries as (tmdbId, type), newest first. */
        suspend fun entries(): List<Pair<Int, SeerrItemType>> {
            if (!isActive()) return emptyList()
            val result = mutableListOf<Pair<Int, SeerrItemType>>()
            var page = 1
            while (page <= 5) {
                val response = seerrService.api.searchApi.discoverWatchlistGet(page = page)
                response.results.orEmpty().forEach { r ->
                    val id = r.tmdbId ?: r.tmdbid ?: return@forEach
                    val type =
                        when (r.mediaType ?: r.type) {
                            "tv", "show" -> SeerrItemType.TV
                            else -> SeerrItemType.MOVIE
                        }
                    result.add(id to type)
                }
                if (page >= (response.totalPages ?: 1)) break
                page++
            }
            _ids.value = result.map { it.first }.toSet()
            loaded = true
            return result
        }

        suspend fun ensureLoaded() {
            if (!loaded) {
                try {
                    entries()
                } catch (ex: Exception) {
                    Timber.w(ex, "Watch later: could not load")
                }
            }
        }

        suspend fun items(): List<DiscoverItem> =
            entries().take(30).mapNotNull { (id, type) ->
                try {
                    when (type) {
                        SeerrItemType.TV -> seerrService.createDiscoverItem(seerrService.api.tvApi.tvTvIdGet(tvId = id))
                        else -> seerrService.createDiscoverItem(seerrService.api.moviesApi.movieMovieIdGet(movieId = id))
                    }
                } catch (ex: Exception) {
                    Timber.w(ex, "Watch later: details failed for %s", id)
                    null
                }
            }

        /** Adds if missing (no toggle). */
        suspend fun add(
            tmdbId: Int,
            type: SeerrItemType,
            title: String?,
        ) {
            ensureLoaded()
            if (tmdbId !in _ids.value) toggle(tmdbId, type, title)
        }

        suspend fun toggle(
            tmdbId: Int,
            type: SeerrItemType,
            title: String?,
        ): Boolean {
            val add = tmdbId !in _ids.value
            if (add) {
                seerrService.api.watchlistApi.watchlistPost(
                    Watchlist(
                        tmdbId = tmdbId,
                        mediaType = if (type == SeerrItemType.TV) "tv" else "movie",
                        type = if (type == SeerrItemType.TV) "tv" else "movie",
                        title = title,
                    ),
                )
                _ids.update { it + tmdbId }
            } else {
                seerrService.api.watchlistApi.watchlistTmdbIdDelete(tmdbId.toString())
                _ids.update { it - tmdbId }
            }
            version.update { it + 1 }
            return add
        }
    }

data class LabProvider(
    val id: Int,
    val name: String,
    val logoUrl: String?,
)

data class LabTitleExtrasState(
    val tmdbId: Int? = null,
    val type: SeerrItemType = SeerrItemType.MOVIE,
    val title: String? = null,
    val seerrActive: Boolean = false,
    val providers: List<LabProvider> = emptyList(),
    val providersLink: String? = null,
    /** Who made it: production companies of a film, networks of a series */
    val studios: List<LabStudio> = emptyList(),
)

@HiltViewModel
class LabTitleExtrasViewModel
    @Inject
    constructor(
        private val seerrService: SeerrService,
        val watchLater: LabWatchLaterService,
        val navigationManager: NavigationManager,
    ) : ViewModel() {
        val state = MutableStateFlow(LabTitleExtrasState())

        fun load(
            tmdbId: Int,
            type: SeerrItemType,
            title: String?,
        ) {
            if (state.value.tmdbId == tmdbId && state.value.type == type) return
            state.value = LabTitleExtrasState(tmdbId = tmdbId, type = type, title = title)
            viewModelScope.launchIO {
                if (!watchLater.isActive()) return@launchIO
                state.update { it.copy(seerrActive = true) }
                watchLater.ensureLoaded()
                try {
                    val (providers, studios) =
                        when (type) {
                            SeerrItemType.TV -> {
                                val series = seerrService.api.tvApi.tvTvIdGet(tvId = tmdbId)
                                series.watchProviders to
                                    series.networks.orEmpty().mapNotNull { network ->
                                        LabStudio(network.name ?: return@mapNotNull null, networkId = network.id ?: return@mapNotNull null)
                                    }
                            }

                            else -> {
                                val movie = seerrService.api.moviesApi.movieMovieIdGet(movieId = tmdbId)
                                movie.watchProviders to
                                    movie.productionCompanies.orEmpty().mapNotNull { company ->
                                        LabStudio(company.name ?: return@mapNotNull null, listOf(company.id ?: return@mapNotNull null))
                                    }
                            }
                        }
                    val region = providers.forRegion()
                    state.update {
                        it.copy(
                            providers = region?.flatrate.orEmpty().sortedBy { p -> p.displayPriority ?: 99 }.mapNotNull { p ->
                                val id = p.id ?: return@mapNotNull null
                                LabProvider(
                                    id = id,
                                    name = p.name ?: "",
                                    logoUrl = p.logoPath?.let { path -> "https://image.tmdb.org/t/p/w92$path" },
                                )
                            },
                            providersLink = region?.link,
                            studios = studios,
                        )
                    }
                } catch (ex: Exception) {
                    Timber.w(ex, "Where to watch failed for %s", tmdbId)
                }
            }
        }

        fun toggleWatchLater(context: Context) {
            val s = state.value
            val id = s.tmdbId ?: return
            viewModelScope.launchIO {
                try {
                    val added = watchLater.toggle(id, s.type, s.title)
                    toast(context, if (added) "Added to Watch later" else "Removed from Watch later")
                } catch (ex: Exception) {
                    Timber.w(ex, "Watch later toggle failed")
                    toast(context, "Couldn't update Watch later (is Seerr set up?)")
                }
            }
        }

        private suspend fun toast(
            context: Context,
            text: String,
        ) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            }
        }
    }

private fun List<WatchProviders>?.forRegion(): WatchProviders? = this?.firstOrNull { it.iso31661.equals(LAB_REGION, true) }

/** Known streaming apps on Android TV, by TMDB provider name keyword. */
private val providerPackages =
    listOf(
        "apple tv" to listOf("com.apple.atve.androidtv.appletv", "com.apple.atve.sony.appletv", "com.apple.atve.amazon.appletv"),
        "osn" to listOf("com.osn.go", "com.osn.orca"),
        "netflix" to listOf("com.netflix.ninja"),
        "shahid" to listOf("net.mbc.shahidTV", "net.mbc.shahid"),
        "amazon" to listOf("com.amazon.amazonvideo.livingroom"),
        "prime video" to listOf("com.amazon.amazonvideo.livingroom"),
        "disney" to listOf("com.disney.disneyplus"),
        "starz" to listOf("com.starzplay.tv", "com.parsifal.starz"),
        "tod" to listOf("com.bein.beIN"),
        "youtube" to listOf("com.google.android.youtube.tv"),
    )

fun openProviderApp(
    context: Context,
    provider: LabProvider,
) {
    val name = provider.name.lowercase()
    val packages = providerPackages.filter { name.contains(it.first) }.flatMap { it.second }
    val pm = context.packageManager
    val intent =
        packages.firstNotNullOfOrNull { pkg ->
            pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg)
        }
    if (intent != null) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } else {
        Toast.makeText(context, "${provider.name} app isn't installed on this TV", Toast.LENGTH_LONG).show()
    }
}

fun BaseItem.labTmdbId(): Int? =
    data.providerIds
        ?.entries
        ?.firstOrNull { it.key.equals("Tmdb", true) }
        ?.value
        ?.toIntOrNull()

fun BaseItem.labSeerrType(): SeerrItemType = if (type == BaseItemKind.SERIES) SeerrItemType.TV else SeerrItemType.MOVIE

/** "Where to watch" for a library title. */
@Composable
fun LabTitleExtras(
    item: BaseItem,
    modifier: Modifier = Modifier,
) {
    val tmdbId = item.labTmdbId() ?: return
    LabTitleExtras(tmdbId, item.labSeerrType(), item.title, modifier)
}

/** "Where to watch" (Saudi Arabia, subscription services) and the studios behind the title. */
@Composable
fun LabTitleExtras(
    tmdbId: Int,
    type: SeerrItemType,
    title: String?,
    modifier: Modifier = Modifier,
    viewModel: LabTitleExtrasViewModel = hiltViewModel(key = "lab_extras_$tmdbId"),
) {
    val context = LocalContext.current
    LaunchedEffect(tmdbId, type) { viewModel.load(tmdbId, type, title) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    if (state.providers.isEmpty() && state.studios.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = modifier) {
        if (state.providers.isNotEmpty()) {
            LabProviders(state.providers) { openProviderApp(context, it) }
        }
        if (state.studios.isNotEmpty()) {
            LabStudios(
                label = if (type == SeerrItemType.TV) "Network" else "Studio",
                studios = state.studios.take(3),
                onClick = { viewModel.navigationManager.navigateTo(it.destination(type)) },
            )
        }
    }
}

/** Studio names; pressing one shows what else it made. */
@Composable
fun LabStudios(
    label: String,
    studios: List<LabStudio>,
    onClick: (LabStudio) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        Text(text = label, fontSize = 13.sp, color = LabColors.TextMuted)
        studios.forEach { studio -> LabChip(text = studio.name, onClick = { onClick(studio) }) }
    }
}

@Composable
private fun LabProviders(
    providers: List<LabProvider>,
    modifier: Modifier = Modifier,
    onClick: (LabProvider) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        Text(text = "Where to watch", fontSize = 13.sp, color = LabColors.TextMuted)
        providers.take(5).forEach { provider ->
            LabProviderChip(provider = provider, onClick = { onClick(provider) })
        }
    }
}

@Composable
fun LabProviderChip(
    provider: LabProvider,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(999.dp)),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = LabColors.Glass,
                contentColor = LabColors.Text,
                focusedContainerColor = LabColors.Focus,
                focusedContentColor = LabColors.OnFocus,
                pressedContainerColor = LabColors.Focus,
                pressedContentColor = LabColors.OnFocus,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        ) {
            AsyncImage(
                model = provider.logoUrl,
                contentDescription = null,
                modifier =
                    Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.DarkGray),
            )
            Text(text = provider.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
