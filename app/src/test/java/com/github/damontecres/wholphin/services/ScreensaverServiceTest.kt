package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.preferences.updateScreensaverPreferences
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Test

/** The in-app screensaver must never stop the TV from sleeping; only playback may. */
class ScreensaverServiceTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @After
    fun tearDown() = scope.cancel()

    private fun service(screensaver: Boolean): ScreensaverService {
        val prefs =
            UserPreferences(
                AppPreferences.getDefaultInstance().updateScreensaverPreferences {
                    enabled = screensaver
                    startDelay = 60_000L
                },
                null,
            )
        val preferences =
            mockk<UserPreferencesService> {
                every { flow } returns MutableStateFlow(prefs)
                coEvery { getCurrent() } returns prefs
            }
        return ScreensaverService(mockk(), scope, mockk(), preferences, mockk())
    }

    @Test
    fun `turning the screensaver on does not keep the TV awake`() =
        runBlocking {
            val service = service(screensaver = true)
            withTimeout(5_000) { service.state.first { it.enabled } }
            assertFalse(service.keepScreenOn.value)
            service.start()
            assertFalse(service.keepScreenOn.value)
        }

    @Test
    fun `playback keeps the TV awake and releases it, with the screensaver on or off`() =
        runBlocking {
            listOf(true, false).forEach { screensaver ->
                val service = service(screensaver)
                withTimeout(5_000) {
                    service.state.first { it.enabled == screensaver }
                    service.keepScreenOn(true)
                    service.keepScreenOn.first { it }
                    service.keepScreenOn(false)
                    service.keepScreenOn.first { !it }
                }
            }
        }
}
