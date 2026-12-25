package com.sagar.filemanager.ui

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.Spannable
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.sagar.filemanager.R
import com.sagar.filemanager.core.RootHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class ScriptEditorActivity : AppCompatActivity() {

    private lateinit var scriptFile: File
    private lateinit var editor: EditText
    private lateinit var outputView: TextView
    private val riskyPatterns = listOf("rm -rf", "rm -fr", "dd ", "mkfs", "fastboot flash", "flash_image", "reboot bootloader", ":(){")
    private val keywords = listOf("if", "then", "else", "elif", "fi", "for", "while", "do", "done", "case", "esac", "function", "return", "export", "echo", "exit", "local")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra("path") ?: return finish()
        scriptFile = File(path)
        if (!scriptFile.exists()) return finish()

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(16, 16, 16, 16) }
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bar.addView(Button(this).apply { text = "Save"; setOnClickListener { saveScript() } })
        bar.addView(Button(this).apply { text = "sh -n"; setOnClickListener { checkSyntax() } })
        bar.addView(Button(this).apply { text = "Run"; setOnClickListener { confirmAndRun() } })

        editor = EditText(this).apply {
            typeface = Typeface.MONOSPACE
            setHorizontallyScrolling(true)
            textSize = 13f
        }
        outputView = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            setBackgroundColor(Color.parseColor("#111111"))
            setTextColor(Color.parseColor("#A5D6A7"))
            setPadding(12, 12, 12, 12)
            textSize = 12f
        }

        root.addView(bar)
        root.addView(ScrollView(this).apply { addView(editor) }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.5f
        ))
        root.addView(ScrollView(this).apply { addView(outputView) }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        setContentView(root)
        title = scriptFile.name

        editor.setText(runCatching { scriptFile.readText() }.getOrElse { "" })
        highlightSyntax(editor.text)
        editor.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { if (s != null) highlightSyntax(s) }
        })
    }

    private fun highlightSyntax(editable: Editable) {
        editable.getSpans(0, editable.length, ForegroundColorSpan::class.java).forEach { editable.removeSpan(it) }
        val text = editable.toString()
        val lines = text.split("\n")
        var idx = 0
        for (line in lines) {
            val trimmed = line.trimStart()
            if (trimmed.startsWith("#")) {
                editable.setSpan(ForegroundColorSpan(Color.parseColor("#6A9955")), idx, idx + line.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else {
                keywords.forEach { kw ->
                    val regex = Regex("\\b$kw\\b")
                    regex.findAll(line).forEach { m ->
                        editable.setSpan(ForegroundColorSpan(Color.parseColor("#569CD6")), idx + m.range.first, idx + m.range.last + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
            }
            idx += line.length + 1
        }
    }

    private fun saveScript() {
        lifecycleScope.launch(Dispatchers.IO) {
            val bak = File(scriptFile.parentFile, "${scriptFile.name}.bak")
            if (!bak.exists()) scriptFile.copyTo(bak)
            scriptFile.writeText(editor.text.toString())
            withContext(Dispatchers.Main) {
                Toast.makeText(this@ScriptEditorActivity, "Saved (backup: ${bak.name})", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun checkSyntax() {
        lifecycleScope.launch {
            val out = withContext(Dispatchers.IO) {
                saveTmpAndRun(listOf("sh", "-n", scriptFile.absolutePath))
            }
            outputView.text = if (out.isBlank()) "Syntax OK (sh -n)" else out
        }
    }

    private fun confirmAndRun() {
        val code = editor.text.toString()
        val foundRisk = riskyPatterns.filter { code.contains(it, ignoreCase = true) }
        val msg = if (foundRisk.isNotEmpty()) {
            getString(R.string.risky_command_warning, foundRisk.joinToString(", ")) + "\n\n" + getString(R.string.confirm_run_script)
        } else {
            getString(R.string.confirm_run_script)
        }
        AlertDialog.Builder(this)
            .setTitle("Run ${scriptFile.name}")
            .setMessage(msg)
            .setPositiveButton("Run") { _, _ -> executeScript(false) }
            .setNeutralButton("Run as Root") { _, _ -> executeScript(true) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun executeScript(asRoot: Boolean) {
        saveScript()
        lifecycleScope.launch {
            val out = if (asRoot) {
                RootHelper.runCommand("sh '${scriptFile.absolutePath}'").second
            } else {
                withContext(Dispatchers.IO) { saveTmpAndRun(listOf("sh", scriptFile.absolutePath)) }
            }
            outputView.text = out.ifBlank { "(exit 0, no output)" }
        }
    }

    private fun saveTmpAndRun(cmd: List<String>): String {
        return runCatching {
            val p = ProcessBuilder(cmd).redirectErrorStream(true).start()
            val text = p.inputStream.bufferedReader().readText()
            p.waitFor()
            text
        }.getOrElse { "Error: ${it.message}" }
    }
}
