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
import androidx.appcompat.widget.SwitchCompat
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
    private lateinit var autoSaveSwitch: SwitchCompat
    private val prefs by lazy { getSharedPreferences("bunker_clipboard", MODE_PRIVATE) }
    private var lastClipboardText: String = ""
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
        autoSaveSwitch = findViewById(R.id.autoSaveSwitch)

        lastClipboardText = prefs.getString("last_clipboard", "").orEmpty()
        autoSaveSwitch.isChecked = prefs.getBoolean("auto_save", true)
        autoSaveSwitch.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean("auto_save", checked).apply()
            if (checked && hasWindowFocus()) {
                window.decorView.post { captureClipboard(autoSave = true) }
            }
        }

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
        // On Android 10+ the clipboard is readable only when the window has focus.
        window.decorView.postDelayed({
            if (hasWindowFocus()) {
                captureClipboard(autoSave = autoSaveSwitch.isChecked)
            } else {
                refreshClipboardPreview()
            }
        }, 300)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            window.decorView.post {
                captureClipboard(autoSave = autoSaveSwitch.isChecked)
            }
        }
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val shared = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        val (updated, added) = ClipboardStore.add(this, shared)
        entries = updated
        rememberClipboard(shared.trim())
        if (added != null) {
            Toast.makeText(this, "Текст сохранён в историю", Toast.LENGTH_SHORT).show()
        }
        intent.action = null
        render()
    }

    private fun readClipboardText(): String {
        val clipboard = getSystemService(ClipboardManager::class.java) ?: return ""
        val clip = clipboard.primaryClip ?: return ""
        if (clip.itemCount == 0) return ""
        return clip.getItemAt(0)?.coerceToText(this)?.toString().orEmpty().trim()
    }

    private fun rememberClipboard(text: String) {
        if (text == lastClipboardText) return
        lastClipboardText = text
        prefs.edit().putString("last_clipboard", text).apply()
    }

    private fun updatePreview(text: String) {
        if (text.isBlank()) {
            clipboardPreview.text = "Буфер обмена пуст. Скопируй текст в другом приложении и вернись сюда."
            saveClipboardButton.isEnabled = false
        } else {
            clipboardPreview.text = if (text.length > 220) text.take(220) + "…" else text
            saveClipboardButton.isEnabled = true
        }
    }

    private fun refreshClipboardPreview() {
        updatePreview(readClipboardText())
    }

    private fun captureClipboard(autoSave: Boolean) {
        val text = readClipboardText()
        updatePreview(text)
        if (text.isBlank() || !autoSave) return
        if (text == lastClipboardText) return
        rememberClipboard(text)
        val (updated, added) = ClipboardStore.add(this, text)
        entries = updated
        if (added != null) {
            Toast.makeText(this, "Добавлено в историю", Toast.LENGTH_SHORT).show()
            render()
        }
    }

    private fun saveCurrentClipboard() {
        val text = readClipboardText()
        if (text.isBlank()) {
            Toast.makeText(this, "Буфер обмена пуст", Toast.LENGTH_SHORT).show()
            updatePreview(text)
            return
        }
        rememberClipboard(text)
        val (updated, added) = ClipboardStore.add(this, text)
        entries = updated
        Toast.makeText(this, if (added != null) "Сохранено" else "Не удалось сохранить", Toast.LENGTH_SHORT).show()
        render()
    }

    private fun copyEntry(entry: ClipEntry) {
        val clipboard = getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText("Bunker Clipboard", entry.text))
        rememberClipboard(entry.text.trim())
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
                rememberClipboard(readClipboardText())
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
