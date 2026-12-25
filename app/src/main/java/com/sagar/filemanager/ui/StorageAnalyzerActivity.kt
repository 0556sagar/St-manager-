package com.sagar.filemanager.ui

import android.graphics.Typeface
import android.os.Bundle
import android.os.Environment
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.Locale

class StorageAnalyzerActivity : AppCompatActivity() {

    private lateinit var output: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Storage Analyzer"

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 16, 16, 16)
        }
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bar.addView(Button(this).apply { text = "Analyze"; setOnClickListener { runAnalysis() } })
        bar.addView(Button(this).apply { text = "Find Duplicates"; setOnClickListener { findDuplicates() } })

        output = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(8, 12, 8, 8)
            text = "Tap Analyze or Find Duplicates to scan internal storage."
        }

        root.addView(bar)
        root.addView(ScrollView(this).apply { addView(output) }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        setContentView(root)
    }

    private fun runAnalysis() {
        output.text = "Scanning storage..."
        lifecycleScope.launch {
            output.text = withContext(Dispatchers.IO) {
                val base = Environment.getExternalStorageDirectory()
                val dirSizes = mutableListOf<Pair<String, Long>>()
                val extSizes = mutableMapOf<String, Long>()
                val largeFiles = mutableListOf<File>()
                var totalBytes = 0L
                var fileCount = 0

                base.listFiles()?.forEach { child ->
                    var childSize = 0L
                    child.walkTopDown().onFail { _, _ -> }.forEach { f ->
                        if (f.isFile) {
                            val len = f.length()
                            childSize += len
                            totalBytes += len
                            fileCount++
                            val ext = f.extension.lowercase(Locale.ROOT).ifEmpty { "(no ext)" }
                            extSizes[ext] = (extSizes[ext] ?: 0L) + len
                            if (len >= 50L * 1024 * 1024) largeFiles.add(f)
                        }
                    }
                    dirSizes.add(child.name to childSize)
                }

                buildString {
                    appendLine("Total Files: $fileCount")
                    appendLine("Total Size : ${fmt(totalBytes)}")
                    appendLine("\nTop Folders:")
                    dirSizes.sortedByDescending { it.second }.take(15).forEach { (name, sz) ->
                        appendLine("  ${fmt(sz).padEnd(10)} $name")
                    }
                    appendLine("\nBy Extension (Top 12):")
                    extSizes.entries.sortedByDescending { it.value }.take(12).forEach { (ext, sz) ->
                        appendLine("  ${fmt(sz).padEnd(10)} .$ext")
                    }
                    appendLine("\nLarge Files (>= 50 MB):")
                    largeFiles.sortedByDescending { it.length() }.take(20).forEach { f ->
                        appendLine("  ${fmt(f.length()).padEnd(10)} ${f.absolutePath}")
                    }
                }
            }
        }
    }

    private fun findDuplicates() {
        output.text = "Scanning for duplicate files..."
        lifecycleScope.launch {
            output.text = withContext(Dispatchers.IO) {
                val base = Environment.getExternalStorageDirectory()
                val bySize = mutableMapOf<Long, MutableList<File>>()
                base.walkTopDown().onFail { _, _ -> }.forEach { f ->
                    if (f.isFile && f.length() > 1024) {
                        bySize.getOrPut(f.length()) { mutableListOf() }.add(f)
                    }
                }

                val dupGroups = mutableListOf<List<File>>()
                bySize.values.filter { it.size > 1 }.forEach { sameSize ->
                    val byHash = mutableMapOf<String, MutableList<File>>()
                    sameSize.forEach { f ->
                        val h = quickHash(f) ?: return@forEach
                        byHash.getOrPut(h) { mutableListOf() }.add(f)
                    }
                    byHash.values.filter { it.size > 1 }.forEach { dupGroups.add(it) }
                }

                if (dupGroups.isEmpty()) {
                    "No duplicate files found (> 1 KB)."
                } else {
                    buildString {
                        appendLine("Duplicate Groups Found: ${dupGroups.size}\n")
                        dupGroups.take(40).forEachIndexed { idx, group ->
                            appendLine("Group #${idx + 1} (${fmt(group.first().length())} each):")
                            group.forEach { appendLine("  - ${it.absolutePath}") }
                            appendLine()
                        }
                    }
                }
            }
        }
    }

    private fun quickHash(file: File): String? = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            var total = 0
            while (total < 1024 * 1024) {
                val r = input.read(buf)
                if (r <= 0) break
                md.update(buf, 0, r)
                total += r
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private fun fmt(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var v = bytes.toDouble()
        var i = -1
        while (v >= 1024 && i < units.lastIndex) { v /= 1024.0; i++ }
        return String.format(Locale.US, "%.1f %s", v, units[i])
    }
}
