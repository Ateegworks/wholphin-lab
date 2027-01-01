package com.github.damontecres.wholphin.ui.lab

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.ChosenStreams
import com.github.damontecres.wholphin.ui.components.DialogParams
import com.github.damontecres.wholphin.ui.components.DialogPopup
import com.github.damontecres.wholphin.ui.components.chooseStream
import com.github.damontecres.wholphin.util.languageName
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType

/** Language of the sound that is playing, shown on the player's audio button */
val LocalAudioLanguage = compositionLocalOf<String?> { null }

/** "Japanese", or null when the file does not say */
fun audioLanguageName(stream: MediaStream?): String? =
    stream?.language?.takeIf { it.isNotBlank() && it != "und" }?.let { languageName(it) }

/** The Audio button of a title page, or null when there is only one track to play */
fun labAudioButton(
    chosenStreams: ChosenStreams?,
    onChoose: (trackIndex: Int) -> Unit,
): (@Composable (Modifier) -> Unit)? {
    val tracks =
        chosenStreams
            ?.source
            ?.mediaStreams
            .orEmpty()
            .filter { it.type == MediaStreamType.AUDIO }
    if (chosenStreams == null || tracks.size < 2) return null
    return { modifier -> LabAudioButton(chosenStreams, tracks, onChoose, modifier) }
}

@Composable
private fun LabAudioButton(
    chosenStreams: ChosenStreams,
    tracks: List<MediaStream>,
    onChoose: (trackIndex: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    var dialog by remember { mutableStateOf<DialogParams?>(null) }
    val language = audioLanguageName(chosenStreams.audioStream.stream)
    LabButton(
        text = if (language != null) stringResource(R.string.lab_audio_button, language) else stringResource(R.string.audio),
        onClick = {
            dialog =
                chooseStream(
                    resources = resources,
                    streams = tracks,
                    streamChoice = chosenStreams.audioStream,
                    type = MediaStreamType.AUDIO,
                    preferredSubtitleLanguage = null,
                    onClick = onChoose,
                )
        },
        modifier = modifier,
    )
    dialog?.let { params ->
        DialogPopup(
            showDialog = true,
            title = params.title,
            dialogItems = params.items,
            onDismissRequest = { dialog = null },
            dismissOnClick = true,
            waitToLoad = false,
        )
    }
}
