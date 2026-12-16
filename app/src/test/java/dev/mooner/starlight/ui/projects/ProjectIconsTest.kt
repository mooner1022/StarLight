package dev.mooner.starlight.ui.projects

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectIconsTest {

    @Test
    fun aColorIsAToneOrSixHexDigits() {
        assertTrue(ProjectIcons.isColor("blue"))
        assertTrue(ProjectIcons.isColor("gold"))
        assertTrue(ProjectIcons.isColor("#3b82e6"))
        assertFalse(ProjectIcons.isColor("teal"))
        assertFalse(ProjectIcons.isColor("#3b82e"))
        assertFalse(ProjectIcons.isColor("#GGGGGG"))
        assertFalse(ProjectIcons.isColor("#-12345"))
        assertFalse(ProjectIcons.isColor("#+12345"))
        assertFalse(ProjectIcons.isColor("3b82e6"))
        assertFalse(ProjectIcons.isColor("#803b82e6"))
    }

    @Test
    fun aColorIsStoredByItsKeyAndTheFirstToneAsNone() {
        assertEquals("blue", ProjectIcons.storedColor("blue"))
        assertNull(ProjectIcons.storedColor("gold"))
        assertEquals("#3B82E6", ProjectIcons.storedColor("#3b82e6"))
    }

    @Test
    fun aHexColorReadsOpaqueAndWritesBackAsItWas() {
        assertEquals(0xFF3B82E6.toInt(), ProjectIcons.parseColor("#3B82E6"))
        assertEquals("#3B82E6", ProjectIcons.colorKey(0xFF3B82E6.toInt()))
        assertEquals("#000000", ProjectIcons.colorKey(0xFF000000.toInt()))
        assertNull(ProjectIcons.parseColor("blue"))
        assertNull(ProjectIcons.parseColor(null))
    }

    @Test
    fun aKeyThatIsNotKnownShowsAsNoneChosen() {
        assertNull(ProjectIcons.glyph("no-such-icon"))
        assertNull(ProjectIcons.glyph(null))
        assertNotNull(ProjectIcons.glyph("chat"))
        assertEquals("gold", ProjectIcons.tone("no-such-color").key)
        assertEquals("gold", ProjectIcons.tone(null).key)
    }

    @Test
    fun everyIconAndToneHasItsOwnKey() {
        assertEquals(ProjectIcons.glyphs.size, ProjectIcons.glyphs.map { it.key }.toSet().size)
        assertEquals(ProjectIcons.tones.size, ProjectIcons.tones.map { it.key }.toSet().size)
    }

    @Test
    fun theLetterIsTheFirstOfTheNameInUpperCase() {
        assertEquals("B", ProjectIcons.letter("bot"))
        assertEquals("디", ProjectIcons.letter(" 디스코드봇"))
        assertEquals("?", ProjectIcons.letter("  "))
    }
}
