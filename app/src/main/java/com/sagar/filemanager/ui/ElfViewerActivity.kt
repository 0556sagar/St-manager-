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

class ElfViewerActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra("path") ?: return finish()
        val file = File(path)
        title = "ELF: ${file.name}"

        val tv = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            setPadding(24, 24, 24, 24)
            setTextIsSelectable(true)
            text = "Parsing ELF header..."
        }
        setContentView(ScrollView(this).apply { addView(tv) })

        lifecycleScope.launch {
            tv.text = withContext(Dispatchers.IO) { parseElf(file) }
        }
    }

    private fun parseElf(file: File): String {
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val ident = ByteArray(16)
                if (raf.read(ident) < 16 || ident[0] != 0x7F.toByte() ||
                    ident[1] != 'E'.code.toByte() || ident[2] != 'L'.code.toByte() || ident[3] != 'F'.code.toByte()
                ) return "Not a valid ELF file."

                val is64 = ident[4].toInt() == 2
                val order = if (ident[5].toInt() == 1) ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN
                val hdrSize = if (is64) 64 else 52
                val hdr = ByteArray(hdrSize)
                raf.seek(0)
                raf.readFully(hdr)
                val bb = ByteBuffer.wrap(hdr).order(order)

                val type = bb.getShort(16).toInt() and 0xFFFF
                val machine = bb.getShort(18).toInt() and 0xFFFF
                val entry = if (is64) bb.getLong(24) else bb.getInt(24).toLong() and 0xFFFFFFFFL
                val phOff = if (is64) bb.getLong(32) else bb.getInt(28).toLong() and 0xFFFFFFFFL
                val shOff = if (is64) bb.getLong(40) else bb.getInt(32).toLong() and 0xFFFFFFFFL
                val phEntSize = bb.getShort(if (is64) 54 else 42).toInt() and 0xFFFF
                val phNum = bb.getShort(if (is64) 56 else 44).toInt() and 0xFFFF
                val shEntSize = bb.getShort(if (is64) 58 else 46).toInt() and 0xFFFF
                val shNum = bb.getShort(if (is64) 60 else 48).toInt() and 0xFFFF

                val typeStr = when (type) {
                    1 -> "REL (Relocatable)"
                    2 -> "EXEC (Executable)"
                    3 -> "DYN (Shared / PIE)"
                    4 -> "CORE"
                    else -> "Unknown ($type)"
                }
                val archStr = when (machine) {
                    3 -> "x86"
                    40 -> "ARM (32-bit)"
                    62 -> "x86_64"
                    183 -> "AArch64 (ARM64)"
                    else -> "Machine $machine"
                }

                var hasRelro = false
                var hasNx = true
                var hasStackCanary = false
                val phBuf = ByteArray(phEntSize)
                for (i in 0 until phNum) {
                    raf.seek(phOff + i.toLong() * phEntSize)
                    if (raf.read(phBuf) < phEntSize) break
                    val pbb = ByteBuffer.wrap(phBuf).order(order)
                    val pType = pbb.getInt(0)
                    val pFlags = if (is64) pbb.getInt(4) else pbb.getInt(24)
                    if (pType == 0x6474e552) hasRelro = true // PT_GNU_RELRO
                    if (pType == 0x6474e551) hasNx = (pFlags and 1) == 0 // PT_GNU_STACK & PF_X
                }

                val textAll = runCatching {
                    val sample = ByteArray(file.length().coerceAtMost(2 * 1024 * 1024).toInt())
                    raf.seek(0)
                    raf.read(sample)
                    String(sample, Charsets.ISO_8859_1)
                }.getOrDefault("")
                if (textAll.contains("__stack_chk_fail")) hasStackCanary = true

                buildString {
                    appendLine("File: ${file.name}")
                    appendLine("Size: ${file.length()} bytes")
                    appendLine("Class: ${if (is64) "ELF64" else "ELF32"}")
                    appendLine("Endian: ${if (order == ByteOrder.LITTLE_ENDIAN) "Little" else "Big"}")
                    appendLine("Type: $typeStr")
                    appendLine("Architecture: $archStr")
                    appendLine("Entry Point: 0x${entry.toString(16)}")
                    appendLine("Program Headers: $phNum (offset 0x${phOff.toString(16)})")
                    appendLine("Section Headers: $shNum (offset 0x${shOff.toString(16)}, size $shEntSize)")
                    appendLine()
                    appendLine("Security Flags:")
                    appendLine("  PIE / DYN : ${if (type == 3) "YES" else "NO"}")
                    appendLine("  RELRO     : ${if (hasRelro) "YES (PT_GNU_RELRO)" else "NO"}")
                    appendLine("  NX Stack  : ${if (hasNx) "ENABLED" else "DISABLED (Executable)"}")
                    appendLine("  Canary    : ${if (hasStackCanary) "LIKELY (__stack_chk_fail)" else "NOT DETECTED"}")
                }
            }
        }.getOrElse { "Error parsing ELF: ${it.message}" }
    }
}
