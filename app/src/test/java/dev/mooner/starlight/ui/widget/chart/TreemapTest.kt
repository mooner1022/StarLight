package dev.mooner.starlight.ui.widget.chart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TreemapTest {

    private val weights = listOf(46f, 23f, 15f, 13f, 3f)

    @Test
    fun `tiles are as large as their weights`() {
        val tiles = treemap(weights, width = 300f, height = 120f)

        assertEquals(weights.size, tiles.size)
        weights.zip(tiles) { weight, tile ->
            assertEquals(weight / 100f * 300f * 120f, tile.width * tile.height, 1f)
        }
    }

    @Test
    fun `tiles stay inside and apart`() {
        val tiles = treemap(weights, width = 300f, height = 120f)

        for (tile in tiles) {
            assertTrue(tile.left >= 0f && tile.left + tile.width <= 300.1f)
            assertTrue(tile.top >= 0f && tile.top + tile.height <= 120.1f)
        }
        for ((index, a) in tiles.withIndex())
            for (b in tiles.drop(index + 1)) {
                val isApart = a.left + a.width <= b.left + 0.1f || b.left + b.width <= a.left + 0.1f ||
                        a.top + a.height <= b.top + 0.1f || b.top + b.height <= a.top + 0.1f
                assertTrue("$a and $b", isApart)
            }
    }

    @Test
    fun `a single weight takes it all`() {
        assertEquals(listOf(Tile(0f, 0f, 300f, 120f)), treemap(listOf(7f), width = 300f, height = 120f))
    }

    @Test
    fun `nothing to draw gives no tiles`() {
        assertEquals(emptyList<Tile>(), treemap(emptyList(), width = 300f, height = 120f))
        assertEquals(emptyList<Tile>(), treemap(weights, width = 0f, height = 0f))
    }
}
