package dev.mooner.starlight

import dev.mooner.configdsl.config
import dev.mooner.configdsl.options.CategoryConfigOption
import dev.mooner.configdsl.options.button
import dev.mooner.configdsl.options.info
import dev.mooner.configdsl.options.string
import dev.mooner.configdsl.options.toggle
import dev.mooner.configdsl.toFaces
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** How a structure is sorted into the status face and the settings of a plugin's screen. */
class ConfigFacesTest {

    private fun structure() = config {
        category {
            id = "control"
            title = "Connection"
            flags = CategoryConfigOption.FLAG_STATUS
            items {
                info { id = "state"; title = "State" }
                button { id = "connect"; title = "Connect" }
                toggle { id = "auto_start"; title = "Connect automatically" }
            }
        }
        category {
            id = "account"
            title = "Account"
            items {
                string { id = "name"; title = "Name" }
                info { id = "version"; title = "Version" }
            }
        }
        category {
            id = "tools"
            title = "Tools"
            flags = CategoryConfigOption.FLAG_STATUS
            items {
                button { id = "repair"; title = "Repair" }
            }
        }
    }

    private fun ids(categories: List<*>): List<String> =
        categories.map { it as CategoryConfigOption }.map { "${it.id}: ${it.childOptions.joinToString { o -> o.id }}" }

    @Test
    fun aStatusCategoryKeepsWhatHoldsNoValueAndLeavesTheRestWithTheSettings() {
        val faces = structure().toFaces()

        assertEquals(listOf("control: state, connect", "tools: repair"), ids(faces.status))
        assertEquals(listOf("control: auto_start", "account: name, version"), ids(faces.settings))
    }

    @Test
    fun theHalvesOfASplitCategoryKeepItsTitleAndFlags() {
        val faces = structure().toFaces()
        val halves = listOf(faces.status.first(), faces.settings.first()).map { it as CategoryConfigOption }

        assertEquals(listOf("Connection", "Connection"), halves.map { it.title })
        assertTrue(halves.all { it.isStatus })
    }

    @Test
    fun aCategoryWithoutTheFlagIsASettingWhateverItHolds() {
        val plain = config {
            category {
                id = "about"
                title = "About"
                items {
                    info { id = "version"; title = "Version" }
                }
            }
        }.toFaces()

        assertFalse(plain.hasStatus)
        assertEquals(listOf("about: version"), ids(plain.settings))
    }

    @Test
    fun aStatusCategoryOfSettingsAloneStaysWhole() {
        val structure = config {
            category {
                id = "sending"
                title = "Sending"
                flags = CategoryConfigOption.FLAG_STATUS
                items {
                    toggle { id = "enabled"; title = "Enabled" }
                }
            }
        }
        val faces = structure.toFaces()

        assertFalse(faces.hasStatus)
        assertTrue(faces.settings.single() === structure.single())
    }

    @Test
    fun aFaceOfDeveloperModeCategoriesAloneIsNotThereOutsideIt() {
        val faces = config {
            category {
                id = "dev"
                title = "Developer"
                flags = CategoryConfigOption.FLAG_STATUS or CategoryConfigOption.FLAG_DEV_MODE_ONLY
                items {
                    info { id = "library"; title = "Library" }
                    toggle { id = "log"; title = "Log" }
                }
            }
        }.toFaces()

        // Developer mode is off unless the app says otherwise.
        assertFalse(faces.hasStatus)
        assertFalse(faces.hasSettings)
        assertEquals(listOf("dev: library"), ids(faces.status))
        assertEquals(listOf("dev: log"), ids(faces.settings))
    }
}
