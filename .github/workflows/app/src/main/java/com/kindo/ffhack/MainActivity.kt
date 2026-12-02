package com.kindo.ffhack

import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import android.graphics.Color
import android.util.TypedValue

class MainActivity : AppCompatActivity() {

    companion object {
        init {
            System.loadLibrary("ffhack")
        }
    }

    external fun startHack()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Overlay para feedback visual (Opcional)
        val overlay = FrameLayout(this)
        val statusText = TextView(this).apply {
            text = "Hack Ativo: ESP + Aimbot\nToque em qualquer lugar para iniciar"
            setTextColor(Color.WHITE)
            textSize = 18f
            gravity = Gravity.CENTER
            setBackgroundColor(Color.argb(150, 0, 0, 0))
        }
        overlay.addView(statusText)
        addContentView(overlay, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        // Inicia o Hack
        startHack()
    }
}