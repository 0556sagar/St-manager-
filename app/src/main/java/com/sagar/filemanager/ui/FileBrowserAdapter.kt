package com.sagar.filemanager.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FileBrowserAdapter(
    private val onClick: (File) -> Unit,
    private val onLongClick: (File) -> Unit
) : ListAdapter<File, FileBrowserAdapter.VH>(Diff()) {

    class VH(val view: android.view.View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(android.R.id.text1)
        val subtitle: TextView = view.findViewById(android.R.id.text2)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(android.R.layout.simple_list_item_2, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val file = getItem(position)
        val prefix = if (file.isDirectory) "[DIR] " else ""
        holder.title.text = prefix + file.name
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
            .format(Date(file.lastModified()))
        holder.subtitle.text = if (file.isDirectory) {
            date
        } else {
            "${formatSize(file.length())}  •  $date"
        }
        holder.view.setOnClickListener { onClick(file) }
        holder.view.setOnLongClickListener {
            onLongClick(file)
            true
        }
    }

    private fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var v = bytes.toDouble()
        var idx = -1
        while (v >= 1024 && idx < units.lastIndex) {
            v /= 1024.0
            idx++
        }
        return String.format(Locale.US, "%.1f %s", v, units[idx])
    }

    private class Diff : DiffUtil.ItemCallback<File>() {
        override fun areItemsTheSame(oldItem: File, newItem: File): Boolean =
            oldItem.absolutePath == newItem.absolutePath

        override fun areContentsTheSame(oldItem: File, newItem: File): Boolean =
            oldItem.lastModified() == newItem.lastModified() && oldItem.length() == newItem.length()
    }
}
