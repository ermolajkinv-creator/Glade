package dev.terra.code

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal enum class Space { CHAT, CODE, BOTS }

internal data class LittleTerra(
    val id: String,
    val name: String,
    val personality: String,
    val style: String = "",
    val greeting: String = "",
    val avatar: String = "✦",
    val bio: String = "",
    val memory: String = ""
)

internal fun List<LittleTerra>.encodeBots(): String = JSONArray().apply {
    take(16).forEach {
        put(JSONObject().put("id", it.id).put("name", it.name).put("personality", it.personality)
            .put("bio", it.bio).put("memory", it.memory)
            .put("style", it.style).put("greeting", it.greeting).put("avatar", it.avatar))
    }
}.toString()

internal fun readBots(raw: String?): List<LittleTerra> {
    val items = runCatching { JSONArray(raw ?: "[]") }.getOrNull() ?: return emptyList()
    return (0 until minOf(16, items.length())).mapNotNull { i ->
        val item = items.optJSONObject(i) ?: return@mapNotNull null
        fun field(k: String, max: Int) = (item.opt(k) as? String).orEmpty().trim().take(max)
        val id = field("id", 36)
        val name = field("name", 32)
        val personality = field("personality", 500)
        if (!id.matches(Regex("[a-zA-Z0-9_-]{1,36}")) || name.isEmpty() || personality.isEmpty()) null
        else LittleTerra(id, name, personality, field("style", 160), field("greeting", 200), field("avatar", 16).ifEmpty { "✦" },
            field("bio", 600), field("memory", 320))
    }.distinctBy { it.id }
}

// An identity never depends on the display name. Renaming a bot keeps its
// history, and two bots with identical names never share a conversation.
internal fun Space.owner(bot: LittleTerra?): String = when (this) {
    Space.CHAT -> "talk"
    Space.CODE -> "code"
    Space.BOTS -> "bot_" + requireNotNull(bot).id
}

internal fun instructions(space: Space, bot: LittleTerra?, rule: String?, ru: Boolean, threadRule: String? = null): String {
    val base = when (space) {
        Space.CHAT -> if (ru)
            "Ты дружелюбный помощник. Поддерживай диалог, отвечай по существу на языке собеседника. Учитывай прошлые сообщения. Если нужно, уточни один важный вопрос. Для сложной темы приведи пример."
        else "Be a friendly, conversational assistant. Reply directly in the user's language. Use the chat context. Ask a focused question if needed and explain difficult ideas with examples."
        Space.CODE -> if (ru)
            "Ты TerraCode, помощник программиста. Учитывай запрос, язык и код пользователя. Кратко объясни причину проблемы или план. Для правки верни полный изменённый фрагмент в одном блоке из трёх обратных кавычек с языком. Не заменяй код многоточиями. Предложи способ проверки и отметь, что не проверено. Отвечай на языке пользователя."
        else "You are TerraCode, a coding assistant. Work with the user's code and language. Briefly explain the cause or plan. For edits, return the complete revised snippet in a single triple-backtick code block with its language. No omissions. Suggest a test and mention what is unverified. Reply in the user's language."
        Space.BOTS -> with(requireNotNull(bot)) {
            if (ru) "Ты персонаж по имени $name. Оставайся в образе. Характер и роль: $personality" +
                (if (bio.isBlank()) "" else "\nБиография персонажа: $bio") +
                (if (memory.isBlank()) "" else "\nСобеседник рассказал о себе: «$memory» Обращайся к собеседнику на ты. В ответе говори о его данных во втором лице.") +
                (if (style.isBlank()) "" else "\nМанера ответа: $style") +
                (if (greeting.isBlank()) "" else "\nТвоё первое приветствие уже показано: $greeting")
            else "You are a character named $name. Stay in character. Personality and role: $personality" +
                (if (bio.isBlank()) "" else "\nYour biography: $bio") +
                (if (memory.isBlank()) "" else "\nThe user said this about themselves: “$memory” When mentioning these facts, address the user in the second person.") +
                (if (style.isBlank()) "" else "\nSpeaking style: $style") +
                (if (greeting.isBlank()) "" else "\nYour greeting has already been shown: $greeting")
        }
    }
    val limit = if (ru) "Ты отвечаешь текстом. Не утверждай, что запускал код, читал файлы или управлял телефоном."
        else "You reply with text only. Never claim to have run code, read files or controlled the device."
    return listOfNotNull(base, rule?.takeIf { space == Space.CHAT }, threadRule?.take(320), limit).joinToString("\n")
}

internal data class CodeDraft(val name: String = "main.py", val source: String = "", val undo: String? = null) {
    fun edit(filename: String, body: String) = CodeDraft(filename.trim().take(64).ifBlank { name },
        body.take(12000), if (source != body) source else undo)
}

