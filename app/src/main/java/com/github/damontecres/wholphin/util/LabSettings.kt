package com.github.damontecres.wholphin.util

import com.github.damontecres.wholphin.preferences.AppPreferences

/** Wholphin Lab settings that non-UI code (player, stream choice) reads. Kept in sync from preferences. */
object LabSettings {
    const val DEFAULT_DIALOGUE_BOOST = 4

    @Volatile
    var preferImax: Boolean = true

    @Volatile
    var smartDownmix: Boolean = true

    /** 0..10 */
    @Volatile
    var dialogueBoost: Int = DEFAULT_DIALOGUE_BOOST

    fun dialogueBoostOf(prefs: AppPreferences): Int = if (prefs.labDialogueBoost <= 0) DEFAULT_DIALOGUE_BOOST else (prefs.labDialogueBoost - 1).coerceIn(0, 10)

    fun update(prefs: AppPreferences) {
        LabRatingFilter.enabled = !prefs.labShowLowRated
        preferImax = !prefs.labNoImaxPreference
        smartDownmix = !prefs.labNoSmartDownmix
        dialogueBoost = dialogueBoostOf(prefs)
    }
}
