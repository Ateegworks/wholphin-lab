package com.github.damontecres.wholphin.ui.playback

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.services.subsync.SubtitleTiming
import com.github.damontecres.wholphin.ui.lab.LabButton
import com.github.damontecres.wholphin.ui.lab.LabColors
import com.github.damontecres.wholphin.ui.tryRequestFocus
import java.util.Locale
import kotlin.math.abs

private val steps = listOf(1000L, 250L, 50L)

/** "2.10 s later", "0.25 s earlier" or "no change" */
fun subtitleOffsetText(
    context: android.content.Context,
    offsetMs: Long,
): String =
    if (abs(offsetMs) < 10) {
        context.getString(R.string.lab_timing_none)
    } else {
        context.getString(
            if (offsetMs > 0) R.string.lab_timing_later else R.string.lab_timing_earlier,
            String.format(Locale.US, "%.2f", abs(offsetMs) / 1000.0),
        )
    }

fun subtitleTimingSummary(
    context: android.content.Context,
    timing: SubtitleTiming,
    durationMs: Long,
): String {
    val start = timing.offsetAt(0)
    val end = timing.offsetAt(durationMs)
    return if (abs(start - end) < 100) {
        subtitleOffsetText(context, start)
    } else {
        context.getString(R.string.lab_timing_start_end, subtitleOffsetText(context, start), subtitleOffsetText(context, end))
    }
}

/** Subtitle timing while watching: shift everything, fix only this part (drift), or let the app listen and do it. */
@Composable
fun SubtitleTimingPanel(
    state: SubtitleTimingState,
    positionMs: () -> Long,
    onShift: (deltaMs: Long, everywhere: Boolean) -> Unit,
    onSync: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.tryRequestFocus() }
    var everywhere by rememberSaveable { mutableStateOf(true) }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier =
            modifier
                .background(LabColors.Surface1.copy(alpha = .92f), RoundedCornerShape(16.dp))
                .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Text(
            text = stringResource(R.string.lab_timing_here, subtitleOffsetText(context, state.timing.offsetAt(positionMs()))),
            color = LabColors.Text,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.lab_timing_show_earlier), color = LabColors.TextMuted, fontSize = 13.sp)
            steps.forEach { step ->
                LabButton("−${step / 1000.0}", { onShift(-step, everywhere) })
            }
            Spacer(Modifier.width(8.dp))
            steps.reversed().forEachIndexed { index, step ->
                LabButton(
                    "+${step / 1000.0}",
                    { onShift(step, everywhere) },
                    if (index == 0) Modifier.focusRequester(focus) else Modifier,
                )
            }
            Text(stringResource(R.string.lab_timing_show_later), color = LabColors.TextMuted, fontSize = 13.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LabButton(stringResource(R.string.lab_timing_everywhere), { everywhere = true }, active = everywhere)
            LabButton(stringResource(R.string.lab_timing_this_part), { everywhere = false }, active = !everywhere)
            Spacer(Modifier.width(8.dp))
            LabButton(stringResource(R.string.lab_timing_auto), onSync)
            LabButton(stringResource(R.string.reset), onReset)
        }
        Text(
            text = stringResource(if (everywhere) R.string.lab_timing_everywhere_help else R.string.lab_timing_this_part_help),
            color = LabColors.TextMuted,
            fontSize = 13.sp,
        )
        val status =
            when (state.status) {
                SubtitleSyncStatus.LOADING -> stringResource(R.string.lab_timing_loading)
                SubtitleSyncStatus.LISTENING -> stringResource(R.string.lab_timing_listening, (state.progress * 100).toInt())
                SubtitleSyncStatus.SYNCED -> stringResource(R.string.lab_timing_synced)
                SubtitleSyncStatus.ALREADY_IN_SYNC -> stringResource(R.string.lab_timing_in_sync)
                SubtitleSyncStatus.NO_MATCH -> stringResource(R.string.lab_timing_no_match)
                SubtitleSyncStatus.FAILED -> stringResource(R.string.lab_timing_failed)
                SubtitleSyncStatus.IDLE -> null
            }
        if (status != null) {
            Text(
                text = status,
                color = LabColors.AccentSoft,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 620.dp),
            )
        }
    }
}