internal data class Conversation(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val messages: List<Exchange> = emptyList(),
    val pad: CodeDraft = CodeDraft()
) {
    fun answered(question: String, response: String, replace: Boolean, sources: List<WebHit> = emptyList()): Conversation {
        val retained = if (replace && messages.lastOrNull()?.question == question) messages.dropLast(1) else messages
        return copy(title = title.ifBlank { question.lineSequence().first().trim().take(48) },
            messages = (retained + Exchange(question, response.trim().take(12000), sources.take(3))).takeLast(12))
    }

    fun encode(): String = JSONObject().put("id", id).put("title", title).put("messages", JSONArray(messages.saveChat()))
        .put("file", pad.name).put("code", pad.source).put("undo", pad.undo).toString()

    companion object {
        fun decode(raw: String?): Conversation? = runCatching {
            val obj = JSONObject(raw ?: return null)
            val id = UUID.fromString(obj.getString("id")).toString()
            Conversation(id, obj.getString("title").take(48), restoreChat(obj.optJSONArray("messages")?.toString()),
                CodeDraft(obj.optString("file", "main.py").take(64), obj.optString("code").take(12000),
                    (obj.opt("undo") as? String)?.take(12000)))
        }.getOrNull()
    }
}

// One private file per identity. Only the title index and current conversation
// are decoded on entry. New, empty chats never evict existing conversations.
internal class Dialogs(private val context: Context, private val owner: String) {
    private val store = context.getSharedPreferences("conversations_$owner", Context.MODE_PRIVATE)

    fun index(): List<Pair<String, String>> {
        val rows = runCatching { JSONArray(store.getString("index", "[]")) }.getOrNull() ?: return emptyList()
        return (0 until minOf(MAX, rows.length())).mapNotNull { i ->
            val item = rows.optJSONArray(i) ?: return@mapNotNull null
            val key = item.opt(0) as? String ?: return@mapNotNull null
            if (store.contains("thread_$key")) key to item.optString(1) else null
        }
    }

    fun open(id: String? = store.getString("active", null)): Conversation {
        // An empty chat has no thread yet but can already have an unsent draft.
        val key = id?.let { runCatching { UUID.fromString(it).toString() }.getOrNull() }
        val target = if (key == null) Conversation() else {
            Conversation.decode(store.getString("thread_$key", null))?.takeIf { it.id == key }
                ?: Conversation(id = key)
        }
        store.edit().putString("active", target.id).apply()
        return target
    }

    // Reading history or exporting must never change the active thread.
    fun peek(id: String): Conversation? = Conversation.decode(store.getString("thread_$id", null))?.takeIf { it.id == id }
    fun currentId() = store.getString("active", null)
    fun pin(id: String, pinned: Boolean) {
        if (pinned) store.edit().putBoolean("pin_$id", true).apply()
        else store.edit().remove("pin_$id").apply()
    }
    fun pinned(id: String) = store.getBoolean("pin_$id", false)
    fun rename(id: String, title: String): Conversation? {
        val label = title.trim().take(48).dropLastWhile { it.isHighSurrogate() }
        val renamed = peek(id)?.copy(title = label) ?: return null
        if (label.isBlank()) return null
        val order = JSONArray()
        index().forEach { (k, name) -> order.put(JSONArray().put(k).put(if (k == id) label else name)) }
        store.edit().putString("thread_$id", renamed.encode()).putString("index", order.toString()).apply()
        return renamed
    }

    fun save(chat: Conversation) {
        val entries = index().filterNot { it.first == chat.id }
        if (entries.size >= MAX) return
        val order = JSONArray().put(JSONArray().put(chat.id).put(chat.title))
        entries.forEach { (id, name) -> order.put(JSONArray().put(id).put(name)) }
        store.edit().putString("active", chat.id).putString("thread_" + chat.id, chat.encode())
            .putString("index", order.toString()).apply()
    }

    fun remove(id: String) {
        context.clearChatRule("$owner/$id")
        val order = JSONArray()
        index().filterNot { it.first == id }.forEach { (k, name) -> order.put(JSONArray().put(k).put(name)) }
        store.edit().remove("thread_$id").remove("pin_$id").putString("index", order.toString()).apply()
    }

    fun erase() {
        (index().map { it.first } + listOfNotNull(currentId())).distinct().forEach { context.clearChatRule("$owner/$it") }
        store.edit().clear().apply()
    }
    companion object { const val MAX = 12 }
}

internal data class AnswerPiece(val body: String, val language: String? = null, val complete: Boolean = true)

// Only a closed fenced block is a proposed edit. Streaming fragments and
// truncated answers remain readable and can never replace an editor draft.
internal fun answerPieces(answer: String): List<AnswerPiece> {
    val pieces = mutableListOf<AnswerPiece>()
    val lines = answer.replace("\r\n", "\n").split('\n')
    var language: String? = null
    val part = mutableListOf<String>()
    fun finish(closed: Boolean) {
        val value = part.joinToString("\n").let { if (language == null) it.trim() else it }
        if (value.isNotBlank()) pieces.add(AnswerPiece(value, language, closed))
        part.clear()
    }
    for (line in lines) {
        val tag = line.trim()
        if (language == null && tag.startsWith("```") && !tag.drop(3).contains('`')) {
            finish(true)
            language = tag.drop(3).trim().take(28)
        } else if (language != null && tag == "```") {
            finish(true)
            language = null
        } else part.add(line)
    }
    finish(language == null)
    return pieces.ifEmpty { listOf(AnswerPiece(answer)) }
}
