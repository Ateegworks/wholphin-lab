package com.github.damontecres.wholphin.ui.preferences

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.ExoPlayerPreferences
import com.github.damontecres.wholphin.preferences.HdrFormatPreferences
import com.github.damontecres.wholphin.preferences.MpvPreferences
import com.github.damontecres.wholphin.preferences.SkipSegmentPreferences
import com.github.damontecres.wholphin.preferences.UserProfileSettings
import com.github.damontecres.wholphin.preferences.advancedPreferences
import com.github.damontecres.wholphin.preferences.basicPreferences
import com.github.damontecres.wholphin.preferences.experimentalPreferences
import com.github.damontecres.wholphin.preferences.screensaverPreferences
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class SettingHelpTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    /** A new setting needs an entry in SettingHelp.kt and a help_ string in both setting_help.xml files. */
    @Test
    fun `every setting is explained`() {
        val groups =
            listOf(
                basicPreferences,
                advancedPreferences,
                ExoPlayerPreferences,
                MpvPreferences,
                HdrFormatPreferences,
                SkipSegmentPreferences,
                experimentalPreferences,
                screensaverPreferences,
                UserProfileSettings.Preferences,
            ).flatten()
        val settings: List<AppPreference<*, *>> =
            groups.flatMap { group -> group.preferences + group.conditionalPreferences.flatMap { it.preferences } }
        assertEquals(emptyList<String>(), settings.filter { settingHelpFor(it) == null }.map { context.getString(it.title) })
    }

    @Test
    fun `defaults use the words of the list`() {
        assertEquals("On", settingDefault(context, AppPreference.HideLowRated))
        assertEquals("ExoPlayer", settingDefault(context, AppPreference.PlayerBackendPref))
    }
}
