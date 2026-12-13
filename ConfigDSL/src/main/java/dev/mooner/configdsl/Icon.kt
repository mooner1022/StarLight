package dev.mooner.configdsl

import androidx.annotation.DrawableRes

/**
 * The icons an option, a button or a plugin can name.
 *
 * Add new ones at the end only, and never rename, reorder or remove one. Plugins are built against these names, a
 * serialized [Icon] is saved by its [name], and the buttons a user adds to a project are saved by their position
 * ([ordinal]): an icon put in the middle would turn every button after it into another.
 */
@Suppress("unused")
enum class Icon(
    @DrawableRes
    val drawableRes: Int
) {
    NONE(
        drawableRes = -1
    ),
    REFRESH(
        drawableRes = R.drawable.ic_round_refresh_24
    ),
    ARROW_RIGHT(
        drawableRes = R.drawable.ic_round_keyboard_arrow_right_24
    ),
    ARROW_LEFT(
        drawableRes = R.drawable.ic_round_keyboard_arrow_left_24
    ),
    ARROW_UP(
        drawableRes = R.drawable.ic_round_keyboard_arrow_up_24
    ),
    ARROW_DOWN(
        drawableRes = R.drawable.ic_round_keyboard_arrow_down_24
    ),
    LIST_BULLETED(
        drawableRes = R.drawable.ic_round_format_list_bulleted_24
    ),
    COPY(
        drawableRes = R.drawable.ic_round_content_copy_24
    ),
    PASTE(
        drawableRes = R.drawable.ic_round_content_paste_24
    ),
    CLOUD(
        drawableRes = R.drawable.ic_round_cloud_24
    ),
    CLOUD_DOWNLOAD(
        drawableRes = R.drawable.ic_round_cloud_download_24
    ),
    ADD(
        drawableRes = R.drawable.ic_round_add_24
    ),
    REMOVE(
        drawableRes = R.drawable.ic_round_remove_24
    ),
    CLOSE(
        drawableRes = R.drawable.ic_round_close_24
    ),
    SETTINGS(
        drawableRes = R.drawable.ic_round_settings_24
    ),
    SEND(
        drawableRes = R.drawable.ic_round_send_24
    ),
    DELETE(
        drawableRes = R.drawable.ic_round_delete_24
    ),
    DELETE_SWEEP(
        drawableRes = R.drawable.ic_round_delete_sweep_24
    ),
    CREATE(
        drawableRes = R.drawable.ic_round_create_24
    ),
    FOLDER(
        drawableRes = R.drawable.ic_round_folder_24
    ),
    CREATE_NEW_FOLDER(
        drawableRes = R.drawable.ic_round_create_new_folder_24
    ),
    EDIT(
        drawableRes = R.drawable.ic_round_edit_24
    ),
    DOWNLOAD(
        drawableRes = R.drawable.ic_round_download_24
    ),
    CHECK(
        drawableRes = R.drawable.ic_round_check_24
    ),
    CHECK_CIRCLE(
        drawableRes = R.drawable.ic_round_check_circle_24
    ),
    FAVORITE(
        drawableRes = R.drawable.ic_round_favorite_24
    ),
    EXIT_TO_APP(
        drawableRes = R.drawable.ic_round_exit_to_app_24
    ),
    EMAIL(
        drawableRes = R.drawable.ic_round_email_24
    ),
    ERROR(
        drawableRes = R.drawable.ic_round_error_24
    ),
    ECO(
        drawableRes = R.drawable.ic_round_eco_24
    ),
    THUMB_UP(
        drawableRes = R.drawable.ic_round_thumb_up_24
    ),
    THUMB_DOWN(
        drawableRes = R.drawable.ic_round_thumb_down_24
    ),
    STAR(
        drawableRes = R.drawable.ic_round_star_24
    ),
    KEY(
        drawableRes = R.drawable.ic_round_vpn_key_24
    ),
    KEYBOARD(
        drawableRes = R.drawable.ic_round_keyboard_24
    ),
    COMPRESS(
        drawableRes = R.drawable.ic_round_compress_24
    ),
    EDIT_ATTRIBUTES(
        drawableRes = R.drawable.ic_round_edit_attributes_24
    ),
    IMPORT_EXPORT(
        drawableRes = R.drawable.ic_round_import_export_24
    ),
    LINK(
        drawableRes = R.drawable.ic_round_link_24
    ),
    LINK_OFF(
        drawableRes = R.drawable.ic_round_link_off_24
    ),
    LAYERS(
        drawableRes = R.drawable.ic_round_layers_24
    ),
    LAYERS_CLEAR(
        drawableRes = R.drawable.ic_round_layers_clear_24
    ),
    LAUNCH(
        drawableRes = R.drawable.ic_round_launch_24
    ),
    MASKS(
        drawableRes = R.drawable.ic_round_masks_24
    ),
    BOOKMARK(
        drawableRes = R.drawable.ic_round_bookmark_24
    ),
    MARK_CHAT_READ(
        drawableRes = R.drawable.ic_round_mark_chat_read_24
    ),
    MARK_CHAT_UNREAD(
        drawableRes = R.drawable.ic_round_mark_chat_unread_24
    ),
    PIN(
        drawableRes = R.drawable.ic_round_push_pin_24
    ),
    NIGHTS_STAY(
        drawableRes = R.drawable.ic_round_nights_stay_24
    ),
    HALF_MOON(
        drawableRes = R.drawable.ic_round_brightness_2_24
    ),
    SUN(
        drawableRes = R.drawable.ic_round_brightness_5_24
    ),
    TIMER(
        drawableRes = R.drawable.ic_round_timer_24
    ),
    TIMER_OFF(
        drawableRes = R.drawable.ic_round_timer_off_24
    ),
    ACCESS_TIME(
        drawableRes = R.drawable.ic_round_access_time_24
    ),
    INFO(
        drawableRes = R.drawable.ic_round_info_24
    ),
    BRANCH(
        drawableRes = R.drawable.ic_round_branch
    ),
    DEVELOPER_MODE(
        drawableRes = R.drawable.ic_round_developer_mode_24
    ),
    DEVELOPER_BOARD(
        drawableRes = R.drawable.ic_round_developer_board_24
    ),
    DEVELOPER_BOARD_OFF(
        drawableRes = R.drawable.ic_round_developer_board_off_24
    ),
    PROJECTS(
        drawableRes = R.drawable.ic_round_auto_awesome_motion_24
    ),
    POWER(
        drawableRes = R.drawable.ic_round_power_settings_new_24
    ),
    SHARE(
        drawableRes = R.drawable.ic_round_share_24
    ),
    IOS_SHARE(
        drawableRes = R.drawable.ic_round_ios_share_24
    ),
    ACCOUNT_BOX(
        drawableRes = R.drawable.ic_round_account_box_24
    ),
    GITHUB(
        drawableRes = R.drawable.ic_github
    ),
    ARCHIVE(
        drawableRes = R.drawable.ic_round_archive_24
    ),
    BATTERY_0_BAR(
        drawableRes = R.drawable.ic_round_battery_0_bar_24
    ),
    BATTERY_1_BAR(
        drawableRes = R.drawable.ic_round_battery_1_bar_24
    ),
    BATTERY_2_BAR(
        drawableRes = R.drawable.ic_round_battery_2_bar_24
    ),
    BATTERY_3_BAR(
        drawableRes = R.drawable.ic_round_battery_3_bar_24
    ),
    BATTERY_4_BAR(
        drawableRes = R.drawable.ic_round_battery_4_bar_24
    ),
    BATTERY_5_BAR(
        drawableRes = R.drawable.ic_round_battery_5_bar_24
    ),
    BATTERY_6_BAR(
        drawableRes = R.drawable.ic_round_battery_6_bar_24
    ),
    BATTERY_ALERT(
        drawableRes = R.drawable.ic_round_battery_alert_24
    ),
    BATTERY_FULL(
        drawableRes = R.drawable.ic_round_battery_full_24
    ),
    BATTERY_SAVER(
        drawableRes = R.drawable.ic_round_battery_saver_24
    ),
    BATTERY_UNKNOWN(
        drawableRes = R.drawable.ic_round_battery_unknown_24
    ),
    NOTIFICATIONS(
        drawableRes = R.drawable.ic_round_notifications_24
    ),
    NOTIFICATIONS_ACTIVE(
        drawableRes = R.drawable.ic_round_notifications_active_24
    ),
    LOCATION_ON(
        drawableRes = R.drawable.ic_round_location_on_24
    ),
    LOCATION_OFF(
        drawableRes = R.drawable.ic_round_location_off_24
    ),
    LOCK(
        drawableRes = R.drawable.ic_round_lock_24
    ),
    FILE(
        drawableRes = R.drawable.ic_round_file_24
    ),
    TEXT_FIELDS(
        drawableRes = R.drawable.ic_round_text_fields_24
    ),
    WRAP_TEXT(
        drawableRes = R.drawable.ic_round_wrap_text_24
    ),

    // Added in 1.3.0, after everything before it: see the note on this enum.
    HOME(
        drawableRes = R.drawable.ic_sl_home
    ),
    SEARCH(
        drawableRes = R.drawable.ic_sl_search
    ),
    MENU(
        drawableRes = R.drawable.ic_sl_menu
    ),
    MORE(
        drawableRes = R.drawable.ic_sl_more
    ),
    ARROW_BACK(
        drawableRes = R.drawable.ic_sl_arrow_left
    ),
    ARROW_DOWNWARD(
        drawableRes = R.drawable.ic_sl_arrow_down
    ),
    UNFOLD_LESS(
        drawableRes = R.drawable.ic_sl_unfold_less
    ),
    SORT(
        drawableRes = R.drawable.ic_sl_sort
    ),
    FILTER(
        drawableRes = R.drawable.ic_sl_filter
    ),
    PLAY(
        drawableRes = R.drawable.ic_sl_play
    ),
    STOP(
        drawableRes = R.drawable.ic_sl_stop
    ),
    SAVE(
        drawableRes = R.drawable.ic_sl_save
    ),
    UNDO(
        drawableRes = R.drawable.ic_sl_rewind
    ),
    ATTACH(
        drawableRes = R.drawable.ic_sl_attach
    ),
    CHAT(
        drawableRes = R.drawable.ic_sl_chat
    ),
    REPLY(
        drawableRes = R.drawable.ic_sl_reply
    ),
    USERS(
        drawableRes = R.drawable.ic_sl_users
    ),
    VISIBILITY(
        drawableRes = R.drawable.ic_sl_eye
    ),
    SHIELD(
        drawableRes = R.drawable.ic_sl_shield
    ),
    SPARKLE(
        drawableRes = R.drawable.ic_sl_sparkle
    ),
    LIGHTBULB(
        drawableRes = R.drawable.ic_sl_thinking
    ),
    PALETTE(
        drawableRes = R.drawable.ic_sl_palette
    ),
    IMAGE(
        drawableRes = R.drawable.ic_sl_image
    ),
    CALENDAR(
        drawableRes = R.drawable.ic_sl_calendar
    ),
    CODE(
        drawableRes = R.drawable.ic_sl_code
    ),
    TOOLS(
        drawableRes = R.drawable.ic_sl_tools
    ),
    SERVER(
        drawableRes = R.drawable.ic_sl_server
    ),
    SCREEN(
        drawableRes = R.drawable.ic_sl_screen
    ),
    WIFI(
        drawableRes = R.drawable.ic_sl_wifi
    ),
    PULSE(
        drawableRes = R.drawable.ic_sl_pulse
    ),
    BAR_CHART(
        drawableRes = R.drawable.ic_sl_usage
    ),
    TASKS(
        drawableRes = R.drawable.ic_sl_tasks
    ),
    LOGS(
        drawableRes = R.drawable.ic_sl_logs
    ),
    NOTE(
        drawableRes = R.drawable.ic_sl_note
    ),
    FILE_ADD(
        drawableRes = R.drawable.ic_sl_file_add
    ),
    PLUGINS(
        drawableRes = R.drawable.ic_sl_plugins
    ),
    VIEW_DAY(
        drawableRes = R.drawable.ic_sl_view_day
    ),
    ALIGN_RIGHT(
        drawableRes = R.drawable.ic_sl_align_right
    ),
    UNFOLD_MORE(
        drawableRes = R.drawable.ic_sl_unfold_more
    ),
    PAUSE(
        drawableRes = R.drawable.ic_sl_pause
    ),
    UPLOAD(
        drawableRes = R.drawable.ic_sl_upload
    ),
    CLOUD_UPLOAD(
        drawableRes = R.drawable.ic_sl_cloud_upload
    ),
    CLOUD_OFF(
        drawableRes = R.drawable.ic_sl_cloud_off
    ),
    SYNC(
        drawableRes = R.drawable.ic_sl_sync
    ),
    HISTORY(
        drawableRes = R.drawable.ic_sl_history
    ),
    HOURGLASS(
        drawableRes = R.drawable.ic_sl_hourglass
    ),
    ALARM(
        drawableRes = R.drawable.ic_sl_alarm
    ),
    LOCK_OPEN(
        drawableRes = R.drawable.ic_sl_lock_open
    ),
    VISIBILITY_OFF(
        drawableRes = R.drawable.ic_sl_eye_off
    ),
    NOTIFICATIONS_OFF(
        drawableRes = R.drawable.ic_sl_bell_off
    ),
    USER_ADD(
        drawableRes = R.drawable.ic_sl_user_add
    ),
    GLOBE(
        drawableRes = R.drawable.ic_sl_globe
    ),
    SMARTPHONE(
        drawableRes = R.drawable.ic_sl_smartphone
    ),
    CAMERA(
        drawableRes = R.drawable.ic_sl_camera
    ),
    MIC(
        drawableRes = R.drawable.ic_sl_mic
    ),
    MUSIC(
        drawableRes = R.drawable.ic_sl_music
    ),
    VIDEO(
        drawableRes = R.drawable.ic_sl_video
    ),
    VOLUME(
        drawableRes = R.drawable.ic_sl_volume
    ),
    HEADPHONES(
        drawableRes = R.drawable.ic_sl_headphones
    ),
    AT(
        drawableRes = R.drawable.ic_sl_at
    ),
    HASH(
        drawableRes = R.drawable.ic_sl_hash
    ),
    EMOJI(
        drawableRes = R.drawable.ic_sl_emoji
    ),
    HELP(
        drawableRes = R.drawable.ic_sl_help
    ),
    BLOCK(
        drawableRes = R.drawable.ic_sl_block
    ),
    FLAG(
        drawableRes = R.drawable.ic_sl_flag
    ),
    TAG(
        drawableRes = R.drawable.ic_sl_tag
    ),
    GIFT(
        drawableRes = R.drawable.ic_sl_gift
    ),
    TROPHY(
        drawableRes = R.drawable.ic_sl_trophy
    ),
    CROWN(
        drawableRes = R.drawable.ic_sl_crown
    ),
    CART(
        drawableRes = R.drawable.ic_sl_cart
    ),
    CARD(
        drawableRes = R.drawable.ic_sl_card
    ),
    PAID(
        drawableRes = R.drawable.ic_sl_paid
    ),
    BUG(
        drawableRes = R.drawable.ic_sl_bug
    ),
    TERMINAL(
        drawableRes = R.drawable.ic_sl_terminal
    ),
    DATABASE(
        drawableRes = R.drawable.ic_sl_database
    ),
    CHIP(
        drawableRes = R.drawable.ic_sl_chip
    ),
    ROBOT(
        drawableRes = R.drawable.ic_sl_robot
    ),
    GAME(
        drawableRes = R.drawable.ic_sl_game
    ),
    DICE(
        drawableRes = R.drawable.ic_sl_dice
    ),
    FIRE(
        drawableRes = R.drawable.ic_sl_fire
    ),
    BOLT(
        drawableRes = R.drawable.ic_sl_bolt
    ),
    DROPLET(
        drawableRes = R.drawable.ic_sl_droplet
    ),
    BOOK(
        drawableRes = R.drawable.ic_sl_book
    ),
    MAP(
        drawableRes = R.drawable.ic_sl_map
    ),
    COMPASS(
        drawableRes = R.drawable.ic_sl_compass
    ),
    TREND(
        drawableRes = R.drawable.ic_sl_trend
    ),
    PIE_CHART(
        drawableRes = R.drawable.ic_sl_pie_chart
    ),
}