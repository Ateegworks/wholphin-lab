package com.github.damontecres.wholphin.services

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import com.github.damontecres.wholphin.util.LabSettings
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * Wholphin Lab audio: smart 5.1 -> stereo, voice level and loud-sound limit.
 *
 * Input order (Android/Media3) for 5.1: FL, FR, FC, LFE, SL, SR.
 * - Smart downmix: centre (voices) to both sides at -3 dB, surrounds and LFE at -6 dB,
 *   normalised, so a stereo + subwoofer setup keeps voices, effects and bass.
 * - Voice level (0..10 = 0..+6 dB): raises the centre channel on 5.1, and the
 *   middle of the stereo image (where voices sit) on stereo tracks.
 * - Loud-sound limit (0..10): a smooth, slow compressor that only lowers sounds
 *   above a threshold (explosions, music peaks). Normal speech is not touched.
 * - With voice 0 and limit 0, stereo audio is copied bit for bit (no change at all).
 *
 * Works only on decoded PCM. Dolby/DTS tracks sent as-is to the TV are not
 * processed unless [LabPassthroughGate] makes the app decode them.
 */
@OptIn(UnstableApi::class)
class LabDownmixProcessor : BaseAudioProcessor() {
    private var downmix = false
    private var env = 0f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val ch = inputAudioFormat.channelCount
        downmix = LabSettings.smartDownmix && ch == 6
        if (downmix) return AudioProcessor.AudioFormat(inputAudioFormat.sampleRate, 2, inputAudioFormat.encoding)
        // Stay active for stereo and 5.1 so the voice/limit sliders work live
        if (ch == 2 || ch == 6) return inputAudioFormat
        return AudioProcessor.AudioFormat.NOT_SET
    }

    override fun onFlush() {
        env = 0f
    }

    override fun onReset() {
        env = 0f
        downmix = false
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        // The player asks for output before any audio is queued, passing the shared empty
        // buffer. replaceOutputBuffer(0) can return that same buffer, and copying a buffer
        // into itself throws, which stopped playback of stereo tracks.
        if (!inputBuffer.hasRemaining()) return
        val float = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val bps = if (float) 4 else 2
        val inCh = inputAudioFormat.channelCount
        val outCh = outputAudioFormat.channelCount
        val frames = inputBuffer.remaining() / (inCh * bps)
        val voice = LabSettings.voiceLevel.coerceIn(0, 10)
        val limit = LabSettings.loudLimit.coerceIn(0, 10)

        if (!downmix && voice == 0 && limit == 0) {
            // Bit-exact pass through
            val out = replaceOutputBuffer(inputBuffer.remaining())
            out.put(inputBuffer)
            out.flip()
            env = 0f
            return
        }

        val out = replaceOutputBuffer(frames * outCh * bps)
        val voiceGain = 10.0.pow((voice * 0.6) / 20.0).toFloat()

        // Downmix coefficients
        val centre = 0.7071f * voiceGain
        val norm = 1.6f / (1f + centre + 0.5f + 0.5f)

        // Compressor: threshold -6 dBFS (level 1) .. -20 dBFS (level 10), ratio 1.5 .. 4
        val sr = inputAudioFormat.sampleRate.toFloat()
        val thrDb = -4.5f - limit * 1.55f
        val thr = 10f.pow(thrDb / 20f)
        val ratio = 1.25f + limit * 0.275f
        val makeup = if (limit > 0) 10f.pow((-thrDb * (1f - 1f / ratio) * 0.3f) / 20f) else 1f
        val attack = 1f - exp(-1f / (0.008f * sr))
        val release = 1f - exp(-1f / (0.25f * sr))

        val inS = FloatArray(inCh)
        val outS = FloatArray(outCh)
        repeat(frames) {
            for (c in 0 until inCh) {
                inS[c] = if (float) inputBuffer.float else inputBuffer.short / 32768f
            }
            when {
                downmix -> {
                    outS[0] = (inS[0] + centre * inS[2] + 0.5f * inS[4] + 0.5f * inS[3]) * norm
                    outS[1] = (inS[1] + centre * inS[2] + 0.5f * inS[5] + 0.5f * inS[3]) * norm
                }

                inCh == 2 && voice > 0 -> {
                    val mid = (inS[0] + inS[1]) * 0.5f * voiceGain
                    val side = (inS[0] - inS[1]) * 0.5f
                    // Keep overall loudness close: raise mid, trim slightly
                    val trim = 2f / (1f + voiceGain)
                    outS[0] = (mid + side) * trim
                    outS[1] = (mid - side) * trim
                }

                inCh == 6 && voice > 0 -> {
                    for (c in 0 until 6) outS[c] = inS[c]
                    outS[2] = inS[2] * voiceGain
                }

                else -> {
                    for (c in 0 until outCh) outS[c] = inS[c]
                }
            }
            if (limit > 0) {
                var peak = 0f
                for (c in 0 until outCh) peak = max(peak, abs(outS[c]))
                env += (peak - env) * (if (peak > env) attack else release)
                val gain =
                    if (env > thr) {
                        val overDb = 20f * kotlin.math.log10(env / thr)
                        10f.pow(-(overDb * (1f - 1f / ratio)) / 20f)
                    } else {
                        1f
                    }
                for (c in 0 until outCh) outS[c] *= gain * makeup
            }
            for (c in 0 until outCh) {
                val v = softKnee(outS[c])
                if (float) {
                    out.putFloat(v)
                } else {
                    out.putShort((v * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
                }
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

/**
 * Wholphin Lab: when voice level or loud-sound limit is on, Dolby/DTS tracks are
 * decoded in the app (if the device has a decoder) instead of being sent as-is,
 * so the processing above can reach them. Off = original behaviour.
 * Takes effect when playback starts.
 */
@OptIn(UnstableApi::class)
class LabPassthroughGate(
    sink: AudioSink,
) : ForwardingAudioSink(sink) {
    private fun blocked(format: Format): Boolean {
        if (!LabSettings.wantsProcessing) return false
        val mime = format.sampleMimeType ?: return false
        if (mime == MimeTypes.AUDIO_RAW || mime !in BITSTREAM) return false
        return try {
            MediaCodecUtil.getDecoderInfos(mime, false, false).isNotEmpty()
        } catch (e: Exception) {
            false
        }
    }

    override fun supportsFormat(format: Format): Boolean = if (blocked(format)) false else super.supportsFormat(format)

    override fun getFormatSupport(format: Format): Int =
        if (blocked(format)) AudioSink.SINK_FORMAT_UNSUPPORTED else super.getFormatSupport(format)

    private companion object {
        val BITSTREAM =
            setOf(
                MimeTypes.AUDIO_AC3,
                MimeTypes.AUDIO_E_AC3,
                MimeTypes.AUDIO_E_AC3_JOC,
                MimeTypes.AUDIO_AC4,
                MimeTypes.AUDIO_DTS,
                MimeTypes.AUDIO_DTS_HD,
                MimeTypes.AUDIO_TRUEHD,
            )
    }
}
