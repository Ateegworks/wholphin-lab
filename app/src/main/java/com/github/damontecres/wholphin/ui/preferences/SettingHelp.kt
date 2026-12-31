package com.github.damontecres.wholphin.ui.preferences

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.preferences.AppChoicePreference
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.AppSliderPreference
import com.github.damontecres.wholphin.preferences.AppSwitchPreference

/** Setting title to its explanation. A setting without an entry simply shows none. */
private val settingHelp: Map<Int, Int> =
    mapOf(
        R.string.lab_hide_low_rated to R.string.help_lab_hide_low_rated,
        R.string.lab_hide_old to R.string.help_lab_hide_old,
        R.string.lab_prefer_imax to R.string.help_lab_prefer_imax,
        R.string.lab_voice_level to R.string.help_lab_voice_level,
        R.string.lab_loud_limit to R.string.help_lab_loud_limit,
        R.string.lab_smart_downmix to R.string.help_lab_smart_downmix,
        R.string.lab_auto_subtitle_sync to R.string.help_lab_auto_subtitle_sync,
        R.string.sign_in_auto to R.string.help_sign_in_auto,
        R.string.remember_selected_tab to R.string.help_remember_selected_tab,
        R.string.play_theme_music to R.string.help_play_theme_music,
        R.string.subtitle_style to R.string.help_subtitle_style,
        R.string.app_theme to R.string.help_app_theme,
        R.string.screensaver_settings to R.string.help_screensaver_settings,
        R.string.skip_forward_preference to R.string.help_skip_forward_preference,
        R.string.skip_back_preference to R.string.help_skip_back_preference,
        R.string.skip_back_on_resume_preference to R.string.help_skip_back_on_resume_preference,
        R.string.show_next_up_when to R.string.help_show_next_up_when,
        R.string.auto_play_next to R.string.help_auto_play_next,
        R.string.auto_play_next_delay to R.string.help_auto_play_next_delay,
        R.string.pass_out_protection to R.string.help_pass_out_protection,
        R.string.profile_protection to R.string.help_profile_protection,
        R.string.customize_home to R.string.help_customize_home,
        R.string.nav_drawer_pins to R.string.help_nav_drawer_pins,
        R.string.user_interface_language to R.string.help_user_interface_language,
        R.string.override_user_profile_settings to R.string.help_override_user_profile_settings,
        R.string.installed_version to R.string.help_installed_version,
        R.string.check_for_updates to R.string.help_check_for_updates,
        R.string.seerr_integration to R.string.help_seerr_integration,
        R.string.advanced_settings to R.string.help_advanced_settings,
        R.string.show_clock to R.string.help_show_clock,
        R.string.backdrop_display to R.string.help_backdrop_display,
        R.string.prefer_logos to R.string.help_prefer_logos,
        R.string.show_media_management to R.string.help_show_media_management,
        R.string.display_toggles_title to R.string.help_display_toggles_title,
        R.string.slideshow_duration to R.string.help_slideshow_duration,
        R.string.play_videos_during_slideshow to R.string.help_play_videos_during_slideshow,
        R.string.one_click_pause to R.string.help_one_click_pause,
        R.string.hide_controller_timeout to R.string.help_hide_controller_timeout,
        R.string.cinema_mode to R.string.help_cinema_mode,
        R.string.global_content_scale to R.string.help_global_content_scale,
        R.string.skip_behavior to R.string.help_skip_behavior,
        R.string.d_pad_seek_mode_title to R.string.help_d_pad_seek_mode_title,
        R.string.max_resolution to R.string.help_max_resolution,
        R.string.max_bitrate to R.string.help_max_bitrate,
        R.string.refresh_rate_switching to R.string.help_refresh_rate_switching,
        R.string.resolution_switching to R.string.help_resolution_switching,
        R.string.playback_debug_info to R.string.help_playback_debug_info,
        R.string.player_backend to R.string.help_player_backend,
        R.string.external_player to R.string.help_external_player,
        R.string.exoplayer_options to R.string.help_exoplayer_options,
        R.string.mpv_options to R.string.help_mpv_options,
        R.string.ffmpeg_extension_pref to R.string.help_ffmpeg_extension_pref,
        R.string.downmix_stereo to R.string.help_downmix_stereo,
        R.string.ac3_supported to R.string.help_ac3_supported,
        R.string.ass_subtitle_playback to R.string.help_ass_subtitle_playback,
        R.string.direct_play_pgs to R.string.help_direct_play_pgs,
        R.string.software_decoding_av1 to R.string.help_software_decoding_av1,
        R.string.hdr_formats to R.string.help_hdr_formats,
        R.string.hdr10_override to R.string.help_hdr10_override,
        R.string.hdr10_plus_override to R.string.help_hdr10_plus_override,
        R.string.dovi_profile_5 to R.string.help_dovi_profile_5,
        R.string.dovi_profile_7 to R.string.help_dovi_profile_7,
        R.string.dovi_profile_8 to R.string.help_dovi_profile_8,
        R.string.mpv_hardware_decoding to R.string.help_mpv_hardware_decoding,
        R.string.mpv_use_gpu_next to R.string.help_mpv_use_gpu_next,
        R.string.mpv_conf to R.string.help_mpv_conf,
        R.string.skip_intro_behavior to R.string.help_skip_intro_behavior,
        R.string.skip_outro_behavior to R.string.help_skip_outro_behavior,
        R.string.skip_commercials_behavior to R.string.help_skip_commercials_behavior,
        R.string.skip_previews_behavior to R.string.help_skip_previews_behavior,
        R.string.skip_recap_behavior to R.string.help_skip_recap_behavior,
        R.string.auto_check_for_updates to R.string.help_auto_check_for_updates,
        R.string.update_url to R.string.help_update_url,
        R.string.quick_connect to R.string.help_quick_connect,
        R.string.send_app_logs to R.string.help_send_app_logs,
        R.string.send_crash_reports to R.string.help_send_crash_reports,
        R.string.verbose_logging to R.string.help_verbose_logging,
        R.string.image_cache_size to R.string.help_image_cache_size,
        R.string.clear_image_cache to R.string.help_clear_image_cache,
        R.string.experimental_settings to R.string.help_experimental_settings,
        R.string.license_info to R.string.help_license_info,
        R.string.video_tunneling to R.string.help_video_tunneling,
        R.string.prefer_dovi_over_hdr10_plus to R.string.help_prefer_dovi_over_hdr10_plus,
        R.string.convert_dovi_profile_7 to R.string.help_convert_dovi_profile_7,
        R.string.prefer_ac3_for_surround to R.string.help_prefer_ac3_for_surround,
        R.string.disable_audio_offload to R.string.help_disable_audio_offload,
        R.string.in_app_screensaver to R.string.help_in_app_screensaver,
        R.string.start_after to R.string.help_start_after,
        R.string.duration to R.string.help_duration,
        R.string.animate to R.string.help_animate,
        R.string.max_age_rating to R.string.help_max_age_rating,
        R.string.include_types to R.string.help_include_types,
        R.string.start_screensaver to R.string.help_start_screensaver,
        R.string.dim_after_delay to R.string.help_dim_after_delay,
        R.string.dim_percentage to R.string.help_dim_percentage,
        R.string.preferred_audio_language to R.string.help_preferred_audio_language,
        R.string.preferred_subtitle_language to R.string.help_preferred_subtitle_language,
        R.string.subtitle_mode to R.string.help_subtitle_mode,
    )

