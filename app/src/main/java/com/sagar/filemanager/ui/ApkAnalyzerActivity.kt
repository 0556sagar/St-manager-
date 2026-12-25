package com.sagar.filemanager.ui

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

class ApkAnalyzerActivity : AppCompatActivity() {

    private lateinit var apkFile: File
    private lateinit var output: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra("path") ?: return finish()
        apkFile = File(path)
        title = "APK: ${apkFile.name}"

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(16, 16, 16, 16) }
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bar.addView(Button(this).apply { text = "Inspect"; setOnClickListener { inspectApk() } })
        bar.addView(Button(this).apply { text = "Audit Report (.md)"; setOnClickListener { saveAuditReport() } })

        output = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(8, 12, 8, 8)
            text = "Loading APK info..."
        }

        root.addView(bar)
        root.addView(ScrollView(this).apply { addView(output) }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        setContentView(root)
        inspectApk()
    }

    private fun inspectApk() {
        lifecycleScope.launch {
            output.text = withContext(Dispatchers.IO) { buildReport(apkFile) }
        }
    }

    private fun saveAuditReport() {
        lifecycleScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                val report = buildReport(apkFile)
                val outFile = File(apkFile.parentFile, "${apkFile.nameWithoutExtension}_audit.md")
                outFile.writeText(report)
                outFile.absolutePath
            }
            Toast.makeText(this@ApkAnalyzerActivity, "Saved: $savedPath", Toast.LENGTH_LONG).show()
        }
    }

    @Suppress("DEPRECATION")
    private fun buildReport(file: File): String {
        val sb = StringBuilder()
        sb.appendLine("# APK Audit Report: `${file.name}`")
        sb.appendLine("- **Size:** ${file.length()} bytes")

        val flags = PackageManager.GET_PERMISSIONS or
            PackageManager.GET_ACTIVITIES or
            PackageManager.GET_SERVICES or
            PackageManager.GET_RECEIVERS or
            PackageManager.GET_PROVIDERS or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES
            else PackageManager.GET_SIGNATURES

        val pkgInfo = runCatching { packageManager.getPackageArchiveInfo(file.absolutePath, flags) }.getOrNull()
        if (pkgInfo != null) {
            val appInfo = pkgInfo.applicationInfo
            sb.appendLine("- **Package:** `${pkgInfo.packageName}`")
            sb.appendLine("- **Version:** ${pkgInfo.versionName} (${if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkgInfo.longVersionCode else pkgInfo.versionCode})")
            if (appInfo != null) {
                val debuggable = (appInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
                val allowBackup = (appInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP) != 0
                val cleartext = (appInfo.flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC) != 0
                sb.appendLine("- **Debuggable:** ${if (debuggable) "YES (HIGH RISK)" else "NO"}")
                sb.appendLine("- **Allow Backup:** ${if (allowBackup) "YES" else "NO"}")
                sb.appendLine("- **Cleartext Traffic:** ${if (cleartext) "YES (WARN)" else "NO"}")
            }

            sb.appendLine("\n## Exported Components")
            pkgInfo.activities?.filter { it.exported }?.forEach { sb.appendLine("- Activity: `${it.name}`") }
            pkgInfo.services?.filter { it.exported }?.forEach { sb.appendLine("- Service: `${it.name}`") }
            pkgInfo.receivers?.filter { it.exported }?.forEach { sb.appendLine("- Receiver: `${it.name}`") }
            pkgInfo.providers?.filter { it.exported }?.forEach { sb.appendLine("- Provider: `${it.name}`") }

            sb.appendLine("\n## Permissions")
            pkgInfo.requestedPermissions?.forEach { sb.appendLine("- `$it`") }

            sb.appendLine("\n## Signing Certificate")
            val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
            } else {
                pkgInfo.signatures?.firstOrNull()?.toByteArray()
            }
            if (sigBytes != null) {
                val sha256 = MessageDigest.getInstance("SHA-256").digest(sigBytes)
                    .joinToString(":") { "%02X".format(it) }
                sb.appendLine("- SHA-256: `$sha256`")
            } else {
                sb.appendLine("- Unable to read signing certificate")
            }
        } else {
            sb.appendLine("\n*Could not parse PackageInfo (damaged or unsupported archive).*")
        }

        sb.appendLine("\n## Archive Contents (DEX / Native / ARSC)")
        runCatching {
            ZipFile(file).use { zip ->
                val entries = zip.entries().toList()
                val dexCount = entries.count { it.name.endsWith(".dex") }
                val soList = entries.filter { it.name.endsWith(".so") }.map { it.name }
                val hasArsc = entries.any { it.name == "resources.arsc" }
                sb.appendLine("- Total Entries: ${entries.size}")
                sb.appendLine("- DEX files: $dexCount")
                sb.appendLine("- resources.arsc present: $hasArsc")
                if (soList.isNotEmpty()) {
                    sb.appendLine("- Native libraries (${soList.size}):")
                    soList.take(25).forEach { sb.appendLine("  - `$it`") }
                }
            }
        }
        return sb.toString()
    }
}
