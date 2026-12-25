package com.sagar.filemanager.ui

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.ListView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class AppAnalyzerActivity : AppCompatActivity() {

    private data class AppItem(val label: String, val pkg: String, val apkPath: String, val isSystem: Boolean)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Installed App Analyzer"

        val listView = ListView(this)
        setContentView(listView)

        lifecycleScope.launch {
            val apps = withContext(Dispatchers.IO) { loadInstalledApps() }
            val labels = apps.map {
                val tag = if (it.isSystem) "[SYS]" else "[USER]"
                "$tag ${it.label}\n${it.pkg}"
            }
            listView.adapter = ArrayAdapter(this@AppAnalyzerActivity, android.R.layout.simple_list_item_1, labels)
            listView.setOnItemClickListener { _, _, position, _ ->
                val item = apps[position]
                if (File(item.apkPath).exists()) {
                    startActivity(
                        Intent(this@AppAnalyzerActivity, ApkAnalyzerActivity::class.java)
                            .putExtra("path", item.apkPath)
                    )
                }
            }
        }
    }

    private fun loadInstalledApps(): List<AppItem> {
        val pm = packageManager
        return pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .map { info ->
                val label = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(info.packageName)
                val isSys = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                AppItem(label, info.packageName, info.sourceDir ?: "", isSys)
            }
            .sortedWith(compareBy({ it.isSystem }, { it.label.lowercase() }))
    }
}
