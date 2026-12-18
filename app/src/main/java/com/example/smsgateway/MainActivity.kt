package com.example.smsgateway

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var etBotToken: EditText
    private lateinit var etChatId: EditText

    private val permissionLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val smsGranted = results[Manifest.permission.SEND_SMS] == true
        if (smsGranted) {
            Toast.makeText(this, "SMS izni verildi", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(
                this,
                "SMS izni verilmeden servis SMS gönderemez",
                Toast.LENGTH_LONG
            ).show()
        }
        updateStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        etBotToken = findViewById(R.id.etBotToken)
        etChatId = findViewById(R.id.etChatId)

        etBotToken.setText(Prefs.botToken(this))
        etChatId.setText(Prefs.allowedChatId(this))

        findViewById<Button>(R.id.btnSave).setOnClickListener {
            val token = etBotToken.text.toString()
            val chatId = etChatId.text.toString()
            if (token.isBlank() || chatId.isBlank()) {
                Toast.makeText(this, "Bot token ve chat ID gerekli", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            Prefs.saveConfig(this, token, chatId)
            Toast.makeText(this, "Ayarlar kaydedildi", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnStart).setOnClickListener {
            if (Prefs.botToken(this).isBlank() || Prefs.allowedChatId(this).isBlank()) {
                Toast.makeText(this, "Önce ayarları kaydet", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            requestNeededPermissions()
            TelegramPollingService.start(this)
            updateStatus()
        }

        findViewById<Button>(R.id.btnStop).setOnClickListener {
            TelegramPollingService.stop(this)
            updateStatus()
        }

        requestNeededPermissions()
        updateStatus()
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    private fun updateStatus() {
        val running = Prefs.isServiceRunning(this)
        tvStatus.text = if (running) "Durum: servis ÇALIŞIYOR" else "Durum: servis kapalı"
    }

    private fun requestNeededPermissions() {
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.SEND_SMS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }
}
