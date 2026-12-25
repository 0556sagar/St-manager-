package com.sagar.filemanager.core

import java.io.File

class HistoryManager {

    private val backStack = ArrayDeque<String>()
    private val forwardStack = ArrayDeque<String>()
    var currentPath: String? = null
        private set

    fun visit(path: String) {
        val cur = currentPath
        if (cur == path) return
        if (cur != null) {
            backStack.addLast(cur)
        }
        currentPath = path
        forwardStack.clear()
    }

    fun canGoBack(): Boolean = backStack.isNotEmpty()
    fun canGoForward(): Boolean = forwardStack.isNotEmpty()

    fun goBack(): String? {
        if (backStack.isEmpty()) return null
        currentPath?.let { forwardStack.addLast(it) }
        val prev = backStack.removeLast()
        currentPath = prev
        return prev
    }

    fun goForward(): String? {
        if (forwardStack.isEmpty()) return null
        currentPath?.let { backStack.addLast(it) }
        val next = forwardStack.removeLast()
        currentPath = next
        return next
    }

    fun getParentPath(): String? {
        val cur = currentPath ?: return null
        return File(cur).parentFile?.absolutePath
    }

    fun recentPaths(limit: Int = 20): List<String> {
        val list = mutableListOf<String>()
        currentPath?.let { list.add(it) }
        backStack.reversed().forEach {
            if (it !in list && list.size < limit) list.add(it)
        }
        return list
    }
}
