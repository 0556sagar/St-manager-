package com.sagar.filemanager.core

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

class PrefsManager(context: Context) {

    private val prefs = context.getSharedPreferences("sagar_prefs", Context.MODE_PRIVATE)

    var themeMode: String
        get() = prefs.getString("theme_mode", THEME_SYSTEM) ?: THEME_SYSTEM
        set(value) {
            prefs.edit().putString("theme_mode", value).apply()
            applyTheme()
        }

    var language: String
        get() = prefs.getString("language", "en") ?: "en"
        set(value) {
            prefs.edit().putString("language", value).apply()
            applyLanguage(value)
        }

    var showHidden: Boolean
        get() = prefs.getBoolean("show_hidden", false)
        set(value) = prefs.edit().putBoolean("show_hidden", value).apply()

    var serverPassword: String
        get() = prefs.getString("server_password", "") ?: ""
        set(value) = prefs.edit().putString("server_password", value).apply()

    var serverPort: Int
        get() = prefs.getInt("server_port", 8080)
        set(value) = prefs.edit().putInt("server_port", value).apply()

    var ftpPort: Int
        get() = prefs.getInt("ftp_port", 2121)
        set(value) = prefs.edit().putInt("ftp_port", value).apply()

    fun applyTheme() {
        val mode = when (themeMode) {
            THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            THEME_DARK, THEME_AMOLED -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    fun applyLanguage(lang: String) {
        val locales = LocaleListCompat.forLanguageTags(lang)
        AppCompatDelegate.setApplicationLocales(locales)
    }

    fun wrapContext(base: Context): Context {
        val locale = Locale(language)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }

    companion object {
        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"
        const val THEME_AMOLED = "amoled"
    }
}
