package dev.glade.launcher

import org.junit.Assert.*
import org.junit.Test

class LauncherTest {
    private val slots = listOf("one", null, "three", "four")

    @Test fun movingFavoriteLeavesOtherSlotsInPlace() {
        assertEquals(listOf(null, "one", "three", "four"), slots.assign(1, "one"))
    }

    @Test fun replacingAndRemovingPreserveFourSlots() {
        assertEquals(listOf("one", null, "new", null), slots.assign(2, "new").assign(3, null))
        assertEquals(6, SLOT_COUNT)
        assertEquals("new", List<String?>(SLOT_COUNT) { null }.assign(5, "new")[5])
    }

    @Test fun batteryAcceptsArbitraryScalesAndEmptyCells() {
        assertEquals(0.81f, batteryFraction(162, 200))
        assertEquals(0f, batteryFraction(0, 100))
        assertEquals(1f, batteryFraction(100, 100))
    }

    @Test fun invalidBatteryValuesDoNotReplaceLastReading() {
        assertNull(batteryFraction(-1, 100))
        assertNull(batteryFraction(Int.MIN_VALUE, 100))
        assertNull(batteryFraction(105, 100))
        assertNull(batteryFraction(0, 0))
    }

    @Test fun recentLaunchesAreUniqueAndBounded() {
        val history = (0..11).fold(emptyList<String>()) { list, i -> list.opened(i.toString()) }
        assertEquals(listOf("8","11","10","9","7","6"), history.opened("8"))
    }

    @Test fun matchingTrimsInputIgnoresCaseAndPreservesOrder() {
        val apps = listOf("Camera", "Mail", "Maps", "Notes")
        assertEquals(listOf("Mail", "Maps"), apps.matching(" ma ") { it })
        assertSame(apps, apps.matching("  ") { it })
        assertTrue(apps.matching("zzz") { it }.isEmpty())
    }
}
