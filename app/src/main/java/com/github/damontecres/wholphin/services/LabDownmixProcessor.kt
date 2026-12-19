package com.github.damontecres.wholphin.services

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.github.damontecres.wholphin.util.LabSettings
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sign

/**
 * Wholphin Lab: smart 5.1 -> stereo mix for a stereo + subwoofer setup.
 *
 * Input order (Android/Media3): FL, FR, FC, LFE, SL, SR.
 * - Centre (voices) goes to both sides at -3 dB, raised by the dialogue boost.
 * - Surrounds fold in at -6 dB so effects stay but don't bury voices.
 * - LFE folds in at -6 dB so the subwoofer still gets the bass.
 * - The mix is normalised, then a gentle soft knee only touches peaks, so
 *   normal levels pass unchanged (no compression, no night mode).
 *
 * Only active on decoded 6-channel PCM. Stereo tracks and Dolby tracks sent
 * as-is to the TV (passthrough) are not touched.
 */
@OptIn(UnstableApi::class)
class LabDownmixProcessor : BaseAudioProcessor() {
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (!LabSettings.smartDownmix || inputAudioFormat.channelCount != 6) return AudioProcessor.AudioFormat.NOT_SET
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return AudioProcessor.AudioFormat(inputAudioFormat.sampleRate, 2, inputAudioFormat.encoding)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val float = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val bytesPerSample = if (float) 4 else 2
        val frameBytes = 6 * bytesPerSample
        val frames = inputBuffer.remaining() / frameBytes
        val out = replaceOutputBuffer(frames * 2 * bytesPerSample)

        // Dialogue boost: level 0..10 -> 0..+6 dB on the centre channel
        val boost = 10.0.pow((LabSettings.dialogueBoost.coerceIn(0, 10) * 0.6) / 20.0).toFloat()
        val front = 1f
        val centre = 0.7071f * boost
        val surround = 0.5f
        val lfe = 0.5f
        // Normalise so a full-scale sum can't clip, with make-up gain to keep loudness
        val norm = 1.6f / (front + centre + surround + lfe)

        repeat(frames) {
            val fl: Float
            val fr: Float
            val fc: Float
            val lf: Float
            val sl: Float
            val sr: Float
            if (float) {
                fl = inputBuffer.float
                fr = inputBuffer.float
                fc = inputBuffer.float
                lf = inputBuffer.float
                sl = inputBuffer.float
                sr = inputBuffer.float
            } else {
                fl = inputBuffer.short / 32768f
                fr = inputBuffer.short / 32768f
                fc = inputBuffer.short / 32768f
                lf = inputBuffer.short / 32768f
                sl = inputBuffer.short / 32768f
                sr = inputBuffer.short / 32768f
            }
            val l = softKnee((front * fl + centre * fc + surround * sl + lfe * lf) * norm)
            val r = softKnee((front * fr + centre * fc + surround * sr + lfe * lf) * norm)
            if (float) {
                out.putFloat(l)
                out.putFloat(r)
            } else {
                out.putShort((l * 32767f).toInt().toShort())
                out.putShort((r * 32767f).toInt().toShort())
            }
        }
        out.flip()
    }

    /** Unchanged below 0.8, smoothly limited above, never past 1.0. */
    private fun softKnee(x: Float): Float {
        val a = abs(x)
        if (a <= KNEE) return x
        val over = a - KNEE
        val room = 1f - KNEE
        return sign(x) * (KNEE + room * (over / (over + room)))
    }

    private companion object {
        const val KNEE = 0.8f
    }
}
