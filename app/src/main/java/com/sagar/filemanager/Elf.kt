package com.sagar.filemanager

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** ELF header, imported / exported symbols and printable strings. */
object Elf {
    fun describe(file: File): String {
        require(file.length() <= 32L * 1024 * 1024) { "File is larger than 32 MB" }
        val bytes = file.readBytes()
        val out = StringBuilder("Size: ${bytes.size} bytes\n")
        if (bytes.size > 64 && bytes[0] == 0x7F.toByte() && String(bytes, 1, 3) == "ELF") {
            runCatching { symbols(bytes, out) }.onFailure { out.append("Damaged ELF: ${it.message}\n") }
        }
        out.append("\n--- Strings ---\n")
        val word = StringBuilder()
        for (b in bytes) {
            if (b in 32..126) word.append(b.toInt().toChar()) else {
                if (word.length >= 5) out.append(word).append('\n')
                word.setLength(0)
            }
            if (out.length > 200_000) break
        }
        return out.toString()
    }

    private fun symbols(bytes: ByteArray, out: StringBuilder) {
        val wide = bytes[4].toInt() == 2
        val data = ByteBuffer.wrap(bytes).order(if (bytes[5].toInt() == 1) ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN)
        fun short(at: Int) = data.getShort(at).toInt() and 0xFFFF
        fun number(at: Int) = if (wide) data.getLong(at).toInt() else data.getInt(at)
        val machine = when (short(18)) {
            183 -> "ARM64"
            40 -> "ARM"
            62 -> "x86_64"
            3 -> "x86"
            else -> "machine ${short(18)}"
        }
        out.append("ELF ${if (wide) 64 else 32}-bit, $machine\n")
        val table = number(if (wide) 40 else 32)
        val entrySize = short(if (wide) 58 else 46)
        val count = short(if (wide) 60 else 48)
        fun offset(i: Int) = number(table + i * entrySize + if (wide) 24 else 16)
        fun size(i: Int) = number(table + i * entrySize + if (wide) 32 else 20)
        fun link(i: Int) = data.getInt(table + i * entrySize + if (wide) 40 else 24)
        for (i in 0 until count) {
            if (data.getInt(table + i * entrySize + 4) != 11) continue
            val names = offset(link(i))
            val step = if (wide) 24 else 16
            out.append("\n--- Dynamic symbols ---\n")
            for (s in 1 until size(i) / step) {
                val at = offset(i) + s * step
                var start = names + data.getInt(at)
                val name = StringBuilder()
                while (bytes[start] != 0.toByte()) name.append(bytes[start++].toInt().toChar())
                if (name.isEmpty()) continue
                val imported = short(at + if (wide) 6 else 14) == 0
                out.append(if (imported) "import " else "export ").append(name).append('\n')
                if (out.length > 120_000) break
            }
        }
    }
}
