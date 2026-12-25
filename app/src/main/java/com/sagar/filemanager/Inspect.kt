package com.sagar.filemanager

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Typeface
import android.os.Bundle
import android.os.Environment
import android.text.Editable
import android.text.TextWatcher
import android.widget.*
import jadx.api.JadxArgs
import jadx.api.JadxDecompiler
import jadx.api.ResourceFile
import jadx.core.xmlgen.ResContainer
import java.io.File

/** APK / DEX / ARSC: decompiled classes and decoded resources. Anything else: ELF info and hex. */
class InspectActivity : Activity() {
    private var jadx: JadxDecompiler? = null
    private var closed = false
    private lateinit var source: String
    private lateinit var content: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        source = intent.getStringExtra("path") ?: return finish()
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; fitsSystemWindows = true }
        setContentView(content)
        val type = source.substringAfterLast('.').lowercase()
        if (type in setOf("apk", "dex", "arsc", "class", "jar")) decompiler() else binary()
    }

    override fun onDestroy() {
        closed = true
        jadx?.close()
        super.onDestroy()
    }

    private fun <T> task(work: () -> T, done: (T) -> Unit) {
        val busy = AlertDialog.Builder(this).setMessage("Working...").setCancelable(false).show()
        Thread {
            val result = runCatching(work)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                busy.dismiss()
                result.onSuccess(done).onFailure { message("Error", it.toString()) }
            }
        }.start()
    }

    private fun message(title: String, text: String) {
        val view = TextView(this).apply {
            this.text = if (text.length > 200_000) text.take(200_000) + "\n... (cut; use Export all)" else text
            typeface = Typeface.MONOSPACE
            textSize = 11f
            setTextIsSelectable(true)
            setPadding(16, 16, 16, 16)
        }
        AlertDialog.Builder(this).setTitle(title).setView(ScrollView(this).apply { addView(view) })
            .setPositiveButton("Close", null).show()
    }

    private fun button(row: LinearLayout, label: String, action: () -> Unit) {
        val b = Button(this).apply { text = label; isAllCaps = false; setOnClickListener { action() } }
        row.addView(b, LinearLayout.LayoutParams(0, -2, 1f))
    }

    private fun decompiler() {
        task({
            val args = JadxArgs()
            args.inputFiles.add(Files.local(source, cacheDir))
            args.outDir = File(Environment.getExternalStorageDirectory(), "SagarFiles/" + File(source).name + "_src")
            args.threadsCount = 2
            val decompiler = JadxDecompiler(args)
            decompiler.load()
            if (closed) decompiler.close() else jadx = decompiler
            val classes = decompiler.classes.map { item -> item.fullName to { item.code } }
            val resources = decompiler.resources.map { res -> res.deobfName to { resourceText(res) } }
            classes + resources
        }) { items -> show(items) }
    }

    private fun resourceText(res: ResourceFile): String {
        val found = StringBuilder()
        fun walk(c: ResContainer) {
            if (c.dataType == ResContainer.DataType.TEXT) found.append(c.text.codeStr).append('\n')
            c.subFiles.forEach {
                found.append("\n=== ").append(it.name).append(" ===\n")
                walk(it)
            }
        }
        walk(res.loadContent())
        return found.toString().ifBlank { "Binary resource. Extract the APK and open it in the hex viewer." }
    }

    private fun show(items: List<Pair<String, () -> String>>) {
        val row = LinearLayout(this)
        button(row, "Export all") {
            task({ jadx?.save() }) { message("Saved", "Output is in the SagarFiles folder on shared storage.") }
        }
        content.addView(row)
        val search = EditText(this).apply { hint = "Search class or resource"; setSingleLine() }
        val list = ListView(this)
        var shown = items
        fun filter(query: String) {
            shown = items.filter { it.first.contains(query, ignoreCase = true) }
            list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, shown.map { it.first })
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = filter(s.toString())
            override fun afterTextChanged(s: Editable?) {}
        })
        list.setOnItemClickListener { _, _, position, _ ->
            val (name, load) = shown[position]
            task(load) { message(name, it) }
        }
        content.addView(search)
        content.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        filter("")
    }

    private fun binary() {
        var page = 0L
        val view = TextView(this).apply { typeface = Typeface.MONOSPACE; textSize = 10f; setTextIsSelectable(true) }
        val scroll = ScrollView(this)
        fun load(target: Long) {
            task({ Files.page(source, target) }) { bytes ->
                if (bytes.isEmpty() && target > 0) return@task
                page = target
                view.text = hex(bytes, target * Files.PAGE)
                scroll.scrollTo(0, 0)
            }
        }
        val row = LinearLayout(this)
        button(row, "Prev") { if (page > 0) load(page - 1) }
        button(row, "Next") { load(page + 1) }
        button(row, "Go") { ask("Offset (hex)") { load(it.toLong(16) / Files.PAGE) } }
        button(row, "Patch") {
            ask("offset: bytes (hex), e.g. 1A0: 00 FF") { input ->
                val offset = input.substringBefore(':').trim().toLong(16)
                val digits = input.substringAfter(':').filter { !it.isWhitespace() }
                require(digits.isNotEmpty() && digits.length % 2 == 0) { "Enter full bytes" }
                val data = digits.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
                task({ Files.patch(source, offset, data) }) { load(page) }
            }
        }
        button(row, "Info") {
            task({ Elf.describe(Files.local(source, cacheDir)) }) { message("Info", it) }
        }
        content.addView(row)
        scroll.addView(view)
        content.addView(HorizontalScrollView(this).apply { addView(scroll) }, LinearLayout.LayoutParams(-1, 0, 1f))
        load(0)
    }

    private fun ask(title: String, ok: (String) -> Unit) {
        val input = EditText(this).apply { setSingleLine() }
        AlertDialog.Builder(this).setTitle(title).setView(input)
            .setPositiveButton("OK") { _, _ ->
                runCatching { ok(input.text.toString().trim()) }
                    .onFailure { Toast.makeText(this, "Invalid input: ${it.message}", Toast.LENGTH_LONG).show() }
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun hex(bytes: ByteArray, base: Long): String = buildString {
        for (start in bytes.indices step 8) {
            val line = bytes.copyOfRange(start, minOf(start + 8, bytes.size))
            append("%08X  ".format(base + start))
            append(line.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }.padEnd(24))
            append(' ')
            line.forEach { append(if (it in 32..126) it.toInt().toChar() else '.') }
            append('\n')
        }
    }
}
