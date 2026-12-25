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

enum class FolderType(val color: Int, val badgeRes: Int?, val badgeColor: Int) {
    DEFAULT(0xFFF2B45C.toInt(), null, 0xFFD1913A.toInt()),
    DOWNLOAD(0xFFF2B45C.toInt(), R.drawable.ic_badge_download, 0xFFD1913A.toInt()),
    DCIM(0xFF9B7EDE.toInt(), R.drawable.ic_badge_camera, 0xFF7E63BD.toInt()),
    PICTURES(0xFF4DB6AC.toInt(), R.drawable.ic_badge_image, 0xFF37948B.toInt()),
    MOVIES(0xFFF28B82.toInt(), R.drawable.ic_badge_play, 0xFFD96B63.toInt()),
    MUSIC(0xFFF48FB1.toInt(), R.drawable.ic_badge_music, 0xFFD16A8E.toInt()),
    ANDROID(0xFF66BB6A.toInt(), R.drawable.ic_badge_cube, 0xFF469B4A.toInt())
}

data class FolderItem(val name: String, val time: String, val type: FolderType)

class FolderAdapter(private val items: List<FolderItem>) : RecyclerView.Adapter<FolderAdapter.VH>() {
    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val ivFolderIcon: ImageView = view.findViewById(R.id.ivFolderIcon)
        val ivBadge: ImageView = view.findViewById(R.id.ivBadge)
        val tvFolderName: TextView = view.findViewById(R.id.tvFolderName)
        val tvFolderTime: TextView = view.findViewById(R.id.tvFolderTime)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_folder, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.ivFolderIcon.setColorFilter(item.type.color, PorterDuff.Mode.SRC_IN)
        if (item.type.badgeRes != null) {
            holder.ivBadge.visibility = View.VISIBLE
            holder.ivBadge.setImageResource(item.type.badgeRes)
            holder.ivBadge.backgroundTintList = ColorStateList.valueOf(item.type.badgeColor)
        } else holder.ivBadge.visibility = View.GONE
        holder.tvFolderName.text = item.name
        holder.tvFolderTime.text = item.time
    }
    override fun getItemCount(): Int = items.size
}
