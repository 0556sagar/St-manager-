package com.sagar.filemanager.ui

import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Bundle
import android.text.format.Formatter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.sagar.filemanager.R
import com.sagar.filemanager.SagarApp
import com.sagar.filemanager.server.FileServerService

class ServerActivity : AppCompatActivity() {

    private lateinit var statusView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.action_server)
        val prefs = SagarApp.instance.prefs

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
        }

        statusView = TextView(this).apply {
            text = if (FileServerService.isRunning) {
                getString(R.string.server_running, "http://${getLocalIp()}:${prefs.serverPort}")
            } else {
                getString(R.string.server_stopped)
            }
            textSize = 16f
            setPadding(0, 0, 0, 24)
        }

        val pwdInput = EditText(this).apply {
            hint = "Password (required to start)"
            setText(prefs.serverPassword)
        }

        val startBtn = Button(this).apply {
            text = "Start Local HTTP Server"
            setOnClickListener {
                val pwd = pwdInput.text.toString().trim()
                if (pwd.isEmpty()) {
                    Toast.makeText(this@ServerActivity, R.string.password_required, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                prefs.serverPassword = pwd
                val intent = Intent(this@ServerActivity, FileServerService::class.java).apply {
                    action = FileServerService.ACTION_START
                }
                ContextCompat.startForegroundService(this@ServerActivity, intent)
                statusView.text = getString(R.string.server_running, "http://${getLocalIp()}:${prefs.serverPort}")
            }
        }

        val stopBtn = Button(this).apply {
            text = "Stop Server"
            setOnClickListener {
                val intent = Intent(this@ServerActivity, FileServerService::class.java).apply {
                    action = FileServerService.ACTION_STOP
                }
                startService(intent)
                statusView.text = getString(R.string.server_stopped)
            }
        }

        root.addView(statusView)
        root.addView(pwdInput)
        root.addView(startBtn)
        root.addView(stopBtn)
        setContentView(root)
    }

    @Suppress("DEPRECATION")
    private fun getLocalIp(): String {
        return runCatching {
            val wm = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
            Formatter.formatIpAddress(wm.connectionInfo.ipAddress)
        }.getOrDefault("127.0.0.1")
    }
}
