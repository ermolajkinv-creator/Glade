package dev.glade.launcher

import org.junit.Assert.*
import org.junit.Test

class MacroLinksTest {
    @Test fun triggerCanBePastedOrTyped() {
        val link = MacroLink.parse(" Ночь ", "night")!!
        assertEquals("Ночь", link.label)
        assertEquals("dev.glade.launcher.home.MACRO.night", link.action)
        assertEquals(link, MacroLink.parse(link.label, link.action))
        assertEquals("night", link.id)
    }

    @Test fun actionIsAlwaysLocalToTheLauncherNamespace() {
        for (invalid in listOf("", "night;other", "night/alarm", "with spaces", "123", "night\nsecond",
            "android.intent.action.VIEW", "dev.glade.launcher.home.MACRO.", "a".repeat(49))) {
            assertNull(MacroLink.parse("Выход", invalid))
        }
        assertNull(MacroLink.parse("   ", "valid"))
        assertNull(MacroLink.parse("A".repeat(65), "ok"))
        assertNotNull(MacroLink.parse("A".repeat(64), "a".repeat(48)))
    }

    @Test fun commandsChooseExactEntriesOnly() {
        val link = MacroLink.parse("Доброй ночи", "night_1")!!
        val list = listOf(link)
        assertEquals(link, list.findMacro(" доброй НОЧИ "))
        assertEquals(link, list.findMacro("night_1"))
        assertEquals(link, list.findMacro(link.action))
        assertNull(list.findMacro("ноч"))
        assertNull(list.findMacro(""))
        assertTrue(list.conflicts(MacroLink.parse(link.label.uppercase(), "other")!!))
        assertTrue(list.conflicts(MacroLink.parse("Другое", "NIGHT_1")!!))
        assertFalse(list.conflicts(MacroLink.parse("Другое", "other")!!))
    }
}