@StringRes
fun settingHelpFor(preference: AppPreference<*, *>): Int? = settingHelp[preference.title]

/** The value a setting starts with, in the words the settings list uses; null when that means nothing (a page, a button). */
fun settingDefault(
    context: Context,
    preference: AppPreference<*, *>,
): String? =
    when (preference) {
        is AppSwitchPreference<*> -> context.getString(if (preference.defaultValue) R.string.setting_help_on else R.string.setting_help_off)
        is AppSliderPreference<*> -> preference.summary(context, preference.defaultValue)
        is AppChoicePreference<*, *> -> choiceDefault(context, preference)
        else -> null
    }

private fun <T> choiceDefault(
    context: Context,
    preference: AppChoicePreference<*, T>,
): String? = context.resources.getStringArray(preference.displayValues).getOrNull(preference.valueToIndex(preference.defaultValue))

/** What the focused setting does and what changing it affects, beside the settings list. */
@Composable
fun SettingHelp(
    preference: AppPreference<*, *>?,
    modifier: Modifier = Modifier,
) {
    val help = preference?.let(::settingHelpFor) ?: return
    val context = LocalContext.current
    val default = remember(preference, context) { settingDefault(context, preference) }
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.padding(start = 56.dp, end = 48.dp).widthIn(max = 460.dp),
    ) {
        Text(
            text = stringResource(preference.title),
            fontSize = 28.sp,
            lineHeight = 34.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = stringResource(help),
            fontSize = 17.sp,
            lineHeight = 26.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = .8f),
        )
        if (!default.isNullOrBlank()) {
            Text(
                text = stringResource(R.string.setting_help_default, default),
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = .6f),
            )
        }
    }
}
