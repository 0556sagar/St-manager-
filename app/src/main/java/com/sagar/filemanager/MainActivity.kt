package com.sagar.filemanager

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import java.io.File

class MainActivity : Activity() {

    private var sort = 0

    private inner class Pane(var path: String) {
        var items: List<Entry> = emptyList()
        val title = TextView(this@MainActivity).apply { setPadding(12, 8, 12, 8); textSize = 12f }
        val list = ListView(this@MainActivity)
    }

    private lateinit var panes: List<Pane>
    private var active = 0
    private val other: Pane get() = panes[1 - active]

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val home = Environment.getExternalStorageDirectory().path
        panes = listOf(Pane(home), Pane(home))

        val screen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
        }
        val bar = LinearLayout(this)
        fun button(label: String, action: (Button) -> Unit) {
            val b = Button(this).apply { text = label; isAllCaps = false }
            b.setOnClickListener { action(b) }
            bar.addView(b, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        button("Up") { up() }
        button("New") { ask("New folder", "") { name -> val dir = panes[active].path; run { Files.mkdir(dir, name) } } }
        button("Root: OFF") { toggleRoot(it) }
        button("Refresh") { refresh() }
        button("More") { Tools(this).menu() }
        screen.addView(bar)

        val row = LinearLayout(this)
        panes.forEachIndexed { index, pane ->
            val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            column.addView(pane.title)
            column.addView(pane.list, LinearLayout.LayoutParams(-1, 0, 1f))
            row.addView(column, LinearLayout.LayoutParams(0, -1, 1f))
            pane.list.setOnItemClickListener { _, _, position, _ ->
                select(index)
                val e = pane.items[position]
                if (e.isDir) open(pane, e.path) else openFile(e)
            }
            pane.list.setOnItemLongClickListener { _, _, position, _ ->
                select(index)
                menu(pane.items[position])
                true
            }
            pane.title.setOnClickListener { select(index) }
        }
        screen.addView(row, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(screen)
        select(0)
        askPermission()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun askPermission() {
        if (Build.VERSION.SDK_INT >= 30) {
            if (!Environment.isExternalStorageManager()) {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
                )
            }
        } else if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 1)
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        refresh()
    }

    private fun select(index: Int) {
        active = index
        panes.forEachIndexed { i, p -> p.title.setBackgroundColor(if (i == index) 0x553F51B5 else 0) }
    }

    internal fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    /** Runs file work off the UI thread and blocks input until it ends. */
    internal fun <T> task(work: () -> T, done: (T) -> Unit) {
        val busy = AlertDialog.Builder(this).setMessage("Working...").setCancelable(false).show()
        Thread {
            val result = runCatching(work)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                busy.dismiss()
                result.onSuccess(done).onFailure { toast(it.message ?: "Failed") }
            }
        }.start()
    }

    internal fun run(work: () -> Unit) = task(work) { refresh() }

    private fun show(pane: Pane) {
        val path = pane.path
        Thread {
            val result = runCatching { Files.list(path) }
            runOnUiThread {
                if (pane.path != path) return@runOnUiThread
                val found = result.getOrDefault(emptyList())
                pane.items = when (sort) {
                    1 -> found.sortedByDescending { it.size }
                    2 -> found.sortedByDescending { File(it.path).lastModified() }
                    3 -> found.sortedBy { it.name.substringAfterLast('.', "").lowercase() }
                    else -> found
                }.sortedBy { !it.isDir }
                pane.title.text = path
                val labels = pane.items.map {
                    when {
                        it.isDir -> "📁 ${it.name}"
                        it.size < 0 -> "📄 ${it.name}"
                        else -> "📄 ${it.name}\n${android.text.format.Formatter.formatShortFileSize(this, it.size)}"
                    }
                }
                pane.list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, labels)
                result.onFailure { toast(it.message ?: "Cannot open folder") }
            }
        }.start()
    }

    internal fun refresh() = panes.forEach { show(it) }

    private fun open(pane: Pane, path: String) {
        pane.path = path
        show(pane)
    }

    internal val currentDir: String get() = panes[active].path
    internal val otherDir: String get() = other.path
    internal val entries: List<Entry> get() = panes[active].items
    internal fun go(path: String) = open(panes[active], path)
    internal fun sortBy(mode: Int) {
        sort = mode
        refresh()
    }

    private fun up() {
        val pane = panes[active]
        val parent = File(pane.path).parent ?: return
        val home = Environment.getExternalStorageDirectory().path
        if (!Files.root && pane.path == home) toast("Turn root on to go above shared storage")
        else open(pane, parent)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val home = Environment.getExternalStorageDirectory().path
        if (panes[active].path == home || panes[active].path == "/") {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        } else up()
    }

    private fun toggleRoot(button: Button) {
        if (Files.root) {
            Files.root = false
            button.text = "Root: OFF"
            val home = Environment.getExternalStorageDirectory().path
            panes.forEach { it.path = home }
            refresh()
        } else task({ Files.hasRoot() }) { ok ->
            Files.root = ok
            button.text = if (ok) "Root: ON" else "Root: OFF"
            if (ok) refresh() else toast("Root access not available or denied")
        }
    }

    internal fun ask(title: String, initial: String, ok: (String) -> Unit) {
        val input = EditText(this).apply { setText(initial); setSingleLine() }
        AlertDialog.Builder(this).setTitle(title).setView(input)
            .setPositiveButton("OK") { _, _ -> ok(input.text.toString().trim()) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun menu(e: Entry) {
        val target = other.path
        val options = arrayOf("Copy to other panel", "Move to other panel", "Rename", "Delete", "Compress to ZIP", "Extract to other panel", "Inspect (decompile / hex)", "Permissions (root)", "Hash and compare")
        AlertDialog.Builder(this).setTitle(e.name).setItems(options) { _, which ->
            when (which) {
                0 -> run { Files.copy(e.path, target) }
                1 -> run { Files.move(e.path, target) }
                2 -> ask("Rename", e.name) { name -> run { Files.rename(e.path, name) } }
                3 -> Tools(this).delete(listOf(e))
                4 -> run { Files.zip(e.path) }
                5 -> run { Files.unzip(e.path, target) }
                6 -> if (e.isDir) toast("Choose a file") else inspect(e.path)
                7 -> ask("Mode, e.g. 644", "") { mode -> run { Files.chmod(e.path, mode) } }
                8 -> if (e.isDir) toast("Choose a file") else Tools(this).hash(e)
            }
        }.show()
    }

    private fun openFile(e: Entry) {
        when (e.name.substringAfterLast('.', "").lowercase()) {
            "apk" -> apk(e)
            "dex", "arsc", "class", "so", "bin", "dat", "img", "odex", "vdex", "oat" -> inspect(e.path)
            "zip", "jar" -> task({ Files.zipNames(e.path) }) { names ->
                AlertDialog.Builder(this).setTitle(e.name)
                    .setItems(names.toTypedArray(), null)
                    .setPositiveButton("Extract") { _, _ -> val t = other.path; run { Files.unzip(e.path, t) } }
                    .setNegativeButton("Close", null).show()
            }
            "txt", "xml", "json", "sh", "prop", "conf", "md", "java", "kt", "smali", "log" -> edit(e)
            else -> AlertDialog.Builder(this).setTitle(e.name)
                .setItems(arrayOf("Open as text", "Inspect (hex)")) { _, which -> if (which == 0) edit(e) else inspect(e.path) }
                .show()
        }
    }

    private fun edit(e: Entry) {
        task({
            val bytes = Files.read(e.path)
            val text = String(bytes)
            require(!text.contains('\u0000') && text.toByteArray().contentEquals(bytes)) { "Not a text file" }
            text
        }) { text ->
            val input = EditText(this).apply { setText(text); textSize = 12f; gravity = Gravity.TOP }
            val dialog = AlertDialog.Builder(this).setTitle(e.name).setView(input)
                .setPositiveButton("Save") { _, _ ->
                    val data = input.text.toString().toByteArray()
                    run { Files.write(e.path, data) }
                }
                .setNegativeButton("Close", null)
                .setNeutralButton("Find / Replace", null).create()
            dialog.setCanceledOnTouchOutside(false)
            dialog.show()
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { Tools(this).findReplace(input) }
        }
    }

    private fun inspect(path: String) {
        startActivity(Intent(this, InspectActivity::class.java).putExtra("path", path))
    }

    private fun apk(e: Entry) {
        val info = packageManager.getPackageArchiveInfo(e.path, PackageManager.GET_PERMISSIONS)
        if (info == null) {
            toast("Cannot read APK. Copy it to shared storage first.")
            return
        }
        val message = "Package: ${info.packageName}\nVersion: ${info.versionName}\n\nPermissions:\n" +
            (info.requestedPermissions?.joinToString("\n") ?: "None")
        AlertDialog.Builder(this).setTitle(e.name).setMessage(message)
            .setPositiveButton("Install") { _, _ -> install(e.path) }
            .setNeutralButton("Decompile") { _, _ -> inspect(e.path) }
            .setNegativeButton("Close", null).show()
    }

    private fun install(path: String) {
        if (!packageManager.canRequestPackageInstalls()) {
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            return
        }
        task({
            val installer = packageManager.packageInstaller
            val id = installer.createSession(
                PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            )
            installer.openSession(id).use { session ->
                val file = File(path)
                session.openWrite("base.apk", 0, file.length()).use { out ->
                    file.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val callback = PendingIntent.getActivity(this, id, Intent(this, MainActivity::class.java), flags)
                session.commit(callback.intentSender)
            }
        }) {}
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
            if (confirm != null) startActivity(confirm)
        } else if (status == PackageInstaller.STATUS_SUCCESS) {
            toast("Installed")
        } else if (status != -999) {
            toast(intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Install failed")
        }
    }
}
