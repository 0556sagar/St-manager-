package com.sagar.filemanager

import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class Entry(val path: String, val isDir: Boolean, val size: Long) {
    val name: String get() = File(path).name
}

object Files {
    @Volatile var root = false

    private fun q(s: String) = "'" + s.replace("'", "'\\''") + "'"

    private fun su(command: String, input: ByteArray? = null): ByteArray {
        val process = ProcessBuilder("su", "-c", command).start()
        var error = ""
        val reader = Thread { error = process.errorStream.bufferedReader().readText() }
        reader.start()
        process.outputStream.use { if (input != null) it.write(input) }
        val output = process.inputStream.readBytes()
        val code = process.waitFor()
        reader.join()
        if (code != 0) throw IOException(error.ifBlank { "Root command failed ($code)" })
        return output
    }

    fun hasRoot(): Boolean = runCatching { String(su("id")).contains("uid=0") }.getOrDefault(false)

    fun list(dir: String): List<Entry> {
        val items = if (root) {
            val out = su("cd ${q(dir)} && { ls -1ApL 2>/dev/null || true; }")
            String(out).split('\n').filter { it.isNotEmpty() }.map {
                Entry(File(dir, it.removeSuffix("/")).path, it.endsWith("/"), -1)
            }
        } else {
            val files = File(dir).listFiles() ?: throw IOException("Cannot open $dir (permission?)")
            files.map { Entry(it.path, it.isDirectory, it.length()) }
        }
        return items.sortedWith(compareBy<Entry> { !it.isDir }.thenBy { it.name.lowercase() })
    }

    private fun exists(path: String): Boolean =
        if (root) runCatching { su("test -e ${q(path)}") }.isSuccess else File(path).exists()

    private fun checkTarget(source: String, target: String) {
        if (exists(target)) throw IOException("Already exists: $target")
        if (target == source || target.startsWith("$source/")) throw IOException("Cannot copy a folder into itself")
    }

    fun copy(source: String, targetDir: String) {
        val target = File(targetDir, File(source).name).path
        checkTarget(source, target)
        if (root) su("cp -a ${q(source)} ${q(target)}")
        else if (!File(source).copyRecursively(File(target))) throw IOException("Copy failed")
    }

    fun move(source: String, targetDir: String) {
        val target = File(targetDir, File(source).name).path
        checkTarget(source, target)
        if (root) su("mv ${q(source)} ${q(target)}")
        else if (!File(source).renameTo(File(target))) {
            copy(source, targetDir)
            delete(source)
        }
    }

    fun delete(path: String) {
        if (root) su("rm -rf ${q(path)}")
        else if (!File(path).deleteRecursively()) throw IOException("Delete failed")
    }

    private fun child(dir: String, name: String): String {
        if (name.isBlank() || name.contains('/') || name == "." || name == "..") throw IOException("Invalid name")
        val target = File(dir, name).path
        if (exists(target)) throw IOException("Already exists: $name")
        return target
    }

    fun rename(path: String, name: String) {
        val target = child(File(path).parent ?: "/", name)
        if (root) su("mv ${q(path)} ${q(target)}")
        else if (!File(path).renameTo(File(target))) throw IOException("Rename failed")
    }

    fun mkdir(dir: String, name: String) {
        val target = child(dir, name)
        if (root) su("mkdir ${q(target)}")
        else if (!File(target).mkdir()) throw IOException("Cannot create folder")
    }

    fun read(path: String, limit: Int = 512 * 1024): ByteArray {
        val size = if (root) String(su("stat -c %s ${q(path)}")).trim().toLong() else File(path).length()
        if (size > limit) throw IOException("File too large for the text editor (max 512 KB)")
        return if (root) su("cat ${q(path)}") else File(path).readBytes()
    }

    fun write(path: String, data: ByteArray) {
        if (root) su("cat > ${q(path)}", data) else File(path).writeBytes(data)
    }

    /** A file the app itself can open; root-only files are copied to the cache. */
    fun local(path: String, cache: File): File {
        if (!root || File(path).canRead()) return File(path)
        val copy = File(cache, File(path).name)
        copy.outputStream().use { it.write(su("cat ${q(path)}")) }
        return copy
    }

    const val PAGE = 4096

