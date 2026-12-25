package com.sagar.filemanager.ui

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.sagar.filemanager.core.RootHelper
import kotlinx.coroutines.launch

class LogcatActivity : AppCompatActivity() {

    private lateinit var logView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Logcat (Root)"

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(12, 12, 12, 12) }
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bar.addView(Button(this).apply { text = "Refresh"; setOnClickListener { loadLogs() } })
        bar.addView(Button(this).apply { text = "Clear"; setOnClickListener { clearLogs() } })

        logView = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 11f
            setBackgroundColor(Color.parseColor("#111111"))
            setTextColor(Color.parseColor("#E0E0E0"))
            setPadding(12, 12, 12, 12)
            setTextIsSelectable(true)
            text = "Loading logcat..."
        }

        root.addView(bar)
        root.addView(ScrollView(this).apply { addView(logView) }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        setContentView(root)
        loadLogs()
    }

    private fun loadLogs() {
        lifecycleScope.launch {
            val (ok, out) = RootHelper.runCommand("logcat -d -t 250")
            logView.text = if (ok) out else "Root required or logcat failed:\n$out"
        }
    }

    private fun clearLogs() {
        lifecycleScope.launch {
            RootHelper.runCommand("logcat -c")
            logView.text = "(Logcat cleared)"
        }
    }
}
