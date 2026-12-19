package com.bunker.clipboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : AppCompatActivity() {
    private lateinit var adapter: ClipboardAdapter
    private lateinit var listView: RecyclerView
    private lateinit var emptyView: TextView
    private lateinit var countView: TextView
    private lateinit var searchInput: EditText
    private lateinit var clipboardPreview: TextView
    private lateinit var saveClipboardButton: Button
    private lateinit var clearButton: Button
    private var entries: List<ClipEntry> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        listView = findViewById(R.id.clipList)
        emptyView = findViewById(R.id.emptyView)
        countView = findViewById(R.id.countView)
        searchInput = findViewById(R.id.searchInput)
        clipboardPreview = findViewById(R.id.clipboardPreview)
        saveClipboardButton = findViewById(R.id.saveClipboardButton)
        clearButton = findViewById(R.id.clearButton)

        adapter = ClipboardAdapter(
            onCopy = { copyEntry(it) },
            onPin = { pinEntry(it) },
            onDelete = { deleteEntry(it) }
        )
        listView.layoutManager = LinearLayoutManager(this)
        listView.adapter = adapter

        saveClipboardButton.setOnClickListener { saveCurrentClipboard() }
        clearButton.setOnClickListener { confirmClear() }
        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { render() }
        })

        entries = ClipboardStore.load(this)
        handleShareIntent(intent)
        render()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshClipboardPreview()
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val shared = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        val (updated, added) = ClipboardStore.add(this, shared)
        entries = updated
        if (added != null) {
            Toast.makeText(this, "Текст сохранён в историю", Toast.LENGTH_SHORT).show()
        }
        intent.action = null
        render()
    }

    private fun refreshClipboardPreview() {
        val clipboard = getSystemService(ClipboardManager::class.java)
        val clip = clipboard?.primaryClip
        val text = if (clip != null && clip.itemCount > 0) {
            clip.getItemAt(0)?.coerceToText(this)?.toString().orEmpty().trim()
        } else {
            ""
        }
        if (text.isBlank()) {
            clipboardPreview.text = "Буфер обмена пуст. Скопируй текст в другом приложении и вернись сюда."
            saveClipboardButton.isEnabled = false
        } else {
            clipboardPreview.text = if (text.length > 220) text.take(220) + "…" else text
            saveClipboardButton.isEnabled = true
        }
    }

    private fun saveCurrentClipboard() {
        val clipboard = getSystemService(ClipboardManager::class.java)
        val clip = clipboard?.primaryClip
        val text = if (clip != null && clip.itemCount > 0) {
            clip.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
        } else {
            ""
        }
        if (text.isBlank()) {
            Toast.makeText(this, "Буфер обмена пуст", Toast.LENGTH_SHORT).show()
            return
        }
        val (updated, added) = ClipboardStore.add(this, text)
        entries = updated
        Toast.makeText(this, if (added != null) "Сохранено" else "Не удалось сохранить", Toast.LENGTH_SHORT).show()
        render()
    }

    private fun copyEntry(entry: ClipEntry) {
        val clipboard = getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText("Bunker Clipboard", entry.text))
        Toast.makeText(this, "Скопировано", Toast.LENGTH_SHORT).show()
    }

    private fun pinEntry(entry: ClipEntry) {
        entries = ClipboardStore.togglePin(this, entry.id)
        render()
    }

    private fun deleteEntry(entry: ClipEntry) {
        entries = ClipboardStore.remove(this, entry.id)
        render()
    }

    private fun confirmClear() {
        if (entries.isEmpty()) return
        AlertDialog.Builder(this)
            .setTitle("Очистить историю?")
            .setMessage("Все сохранённые записи будут удалены с устройства.")
            .setNegativeButton("ОТМЕНА", null)
            .setPositiveButton("УДАЛИТЬ") { _, _ ->
                entries = ClipboardStore.clear(this)
                render()
            }
            .show()
    }

    private fun render() {
        val query = searchInput.text?.toString()?.trim().orEmpty()
        val visible = entries
            .filter { query.isEmpty() || it.text.contains(query, ignoreCase = true) }
            .sortedWith(compareByDescending<ClipEntry> { it.pinned }.thenByDescending { it.createdAt })
        adapter.submit(visible)
        countView.text = "ЗАПИСЕЙ: ${visible.size}"
        emptyView.visibility = if (visible.isEmpty()) View.VISIBLE else View.GONE
        listView.visibility = if (visible.isEmpty()) View.GONE else View.VISIBLE
        clearButton.visibility = if (entries.isEmpty()) View.GONE else View.VISIBLE
    }
}
