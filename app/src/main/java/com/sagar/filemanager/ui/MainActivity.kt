package com.sagar.filemanager.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.sagar.filemanager.R
import com.sagar.filemanager.SagarApp
import com.sagar.filemanager.core.ArchiveManager
import com.sagar.filemanager.core.FileKind
import com.sagar.filemanager.core.HistoryManager
import com.sagar.filemanager.core.MagicDetector
import com.sagar.filemanager.core.RootHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : AppCompatActivity() {

    private val history = HistoryManager()
    private lateinit var adapter: FileBrowserAdapter
    private lateinit var recycler: RecyclerView
    private var currentDir: File = Environment.getExternalStorageDirectory()

    override fun attachBaseContext(newBase: Context) {
        val prefs = SagarApp.instance.prefs
        super.attachBaseContext(prefs.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (SagarApp.instance.prefs.themeMode == "amoled") {
            setTheme(R.style.Theme_SagarFileManager_Amoled)
        }

        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val toolbar = androidx.appcompat.widget.Toolbar(this).apply {
            title = getString(R.string.app_name)
            overflowIcon = androidx.core.content.ContextCompat.getDrawable(this@MainActivity, android.R.drawable.ic_menu_more)
            menu.add(0, 1, 0, R.string.nav_back)
            menu.add(0, 2, 1, R.string.nav_up)
            menu.add(0, 3, 2, R.string.action_server)
            menu.add(0, 4, 3, R.string.action_storage)
            menu.add(0, 5, 4, R.string.action_apps)
            menu.add(0, 6, 5, R.string.action_logcat)
            menu.add(0, 7, 6, R.string.action_settings)
            menu.add(0, 8, 7, R.string.action_new_folder)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    1 -> history.goBack()?.let { loadDir(File(it), false) }
                    2 -> currentDir.parentFile?.let { loadDir(it) }
                    3 -> startActivity(Intent(this@MainActivity, ServerActivity::class.java))
                    4 -> startActivity(Intent(this@MainActivity, StorageAnalyzerActivity::class.java))
                    5 -> startActivity(Intent(this@MainActivity, AppAnalyzerActivity::class.java))
                    6 -> startActivity(Intent(this@MainActivity, LogcatActivity::class.java))
                    7 -> startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
                    8 -> promptNewFolder()
                }
                true
            }
        }
        recycler = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
        }
        adapter = FileBrowserAdapter(
            onClick = { file -> openFile(file) },
            onLongClick = { file -> showFileActions(file) }
        )
        recycler.adapter = adapter
        rootLayout.addView(toolbar)
        rootLayout.addView(recycler, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        setContentView(rootLayout)

        requestStoragePermission()
        loadDir(currentDir)
    }

    private fun requestStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            try {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        }
    }

    private fun loadDir(dir: File, recordHistory: Boolean = true) {
        lifecycleScope.launch {
            val files = withContext(Dispatchers.IO) {
                val showHidden = SagarApp.instance.prefs.showHidden
                dir.listFiles()
                    ?.filter { showHidden || !it.name.startsWith(".") }
                    ?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
                    ?: emptyList()
            }
            currentDir = dir
            if (recordHistory) history.visit(dir.absolutePath)
            title = dir.absolutePath
            adapter.submitList(files)
        }
    }

    private fun openFile(file: File) {
        if (file.isDirectory) {
            loadDir(file)
            return
        }
        val path = file.absolutePath
        when (MagicDetector.detect(file)) {
            FileKind.ELF -> startActivity(Intent(this, ElfViewerActivity::class.java).putExtra("path", path))
            FileKind.APK_ZIP -> startActivity(Intent(this, ApkAnalyzerActivity::class.java).putExtra("path", path))
            FileKind.ARCHIVE -> promptExtract(file)
            FileKind.BOOT_IMG -> startActivity(Intent(this, BootImgViewerActivity::class.java).putExtra("path", path))
            FileKind.SQLITE -> startActivity(Intent(this, SqliteViewerActivity::class.java).putExtra("path", path))
            FileKind.IMAGE, FileKind.AUDIO, FileKind.VIDEO, FileKind.PDF, FileKind.FONT ->
                startActivity(Intent(this, MediaViewerActivity::class.java).putExtra("path", path))
            FileKind.SCRIPT -> startActivity(Intent(this, ScriptEditorActivity::class.java).putExtra("path", path))
            FileKind.JSON, FileKind.XML, FileKind.HTML, FileKind.MARKDOWN, FileKind.TEXT ->
                startActivity(Intent(this, TreeTextViewerActivity::class.java).putExtra("path", path))
            else -> startActivity(Intent(this, HexEditorActivity::class.java).putExtra("path", path))
        }
    }

    private fun showFileActions(file: File) {
        val options = arrayOf(
            getString(R.string.action_hex),
            getString(R.string.action_script),
            getString(R.string.action_create_archive),
            getString(R.string.action_permissions),
            getString(R.string.action_delete)
        )
        AlertDialog.Builder(this)
            .setTitle(file.name)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> startActivity(Intent(this, HexEditorActivity::class.java).putExtra("path", file.absolutePath))
                    1 -> startActivity(Intent(this, ScriptEditorActivity::class.java).putExtra("path", file.absolutePath))
                    2 -> promptCreateZip(file)
                    3 -> promptPermissions(file)
                    4 -> confirmDelete(file)
                }
            }.show()
    }

    private fun promptNewFolder() {
        val input = EditText(this)
        AlertDialog.Builder(this)
            .setTitle(R.string.action_new_folder)
            .setView(input)
            .setPositiveButton(R.string.ok) { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    File(currentDir, name).mkdirs()
                    loadDir(currentDir, false)
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun promptExtract(file: File) {
        val outDir = File(file.parentFile, file.nameWithoutExtension)
        AlertDialog.Builder(this)
            .setTitle(R.string.action_extract)
            .setMessage("Extract to ${outDir.absolutePath}?")
            .setPositiveButton(R.string.ok) { _, _ ->
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) { ArchiveManager.extract(file, outDir) }
                    Toast.makeText(this@MainActivity, "Extracted to ${outDir.name}", Toast.LENGTH_SHORT).show()
                    loadDir(currentDir, false)
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun promptCreateZip(file: File) {
        val input = EditText(this)
        AlertDialog.Builder(this)
            .setTitle("Password (optional)")
            .setView(input)
            .setPositiveButton(R.string.ok) { _, _ ->
                val pw = input.text.toString().ifEmpty { null }
                val outFile = File(file.parentFile, "${file.name}.zip")
                lifecycleScope.launch {
                    val res = withContext(Dispatchers.IO) { ArchiveManager.createZip(listOf(file), outFile, pw) }
                    Toast.makeText(this@MainActivity, if (res.isSuccess) "Created" else "Error: ${res.exceptionOrNull()?.message}", Toast.LENGTH_SHORT).show()
                    loadDir(currentDir, false)
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun promptPermissions(file: File) {
        lifecycleScope.launch {
            val input = EditText(this@MainActivity).apply {
                hint = "e.g. 0755 root:root"
            }
            AlertDialog.Builder(this@MainActivity)
                .setTitle(R.string.action_permissions)
                .setView(input)
                .setPositiveButton(R.string.ok) { _, _ ->
                    val parts = input.text.toString().trim().split(Regex("\\s+"))
                    lifecycleScope.launch {
                        withContext(Dispatchers.IO) {
                            if (parts.isNotEmpty() && parts[0].isNotEmpty())
                                RootHelper.chmod(file.absolutePath, parts[0])
                            if (parts.size > 1) {
                                val ownerGroup = parts[1].split(":")
                                val owner = ownerGroup[0]
                                val group = ownerGroup.getOrElse(1) { owner }
                                RootHelper.chown(file.absolutePath, owner, group)
                            }
                        }
                        Toast.makeText(this@MainActivity, "Updated", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }

    private fun confirmDelete(file: File) {
        AlertDialog.Builder(this)
            .setTitle(R.string.action_delete)
            .setMessage("Delete ${file.name}?")
            .setPositiveButton(R.string.ok) { _, _ ->
                if (file.isDirectory) file.deleteRecursively() else file.delete()
                loadDir(currentDir, false)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
