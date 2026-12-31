package com.github.damontecres.wholphin.util

import com.github.damontecres.wholphin.preferences.AppPreferences

/** Wholphin Lab settings that non-UI code (player, stream choice) reads. Kept in sync from preferences. */
object LabSettings {
    @Volatile
    var preferImax: Boolean = true

    /** Leave titles released before 1990 out of suggestions and Discover. */
    @Volatile
    var hideOld: Boolean = true

    /** 5.1 -> stereo mix for stereo + subwoofer. */
    @Volatile
    var smartDownmix: Boolean = true

    /** Voice level 0..10: 0 = unchanged, 10 = +6 dB on dialogue. Changes apply live. */
    @Volatile
    var voiceLevel: Int = 0

    /** Loud-sound limit 0..10: 0 = off, 10 = strongest. Changes apply live. */
    @Volatile
    var loudLimit: Int = 0

    /** Correct the timing of separate subtitle files on first play. */
    @Volatile
    var autoSubtitleSync: Boolean = true

    /** Any processing that needs decoded audio (so Dolby is decoded in the app). */
    val wantsProcessing: Boolean get() = voiceLevel > 0 || loudLimit > 0

    fun update(prefs: AppPreferences) {
        LabRatingFilter.enabled = !prefs.labShowLowRated
        hideOld = !prefs.labShowOld
        preferImax = !prefs.labNoImaxPreference
        autoSubtitleSync = !prefs.labNoAutoSubtitleSync
        smartDownmix = !prefs.labNoSmartDownmix
        voiceLevel = prefs.labVoiceLevel.coerceIn(0, 10)
        loudLimit = prefs.labLoudLimit.coerceIn(0, 10)
    }
}
