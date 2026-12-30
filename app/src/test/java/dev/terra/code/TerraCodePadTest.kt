package dev.terra.code

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class TerraCodePadTest {
    @Test fun comparisonKeepsCommonLinesBetweenEdits() {
        val lines = padDiff("import x\nobsolete\nf()\nreturn 1", "import x\nf()\nreturn 2")
        assertEquals(listOf(
            PadLine(' ', "import x"), PadLine('-', "obsolete"), PadLine(' ', "f()"),
            PadLine('-', "return 1"), PadLine('+', "return 2")
        ), lines)
        assertEquals(emptyList<PadLine>(), padDiff("", ""))
        assertEquals(listOf(PadLine('+', "a")), padDiff("", "a"))
        assertEquals(listOf(PadLine('-', "a")), padDiff("a", ""))
        assertEquals(listOf(PadLine(' ', "a"), PadLine('+', "")), padDiff("a", "a\n"))
    }

    private fun roundTrip(old: String, new: String) {
        val lines = padDiff(old, new)
        assertEquals(old, lines.filterNot { it.sign == '+' }.joinToString("\n") { it.content })
        assertEquals(new, lines.filterNot { it.sign == '-' }.joinToString("\n") { it.content })
    }

    @Test fun repeatedLinesBlankLinesAndLineEndingsAreLossless() {
        val random = Random(21)
        fun text() = List(random.nextInt(20)) {
            listOf("a", "b", "b", "\r", "", "    ", "    z()", "ёж").random(random)
        }.joinToString("\n")
        repeat(250) { roundTrip(text(), text()) }
        roundTrip("foo\r\n \n", "foo\n \n")
    }

    @Test fun longComparisonIsBoundedAndStillShowsBothVersions() {
        val a = "prefix\n" + "a\n".repeat(5900) + "suffix"
        val b = "prefix\n" + "b\n".repeat(5900) + "suffix"
        roundTrip(a, b)
        val lines = padDiff(a, b)
        assertEquals(PadLine(' ', "prefix"), lines.first())
        assertEquals(PadLine(' ', "suffix"), lines.last())
    }

    @Test fun promptKeepsCodeUntouchedAndMakesRoomForEmbeddedFences() {
        val mark = '`'.toString()
        val source = "    println(\"" + mark.repeat(3) + "\")  \n"
        val question = padQuestion("task.kt", source, "Review", "  Check edge cases  ")
        assertEquals("Review\nCheck edge cases\ntask.kt\n" + mark.repeat(4) + "\n" +
            source + "\n" + mark.repeat(4), question)
    }

    @Test fun questionBudgetIncludesInstructionsFencesAndName() {
        val baseline = padQuestion("main.kt", "", "Review", "Test")
        val exact = "a".repeat(2048 - baseline.length)
        val q = padQuestion("main.kt", exact, "Review", "Test")
        assertEquals(2048, q.length)
        assertTrue(canAskPad("main.kt", exact, "Test", q))
        val longer = padQuestion("main.kt", exact + "x", "Review", "Test")
        assertTrue(longer.contains(exact + "x"))
        assertFalse(canAskPad("main.kt", exact + "x", "Test", longer))
        assertFalse(canAskPad(" ", "source", "", q))
        assertFalse(canAskPad("x".repeat(65), "source", "", q))
        assertFalse(canAskPad("main.kt", "", "", q))
        assertTrue(canAskPad("main.kt", "", "Write a greeting", q))
    }
}
