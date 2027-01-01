package com.github.damontecres.wholphin.ui.playback

import androidx.media3.common.text.Cue
import com.github.damontecres.wholphin.services.subsync.SubtitleSyncService
import com.github.damontecres.wholphin.services.subsync.SubtitleText
import com.github.damontecres.wholphin.services.subsync.SubtitleTiming
import com.github.damontecres.wholphin.services.subsync.SyncResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** The subtitle being shown */
data class SubtitleTrack(
    val itemId: UUID,
    val sourceId: String,
    val index: Int,
    val external: Boolean,
    val durationMs: Long,
    /** Text subtitles inside the video file that can show where the dialogue is, best first */
    val references: List<Int> = emptyList(),
)

enum class SubtitleSyncStatus {
    IDLE,
    LOADING,
    LISTENING,
    SYNCED,
    ALREADY_IN_SYNC,
    NO_MATCH,
    FAILED,
}

data class SubtitleTimingState(
    /** False for picture subtitles and those burned into the video */
    val available: Boolean = false,
    val timing: SubtitleTiming = SubtitleTiming(),
    val status: SubtitleSyncStatus = SubtitleSyncStatus.IDLE,
    val progress: Float = 0f,
    /** True while the lines come from here instead of the player */
    val active: Boolean = false,
)

/**
 * Shows a text subtitle at corrected times. The player cannot shift subtitles itself, so while a correction is set
 * the whole file is held here and the right lines are picked from the playback position, also right after seeking.
 *
 * Call everything on the main thread; [scope] must run there too.
 */
