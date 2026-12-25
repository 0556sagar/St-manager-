package com.sagar.filemanager.ui

import android.graphics.Typeface
import android.os.Bundle
import android.webkit.WebView
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.sagar.filemanager.core.FileKind
import com.sagar.filemanager.core.MagicDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.commonmark.parser.Parser
import org.commonmark.renderer.html.HtmlRenderer
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class TreeTextViewerActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra("path") ?: return finish()
        val file = File(path)
        if (!file.exists()) return finish()
        title = file.name

        val kind = MagicDetector.detect(file)
        if (kind == FileKind.HTML || kind == FileKind.MARKDOWN) {
            showWebView(file, kind == FileKind.MARKDOWN)
        } else {
            showFormattedText(file, kind)
        }
    }

    private fun showWebView(file: File, isMarkdown: Boolean) {
        val web = WebView(this)
        setContentView(web)
        lifecycleScope.launch {
            val html = withContext(Dispatchers.IO) {
                val raw = readSafe(file)
                if (isMarkdown) {
                    val parser = Parser.builder().build()
                    val doc = parser.parse(raw)
                    val body = HtmlRenderer.builder().build().render(doc)
                    "<html><body style='font-family:sans-serif;padding:12px;'>$body</body></html>"
                } else raw
            }
            web.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
        }
    }

    private fun showFormattedText(file: File, kind: FileKind) {
        val tv = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            setPadding(20, 20, 20, 20)
            setTextIsSelectable(true)
            text = "Loading..."
        }
        setContentView(ScrollView(this).apply { addView(tv) })

        lifecycleScope.launch {
            tv.text = withContext(Dispatchers.IO) {
                val raw = readSafe(file)
                when (kind) {
                    FileKind.JSON -> prettyJson(raw)
                    else -> raw
                }
            }
        }
    }

    private fun prettyJson(raw: String): String {
        val trimmed = raw.trim()
        return runCatching {
            when {
                trimmed.startsWith("{") -> JSONObject(trimmed).toString(2)
                trimmed.startsWith("[") -> JSONArray(trimmed).toString(2)
                else -> raw
            }
        }.getOrDefault(raw)
    }

    private fun readSafe(file: File): String {
        val max = 512 * 1024
        return runCatching {
            file.inputStream().use { input ->
                val buf = ByteArray(file.length().coerceAtMost(max.toLong()).toInt())
                val read = input.read(buf)
                val text = if (read > 0) String(buf, 0, read, Charsets.UTF_8) else ""
                if (file.length() > max) "$text\n\n... [truncated at 512 KB]" else text
            }
        }.getOrElse { "Error reading file: ${it.message}" }
    }
}
