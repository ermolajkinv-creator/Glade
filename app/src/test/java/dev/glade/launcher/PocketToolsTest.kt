package dev.glade.launcher

import org.junit.Assert.*
import org.junit.Test

class PocketToolsTest {
    @Test fun orderOfOperationsAndSignedTerms() {
        assertEquals("14", calculate("2+3×4"))
        assertEquals("20", calculate("(2+3)*4"))
        assertEquals("2", calculate(" 16 ÷ 4 / 2 "))
        assertEquals("-7", calculate("−(5 + 2)"))
        assertEquals("6", calculate("2 * -(-3)"))
    }

    @Test fun decimalCommaAndFractionalResults() {
        assertEquals("0.3", calculate("0,1 + .2"))
        assertEquals("0.125", calculate("1 / 8"))
        assertEquals("3.5", calculate("4.000 − 0,500"))
        assertEquals("0", calculate("-0.0000"))
        assertEquals("1", calculate("1 / 3 * 3"))
    }

    @Test fun percentagesSupportDiscountsAndChaining() {
        assertEquals("0.25", calculate("25%"))
        assertEquals("25", calculate("200 × 12,5%"))
        assertEquals("160", calculate("200 - 20%"))
        assertEquals("242", calculate("200 + 10% + 10%"))
        assertEquals("23", calculate("20 + 30 × 10%"))
    }

    @Test fun invalidInputsFailWithoutEvaluatingArbitraryText() {
        for (text in listOf("", " ", "3 / (2 − 2)", "(", "1 +", ".", "3.2.1", "5 2",
            "4 + ()", "1)", "5%%", "12e8", "run()", "2".repeat(181),
            "(".repeat(25) + "1" + ")".repeat(25))) assertNull(text, calculate(text))
    }

    @Test fun noteOrderAndMultilineContentsRoundTrip() {
        val notes = listOf(PocketNote("2", "Молоко\nЧай 🍵\n", 1200),
            PocketNote("1", "Keep \"quotes\" and spaces  ", 100))
        assertEquals(notes, decodeNotes(encodeNotes(notes)))
    }

    @Test fun malformedOrDuplicateNotesDoNotHideLaterOnes() {
        assertTrue(decodeNotes(null).isEmpty())
        assertTrue(decodeNotes("broken").isEmpty())
        val text = """[{"id":"a","body":"First"},42,{},{"id":"b","body":" "},
            {"id":"a","body":"Repeated"},{"id":"b","body":"Second","time":7}]"""
        assertEquals(listOf(PocketNote("a", "First", 0), PocketNote("b", "Second", 7)), decodeNotes(text))
    }
}
