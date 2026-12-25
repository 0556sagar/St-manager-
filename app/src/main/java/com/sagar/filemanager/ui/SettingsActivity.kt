package com.sagar.filemanager.ui

import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.sagar.filemanager.R
import com.sagar.filemanager.SagarApp
import com.sagar.filemanager.core.PrefsManager

class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = SagarApp.instance.prefs
        title = getString(R.string.action_settings)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
        }

        val themeLabel = TextView(this).apply { text = "Theme" }
        val themes = arrayOf(
            PrefsManager.THEME_SYSTEM,
            PrefsManager.THEME_LIGHT,
            PrefsManager.THEME_DARK,
            PrefsManager.THEME_AMOLED
        )
        val themeSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@SettingsActivity, android.R.layout.simple_spinner_dropdown_item, themes)
            setSelection(themes.indexOf(prefs.themeMode).coerceAtLeast(0))
        }

        val langLabel = TextView(this).apply { text = "Language / भाषा" }
        val langs = arrayOf("en", "hi")
        val langSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@SettingsActivity, android.R.layout.simple_spinner_dropdown_item, arrayOf("English (en)", "हिन्दी (hi)"))
            setSelection(if (prefs.language == "hi") 1 else 0)
        }

        val showHiddenCheck = CheckBox(this).apply {
            text = "Show hidden files (dotfiles)"
            isChecked = prefs.showHidden
        }

        val pwdLabel = TextView(this).apply { text = "Server Password" }
        val pwdInput = EditText(this).apply {
            hint = "Leave empty for none"
            setText(prefs.serverPassword)
        }

        val portLabel = TextView(this).apply { text = "HTTP Server Port" }
        val portInput = EditText(this).apply {
            setText(prefs.serverPort.toString())
        }

        val saveBtn = Button(this).apply {
            text = getString(R.string.save)
            setOnClickListener {
                prefs.themeMode = themes[themeSpinner.selectedItemPosition]
                prefs.language = langs[langSpinner.selectedItemPosition]
                prefs.showHidden = showHiddenCheck.isChecked
                prefs.serverPassword = pwdInput.text.toString()
                prefs.serverPort = portInput.text.toString().toIntOrNull()?.coerceIn(1024, 65535) ?: 8080
                Toast.makeText(this@SettingsActivity, "Settings saved", Toast.LENGTH_SHORT).show()
                recreate()
            }
        }

        root.addView(themeLabel)
        root.addView(themeSpinner)
        root.addView(langLabel)
        root.addView(langSpinner)
        root.addView(showHiddenCheck)
        root.addView(pwdLabel)
        root.addView(pwdInput)
        root.addView(portLabel)
        root.addView(portInput)
        root.addView(saveBtn)
        setContentView(root)
    }
}
