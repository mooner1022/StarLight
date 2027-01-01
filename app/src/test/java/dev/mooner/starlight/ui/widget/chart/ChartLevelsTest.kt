package dev.mooner.starlight.ui.widget.chart

import org.junit.Assert.assertEquals
import org.junit.Test

class ChartLevelsTest {

    @Test
    fun `a cell is empty only with nothing in it`() {
        assertEquals(0, HeatMapView.levelOf(0f, peak = 100f))
        assertEquals(1, HeatMapView.levelOf(1f, peak = 100f))
        assertEquals(HeatMapView.LEVEL_COLORS.lastIndex, HeatMapView.levelOf(100f, peak = 100f))
    }

    @Test
    fun `a dial lights a petal for an eighth`() {
        assertEquals(0, StarDialView.litPetals(0f))
        assertEquals(1, StarDialView.litPetals(0.01f))
        assertEquals(4, StarDialView.litPetals(0.5f))
        assertEquals(8, StarDialView.litPetals(1f))
    }
}
