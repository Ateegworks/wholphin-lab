package com.github.damontecres.wholphin.services

import android.app.Application
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.github.damontecres.wholphin.util.LabSettings
import org.junit.Assert.assertArrayEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class LabDownmixProcessorTest {
    @Before
    fun setUp() {
        LabSettings.voiceLevel = 0
        LabSettings.loudLimit = 0
    }

    /** The player asks for output before any audio arrives; this used to stop stereo playback. */
    @Test
    fun `stereo plays bit for bit after an empty first buffer`() {
        val processor = LabDownmixProcessor()
        // Twice: the same thing happens on a fresh processor and after a reset
        repeat(2) {
            processor.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
            processor.flush()
            processor.queueInput(AudioProcessor.EMPTY_BUFFER)

            val samples = shortArrayOf(0, 1, -1, 12_345, Short.MAX_VALUE, Short.MIN_VALUE)
            val input = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
            samples.forEach { input.putShort(it) }
            input.flip()
            processor.queueInput(input)

            val output = processor.output
            assertArrayEquals(samples, ShortArray(output.remaining() / 2) { output.short })
            processor.reset()
        }
    }
}
