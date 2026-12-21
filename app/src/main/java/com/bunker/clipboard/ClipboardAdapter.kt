package com.bunker.clipboard

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ClipboardAdapter(
    private val onCopy: (ClipEntry) -> Unit,
    private val onPin: (ClipEntry) -> Unit,
    private val onDelete: (ClipEntry) -> Unit
) : RecyclerView.Adapter<ClipboardAdapter.ViewHolder>() {

    private var items: List<ClipEntry> = emptyList()
    private val timeFormat = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault())

    init {
        setHasStableIds(true)
    }

    fun submit(newItems: List<ClipEntry>) {
        val oldItems = items
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize(): Int = oldItems.size
            override fun getNewListSize(): Int = newItems.size

            override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean =
                oldItems[oldItemPosition].id == newItems[newItemPosition].id

            override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                val old = oldItems[oldItemPosition]
                val new = newItems[newItemPosition]
                return old.text == new.text &&
                    old.createdAt == new.createdAt &&
                    old.pinned == new.pinned
            }
        })
        items = newItems
        diff.dispatchUpdatesTo(this)
    }

    override fun getItemId(position: Int): Long = items[position].id.hashCode().toLong()

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val text: TextView = view.findViewById(R.id.clipText)
        val meta: TextView = view.findViewById(R.id.clipMeta)
        val copyButton: TextView = view.findViewById(R.id.copyButton)
        val pinButton: TextView = view.findViewById(R.id.pinButton)
        val deleteButton: TextView = view.findViewById(R.id.deleteButton)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_clip, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.text.text = item.text
        val time = timeFormat.format(Date(item.createdAt))
        holder.meta.text = if (item.pinned) "$time  ·  📌 ЗАКРЕПЛЕНО" else time
        holder.pinButton.text = if (item.pinned) "ОТКРЕПИТЬ" else "ЗАКРЕПИТЬ"
        holder.copyButton.setOnClickListener { onCopy(item) }
        holder.pinButton.setOnClickListener { onPin(item) }
        holder.deleteButton.setOnClickListener { onDelete(item) }
        holder.itemView.setOnClickListener { onCopy(item) }
        holder.itemView.setOnLongClickListener {
            onDelete(item)
            true
        }
    }

    override fun getItemCount(): Int = items.size
}
