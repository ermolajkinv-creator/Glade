package dev.terra.code

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ThreadRulesTest {
    private val builtIns = listOf(ThreadRule("short", "Коротко", "Дай короткий ответ."))
    private val chat = "talk/42"
    private val code = "code/42"

    @Test fun threadAndOwnerAreIsolatedAndNewChatsAreEmpty() {
        val rules = ThreadRules().select(chat, "short").save(code, null, " C++ ", " Use C++17.\n ")
        val loaded = ThreadRules.read(rules.encode())
        assertEquals(rules, loaded)
        assertEquals(builtIns.single(), loaded.selected(chat, builtIns))
        assertEquals("C++", loaded.selected(code, builtIns)?.title)
        assertEquals("Use C++17.", loaded.selected(code, builtIns)?.prompt)
        assertNull(loaded.selected("talk/43", builtIns))
        assertNull(loaded.selected("bot_42/42", builtIns))
        val disabled = loaded.select(code, null)
        assertNull(disabled.selected(code, builtIns))
        assertEquals(loaded.custom, disabled.custom)
        assertEquals(loaded.selected(chat, builtIns), disabled.selected(chat, builtIns))
    }

    @Test fun editChangesLinkedChatsAndDeletingTheRuleRemovesAllBindings() {
        val start = ThreadRules().save(chat, null, "Шахматы", "Ходы белых")
        val id = start.custom.single().id
        val updated = start.select(code, id).select("talk/44", "short")
            .save(code, id, "Новый план", "Ходы чёрных")
        assertEquals("Ходы чёрных", updated.selected(chat, builtIns)?.prompt)
        assertEquals(updated.selected(chat, builtIns), updated.selected(code, builtIns))
        assertFalse("Ходы белых" in updated.encode())
        val removed = ThreadRules.read(updated.delete(id).encode())
        assertNull(removed.selected(chat, builtIns))
        assertNull(removed.selected(code, builtIns))
        assertTrue(removed.custom.isEmpty())
        assertFalse(id in removed.encode())
        assertEquals(builtIns.single(), removed.selected("talk/44", builtIns))
    }

    @Test fun corruptedPreferencesCannotCreateAnInstructionOrMisapplyAnother() {
        val good = ThreadRules().save(code, null, "test", "good")
        val obj = JSONObject(good.encode())
        obj.getJSONArray("rules").put(JSONArray().put("short").put("Bad").put("spoof"))
            .put(JSONArray().put(good.custom.single().id).put("duplicate").put("other"))
        obj.getJSONObject("active").put(chat, "missing")
        assertEquals(good, ThreadRules.read(obj.toString()))
        assertEquals(ThreadRules(), ThreadRules.read(null))
        assertEquals(ThreadRules(), ThreadRules.read("{oops"))
        assertEquals(ThreadRules(), ThreadRules.read("x".repeat(300_000)))
    }

    @Test fun promptAndNameValidationIncludesUnicodeAndBlankText() {
        val initial = ThreadRules().save(chat, null, "Alex", "Пиши\nпо шагам 🦉")
        assertTrue(initial.custom.single().prompt.endsWith("🦉"))
        for (invalid in listOf("", " ", "\uD800", "A\u0000B", "a".repeat(321))) {
            assertThrows(IllegalArgumentException::class.java) { initial.save(chat, null, "New", invalid) }
        }
        for (invalid in listOf(" ", "\n\n", "a\nb", "alex", "a".repeat(33))) {
            assertThrows(IllegalArgumentException::class.java) { initial.save(chat, null, invalid, "yes") }
        }
        assertThrows(IllegalArgumentException::class.java) { initial.select(code, "unknown") }
        assertThrows(IllegalArgumentException::class.java) { initial.save(chat, "short", "one", "two") }
    }

    @Test fun reachingCapacityStillAllowsEditsAndDoesNotEvictAnything() {
        val full = (1..RULE_COUNT_LIMIT).fold(ThreadRules()) { rules, n ->
            rules.save("talk/$n", null, "Rule $n", "x".repeat(RULE_PROMPT_LIMIT))
        }
        assertEquals(full, ThreadRules.read(full.encode()))
        assertThrows(IllegalArgumentException::class.java) { full.save(chat, null, "another", "extra") }
        val revised = full.save("talk/1", full.custom.last().id, "Revised", "changed")
        assertEquals(RULE_COUNT_LIMIT, revised.custom.size)
        assertEquals("changed", revised.selected("talk/1", builtIns)?.prompt)
    }
}
