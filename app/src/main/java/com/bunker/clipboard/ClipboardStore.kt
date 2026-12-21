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
    private const val MAX_PINNED = 50
    private const val MAX_TEXT_LENGTH = 200_000
    private const val MAX_TOTAL_CHARS = 1_000_000

    fun load(context: Context): List<ClipEntry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val seenIds = HashSet<String>()
            val result = mutableListOf<ClipEntry>()
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val text = item.optString("text")
                if (text.isBlank()) continue
                val createdAt = item.optLong("createdAt", System.currentTimeMillis())
                val rawId = item.optString("id").trim()
                val id = when {
                    rawId.isNotBlank() && seenIds.add(rawId) -> rawId
                    else -> generateStableId(text, createdAt, seenIds)
                }
                result.add(
                    ClipEntry(
                        id = id,
                        text = text,
                        createdAt = createdAt,
                        pinned = item.optBoolean("pinned")
                    )
                )
            }
            result
        }.getOrDefault(emptyList())
    }

    private fun generateStableId(text: String, createdAt: Long, seenIds: MutableSet<String>): String {
        val base = "$createdAt:$text"
        var attempt = 0
        while (true) {
            val seed = if (attempt == 0) base else "$base#$attempt"
            val candidate = UUID.nameUUIDFromBytes(seed.toByteArray(Charsets.UTF_8)).toString()
            if (seenIds.add(candidate)) return candidate
            attempt++
        }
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
        if (unpinned.size > MAX_UNPINNED) {
            unpinned.drop(MAX_UNPINNED).forEach { entries.remove(it) }
        }
        val pinned = entries.filter { it.pinned }.sortedByDescending { it.createdAt }
        if (pinned.size > MAX_PINNED) {
            pinned.drop(MAX_PINNED).forEach { entries.remove(it) }
        }
        var totalChars = entries.sumOf { it.text.length }
        while (totalChars > MAX_TOTAL_CHARS && entries.isNotEmpty()) {
            val candidate = entries.filterNot { it.pinned }.minByOrNull { it.createdAt }
                ?: entries.minByOrNull { it.createdAt }
                ?: break
            entries.remove(candidate)
            totalChars -= candidate.text.length
        }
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
