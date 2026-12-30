package dev.glade.launcher

import org.junit.Assert.*
import org.junit.Test

class IconStyleTest {
    @Test fun customNamesAndShapesAreStoredPerComponent() {
        val values = IconShape.entries.mapIndexed { index, mask ->
            "app/Activity$index" to AppStyle("Чай | \"Tea\" 🍵", mask, 70 + index * 5)
        }.toMap() + ("app/Launcher" to AppStyle("Работа", scale = 120))
        assertEquals(values, decodeEdits(encodeEdits(values)))
    }

    @Test fun defaultsAndInvalidKeysAreNotStored() {
        val data = mapOf("app/A" to AppStyle(), "app/B" to AppStyle("   "),
            "" to AppStyle("A"), "a".repeat(513) to AppStyle("B"), "bad\nid" to AppStyle(scale = 80))
        assertEquals("{}", encodeEdits(data))
        for (raw in listOf(null, "", "{", "[]", "false", """{"id":null}""")) {
            assertTrue(decodeEdits(raw).isEmpty())
        }
    }

    @Test fun malformedEntriesLeaveOtherAppsIntact() {
        val data = """{"a":{"alias":"  First  ","shape":"missing","scale":900},
            "b":{"alias":null,"shape":"CLOVER","scale":-30},
            "c":false,"d":{"alias":"Music","scale":"oops"},"e":{"alias":42}}"""
        assertEquals(mapOf(
            "a" to AppStyle("First", scale = 120),
            "b" to AppStyle(shape = IconShape.CLOVER, scale = 70),
            "d" to AppStyle("Music")
        ), decodeEdits(data))
    }

    @Test fun longNamesKeepCompleteEmojiAndStayOnOneLine() {
        val prefix = "A".repeat(47)
        assertEquals(prefix + "🐈", AppStyle(prefix + "🐈!").normalized().alias)
        assertEquals("А Б", AppStyle("А\nБ").normalized().alias)
    }
}
