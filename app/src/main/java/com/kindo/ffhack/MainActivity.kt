package com.kindo.ffhack

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    companion object {
        init {
            try {
                System.loadLibrary("ffhack")
            } catch (e: UnsatisfiedLinkError) {
                println("Erro ao carregar libffhack: ${e.message}")
            }
        }
    }

    external fun startHack()
    external fun setAimbotEnabled(enabled: Boolean)
    external fun setEspEnabled(enabled: Boolean)
    external fun getHackStatus(): String
    external fun getTargetPid(): Int
    external fun injectManualTouch(x: Float, y: Float)

    private lateinit var tvStatus: TextView
    private lateinit var tvPid: TextView
    private lateinit var btnToggleAimbot: Button
    private lateinit var btnToggleEsp: Button

    private val handler = Handler(Looper.getMainLooper())
    private var aimbotActive = true
    private var espActive = true
    private var isHackRunning = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tv_status)
        tvPid = findViewById(R.id.tv_pid)
        btnToggleAimbot = findViewById(R.id.btn_toggle_aimbot)
        btnToggleEsp = findViewById(R.id.btn_toggle_esp)

        updateToggleButton(btnToggleAimbot, aimbotActive, "AIMBOT")
        updateToggleButton(btnToggleEsp, espActive, "ESP")

        setupListeners()
        startHackThread()
    }

    private fun setupListeners() {
        btnToggleAimbot.setOnClickListener {
            aimbotActive = !aimbotActive
            setAimbotEnabled(aimbotActive)
            updateToggleButton(btnToggleAimbot, aimbotActive, "AIMBOT")
        }

        btnToggleEsp.setOnClickListener {
            espActive = !espActive
            setEspEnabled(espActive)
            updateToggleButton(btnToggleEsp, espActive, "ESP")
        }

        findViewById<View>(R.id.root_layout).setOnTouchListener { v, event ->
            if (event.action == MotionEvent.ACTION_DOWN) {
                val x = event.x
                val y = event.y
                injectManualTouch(x, y)
                Toast.makeText(
                    this,
                    "Injetado em (${x.toInt()}, ${y.toInt()})",
                    Toast.LENGTH_SHORT
                ).show()
                true
            } else {
                v.onTouchEvent(event)
            }
        }
    }

    private fun startHackThread() {
        if (isHackRunning) return
        isHackRunning = true

        startHack()

        val updateRunnable = object : Runnable {
            override fun run() {
                updateUI()
                handler.postDelayed(this, 500)
            }
        }
        handler.post(updateRunnable)
    }

    private fun updateUI() {
        try {
            val status = getHackStatus()
            val pid = getTargetPid()

            tvStatus.text = status

            if (pid > 0) {
                tvPid.text = getString(R.string.pid_label, pid)
                tvPid.setTextColor(ContextCompat.getColor(this, R.color.colorPrimary))
            } else {
                tvPid.text = getString(R.string.pid_not_found)
                tvPid.setTextColor(ContextCompat.getColor(this, R.color.colorError))
            }

            if (btnToggleAimbot.text.contains("ON") != aimbotActive) {
                updateToggleButton(btnToggleAimbot, aimbotActive, "AIMBOT")
            }
            if (btnToggleEsp.text.contains("ON") != espActive) {
                updateToggleButton(btnToggleEsp, espActive, "ESP")
            }
        } catch (e: Exception) {
            tvStatus.text = "Erro JNI: ${e.message}"
        }
    }

    private fun updateToggleButton(button: Button, isActive: Boolean, label: String) {
        val text = if (isActive) "$label: ON" else "$label: OFF"
        button.text = text
        button.setBackgroundColor(
            ContextCompat.getColor(this, if (isActive) R.color.colorPrimary else R.color.colorSecondary)
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        isHackRunning = false
    }
}
