package dev.mooner.starlight.ui.widget.resource

import dev.mooner.starlight.plugincore.project.ProjectInfo
import dev.mooner.starlight.stats.ResourceReadings.Companion.WINDOW_MINUTES
import dev.mooner.starlight.stats.ResourceReadings.Usage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ResourceWidgetsTest {

    private fun usage(name: String, millis: Long) =
        Usage(ProjectInfo(name = name, mainScript = "", languageId = "", isEnabled = true), LongArray(WINDOW_MINUTES) { if (it == 3) millis else 0 })

    @Test
    fun `shares add up to the whole`() {
        val usages = listOf(usage("a", 750), usage("b", 250))

        assertEquals(listOf(0.75f, 0.25f), usages.shares())
        assertEquals(1000L, usages.sumByMinute()[3])
        assertEquals(1000L, usages.sumByMinute().sum())
        assertEquals("a 75%, b 25%", usages.describe())
    }

    @Test
    fun `a share too small for a percent is told as one`() {
        assertEquals("0%", formatShare(0f))
        assertEquals("<1%", formatShare(0.004f))
        assertEquals("46%", formatShare(0.46f))
        assertEquals("100%", formatShare(1f))
    }

    @Test
    fun `a CPU time just under a minute stays in seconds`() {
        assertTrue(formatCpuTime(59_970), formatCpuTime(59_970).startsWith("59.9"))
        assertTrue(formatCpuTime(1_200), formatCpuTime(1_200).startsWith("1.2"))
    }

    @Test
    fun `memory is told in whole megabytes`() {
        assertEquals("142MB", formatMemory(142L * 1024 * 1024))
    }
}
