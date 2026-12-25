package com.sagar.filemanager.ui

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
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

class BootImgViewerActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra("path") ?: return finish()
        val file = File(path)
        title = "boot.img: ${file.name}"

        val tv = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            setPadding(24, 24, 24, 24)
            setTextIsSelectable(true)
            text = "Reading boot.img header (read-only)..."
        }
        setContentView(ScrollView(this).apply { addView(tv) })

        lifecycleScope.launch {
            tv.text = withContext(Dispatchers.IO) { parseBootImg(file) }
        }
    }

    private fun parseBootImg(file: File): String {
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val buf = ByteArray(1632)
                if (raf.read(buf) < 64) return "File too small for Android boot.img header."
                val magic = String(buf, 0, 8, Charsets.US_ASCII)
                if (magic != "ANDROID!") return "Invalid boot.img magic: '$magic' (expected ANDROID!)."

                val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
                val kernelSize = bb.getInt(8).toLong() and 0xFFFFFFFFL
                val kernelAddr = bb.getInt(12).toLong() and 0xFFFFFFFFL
                val ramdiskSize = bb.getInt(16).toLong() and 0xFFFFFFFFL
                val ramdiskAddr = bb.getInt(20).toLong() and 0xFFFFFFFFL
                val secondSize = bb.getInt(24).toLong() and 0xFFFFFFFFL
                val pageSize = bb.getInt(36).toLong() and 0xFFFFFFFFL
                val headerVersion = bb.getInt(40)
                val osVersionRaw = bb.getInt(44)

                val osPatchMonth = osVersionRaw and 0x0F
                val osPatchYear = 2000 + ((osVersionRaw shr 4) and 0x7F)
                val osMajor = (osVersionRaw shr 25) and 0x7F
                val osMinor = (osVersionRaw shr 18) and 0x7F
                val osPatch = (osVersionRaw shr 11) and 0x7F

                val name = String(buf, 48, 16, Charsets.US_ASCII).trim('\u0000')
                val cmdline = String(buf, 64, 512, Charsets.US_ASCII).trim('\u0000')

                buildString {
                    appendLine("Android Boot Image (Read-Only)")
                    appendLine("File: ${file.name}")
                    appendLine("Total Size: ${file.length()} bytes")
                    appendLine("Header Version: v$headerVersion")
                    appendLine("Page Size: $pageSize bytes")
                    appendLine("Kernel Size: $kernelSize bytes (addr: 0x${kernelAddr.toString(16)})")
                    appendLine("Ramdisk Size: $ramdiskSize bytes (addr: 0x${ramdiskAddr.toString(16)})")
                    appendLine("Second Stage Size: $secondSize bytes")
                    appendLine("OS Version (decoded): $osMajor.$osMinor.$osPatch (patch $osPatchYear-${"%02d".format(osPatchMonth)})")
                    if (name.isNotEmpty()) appendLine("Board Name: $name")
                    if (cmdline.isNotEmpty()) {
                        appendLine("\nCmdline:")
                        appendLine(cmdline)
                    }
                }
            }
        }.getOrElse { "Error reading boot.img: ${it.message}" }
    }
}
