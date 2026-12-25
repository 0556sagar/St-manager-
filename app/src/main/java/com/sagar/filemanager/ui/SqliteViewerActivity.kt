package com.sagar.filemanager.ui

import android.database.sqlite.SQLiteDatabase
import android.graphics.Typeface
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class SqliteViewerActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra("path") ?: return finish()
        val file = File(path)
        title = "SQLite: ${file.name}"

        val tv = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            setPadding(20, 20, 20, 20)
            setTextIsSelectable(true)
            text = "Loading database..."
        }
        setContentView(ScrollView(this).apply { addView(tv) })

        lifecycleScope.launch {
            tv.text = withContext(Dispatchers.IO) { dumpDatabase(file) }
        }
    }

    private fun dumpDatabase(file: File): String {
        return runCatching {
            val db = SQLiteDatabase.openDatabase(
                file.absolutePath, null, SQLiteDatabase.OPEN_READONLY
            )
            db.use {
                val sb = StringBuilder()
                val tables = mutableListOf<String>()
                db.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table' ORDER BY name", null
                ).use { c ->
                    while (c.moveToNext()) tables.add(c.getString(0))
                }
                sb.appendLine("Database: ${file.name} (${tables.size} tables)")
                sb.appendLine("====================================")
                tables.forEach { table ->
                    sb.appendLine("\nTABLE: $table")
                    runCatching {
                        db.rawQuery("SELECT * FROM \"$table\" LIMIT 25", null).use { c ->
                            sb.appendLine(c.columnNames.joinToString(" | "))
                            sb.appendLine("-".repeat(40))
                            while (c.moveToNext()) {
                                val row = (0 until c.columnCount).joinToString(" | ") { idx ->
                                    when (c.getType(idx)) {
                                        android.database.Cursor.FIELD_TYPE_NULL -> "NULL"
                                        android.database.Cursor.FIELD_TYPE_BLOB -> "[BLOB ${c.getBlob(idx)?.size ?: 0}B]"
                                        else -> c.getString(idx) ?: ""
                                    }
                                }
                                sb.appendLine(row)
                            }
                        }
                    }.onFailure { sb.appendLine("  (Error reading table: ${it.message})") }
                }
                sb.toString()
            }
        }.getOrElse { "Error opening SQLite DB: ${it.message}" }
    }
}
