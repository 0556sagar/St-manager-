package com.sagar.filemanager

import android.app.AlertDialog
import android.content.Context
import android.os.Environment
import android.widget.EditText
import android.widget.LinearLayout
import java.io.File
import java.security.MessageDigest

/** "More" menu: multi-select, search, sort, bookmarks, recycle bin, app backup, hash, find/replace. */
class Tools(private val app: MainActivity) {
    private val base = File(Environment.getExternalStorageDirectory(), "SagarFiles")
    private val bin = File(base, ".recycle")

    private fun pick(title: String, items: List<String>, action: (Int) -> Unit) {
        if (items.isEmpty()) return app.toast("Nothing here")
        AlertDialog.Builder(app).setTitle(title)
            .setItems(items.toTypedArray()) { _, i -> action(i) }
            .setNegativeButton("Close", null).show()
    }

    fun menu() {
        val options = listOf(
            "Select multiple", "New file", "Search", "Sort", "Bookmark this folder",
            "Bookmarks", "Recycle bin", "Back up an installed app"
        )
        pick("More", options) {
            when (it) {
                0 -> multiple()
                1 -> app.ask("New file", "") { name -> val dir = app.currentDir; app.run { Files.newFile(dir, name) } }
                2 -> search()
                3 -> pick("Sort by", listOf("Name", "Size", "Date", "Type")) { mode -> app.sortBy(mode) }
                4 -> bookmark()
                5 -> bookmarks()
                6 -> if (bin.isDirectory) app.go(bin.path) else app.toast("Recycle bin is empty")
                7 -> apps()
            }
        }
    }

    private fun multiple() {
        val all = app.entries
        if (all.isEmpty()) return app.toast("Nothing here")
        val checked = BooleanArray(all.size)
        AlertDialog.Builder(app).setTitle("Select")
            .setMultiChoiceItems(all.map { it.name }.toTypedArray(), checked) { _, i, on -> checked[i] = on }
            .setPositiveButton("Next") { _, _ -> actions(all.filterIndexed { i, _ -> checked[i] }) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun actions(selected: List<Entry>) {
        if (selected.isEmpty()) return
        val target = app.otherDir
        pick("${selected.size} selected", listOf("Copy to other panel", "Move to other panel", "Delete", "Batch rename")) {
            when (it) {
                0 -> app.run { selected.forEach { e -> Files.copy(e.path, target) } }
                1 -> app.run { selected.forEach { e -> Files.move(e.path, target) } }
                2 -> delete(selected)
                3 -> app.ask("New base name", "file") { name ->
                    app.run {
                        selected.forEachIndexed { i, e ->
                            val ext = if (e.isDir) "" else File(e.path).extension
                            Files.rename(e.path, "${name}_${i + 1}" + if (ext.isEmpty()) "" else ".$ext")
                        }
                    }
                }
            }
        }
    }

    fun delete(items: List<Entry>) {
        val inBin = items.all { it.path.startsWith(bin.path) }
        val dialog = AlertDialog.Builder(app).setMessage("Delete ${items.size} item(s)?")
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Delete permanently") { _, _ -> app.run { items.forEach { Files.delete(it.path) } } }
        if (!inBin) dialog.setPositiveButton("Recycle bin") { _, _ ->
            app.run { items.forEach { Files.recycle(it.path, bin.path) } }
        }
        dialog.show()
    }

    private fun search() {
        val dir = app.currentDir
        app.ask("Search in this folder", "") { query ->
            if (query.isEmpty()) return@ask
            pick("Search by", listOf("File name", "Text inside files")) { mode ->
                app.task({ Files.search(dir, query, mode == 1) }) { found ->
                    pick("${found.size} result(s)", found) { i -> app.go(File(found[i]).parent ?: dir) }
                }
            }
        }
    }

    private val prefs get() = app.getSharedPreferences("app", Context.MODE_PRIVATE)
    private fun saved() = prefs.getStringSet("bookmarks", emptySet()).orEmpty()

    private fun bookmark() {
        prefs.edit().putStringSet("bookmarks", saved() + app.currentDir).apply()
        app.toast("Bookmarked")
    }

    private fun bookmarks() {
        val list = saved().sorted()
        pick("Bookmarks", list) { i ->
            pick(list[i], listOf("Open", "Remove")) {
                if (it == 0) app.go(list[i])
                else prefs.edit().putStringSet("bookmarks", saved() - list[i]).apply()
            }
        }
    }

    private fun apps() {
        val manager = app.packageManager
        app.task({
            manager.getInstalledApplications(0)
                .filter { it.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM == 0 }
                .map { manager.getApplicationLabel(it).toString() to it }
                .sortedBy { it.first.lowercase() }
        }) { list ->
            pick("Installed apps", list.map { "${it.first}\n${it.second.packageName}" }) { i ->
                val info = list[i].second
                app.run {
                    val dir = File(base, "apks/${info.packageName}")
                    dir.mkdirs()
                    val parts = listOf(info.sourceDir) + info.splitSourceDirs.orEmpty()
                    parts.forEach { File(it).copyTo(File(dir, File(it).name), overwrite = true) }
                }
                app.toast("Saving to SagarFiles/apks")
            }
        }
    }

    fun hash(e: Entry) {
        val twin = File(app.otherDir, e.name)
        fun digest(file: File, type: String): String {
            val md = MessageDigest.getInstance(type)
            file.inputStream().use { input ->
                val buffer = ByteArray(65536)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    md.update(buffer, 0, n)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it.toInt() and 0xFF) }
        }
        app.task({
            val file = Files.local(e.path, app.cacheDir)
            var text = "MD5:\n${digest(file, "MD5")}\n\nSHA-256:\n${digest(file, "SHA-256")}"
            if (twin.path != e.path && twin.isFile && twin.canRead()) {
                val same = digest(twin, "SHA-256") == digest(file, "SHA-256")
                text += "\n\nOther panel file with this name: " + if (same) "identical" else "different"
            }
            text
        }) { AlertDialog.Builder(app).setTitle(e.name).setMessage(it).setPositiveButton("Close", null).show() }
    }

    fun findReplace(editor: EditText) {
        val find = EditText(app).apply { hint = "Find" }
        val replace = EditText(app).apply { hint = "Replace with" }
        val box = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            addView(find)
            addView(replace)
        }
        AlertDialog.Builder(app).setView(box)
            .setPositiveButton("Find next") { _, _ ->
                val word = find.text.toString()
                val text = editor.text.toString()
                var at = text.indexOf(word, editor.selectionEnd, ignoreCase = true)
                if (at < 0) at = text.indexOf(word, ignoreCase = true)
                if (at >= 0 && word.isNotEmpty()) {
                    editor.requestFocus()
                    editor.setSelection(at, at + word.length)
                } else app.toast("Not found")
            }
            .setNeutralButton("Replace all") { _, _ ->
                val word = find.text.toString()
                if (word.isNotEmpty()) editor.setText(editor.text.toString().replace(word, replace.text.toString()))
            }
            .setNegativeButton("Close", null).show()
    }
}
