package com.pessoal.alarmewhats

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Tela cheia que aparece por cima da tela de bloqueio enquanto o alarme toca. */
class AlarmActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        if (!AlarmPlayer.isRinging) {
            finish()
            return
        }

        val dp = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0B5D33"))
            setPadding((24 * dp).toInt(), 0, (24 * dp).toInt(), 0)
        }

        root.addView(TextView(this).apply {
            text = "🔔"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 72f)
            gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            text = "Mensagem no WhatsApp de"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            text = AlarmPlayer.currentSender ?: ""
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f)
            gravity = Gravity.CENTER
            setPadding(0, (8 * dp).toInt(), 0, (48 * dp).toInt())
        })
        root.addView(Button(this).apply {
            text = "PARAR"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            setOnClickListener { AlarmPlayer.stop(this@AlarmActivity) }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (80 * dp).toInt()))

        setContentView(root)
        AlarmPlayer.onStopped = { runOnUiThread { finish() } }
    }

    override fun onDestroy() {
        super.onDestroy()
        AlarmPlayer.onStopped = null
    }
}