    fun page(path: String, index: Long): ByteArray {
        if (root) return su("dd if=${q(path)} bs=$PAGE skip=$index count=1 2>/dev/null")
        java.io.RandomAccessFile(path, "r").use { file ->
            file.seek(index * PAGE)
            val buffer = ByteArray(PAGE)
            var total = 0
            while (total < PAGE) {
                val n = file.read(buffer, total, PAGE - total)
                if (n < 0) break
                total += n
            }
            return buffer.copyOf(total)
        }
    }

    /** Overwrites bytes in place; keeps one backup as name.bak and never grows the file. */
    fun patch(path: String, offset: Long, data: ByteArray) {
        val size = if (root) String(su("stat -c %s ${q(path)}")).trim().toLong() else File(path).length()
        if (offset < 0 || offset + data.size > size) throw IOException("Offset is outside the file")
        val backup = "$path.bak"
        if (!exists(backup)) {
            if (root) su("cp -a ${q(path)} ${q(backup)}") else File(path).copyTo(File(backup))
        }
        if (root) su("dd of=${q(path)} bs=1 seek=$offset conv=notrunc 2>/dev/null", data)
        else java.io.RandomAccessFile(path, "rw").use { it.seek(offset); it.write(data) }
    }

    fun newFile(dir: String, name: String) {
        val target = child(dir, name)
        if (root) su("touch ${q(target)}")
        else if (!File(target).createNewFile()) throw IOException("Cannot create file")
    }

    fun chmod(path: String, mode: String) {
        if (!root) throw IOException("Permissions can be changed only in root mode")
        if (!mode.matches(Regex("[0-7]{3,4}"))) throw IOException("Use a mode such as 644 or 755")
        su("chmod $mode ${q(path)}")
    }

    /** Up to 500 matches by name, or by text inside files. */
    fun search(dir: String, query: String, inside: Boolean): List<String> {
        if (root) {
            val command = if (inside) "grep -rlIiF -e ${q(query)} ${q(dir)}" else "find ${q(dir)} -iname ${q("*$query*")}"
            return String(su("$command 2>/dev/null | head -n 500; true")).split('\n').filter { it.isNotEmpty() }
        }
        return File(dir).walkTopDown().filter { file ->
            if (!inside) file.path != dir && file.name.contains(query, true)
            else file.isFile && file.length() < 1_048_576 &&
                runCatching { file.readText().contains(query, true) }.getOrDefault(false)
        }.take(500).map { it.path }.toList()
    }

    /** Moves into a time-stamped folder, so equal names never collide. */
    fun recycle(path: String, bin: String) {
        val folder = File(bin, System.nanoTime().toString()).path
        if (root) su("mkdir -p ${q(folder)}")
        else if (!File(folder).mkdirs()) throw IOException("Cannot create recycle bin")
        move(path, folder)
    }

    fun zip(source: String) {
        val src = File(source)
        if (!src.canRead()) throw IOException("Copy it to shared storage first")
        val out = File("$source.zip")
        if (out.exists()) throw IOException("${out.name} already exists")
        ZipOutputStream(out.outputStream().buffered()).use { zip ->
            src.walkTopDown().filter { it.isFile }.forEach { file ->
                zip.putNextEntry(ZipEntry(file.relativeTo(src.parentFile ?: src).invariantSeparatorsPath))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    fun zipNames(path: String): List<String> =
        ZipFile(path).use { zip -> zip.entries().asSequence().map { it.name }.toList() }

    fun unzip(path: String, targetDir: String) {
        val dest = File(targetDir, File(path).nameWithoutExtension)
        if (dest.exists()) throw IOException("${dest.name} already exists in the other panel")
        if (!dest.mkdirs()) throw IOException("Cannot write to $targetDir")
        val base = dest.canonicalPath + File.separator
        ZipFile(path).use { zip ->
            zip.entries().asSequence().forEach { entry ->
                val out = File(dest, entry.name)
                if (!out.canonicalPath.startsWith(base)) throw IOException("Unsafe zip entry: ${entry.name}")
                if (entry.isDirectory) out.mkdirs() else {
                    out.parentFile?.mkdirs()
                    zip.getInputStream(entry).use { input -> out.outputStream().use { input.copyTo(it) } }
                }
            }
        }
    }
}
