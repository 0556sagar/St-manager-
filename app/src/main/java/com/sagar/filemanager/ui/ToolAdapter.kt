package com.sagar.filemanager.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.sagar.filemanager.R

data class ToolItem(val title: String, val bgColor: Int, val tintColor: Int, val iconRes: Int)

class ToolAdapter(private val items: List<ToolItem>) : RecyclerView.Adapter<ToolAdapter.VH>() {
    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val iconBg: MaterialCardView = view.findViewById(R.id.toolIconBg)
        val ivIcon: ImageView = view.findViewById(R.id.ivToolIcon)
        val tvTitle: TextView = view.findViewById(R.id.tvToolTitle)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_tool, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.iconBg.setCardBackgroundColor(item.bgColor)
        holder.ivIcon.setColorFilter(item.tintColor)
        holder.ivIcon.setImageResource(item.iconRes)
        holder.tvTitle.text = item.title
    }
    override fun getItemCount(): Int = items.size
}
