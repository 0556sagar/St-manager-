package com.sagar.filemanager.ui

import android.graphics.Color
import android.graphics.PorterDuff
import android.os.Bundle
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.google.android.material.button.MaterialButton
import com.sagar.filemanager.R

class StManagerActivity : AppCompatActivity() {
    private lateinit var mainContent: LinearLayout
    private lateinit var scrim: View
    private lateinit var sidebar: MaterialCardView
    private lateinit var ivLogo: ImageView
    private lateinit var btnSwap: ImageButton

    private data class PaneRefs(val header: LinearLayout, val title: TextView, val arrow: ImageView, val recycler: RecyclerView)
    private lateinit var leftPane: PaneRefs
    private lateinit var rightPane: PaneRefs
    private var activePane = 1
    private var sidebarOpen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_st_manager)

        mainContent = findViewById(R.id.mainContent)
        scrim = findViewById(R.id.scrim)
        sidebar = findViewById(R.id.sidebarCard)
        ivLogo = findViewById(R.id.ivLogo)
        btnSwap = findViewById(R.id.btnSwap)

        animateLogo()
        setupPanes()
        setupSidebar()
        setupBottomBar()
    }

    private fun animateLogo() {
        ivLogo.scaleX = 0.7f; ivLogo.scaleY = 0.7f; ivLogo.alpha = 0f
        ivLogo.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(450).setInterpolator(OvershootInterpolator()).start()
    }

    private fun setupPanes() {
        val leftView = layoutInflater.inflate(R.layout.view_pane, findViewById<FrameLayout>(R.id.leftPaneContainer), false)
        val rightView = layoutInflater.inflate(R.layout.view_pane, findViewById<FrameLayout>(R.id.rightPaneContainer), false)
        findViewById<FrameLayout>(R.id.leftPaneContainer).addView(leftView)
        findViewById<FrameLayout>(R.id.rightPaneContainer).addView(rightView)

        leftPane = paneRefs(leftView)
        rightPane = paneRefs(rightView)
        val folders = sampleFolders()
        leftPane.recycler.layoutManager = LinearLayoutManager(this); leftPane.recycler.adapter = FolderAdapter(folders)
        rightPane.recycler.layoutManager = LinearLayoutManager(this); rightPane.recycler.adapter = FolderAdapter(folders)
        leftPane.header.setOnClickListener { selectPane(0) }
        rightPane.header.setOnClickListener { selectPane(1) }
        selectPane(activePane)
    }

    private fun paneRefs(view: View): PaneRefs = PaneRefs(
        view.findViewById(R.id.paneHeader), view.findViewById(R.id.tvPaneTitle),
        view.findViewById(R.id.ivHeaderArrow), view.findViewById(R.id.paneRecycler)
    )

    private fun selectPane(index: Int) {
        activePane = index
        listOf(leftPane, rightPane).forEachIndexed { i, pane ->
            val active = i == index
            pane.header.setBackgroundResource(if (active) R.drawable.bg_pane_header_active else R.drawable.bg_pane_header_inactive)
            val textColor = ContextCompat.getColor(this, if (active) R.color.st_bg else R.color.st_text_primary)
            pane.title.setTextColor(textColor)
            pane.arrow.setColorFilter(textColor, PorterDuff.Mode.SRC_IN)
        }
    }

    private fun setupSidebar() {
        sidebar.findViewById<RecyclerView>(R.id.quickFoldersRecycler).apply {
            layoutManager = GridLayoutManager(this@StManagerActivity, 4)
            adapter = QuickFolderAdapter(sampleQuickFolders())
        }
        sidebar.findViewById<RecyclerView>(R.id.toolsRecycler).apply {
            layoutManager = GridLayoutManager(this@StManagerActivity, 2)
            adapter = ToolAdapter(sampleTools())
        }
        sidebar.findViewById<ImageButton>(R.id.btnCloseSidebar).setOnClickListener { closeSidebar() }
        ivLogo.setOnClickListener { openSidebar() }
        scrim.setOnClickListener { closeSidebar() }
        sidebar.post { sidebar.translationX = -sidebar.width.toFloat() - 40f; sidebar.alpha = 0f }
    }

    private fun openSidebar() {
        if (sidebarOpen) return; sidebarOpen = true
        sidebar.visibility = View.VISIBLE
        sidebar.animate().translationX(0f).alpha(1f).setDuration(320).setInterpolator(DecelerateInterpolator()).start()
        scrim.visibility = View.VISIBLE; scrim.alpha = 0f; scrim.animate().alpha(1f).setDuration(220).start()
        mainContent.animate().scaleX(0.96f).scaleY(0.96f).alpha(0.7f).setDuration(260).start()
    }

    private fun closeSidebar() {
        if (!sidebarOpen) return; sidebarOpen = false
        sidebar.animate().translationX(-sidebar.width.toFloat() - 40f).alpha(0f).setDuration(260).withEndAction { sidebar.visibility = View.INVISIBLE }.start()
        scrim.animate().alpha(0f).setDuration(200).withEndAction { scrim.visibility = View.GONE }.start()
        mainContent.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(260).start()
    }

    private fun setupBottomBar() {
        findViewById<MaterialButton>(R.id.btnNew).setOnClickListener { Toast.makeText(this, "New folder / file action", Toast.LENGTH_SHORT).show() }
        btnSwap.setOnClickListener { btnSwap.animate().rotationBy(180f).setDuration(300).start(); activePane = 1 - activePane; selectPane(activePane) }
        findViewById<ImageButton>(R.id.btnMore).setOnClickListener { Toast.makeText(this, "More actions", Toast.LENGTH_SHORT).show() }
    }

    private fun sampleFolders(): List<FolderItem> = listOf(
        FolderItem(".aide", "21 Dec 26, 00:20", FolderType.DEFAULT),
        FolderItem("AideProjects", "20 Dec 26, 23:40", FolderType.DEFAULT),
        FolderItem("Android", "21 Nov 26, 19:45", FolderType.ANDROID),
        FolderItem("backups", "20 Dec 26, 23:40", FolderType.DEFAULT),
        FolderItem("DCIM", "20 Dec 26, 17:09", FolderType.DCIM),
        FolderItem("Download", "Today 02:58", FolderType.DOWNLOAD),
        FolderItem("MIUI", "21 Dec 26, 06:32", FolderType.DEFAULT),
        FolderItem("Movies", "21 Dec 26, 10:32", FolderType.MOVIES)
    )

    private fun sampleQuickFolders(): List<FolderItem> = listOf(
        FolderItem("Download", "", FolderType.DOWNLOAD),
        FolderItem("DCIM", "", FolderType.DCIM),
        FolderItem("Pictures", "", FolderType.PICTURES),
        FolderItem("Movies", "", FolderType.MOVIES),
        FolderItem("Music", "", FolderType.MUSIC),
        FolderItem("Android", "", FolderType.ANDROID),
        FolderItem("Twinleaf", "", FolderType.DEFAULT)
    )

    private fun sampleTools(): List<ToolItem> = listOf(
        ToolItem("Apps", Color.parseColor("#1F3D32"), Color.parseColor("#66D9A6"), R.drawable.ic_tool_apps),
        ToolItem("Terminal", Color.parseColor("#173842"), Color.parseColor("#4DD0E1"), R.drawable.ic_tool_terminal),
        ToolItem("Scripts", Color.parseColor("#3D311B"), Color.parseColor("#FFCA28"), R.drawable.ic_tool_scripts),
        ToolItem("Recycle bin", Color.parseColor("#422427"), Color.parseColor("#FF8A80"), R.drawable.ic_tool_recycle),
        ToolItem("Signing keys", Color.parseColor("#2A2146"), Color.parseColor("#B39DDB"), R.drawable.ic_tool_key),
        ToolItem("Bookmarks", Color.parseColor("#3D2133"), Color.parseColor("#F48FB1"), R.drawable.ic_tool_bookmark)
    )
}
