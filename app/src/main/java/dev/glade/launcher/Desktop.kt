package dev.glade.launcher

import org.json.JSONArray
import org.json.JSONObject

internal const val MAX_CELLS = 120
internal const val MAX_WIDGETS = 12

// Store an ordered list of component names. A one-member folder is always a shortcut.
internal data class HomeItem(val apps: List<String>, val title: String = "") {
    val folder get() = apps.size > 1
    val key get() = apps.first()
}

internal data class PlacedWidget(val id: Int, val height: Int = 184, val wide: Boolean = false)

internal data class Desktop(
    val cells: Map<Int, HomeItem> = emptyMap(),
    val widgets: List<PlacedWidget> = emptyList()
) {
    fun indexOf(id: String) = cells.entries.firstOrNull { id in it.value.apps }?.key
    fun freeCell() = (0 until MAX_CELLS).firstOrNull { it !in cells }

    fun without(id: String): Desktop {
        val from = indexOf(id) ?: return this
        val old = cells.getValue(from)
        val rest = old.apps - id
        return if (rest.isEmpty()) copy(cells = cells - from)
        else copy(cells = cells + (from to HomeItem(rest, if (rest.size > 1) old.title else "")))
    }

    fun rename(at: Int, text: String): Desktop {
        val old = cells[at]?.takeIf { it.folder } ?: return this
        return copy(cells = cells + (at to old.copy(title = text.trim().take(40))))
    }

    /** A drag of a shortcut merges it with the destination. Dragging a whole
     * folder swaps positions to avoid accidental nesting or data loss. */
    fun place(id: String, to: Int, wholeFolder: Boolean = false): Desktop {
        if (to !in 0 until MAX_CELLS || id.isBlank()) return this
        val from = indexOf(id)
        if (from == to) return this
        val target = cells[to]
        if (wholeFolder && from != null && cells.getValue(from).folder) {
            val moved = cells.toMutableMap()
            moved[to] = moved.remove(from)!!
            if (target != null) moved[from] = target
            return copy(cells = moved)
        }
        val added = target?.copy(apps = target.apps + id) ?: HomeItem(listOf(id))
        return copy(cells = without(id).cells + (to to added))
    }

    fun addWidget(id: Int): Desktop {
        if (id <= 0 || widgets.size >= MAX_WIDGETS || widgets.any { it.id == id }) return this
        return copy(widgets = widgets + PlacedWidget(id))
    }

    fun moveWidget(id: Int, delta: Int): Desktop {
        val from = widgets.indexOfFirst { it.id == id }
        if (from < 0 || from + delta !in widgets.indices) return this
        val next = widgets.toMutableList()
        next.add(from + delta, next.removeAt(from))
        return copy(widgets = next)
    }

    fun resize(id: Int, dp: Int) = copy(widgets = widgets.map {
        if (it.id == id) it.copy(height = dp.coerceIn(96, 400)) else it
    })

    fun setWide(id: Int, wide: Boolean) = copy(widgets = widgets.map {
        if (it.id == id) it.copy(wide = wide) else it
    })

    // Mirror membership, not placement. Reserve surviving cells before placing new
    // shortcuts. The largest overlap wins if the old folder was split in two.
    fun mirrorContent(source: Desktop): Desktop {
        val byApp = buildMap { cells.forEach { (at, item) -> item.apps.forEach { put(it, at) } } }
        val candidates = source.cells.flatMap { (slot, item) ->
            item.apps.mapNotNull { byApp[it] }.groupingBy { it }.eachCount().map { (previous, matches) ->
                Triple(slot, previous, matches)
            }
        }.sortedWith(compareByDescending<Triple<Int, Int, Int>> { it.third }
            .thenByDescending { source.cells.getValue(it.first).apps.size }
            .thenBy { it.first })
        val used = mutableSetOf<Int>()
        val next = mutableMapOf<Int, HomeItem>()
        for ((slot, position) in candidates) {
            if (position !in next && used.add(slot)) next[position] = source.cells.getValue(slot)
        }
        source.cells.forEach { (slot, item) ->
            if (slot !in used) {
                val at = if (slot !in next) slot else (0 until MAX_CELLS).first { it !in next }
                next[at] = item
            }
        }
        val sizes = widgets.associateBy { it.id }
        return Desktop(next, source.widgets.map { sizes[it.id] ?: it })
    }

    fun encode(): String {
        val rows = JSONArray()
        cells.forEach { (slot, item) ->
            rows.put(JSONObject().put("slot", slot).put("title", item.title).put("apps", JSONArray(item.apps)))
        }
        val hosts = JSONArray()
        widgets.forEach { hosts.put(JSONObject().put("id", it.id).put("height", it.height).put("wide", it.wide)) }
        return JSONObject().put("cells", rows).put("widgets", hosts).toString()
    }

    companion object {
        fun decode(raw: String?): Desktop {
            if (raw.isNullOrEmpty()) return Desktop()
            val json = runCatching { JSONObject(raw) }.getOrNull() ?: return Desktop()
            val cells = mutableMapOf<Int, HomeItem>()
            val seen = mutableSetOf<String>()
            val rows = json.optJSONArray("cells") ?: JSONArray()
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                val at = row.optInt("slot", -1)
                if (at !in 0 until MAX_CELLS || at in cells) continue
                val members = row.optJSONArray("apps") ?: continue
                val ids = (0 until members.length()).mapNotNull { members.opt(it) as? String }
                    .filter { it.isNotBlank() && seen.add(it) }
                if (ids.isNotEmpty()) cells[at] = HomeItem(ids, row.optString("title").take(40))
            }
            val hosts = json.optJSONArray("widgets") ?: JSONArray()
            val widgets = (0 until hosts.length()).mapNotNull { i ->
                val row = hosts.optJSONObject(i) ?: return@mapNotNull null
                val id = row.optInt("id")
                if (id <= 0) null else PlacedWidget(id, row.optInt("height", 184).coerceIn(96, 400), row.optBoolean("wide"))
            }.distinctBy { it.id }.take(MAX_WIDGETS)
            return Desktop(cells, widgets)
        }
    }
}
