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
        assertEquals(4, SLOT_COUNT)
    }

    @Test fun matchingTrimsInputIgnoresCaseAndPreservesOrder() {
        val apps = listOf("Camera", "Mail", "Maps", "Notes")
        assertEquals(listOf("Mail", "Maps"), apps.matching(" ma ") { it })
        assertSame(apps, apps.matching("  ") { it })
        assertTrue(apps.matching("zzz") { it }.isEmpty())
    }
}
