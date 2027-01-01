package dev.mooner.starlight

import dev.mooner.configdsl.Icon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [Icon] can only grow at its end. A project's custom buttons are saved by the position of their icon and a
 * serialized icon by its name, and plugins are built against the names.
 */
class IconCompatibilityTest {

    /** The icons of 1.2.0, in their order. */
    private val released = listOf(
        "NONE", "REFRESH", "ARROW_RIGHT", "ARROW_LEFT", "ARROW_UP", "ARROW_DOWN", "LIST_BULLETED", "COPY", "PASTE",
        "CLOUD", "CLOUD_DOWNLOAD", "ADD", "REMOVE", "CLOSE", "SETTINGS", "SEND", "DELETE", "DELETE_SWEEP", "CREATE",
        "FOLDER", "CREATE_NEW_FOLDER", "EDIT", "DOWNLOAD", "CHECK", "CHECK_CIRCLE", "FAVORITE", "EXIT_TO_APP",
        "EMAIL", "ERROR", "ECO", "THUMB_UP", "THUMB_DOWN", "STAR", "KEY", "KEYBOARD", "COMPRESS", "EDIT_ATTRIBUTES",
        "IMPORT_EXPORT", "LINK", "LINK_OFF", "LAYERS", "LAYERS_CLEAR", "LAUNCH", "MASKS", "BOOKMARK", "MARK_CHAT_READ",
        "MARK_CHAT_UNREAD", "PIN", "NIGHTS_STAY", "HALF_MOON", "SUN", "TIMER", "TIMER_OFF", "ACCESS_TIME", "INFO",
        "BRANCH", "DEVELOPER_MODE", "DEVELOPER_BOARD", "DEVELOPER_BOARD_OFF", "PROJECTS", "POWER", "SHARE", "IOS_SHARE",
        "ACCOUNT_BOX", "GITHUB", "ARCHIVE", "BATTERY_0_BAR", "BATTERY_1_BAR", "BATTERY_2_BAR", "BATTERY_3_BAR",
        "BATTERY_4_BAR", "BATTERY_5_BAR", "BATTERY_6_BAR", "BATTERY_ALERT", "BATTERY_FULL", "BATTERY_SAVER", "BATTERY_UNKNOWN",
        "NOTIFICATIONS", "NOTIFICATIONS_ACTIVE", "LOCATION_ON", "LOCATION_OFF", "LOCK", "FILE", "TEXT_FIELDS",
        "WRAP_TEXT",
    )

    @Test
    fun theIconsOfAReleaseKeepTheirNamesAndPlaces() {
        assertEquals(released, Icon.entries.take(released.size).map { it.name })
    }

    @Test
    fun aNameIsOnlyThereOnce() {
        val names = Icon.entries.map { it.name }
        assertEquals(names.size, names.toSet().size)
    }

    @Test
    fun everyIconButNoneHasADrawable() {
        assertEquals(-1, Icon.NONE.drawableRes)
        val missing = Icon.entries.filter { it != Icon.NONE && it.drawableRes <= 0 }
        assertTrue("No drawable: $missing", missing.isEmpty())
    }
}
