package com.sagar.filemanager.core

import com.github.junrar.Junrar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

object ArchiveManager {

    suspend fun createZip(
        sources: List<File>,
        destZip: File,
        password: String? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val zip = if (!password.isNullOrEmpty()) {
                ZipFile(destZip, password.toCharArray())
            } else {
                ZipFile(destZip)
            }
            val params = ZipParameters().apply {
                if (!password.isNullOrEmpty()) {
                    isEncryptFiles = true
                    encryptionMethod = EncryptionMethod.AES
                }
            }
            sources.forEach { src ->
                if (src.isDirectory) zip.addFolder(src, params) else zip.addFile(src, params)
            }
            destZip
        }
    }

    suspend fun updateFileInZip(
        zipFile: File,
        entryFile: File,
        entryPathInZip: String,
        password: String? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val zip = if (!password.isNullOrEmpty()) {
                ZipFile(zipFile, password.toCharArray())
            } else {
                ZipFile(zipFile)
            }
            val params = ZipParameters().apply {
                fileNameInZip = entryPathInZip
                if (!password.isNullOrEmpty()) {
                    isEncryptFiles = true
                    encryptionMethod = EncryptionMethod.AES
                }
            }
            zip.addFile(entryFile, params)
        }
    }

    suspend fun createTarGz(sources: List<File>, destFile: File): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                FileOutputStream(destFile).use { fos ->
                    GzipCompressorOutputStream(fos).use { gzos ->
                        TarArchiveOutputStream(gzos).use { taos ->
                            taos.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                            sources.forEach { src -> addFileToTar(taos, src, "") }
                        }
                    }
                }
                destFile
            }
        }

    private fun addFileToTar(taos: TarArchiveOutputStream, file: File, parent: String) {
        val entryName = if (parent.isEmpty()) file.name else "$parent/${file.name}"
        val entry = TarArchiveEntry(file, entryName)
        taos.putArchiveEntry(entry)
        if (file.isFile) {
            FileInputStream(file).use { it.copyTo(taos) }
            taos.closeArchiveEntry()
        } else {
            taos.closeArchiveEntry()
            file.listFiles()?.forEach { child -> addFileToTar(taos, child, entryName) }
        }
    }

    suspend fun create7z(sources: List<File>, destFile: File): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                SevenZOutputFile(destFile).use { sevenZ ->
                    sources.forEach { src -> addFileTo7z(sevenZ, src, "") }
                }
                destFile
            }
        }

    private fun addFileTo7z(sevenZ: SevenZOutputFile, file: File, parent: String) {
        val name = if (parent.isEmpty()) file.name else "$parent/${file.name}"
        val entry = sevenZ.createArchiveEntry(file, name)
        sevenZ.putArchiveEntry(entry)
        if (file.isFile) {
            FileInputStream(file).use { input ->
                val buf = ByteArray(8192)
                var len: Int
                while (input.read(buf).also { len = it } > 0) sevenZ.write(buf, 0, len)
            }
        }
        sevenZ.closeArchiveEntry()
        if (file.isDirectory) {
            file.listFiles()?.forEach { child -> addFileTo7z(sevenZ, child, name) }
        }
    }

    suspend fun extract(
        archive: File,
        destDir: File,
        password: String? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (!destDir.exists()) destDir.mkdirs()
            val name = archive.name.lowercase(Locale.ROOT)
            when {
                name.endsWith(".zip") || name.endsWith(".apk") || name.endsWith(".jar") -> {
                    val zip = if (!password.isNullOrEmpty()) {
                        ZipFile(archive, password.toCharArray())
                    } else ZipFile(archive)
                    zip.extractAll(destDir.absolutePath)
                }
                name.endsWith(".tar.gz") || name.endsWith(".tgz") -> extractTarGz(archive, destDir)
                name.endsWith(".tar") -> extractTar(archive, destDir)
                name.endsWith(".gz") -> {
                    val out = File(destDir, archive.name.removeSuffix(".gz"))
                    FileInputStream(archive).use { fis ->
                        GzipCompressorInputStream(fis).use { gz ->
                            FileOutputStream(out).use { fos -> gz.copyTo(fos) }
                        }
                    }
                }
                name.endsWith(".7z") -> extract7z(archive, destDir, password)
                name.endsWith(".rar") -> {
                    if (!password.isNullOrEmpty()) {
                        Junrar.extract(archive, destDir, password)
                    } else {
                        Junrar.extract(archive, destDir)
                    }
                }
                else -> throw IllegalArgumentException("Unsupported archive: ${archive.name}")
            }
            destDir
        }
    }

    private fun extractTarGz(archive: File, destDir: File) {
        FileInputStream(archive).use { fis ->
            GzipCompressorInputStream(BufferedInputStream(fis)).use { gzis ->
                TarArchiveInputStream(gzis).use { tais -> readTarEntries(tais, destDir) }
            }
        }
    }

    private fun extractTar(archive: File, destDir: File) {
        FileInputStream(archive).use { fis ->
            TarArchiveInputStream(BufferedInputStream(fis)).use { tais -> readTarEntries(tais, destDir) }
        }
    }

    private fun readTarEntries(tais: TarArchiveInputStream, destDir: File) {
        var entry = tais.nextTarEntry
        val destCanonical = destDir.canonicalPath
        while (entry != null) {
            val outFile = File(destDir, entry.name)
            if (!outFile.canonicalPath.startsWith(destCanonical)) {
                throw SecurityException("Zip slip detected: ${entry.name}")
            }
            if (entry.isDirectory) {
                outFile.mkdirs()
            } else {
                outFile.parentFile?.mkdirs()
                FileOutputStream(outFile).use { tais.copyTo(it) }
            }
            entry = tais.nextTarEntry
        }
    }

    private fun extract7z(archive: File, destDir: File, password: String?) {
        val builder = SevenZFile.builder().setFile(archive)
        if (!password.isNullOrEmpty()) builder.setPassword(password.toCharArray())
        builder.get().use { sevenZ ->
            val destCanonical = destDir.canonicalPath
            var entry: SevenZArchiveEntry? = sevenZ.nextEntry
            while (entry != null) {
                val outFile = File(destDir, entry.name)
                if (!outFile.canonicalPath.startsWith(destCanonical)) {
                    throw SecurityException("Zip slip detected: ${entry.name}")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos ->
                        val buf = ByteArray(8192)
                        var len: Int
                        while (sevenZ.read(buf).also { len = it } > 0) fos.write(buf, 0, len)
                    }
                }
                entry = sevenZ.nextEntry
            }
        }
    }
}
