package com.sagar.filemanager.core

import java.io.File
import java.io.FileInputStream
import java.util.Locale

enum class FileKind {
    DIRECTORY, IMAGE, AUDIO, VIDEO, PDF, SQLITE,
    ELF, APK_ZIP, ARCHIVE, BOOT_IMG, FONT,
    SCRIPT, JSON, XML, HTML, MARKDOWN, TEXT, UNKNOWN
}

object MagicDetector {

    fun detect(file: File): FileKind {
        if (file.isDirectory) return FileKind.DIRECTORY
        val ext = file.extension.lowercase(Locale.ROOT)
        val header = readHeader(file, 16)

        if (header.size >= 4) {
            if (header[0] == 0x7F.toByte() && header[1] == 'E'.code.toByte() &&
                header[2] == 'L'.code.toByte() && header[3] == 'F'.code.toByte()
            ) return FileKind.ELF
            if (header[0] == '%'.code.toByte() && header[1] == 'P'.code.toByte() &&
                header[2] == 'D'.code.toByte() && header[3] == 'F'.code.toByte()
            ) return FileKind.PDF
            if (header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte() &&
                (header[2] == 3.toByte() || header[2] == 5.toByte())
            ) {
                return if (ext in setOf("apk", "jar", "dex", "aar")) FileKind.APK_ZIP else FileKind.ARCHIVE
            }
            if (header[0] == 'R'.code.toByte() && header[1] == 'a'.code.toByte() &&
                header[2] == 'r'.code.toByte() && header[3] == '!'.code.toByte()
            ) return FileKind.ARCHIVE
            if (header.size >= 6 && header[0] == 0x37.toByte() && header[1] == 0x7A.toByte() &&
                header[2] == 0xBC.toByte() && header[3] == 0xAF.toByte()
            ) return FileKind.ARCHIVE
            if (header[0] == 0x1F.toByte() && header[1] == 0x8B.toByte()) return FileKind.ARCHIVE
            if (header.size >= 8 && String(header, 0, 8, Charsets.US_ASCII) == "ANDROID!") {
                return FileKind.BOOT_IMG
            }
            if (header.size >= 15 && String(header, 0, 15, Charsets.US_ASCII) == "SQLite format 3") {
                return FileKind.SQLITE
            }
            if (header[0] == 0x89.toByte() && header[1] == 'P'.code.toByte()) return FileKind.IMAGE
            if (header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte()) return FileKind.IMAGE
            if (header[0] == 'G'.code.toByte() && header[1] == 'I'.code.toByte()) return FileKind.IMAGE
            if (header.size >= 12 && String(header, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                String(header, 8, 4, Charsets.US_ASCII) == "WEBP"
            ) return FileKind.IMAGE
            if ((header[0] == 0x00.toByte() && header[1] == 0x01.toByte()) ||
                String(header, 0, 4, Charsets.US_ASCII) in setOf("OTTO", "wOFF", "wOF2")
            ) return FileKind.FONT
        }

        return when (ext) {
            "sh", "bash", "zsh", "py", "kt", "java", "js", "prop" -> FileKind.SCRIPT
            "json" -> FileKind.JSON
            "xml" -> FileKind.XML
            "html", "htm" -> FileKind.HTML
            "md", "markdown" -> FileKind.MARKDOWN
            "txt", "log", "csv", "ini", "cfg", "smali" -> FileKind.TEXT
            "jpg", "jpeg", "png", "gif", "webp", "bmp" -> FileKind.IMAGE
            "mp3", "wav", "ogg", "m4a", "flac", "aac" -> FileKind.AUDIO
            "mp4", "mkv", "avi", "webm", "mov", "3gp" -> FileKind.VIDEO
            "tar", "gz", "tgz", "7z", "rar", "bz2", "xz", "zip" -> FileKind.ARCHIVE
            "apk", "dex", "jar" -> FileKind.APK_ZIP
            "so", "elf" -> FileKind.ELF
            "img" -> if (file.name.contains("boot", true)) FileKind.BOOT_IMG else FileKind.UNKNOWN
            "db", "sqlite", "sqlite3" -> FileKind.SQLITE
            "ttf", "otf", "woff", "woff2" -> FileKind.FONT
            else -> FileKind.UNKNOWN
        }
    }

    private fun readHeader(file: File, maxBytes: Int): ByteArray {
        return try {
            FileInputStream(file).use { input ->
                val buf = ByteArray(maxBytes)
                val read = input.read(buf)
                if (read > 0) buf.copyOf(read) else ByteArray(0)
            }
        } catch (_: Exception) {
            ByteArray(0)
        }
    }
}
