package com.sagar.filemanager.ui

import android.content.res.ColorStateList
import android.graphics.PorterDuff
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.sagar.filemanager.R

class QuickFolderAdapter(private val items: List<FolderItem>) : RecyclerView.Adapter<QuickFolderAdapter.VH>() {
    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val ivIcon: ImageView = view.findViewById(R.id.ivQuickFolderIcon)
        val ivBadge: ImageView = view.findViewById(R.id.ivQuickBadge)
        val tvName: TextView = view.findViewById(R.id.tvQuickFolderName)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_quick_folder, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.ivIcon.setColorFilter(item.type.color, PorterDuff.Mode.SRC_IN)
        if (item.type.badgeRes != null) {
            holder.ivBadge.visibility = View.VISIBLE
            holder.ivBadge.setImageResource(item.type.badgeRes)
            holder.ivBadge.backgroundTintList = ColorStateList.valueOf(item.type.badgeColor)
        } else holder.ivBadge.visibility = View.GONE
        holder.tvName.text = item.name
    }
    override fun getItemCount(): Int = items.size
}
