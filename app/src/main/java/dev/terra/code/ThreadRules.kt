package dev.terra.code

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** An extra instruction for a single conversation, independent of slash commands. */
internal data class ThreadRule(val id: String, val title: String, val prompt: String)

internal const val RULE_TITLE_LIMIT = 32
internal const val RULE_PROMPT_LIMIT = 320
internal const val RULE_COUNT_LIMIT = 24

private enum class Starter(val key: String, val title: Int, val prompt: Int) {
    SHORT("short", R.string.rule_short, R.string.rule_short_text),
    STEP("step", R.string.rule_step, R.string.rule_step_text),
    SPOILERS("spoilers", R.string.rule_spoilers, R.string.rule_spoilers_text),
    TERMS("terms", R.string.rule_terms, R.string.rule_terms_text)
}

internal fun Context.starterRules(): List<ThreadRule> = Starter.entries.map {
    ThreadRule(it.key, getString(it.title), getString(it.prompt))
}

private fun String.validThread() = isNotBlank() && length <= 128 && none(Char::isISOControl)

internal fun String.validRuleInput(limit: Int, multiline: Boolean = false): Boolean {
    if (isBlank() || length > limit) return false
    return indices.all { i ->
        val c = this[i]
        when {
            c.isHighSurrogate() -> getOrNull(i + 1)?.isLowSurrogate() == true
            c.isLowSurrogate() -> getOrNull(i - 1)?.isHighSurrogate() == true
            c.isISOControl() -> multiline && c in "\n\r\t"
            else -> true
        }
    }
}

private fun ThreadRule.valid() = runCatching { UUID.fromString(id).toString() == id }.getOrDefault(false) &&
    title.validRuleInput(RULE_TITLE_LIMIT) && prompt.validRuleInput(RULE_PROMPT_LIMIT, multiline = true)

// Persist references rather than copying instructions to each chat. Editing a
// template updates all linked chats and deleting it cannot leave older copies.
internal data class ThreadRules(
    val custom: List<ThreadRule> = emptyList(),
    private val byThread: Map<String, String> = emptyMap()
) {
    fun selected(threadId: String, builtIns: List<ThreadRule>): ThreadRule? {
        val id = byThread[threadId] ?: return null
        return custom.find { it.id == id } ?: builtIns.find { it.id == id }
    }

    fun select(threadId: String, ruleId: String?): ThreadRules {
        if (ruleId == null) return copy(byThread = byThread - threadId)
        require(threadId.validThread() && known(ruleId))
        return copy(byThread = byThread + (threadId to ruleId))
    }

    private fun known(ruleId: String) = custom.any { it.id == ruleId } || Starter.entries.any { it.key == ruleId }

    fun save(threadId: String, editId: String?, title: String, prompt: String): ThreadRules {
        val rule = ThreadRule(editId ?: UUID.randomUUID().toString(), title.trim(), prompt.trim())
        require(rule.valid())
        require(if (editId == null) custom.size < RULE_COUNT_LIMIT else custom.any { it.id == editId })
        require(custom.none { it.id != editId && it.title.equals(rule.title, ignoreCase = true) })
        return copy(custom = listOf(rule) + custom.filterNot { it.id == rule.id }).select(threadId, rule.id)
    }

    fun delete(ruleId: String): ThreadRules {
        if (custom.none { it.id == ruleId }) return this
        return ThreadRules(custom.filterNot { it.id == ruleId }, byThread.filterValues { it != ruleId })
    }

    fun encode(): String {
        val rows = JSONArray()
        custom.forEach { rows.put(JSONArray().put(it.id).put(it.title).put(it.prompt)) }
        return JSONObject().put("rules", rows).put("active", JSONObject(byThread)).toString()
    }

    companion object {
        fun read(raw: String?): ThreadRules {
            // At most 18 identities with 12 saved conversations each, plus open drafts.
            if (raw == null || raw.length > 256_000) return ThreadRules()
            val root = runCatching { JSONObject(raw) }.getOrNull() ?: return ThreadRules()
            val rows = root.optJSONArray("rules") ?: JSONArray()
            val templates = (0 until minOf(rows.length(), RULE_COUNT_LIMIT)).mapNotNull { i ->
                val row = rows.optJSONArray(i) ?: return@mapNotNull null
                fun field(n: Int) = (row.opt(n) as? String).orEmpty().trim()
                ThreadRule(field(0), field(1), field(2)).takeIf { it.valid() }
            }.distinctBy { it.id }
            val rules = ThreadRules(templates)
            val links = root.optJSONObject("active") ?: return rules
            val valid = links.keys().asSequence().mapNotNull { thread ->
                val id = links.opt(thread) as? String ?: return@mapNotNull null
                if (thread.validThread() && rules.known(id)) thread to id else null
            }.take(512).toMap()
            return rules.copy(byThread = valid)
        }
    }
}

private const val LIBRARY = "library"
private fun Context.ruleStore() = getSharedPreferences("thread_rules", Context.MODE_PRIVATE)
private fun SharedPreferences.readRules() = ThreadRules.read(getString(LIBRARY, null))

internal fun Context.updateRules(edit: (ThreadRules) -> ThreadRules) {
    val store = ruleStore()
    val old = store.readRules()
    val next = edit(old)
    if (next != old) store.edit().putString(LIBRARY, next.encode()).apply()
}

internal fun Context.clearChatRule(threadId: String) = updateRules { it.select(threadId, null) }

internal fun Context.chatRule(threadId: String): ThreadRule? =
    ruleStore().readRules().selected(threadId, starterRules())

@Composable
internal fun rememberRules(): ThreadRules {
    val context = LocalContext.current
    val store = remember(context) { context.ruleStore() }
    var rules by remember(store) { mutableStateOf(store.readRules()) }
    DisposableEffect(store) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == LIBRARY || key == null) rules = store.readRules()
        }
        store.registerOnSharedPreferenceChangeListener(listener)
        onDispose { store.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return rules
}

@Composable
internal fun currentRule(threadId: String): ThreadRule? {
    val context = LocalContext.current
    val defaults = remember(context, LocalConfiguration.current) { context.starterRules() }
    return rememberRules().selected(threadId, defaults)
}
