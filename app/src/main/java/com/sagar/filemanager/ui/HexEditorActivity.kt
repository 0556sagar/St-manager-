package com.sagar.filemanager.ui

import android.graphics.Typeface
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import kotlin.math.log2

class HexEditorActivity : AppCompatActivity() {

    private lateinit var targetFile: File
    private lateinit var contentView: TextView
    private lateinit var offsetView: TextView
    private var currentOffset: Long = 0L
    private val pageSize = 512
    private val undoStack = ArrayDeque<Pair<Long, Byte>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra("path") ?: return finish()
        targetFile = File(path)
        if (!targetFile.exists()) return finish()

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(16, 16, 16, 16) }
        offsetView = TextView(this).apply { typeface = Typeface.MONOSPACE }
        contentView = TextView(this).apply { typeface = Typeface.MONOSPACE; setTextIsSelectable(true) }

        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val btnPrev = Button(this).apply { text = "Prev"; setOnClickListener { movePage(-pageSize) } }
        val btnNext = Button(this).apply { text = "Next"; setOnClickListener { movePage(pageSize) } }
        val btnGoto = Button(this).apply { text = "Go"; setOnClickListener { promptGoto() } }
        val btnInfo = Button(this).apply { text = "Hashes"; setOnClickListener { showHashesAndEntropy() } }
        controls.addView(btnPrev); controls.addView(btnNext); controls.addView(btnGoto); controls.addView(btnInfo)

        val controls2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val btnSearch = Button(this).apply { text = "Search"; setOnClickListener { promptSearch() } }
        val btnStrings = Button(this).apply { text = "Strings"; setOnClickListener { showStrings() } }
        val btnEdit = Button(this).apply { text = "Edit Byte"; setOnClickListener { promptEditByte() } }
        val btnUndo = Button(this).apply { text = "Undo"; setOnClickListener { undoLastEdit() } }
        controls2.addView(btnSearch); controls2.addView(btnStrings); controls2.addView(btnEdit); controls2.addView(btnUndo)

        root.addView(offsetView)
        root.addView(controls)
        root.addView(controls2)
        root.addView(ScrollView(this).apply { addView(contentView) }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        setContentView(root)
        title = targetFile.name
        loadPage()
    }

    private fun movePage(delta: Int) {
        val next = (currentOffset + delta).coerceAtLeast(0L)
        if (next < targetFile.length()) {
            currentOffset = next
            loadPage()
        }
    }

    private fun loadPage() {
        lifecycleScope.launch {
            val dump = withContext(Dispatchers.IO) {
                runCatching {
                    RandomAccessFile(targetFile, "r").use { raf ->
                        raf.seek(currentOffset)
                        val buf = ByteArray(pageSize)
                        val read = raf.read(buf).coerceAtLeast(0)
                        formatHexDump(buf, read, currentOffset)
                    }
                }.getOrElse { "Error reading file: ${it.message}" }
            }
            offsetView.text = "Offset: 0x${currentOffset.toString(16).uppercase()} / Size: ${targetFile.length()} bytes"
            contentView.text = dump
        }
    }

    private fun formatHexDump(buf: ByteArray, len: Int, base: Long): String {
        val sb = StringBuilder()
        var i = 0
        while (i < len) {
            sb.append(String.format("%08X  ", base + i))
            val ascii = StringBuilder()
            for (j in 0 until 16) {
                if (i + j < len) {
                    val b = buf[i + j].toInt() and 0xFF
                    sb.append(String.format("%02X ", b))
                    ascii.append(if (b in 32..126) b.toChar() else '.')
                } else {
                    sb.append("   ")
                }
            }
            sb.append(" |").append(ascii).append("|\n")
            i += 16
        }
        return sb.toString()
    }

    private fun promptGoto() {
        val input = EditText(this).apply { hint = "Offset (decimal or 0xHEX)" }
        AlertDialog.Builder(this).setTitle("Go to offset").setView(input)
            .setPositiveButton("Go") { _, _ ->
                val raw = input.text.toString().trim()
                val off = if (raw.startsWith("0x", true)) raw.substring(2).toLongOrNull(16) else raw.toLongOrNull()
                if (off != null && off in 0L until targetFile.length()) {
                    currentOffset = off
                    loadPage()
                }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun promptSearch() {
        val input = EditText(this).apply { hint = "ASCII text to find" }
        AlertDialog.Builder(this).setTitle("Search").setView(input)
            .setPositiveButton("Find") { _, _ ->
                val needle = input.text.toString().toByteArray(Charsets.UTF_8)
                if (needle.isEmpty()) return@setPositiveButton
                lifecycleScope.launch {
                    val found = withContext(Dispatchers.IO) { findBytes(needle, currentOffset + 1) }
                    if (found >= 0) {
                        currentOffset = found
                        loadPage()
                    } else {
                        Toast.makeText(this@HexEditorActivity, "Not found", Toast.LENGTH_SHORT).show()
                    }
                }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun findBytes(needle: ByteArray, start: Long): Long {
        RandomAccessFile(targetFile, "r").use { raf ->
            var pos = start
            val buf = ByteArray(4096)
            while (pos < raf.length()) {
                raf.seek(pos)
                val read = raf.read(buf)
                if (read <= 0) break
                for (i in 0..(read - needle.size)) {
                    var ok = true
                    for (j in needle.indices) if (buf[i + j] != needle[j]) { ok = false; break }
                    if (ok) return pos + i
                }
                pos += (read - needle.size).coerceAtLeast(1)
            }
        }
        return -1L
    }

    private fun promptEditByte() {
        val input = EditText(this).apply { hint = "0xOFFSET:0xBYTE (e.g. 0x10:0xFF)" }
        AlertDialog.Builder(this).setTitle("Edit byte (auto backup)").setView(input)
            .setPositiveButton("Write") { _, _ ->
                val parts = input.text.toString().trim().split(":")
                if (parts.size != 2) return@setPositiveButton
                val off = parts[0].removePrefix("0x").toLongOrNull(16) ?: return@setPositiveButton
                val newVal = parts[1].removePrefix("0x").toIntOrNull(16)?.toByte() ?: return@setPositiveButton
                lifecycleScope.launch(Dispatchers.IO) {
                    val bak = File(targetFile.parentFile, "${targetFile.name}.bak")
                    if (!bak.exists()) targetFile.copyTo(bak)
                    RandomAccessFile(targetFile, "rw").use { raf ->
                        raf.seek(off)
                        undoStack.addLast(off to raf.readByte())
                        raf.seek(off)
                        raf.writeByte(newVal.toInt())
                    }
                    withContext(Dispatchers.Main) { loadPage() }
                }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun undoLastEdit() {
        val last = undoStack.removeLastOrNull() ?: return
        lifecycleScope.launch(Dispatchers.IO) {
            RandomAccessFile(targetFile, "rw").use { raf ->
                raf.seek(last.first)
                raf.writeByte(last.second.toInt())
            }
            withContext(Dispatchers.Main) { loadPage() }
        }
    }

    private fun showStrings() {
        lifecycleScope.launch {
            val text = withContext(Dispatchers.IO) {
                val sb = StringBuilder()
                val cur = StringBuilder()
                FileInputStream(targetFile).use { fis ->
                    val buf = ByteArray(4096)
                    var read: Int
                    while (fis.read(buf).also { read = it } > 0 && sb.length < 16000) {
                        for (i in 0 until read) {
                            val c = buf[i].toInt() and 0xFF
                            if (c in 32..126) cur.append(c.toChar()) else {
                                if (cur.length >= 4) sb.append(cur).append('\n')
                                cur.clear()
                            }
                        }
                    }
                }
                sb.toString().ifEmpty { "No printable ASCII strings found." }
            }
            AlertDialog.Builder(this@HexEditorActivity).setTitle("Strings").setMessage(text).setPositiveButton("OK", null).show()
        }
    }

    private fun showHashesAndEntropy() {
        lifecycleScope.launch {
            val info = withContext(Dispatchers.IO) {
                val md5 = MessageDigest.getInstance("MD5")
                val sha1 = MessageDigest.getInstance("SHA-1")
                val sha256 = MessageDigest.getInstance("SHA-256")
                val counts = LongArray(256)
                var total = 0L
                FileInputStream(targetFile).use { fis ->
                    val buf = ByteArray(8192)
                    var read: Int
                    while (fis.read(buf).also { read = it } > 0) {
                        md5.update(buf, 0, read)
                        sha1.update(buf, 0, read)
                        sha256.update(buf, 0, read)
                        for (i in 0 until read) counts[buf[i].toInt() and 0xFF]++
                        total += read
                    }
                }
                var entropy = 0.0
                if (total > 0) {
                    for (c in counts) if (c > 0) {
                        val p = c.toDouble() / total
                        entropy -= p * log2(p)
                    }
                }
                fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
                "Entropy: ${"%.4f".format(entropy)} / 8.0\n\nMD5:\n${md5.digest().hex()}\n\nSHA-1:\n${sha1.digest().hex()}\n\nSHA-256:\n${sha256.digest().hex()}"
            }
            AlertDialog.Builder(this@HexEditorActivity).setTitle("Hashes & Entropy").setMessage(info).setPositiveButton("OK", null).show()
        }
    }
}
