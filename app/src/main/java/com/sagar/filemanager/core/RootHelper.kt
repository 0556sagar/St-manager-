package com.sagar.filemanager.core

import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object RootHelper {

    suspend fun isRootAvailable(): Boolean = withContext(Dispatchers.IO) {
        try {
            Shell.isAppGrantedRoot() == true || Shell.getShell().isRoot
        } catch (_: Exception) {
            false
        }
    }

    suspend fun runCommand(cmd: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            val result = Shell.cmd(cmd).exec()
            val output = (result.out + result.err).joinToString("\n")
            Pair(result.isSuccess, output)
        } catch (e: Exception) {
            Pair(false, e.message ?: "Root command failed")
        }
    }

    suspend fun chmod(path: String, mode: String): Pair<Boolean, String> {
        val safePath = escapePath(path)
        return runCommand("chmod $mode $safePath")
    }

    suspend fun chown(path: String, owner: String, group: String): Pair<Boolean, String> {
        val safePath = escapePath(path)
        return runCommand("chown $owner:$group $safePath")
    }

    suspend fun getFileStat(path: String): String {
        val safePath = escapePath(path)
        val (_, out) = runCommand("stat -c '%a %U:%G' $safePath")
        return out.trim()
    }

    private fun escapePath(path: String): String {
        return "'" + path.replace("'", "'\\''") + "'"
    }
}
