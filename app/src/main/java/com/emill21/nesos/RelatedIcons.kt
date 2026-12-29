package com.emill21.nesos

/** Which icons belong to each item, so Wi-Fi only offers Wi-Fi icons, music only music ones, and so on. */
object RelatedIcons {
    /** [own]: icons, by their [Glyphs] name; the ones starting with "a-" are more of Android's. [moving]: moving icons. */
    private class Topic(own: String, moving: String) {
        val own = own.split(' ')
        val moving = moving.split(' ')
    }

    /** Checks, alerts and switches say what happened (on, off, connected), so every event keeps them. */
    private const val STATUS = "check check_circle check_badge cross cross_circle check_cross exclaim exclaim_two exclaim_circle exclaim_badge warning info switch switch_check checkbox radio"

    private val unlock = Topic(
        "unlock lock fingerprint face security vpn a-lock_clock a-password a-pin a-key a-verified_user a-admin_panel_settings a-shield a-phonelink_lock a-screen_lock_portrait a-no_encryption a-enhanced_encryption",
        "unlock lock check check_circle check_badge",
    )
    private val power = Topic(
        "bolt charging battery battery_alert battery_std plug power power_off ev a-battery_unknown a-battery_0_bar a-battery_1_bar a-battery_2_bar a-battery_3_bar a-battery_4_bar a-battery_5_bar a-battery_6_bar a-electric_bolt a-offline_bolt a-electrical_services a-outlet a-charging_station a-energy_savings_leaf a-power_input a-electric_meter a-solar_power a-recycling",
        "battery bolt power $STATUS",
    )
    private val saver = Topic(
        "saver battery battery_std battery_alert charging a-energy_savings_leaf a-recycling a-battery_1_bar a-battery_3_bar",
        "battery $STATUS",
    )
    private val wifi = Topic(
        "wifi wifi_off signal a-signal_wifi_4_bar a-signal_wifi_0_bar a-network_wifi a-network_wifi_1_bar a-network_wifi_2_bar a-network_wifi_3_bar a-wifi_1_bar a-wifi_2_bar a-signal_wifi_4_bar_lock a-signal_wifi_statusbar_4_bar a-signal_wifi_statusbar_connected_no_internet_4 a-signal_wifi_bad a-signal_wifi_off a-wifi_lock a-wifi_password a-wifi_find a-wifi_channel a-perm_scan_wifi a-network_check a-router a-settings_ethernet a-lan",
        "wifi $STATUS",
    )
    private val hotspot = Topic(
        "hotspot hotspot_off wifi signal a-tap_and_play a-wifi_calling a-sensors a-sensors_off a-podcasts a-cell_tower a-satellite_alt a-phonelink_ring a-devices",
        "wifi $STATUS",
    )
    private val vpn = Topic(
        "vpn vpn_lock security lock language a-https a-privacy_tip a-policy a-safety_check a-security_update_good a-gpp_good a-gpp_bad a-gpp_maybe a-public a-public_off a-visibility_off a-private_connectivity",
        "lock unlock $STATUS",
    )
    private val phones = Topic(
        "headphones headset headset_off bluetooth music a-headset_mic a-headphones_battery a-media_bluetooth_on a-media_bluetooth_off a-earbuds a-earbuds_battery a-spatial_audio a-spatial_audio_off",
        "sound $STATUS",
    )
    private val bluetooth = Topic(
        "bluetooth bluetooth_off bluetooth_on a-bluetooth_searching a-bluetooth_drive a-bluetooth_audio a-settings_bluetooth a-phone_bluetooth_speaker",
        STATUS,
    )
    private val devices = Topic(
        "bluetooth_on bluetooth car watch speaker headphones headset keyboard laptop a-speaker_group a-mouse a-gamepad a-sports_esports a-videogame_asset a-tv a-tablet a-print a-tablet_android a-watch_off a-speaker_phone",
        STATUS,
    )
    private val plane = Topic(
        "plane plane_off a-flight a-flight_takeoff a-flight_land a-connecting_airports a-local_airport a-airplane_ticket a-luggage",
        STATUS,
    )
    private val location = Topic(
        "location location_off near_me navigation map a-my_location a-gps_fixed a-gps_not_fixed a-gps_off a-location_searching a-location_disabled a-place a-pin_drop a-person_pin_circle a-share_location a-add_location a-edit_location a-where_to_vote a-wrong_location a-not_listed_location a-explore a-explore_off",
        STATUS,
    )
    private val sound = Topic(
        "vibrate bell bell_off bell_ring speaker speaker_low mute a-notifications_paused a-edit_notifications a-notification_important a-circle_notifications a-ring_volume a-volume_mute a-audiotrack a-campaign",
        "bell sound $STATUS",
    )
    private val dnd = Topic(
        "dnd dnd_off moon bell_off mute a-bedtime a-bedtime_off a-do_not_disturb_alt a-do_not_disturb_on_total_silence a-block a-snooze a-hotel a-self_improvement a-remove_circle a-notifications_none a-mode_night",
        "bell minus $STATUS",
    )
    private val brightness = Topic(
        "brightness bright sun light a-brightness_1 a-brightness_2 a-brightness_3 theme a-brightness_5 a-brightness_low a-brightness_medium a-wb_incandescent a-tungsten a-lightbulb_circle a-tips_and_updates a-settings_brightness a-hdr_auto a-flare",
        "slider $STATUS",
    )
    private val theme = Topic(
        "theme moon sun brightness a-invert_colors a-contrast a-tonality a-palette a-color_lens a-format_paint a-auto_awesome a-filter_b_and_w",
        STATUS,
    )
    private val rotate = Topic(
        "rotate rotate_lock smartphone sync a-screen_rotation_alt a-stay_current_portrait a-stay_current_landscape a-rotate_left a-rotate_right a-rotate_90_degrees_ccw a-crop_rotate a-flip_camera_android a-stay_primary_portrait a-stay_primary_landscape a-autorenew a-cached a-crop_portrait a-crop_landscape",
        "refresh lock unlock $STATUS",
    )
    private val usb = Topic(
        "usb eject sd storage keyboard a-cable a-usb_off a-computer a-dock a-device_hub a-settings_input_hdmi a-settings_input_component a-desktop_windows",
        STATUS,
    )
    private val internet = Topic(
        "signal wifi wifi_off data language a-signal_cellular_0_bar a-signal_cellular_4_bar a-signal_cellular_connected_no_internet_4_bar a-signal_cellular_nodata a-signal_cellular_off a-network_cell a-lte_mobiledata a-4g_mobiledata a-5g a-cloud_done a-cloud_off a-cell_wifi a-import_export a-swap_vert",
        "wifi $STATUS",
    )
    private val torch = Topic(
        "torch flash_off light bolt a-flashlight_on a-flashlight_off a-flash_auto a-emoji_objects a-light a-nightlight",
        "bolt switch switch_check power",
    )
    private val rain = Topic(
        "umbrella cloud snow a-water_drop a-thunderstorm a-grain a-cloud_queue a-cyclone a-flood a-shower a-opacity a-cloud_circle a-wb_cloudy a-severe_cold a-air a-filter_drama a-tsunami",
        "exclaim exclaim_two exclaim_circle exclaim_badge warning info",
    )
    private val music = Topic(
        "music eq equalizer album headphones play play_circle pause speaker mic a-queue_music a-library_music a-music_video a-music_off a-audio_file a-playlist_play a-skip_next a-skip_previous a-repeat a-shuffle a-radio a-piano a-nightlife a-lyrics a-favorite_border a-stop a-stop_circle a-fast_forward a-mic_external_on a-theater_comedy a-surround_sound",
        "sound pulse heart star",
    )
    private val volume = Topic(
        "speaker speaker_low mute eq equalizer a-tune a-noise_aware",
        "sound slider up down plus minus",
    )
    private val progress = Topic(
        "download cloud_download upload sync data a-downloading a-file_download_done a-download_for_offline a-download_done a-arrow_downward a-arrow_circle_down a-save_alt a-system_update a-install_mobile a-cloud_upload a-cloud_sync a-upload_file a-publish a-arrow_upward a-arrow_circle_up a-pending a-update a-get_app a-donut_large a-inbox a-move_to_inbox",
        "down up loading refresh hourglass check check_circle",
    )
    private val directions = Topic(
        "navigation directions near_me map location car a-assistant_direction a-turn_left a-turn_right a-turn_slight_left a-turn_slight_right a-turn_sharp_left a-turn_sharp_right a-u_turn_left a-u_turn_right a-straight a-roundabout_left a-roundabout_right a-merge a-fork_left a-fork_right a-ramp_left a-ramp_right a-route a-alt_route a-signpost a-traffic a-directions_bus a-directions_walk a-directions_bike a-directions_run a-train a-directions_subway a-directions_boat a-local_taxi a-two_wheeler a-electric_car a-local_shipping a-flag a-sports_score a-commute a-local_gas_station",
        "up",
    )
    private val timer = Topic(
        "timer alarm hourglass watch a-timer_off a-timer_3 a-timer_10 a-schedule a-access_time_filled a-access_alarm a-alarm_on a-alarm_off a-alarm_add a-hourglass_top a-hourglass_bottom a-hourglass_full a-hourglass_disabled a-more_time a-history a-av_timer a-watch_later a-punch_clock",
        "clock hourglass bell",
    )
    private val call = Topic(
        "phone phone_talk call_end smartphone mic mic_off a-phone_enabled a-phone_disabled a-phone_forwarded a-phone_callback a-phone_missed a-phone_paused a-phone_locked a-add_ic_call a-call_made a-call_received a-call_missed a-call_merge a-call_split a-contact_phone a-video_call a-voicemail a-perm_phone_msg a-dialpad a-support_agent a-settings_phone",
        "bell pulse sound",
    )
    private val recording = Topic(
        "rec record videocam camera smartphone a-screen_share a-stop_screen_share a-present_to_all a-screenshot a-screenshot_monitor a-mobile_screen_share a-video_camera_back a-video_camera_front a-videocam_off a-movie a-movie_creation a-slow_motion_video a-fiber_smart_record a-theaters a-missed_video_call a-emergency_recording a-switch_video a-camera_alt a-ondemand_video",
        "pulse eye",
    )
    private val speed = Topic(
        "speed data signal download upload wifi a-network_ping a-shutter_speed a-swap_vertical_circle a-rocket a-rocket_launch a-trending_up a-show_chart a-timeline a-moving a-double_arrow a-data_exploration a-insights a-stacked_line_chart a-query_stats",
        "down up pulse",
    )
    private val voice = Topic(
        "mic mic_off record rec eq a-mic_none a-keyboard_voice a-settings_voice a-record_voice_over a-voice_over_off a-interpreter_mode a-voice_chat",
        "sound pulse",
    )
    private val countdown = Topic(
        "event timer alarm hourglass gift star heart trophy a-event_available a-event_busy a-event_note a-event_repeat a-today a-date_range a-calendar_month a-calendar_today a-calendar_view_day a-cake a-celebration a-festival a-redeem a-forest a-park a-holiday_village a-school a-sports_soccer a-sports_football a-sports_basketball a-stadium a-attractions a-local_activity a-movie_filter",
        "clock hourglass star heart sparkle bell",
    )

