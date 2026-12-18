package com.bunker.clipboard

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class ClipEntry(
    val id: String,
    val text: String,
    val createdAt: Long,
    val pinned: Boolean
)

object ClipboardStore {
    private const val PREFS = "bunker_clipboard"
    private const val KEY = "entries"
    private const val MAX_UNPINNED = 200
    private const val MAX_TEXT_LENGTH = 200_000

    fun load(context: Context): List<ClipEntry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                ClipEntry(
                    id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                    text = item.optString("text"),
                    createdAt = item.optLong("createdAt", System.currentTimeMillis()),
                    pinned = item.optBoolean("pinned")
                )
            }.filter { it.text.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    private fun save(context: Context, entries: List<ClipEntry>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("text", entry.text)
                    .put("createdAt", entry.createdAt)
                    .put("pinned", entry.pinned)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, array.toString())
            .apply()
    }

    fun add(context: Context, text: String): Pair<List<ClipEntry>, ClipEntry?> {
        val clean = text.trim().trimEnd('\u0000').take(MAX_TEXT_LENGTH)
        val entries = load(context).toMutableList()
        if (clean.isBlank()) return entries to null
        val existing = entries.firstOrNull { it.text == clean }
        if (existing != null) {
            entries.remove(existing)
            val updated = existing.copy(createdAt = System.currentTimeMillis())
            entries.add(0, updated)
            trim(entries)
            save(context, entries)
            return entries to updated
        }
        val created = ClipEntry(UUID.randomUUID().toString(), clean, System.currentTimeMillis(), false)
        entries.add(0, created)
        trim(entries)
        save(context, entries)
        return entries to created
    }

    private fun trim(entries: MutableList<ClipEntry>) {
        val unpinned = entries.filterNot { it.pinned }
        if (unpinned.size <= MAX_UNPINNED) return
        unpinned.drop(MAX_UNPINNED).forEach { entries.remove(it) }
    }

    fun togglePin(context: Context, id: String): List<ClipEntry> {
        val entries = load(context).map {
            if (it.id == id) it.copy(pinned = !it.pinned) else it
        }
        save(context, entries)
        return entries
    }

    fun remove(context: Context, id: String): List<ClipEntry> {
        val entries = load(context).filterNot { it.id == id }
        save(context, entries)
        return entries
    }

    fun clear(context: Context): List<ClipEntry> {
        save(context, emptyList())
        return emptyList()
    }
}
