package com.sagar.filemanager.server

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.sagar.filemanager.SagarApp
import fi.iki.elonen.NanoHTTPD
import java.io.File
import java.io.FileInputStream
import java.util.Base64

class FileServerService : Service() {

    private var server: LocalHttpServer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startServer()
            ACTION_STOP -> stopServer()
        }
        return START_NOT_STICKY
    }

    private fun startServer() {
        val prefs = SagarApp.instance.prefs
        val password = prefs.serverPassword
        if (password.isEmpty()) {
            stopSelf()
            return
        }
        createChannel()
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Sagar File Server Running")
            .setContentText("Local HTTP on port ${prefs.serverPort}")
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .build()
        startForeground(101, notification)

        server?.stop()
        server = LocalHttpServer(prefs.serverPort, Environment.getExternalStorageDirectory(), password)
        runCatching { server?.start() }
        isRunning = true
    }

    private fun stopServer() {
        server?.stop()
        server = null
        isRunning = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        server?.stop()
        isRunning = false
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "Local File Server", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    private class LocalHttpServer(
        port: Int,
        private val rootDir: File,
        private val password: String
    ) : NanoHTTPD(port) {

        override fun serve(session: IHTTPSession): Response {
            val auth = session.headers["authorization"] ?: ""
            val expected = "Basic " + Base64.getEncoder().encodeToString("admin:$password".toByteArray())
            if (auth != expected) {
                return newFixedLengthResponse(Response.Status.UNAUTHORIZED, MIME_PLAINTEXT, "Unauthorized").apply {
                    addHeader("WWW-Authenticate", "Basic realm=\"Sagar File Manager\"")
                }
            }

            val relPath = session.uri.removePrefix("/")
            val target = File(rootDir, relPath).canonicalFile
            if (!target.path.startsWith(rootDir.canonicalPath)) {
                return newFixedLengthResponse(Response.Status.FORBIDDEN, MIME_PLAINTEXT, "Forbidden")
            }
            if (!target.exists()) {
                return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Not found")
            }
            if (target.isDirectory) {
                val html = buildString {
                    append("<html><body><h3>/${relPath}</h3><ul>")
                    if (relPath.isNotEmpty()) append("<li><a href=\"../\">..</a></li>")
                    target.listFiles()?.sortedBy { it.name.lowercase() }?.forEach { f ->
                        val suffix = if (f.isDirectory) "/" else ""
                        append("<li><a href=\"${f.name}$suffix\">${f.name}$suffix</a></li>")
                    }
                    append("</ul></body></html>")
                }
                return newFixedLengthResponse(Response.Status.OK, "text/html", html)
            }
            return newChunkedResponse(Response.Status.OK, "application/octet-stream", FileInputStream(target))
        }
    }

    companion object {
        const val ACTION_START = "com.sagar.filemanager.server.START"
        const val ACTION_STOP = "com.sagar.filemanager.server.STOP"
        private const val CHANNEL_ID = "sagar_file_server"
        @Volatile var isRunning = false
    }
}
