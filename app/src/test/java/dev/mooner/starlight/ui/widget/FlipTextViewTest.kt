package dev.mooner.starlight.ui.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FlipTextViewTest {

    @Test
    fun aTickFlipsTheSecondsAlone() {
        assertEquals(listOf(6..7), changedFigures("12:10:28", "12:10:29"))
    }

    @Test
    fun aFigureFlipsWholeWhenOneOfItsDigitsChanges() {
        assertEquals(listOf(6..7), changedFigures("12:10:29", "12:10:30"))
    }

    @Test
    fun aCarryFlipsEveryFigureItReaches() {
        assertEquals(listOf(3..4, 6..7), changedFigures("12:10:59", "12:11:00"))
        assertEquals(listOf(0..1, 3..4, 6..7), changedFigures("12:59:59", "13:00:00"))
    }

    @Test
    fun theDaysAreAFigureOfTheirOwn() {
        assertEquals(listOf(10..11), changedFigures("3 | 01:02:03", "3 | 01:02:04"))
        assertEquals(listOf(0..0, 4..5, 7..8, 10..11), changedFigures("3 | 23:59:59", "4 | 00:00:00"))
    }

    @Test
    fun theSameTextFlipsNothing() {
        assertEquals(emptyList<IntRange>(), changedFigures("12:10:28", "12:10:28"))
    }

    @Test
    fun aLineOfAnotherShapeHasNoFiguresToMatch() {
        assertNull(changedFigures("23:59:59", "1 | 00:00:00"))
        assertNull(changedFigures("9 | 23:59:59", "10 | 00:00:00"))
        assertNull(changedFigures("12:10:28", "12-10-29"))
    }
}