class SubtitleTimingController(
    private val scope: CoroutineScope,
    private val service: SubtitleSyncService,
    private val position: () -> Long,
    private val showCues: (List<Cue>) -> Unit,
    private val restoreCues: () -> Unit,
    /** Automatic sync finished and changed something */
    private val onSynced: (SubtitleTiming, durationMs: Long) -> Unit = { _, _ -> },
) {
    private val _state = MutableStateFlow(SubtitleTimingState())
    val state: StateFlow<SubtitleTimingState> = _state

    private var track: SubtitleTrack? = null
    private var text: SubtitleText? = null
    private var trackJob: Job? = null
    private var syncJob: Job? = null
    private var showJob: Job? = null

    /** [automatic]: sync by itself when this file was never corrected. Only for separate files; embedded ones already fit. */
    fun onTrack(
        newTrack: SubtitleTrack?,
        automatic: Boolean,
    ) {
        if (newTrack == track) return
        listOf(trackJob, syncJob).forEach { it?.cancel() }
        stopShowing()
        track = newTrack
        text = null
        _state.value = SubtitleTimingState(available = newTrack != null)
        if (newTrack == null) return
        trackJob =
            scope.launch {
                try {
                    // Embedded subtitles make the server read the whole video once, so only when a correction needs them
                    if (!newTrack.external && service.load(key(newTrack, null)) == null) return@launch
                    val loaded = service.subtitle(newTrack.itemId, newTrack.sourceId, newTrack.index)
                    text = loaded
                    val saved = service.load(key(newTrack, loaded))
                    if (saved != null) {
                        apply(saved)
                    } else if (automatic && newTrack.external) {
                        // Let the video start first
                        delay(6.seconds)
                        startSync()
                    }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Subtitle timing not loaded")
                }
            }
    }

    fun shift(
        deltaMs: Long,
        everywhere: Boolean,
    ) {
        syncJob?.cancel()
        val at = position()
        val timing = _state.value.timing
        change(if (everywhere) timing.shiftAll(at, deltaMs) else timing.shiftHere(at, deltaMs))
    }

    fun reset() {
        syncJob?.cancel()
        change(SubtitleTiming())
    }

    private fun change(timing: SubtitleTiming) {
        _state.update { it.copy(timing = timing, status = SubtitleSyncStatus.IDLE) }
        val current = track ?: return
        withText(current) {
            // Kept even when zero, so the automatic sync does not undo a choice made by hand
            service.save(key(current, it), _state.value.timing)
            apply(_state.value.timing)
        }
    }

    fun startSync() {
        val current = track ?: return
        if (syncJob?.isActive == true) return
        syncJob =
            scope.launch {
                try {
                    _state.update { it.copy(status = SubtitleSyncStatus.LOADING, progress = 0f) }
                    val loaded = text ?: service.subtitle(current.itemId, current.sourceId, current.index).also { text = it }
                    _state.update { it.copy(status = SubtitleSyncStatus.LISTENING) }
                    val result =
                        service.analyse(
                            current.itemId,
                            current.sourceId,
                            current.durationMs,
                            loaded,
                            current.references,
                            // Good enough to watch with while the server still reads a big file; not saved yet
                            onEarly = { early -> if (_state.value.timing.isZero) apply(early) },
                        ) { progress -> _state.update { it.copy(progress = progress) } }
                    Timber.i("Subtitle sync: %s", result)
                    when (result) {
                        is SyncResult.Found -> {
                            finish(current, loaded, result.timing, SubtitleSyncStatus.SYNCED)
                            onSynced(result.timing, current.durationMs)
                        }

                        SyncResult.AlreadyInSync -> {
                            finish(current, loaded, SubtitleTiming(automatic = true), SubtitleSyncStatus.ALREADY_IN_SYNC)
                        }

                        SyncResult.NoMatch -> {
                            // Keep what is there, but do not listen again on every play
                            finish(current, loaded, _state.value.timing, SubtitleSyncStatus.NO_MATCH)
                        }
                    }
                } catch (ex: CancellationException) {
                    _state.update { if (it.status in running) it.copy(status = SubtitleSyncStatus.IDLE) else it }
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Subtitle sync failed")
                    _state.update { it.copy(status = SubtitleSyncStatus.FAILED) }
                }
            }
    }

    private fun finish(
        current: SubtitleTrack,
        loaded: SubtitleText,
        timing: SubtitleTiming,
        status: SubtitleSyncStatus,
    ) {
        service.save(key(current, loaded), timing)
        apply(timing)
        _state.update { it.copy(status = status) }
    }

    private fun withText(
        current: SubtitleTrack,
        block: (SubtitleText) -> Unit,
    ) {
        text?.let {
            block(it)
            return
        }
        trackJob?.cancel()
        trackJob =
            scope.launch {
                _state.update { it.copy(status = SubtitleSyncStatus.LOADING) }
                try {
                    val loaded = service.subtitle(current.itemId, current.sourceId, current.index)
                    text = loaded
                    _state.update { it.copy(status = SubtitleSyncStatus.IDLE) }
                    block(loaded)
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Subtitle file not loaded")
                    _state.update { it.copy(status = SubtitleSyncStatus.FAILED) }
                }
            }
    }

    private fun apply(timing: SubtitleTiming) {
        _state.update { it.copy(timing = timing) }
        val lines = text
        if (timing.isZero || lines == null) {
            stopShowing()
            return
        }
        if (showJob?.isActive == true) return
        _state.update { it.copy(active = true) }
        showJob =
            scope.launch {
                var shown: List<SubtitleText.Line>? = null
                while (isActive) {
                    val now = lines.at(_state.value.timing.subtitleTime(position()))
                    if (now != shown) {
                        shown = now
                        showCues(now.flatMap { it.cues })
                    }
                    delay(TICK)
                }
            }
    }

    private fun stopShowing() {
        showJob?.cancel()
        showJob = null
        if (_state.value.active) {
            _state.update { it.copy(active = false) }
            restoreCues()
        }
    }

    private fun key(
        track: SubtitleTrack,
        text: SubtitleText?,
    ): String =
        if (track.external && text != null) {
            "${track.itemId}/${track.sourceId}/${text.fingerprint}"
        } else {
            "${track.itemId}/${track.sourceId}/#${track.index}"
        }

    private companion object {
        val TICK = 40.milliseconds
        val running = setOf(SubtitleSyncStatus.LOADING, SubtitleSyncStatus.LISTENING)
    }
}
