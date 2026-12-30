package dev.glade.launcher

import org.junit.Assert.*
import org.junit.Test

class DesktopTest {
    private val pair = Desktop().place("org.app/One", 0).place("org.app/Two", 0)
    private val home = pair.rename(0, "Работа · 🗂").place("third", 4)

    @Test fun droppingOnShortcutCreatesFolderAndExtractingDissolvesIt() {
        assertTrue(pair.cells.getValue(0).folder)
        val extracted = home.place("org.app/One", 5)
        assertEquals(HomeItem(listOf("org.app/Two")), extracted.cells[0])
        assertEquals(5, extracted.indexOf("org.app/One"))
        assertNull(extracted.without("org.app/Two").cells[0])
    }

    @Test fun moveWholeFolderExchangesCellsAndPreservesTitle() {
        val moved = home.place("org.app/One", 4, wholeFolder = true)
        assertEquals(home.cells[0], moved.cells[4])
        assertEquals(0, moved.indexOf("third"))
        assertEquals("Работа · 🗂", moved.cells[4]?.title)
        assertEquals(home, moved.place("third", 0).place("org.app/One", 0, wholeFolder = true))
    }

    @Test fun repeatedDropsNeverDuplicateOrForgetAnActivity() {
        val original = home.cells.values.flatMap { it.apps }.sorted()
        var layout = home
        repeat(400) { i ->
            layout = layout.place(original[i % 3], (i * 13 + i / 3) % 8, i % 4 == 0)
            assertEquals(original, layout.cells.values.flatMap { it.apps }.sorted())
        }
        assertEquals(layout, layout.place("extra", MAX_CELLS))
    }

    @Test fun widgetsAndFolderTitlesRoundTripTogether() {
        val placed = home.addWidget(41).addWidget(42).resize(41, 224).moveWidget(41, 1)
        assertEquals(PlacedWidget(41, 224), placed.widgets.last())
        assertEquals(placed, placed.addWidget(41).moveWidget(41, 1))
        assertEquals(placed, Desktop.decode(placed.encode()))
    }

    @Test fun malformedLayoutAndDuplicatesRecover() {
        assertEquals(Desktop(), Desktop.decode("not a document"))
        val recovered = Desktop.decode("""{"cells":[{"slot":-1,"apps":["X"]},{"slot":0,"apps":["X","X"]},
            {"slot":2,"apps":["X","Y"]}],"widgets":[{"id":2,"height":-1},{"id":2}]}""")
        assertEquals(1, recovered.freeCell())
        assertEquals(HomeItem(listOf("Y")), recovered.cells[2])
        assertEquals(listOf(PlacedWidget(2, 96)), recovered.widgets)
    }
}

class DropGridTest {
    @Test fun offsetGridRespectsScrollAndRejectsOuterEdges() {
        val grid = DropGrid(androidx.compose.ui.geometry.Offset(15f, -70f), 400, 90, 4, 3)
        assertEquals(0, grid.cell(androidx.compose.ui.geometry.Offset(15f, 0f)))
        assertEquals(6, grid.cell(androidx.compose.ui.geometry.Offset(215f, 20f)))
        assertEquals(11, grid.cell(androidx.compose.ui.geometry.Offset(414f, 199f)))
        assertNull(grid.cell(androidx.compose.ui.geometry.Offset(415f, 20f)))
        assertNull(grid.cell(androidx.compose.ui.geometry.Offset(20f, 200f)))
        assertNull(grid.cell(androidx.compose.ui.geometry.Offset(14f, 0f)))
    }
}