    private val topics = mapOf(
        Prefs.UNLOCK_ANIM to unlock,
        Prefs.CHARGE_ALERT to power, Prefs.UNPLUG_ALERT to power, Prefs.LOW_BATTERY to power, Prefs.FULL_ALERT to power, Prefs.CHARGE_PILL to power,
        Prefs.EV_SAVER_ON to saver, Prefs.EV_SAVER_OFF to saver,
        Prefs.EV_WIFI_ON to wifi, Prefs.EV_WIFI_OFF to wifi,
        Prefs.EV_HOTSPOT_ON to hotspot, Prefs.EV_HOTSPOT_OFF to hotspot,
        Prefs.EV_VPN_ON to vpn, Prefs.EV_VPN_OFF to vpn,
        Prefs.EV_PHONES_ON to phones, Prefs.EV_PHONES_OFF to phones,
        Prefs.EV_BT_ON to bluetooth, Prefs.EV_BT_OFF to bluetooth, Prefs.BT_ALERT to devices,
        Prefs.EV_AIR_ON to plane, Prefs.EV_AIR_OFF to plane,
        Prefs.EV_LOC_ON to location, Prefs.EV_LOC_OFF to location,
        Prefs.RINGER_ALERT to sound, Prefs.EV_DND_ON to dnd, Prefs.EV_DND_OFF to dnd,
        Prefs.EV_BRIGHTNESS to brightness, Prefs.EV_THEME to theme,
        Prefs.EV_ROTATE_ON to rotate, Prefs.EV_ROTATE_OFF to rotate,
        Prefs.EV_USB_ON to usb, Prefs.EV_USB_OFF to usb,
        Prefs.NET_ALERT to internet, Prefs.TORCH_ALERT to torch, Prefs.RAIN_ALERT to rain,
        Prefs.MEDIA to music, Prefs.LIVE_TORCH to torch, Prefs.LIVE_VOLUME to volume, Prefs.LIVE_PROGRESS to progress,
        Prefs.LIVE_NAV to directions, Prefs.LIVE_TIMERS to timer, Prefs.LIVE_CALLS to call, Prefs.LIVE_RECORD to recording,
        Prefs.LIVE_SPEED to speed, Prefs.LIVE_VOICE to voice, Prefs.COUNTDOWN_ON to countdown,
    )

    fun has(item: IslandItem) = item.key in topics

    /** Icons for [item], as (name, label). */
    fun own(item: IslandItem): List<Pair<String, String>> =
        topics[item.key]?.own?.mapNotNull { g -> Glyphs.label(g)?.let { g to it } } ?: listOf(item.glyph to item.title)

    /** Moving icons for [item], as (name, label). */
    fun moving(item: IslandItem): List<Pair<String, String>> =
        topics[item.key]?.moving?.mapNotNull { m -> AnimIcons.label(m)?.let { m to it } } ?: emptyList()
}
