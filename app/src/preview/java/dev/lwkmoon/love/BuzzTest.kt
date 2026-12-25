package dev.lwkmoon.love

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.*
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

/** Shows a number and plays one buzz, to find out which kinds a phone really plays. Not part of the store version. */
class BuzzTest : Activity() {
    private lateinit var text: TextView
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        text = TextView(this).apply { setTextColor(Color.WHITE); setBackgroundColor(Color.BLACK); textSize = 120f; gravity = Gravity.CENTER }
        setContentView(text); show(intent)
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); show(i) }

    private fun show(i: Intent) {
        text.text = i.getStringExtra("n") ?: ""
        val v = getSystemService(Vibrator::class.java); val at = Handler(Looper.getMainLooper())
        when (i.getStringExtra("how")) {
            "app" -> at.postDelayed({ v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 1500), intArrayOf(0, 255), -1), VibrationAttributes.createForUsage(VibrationAttributes.USAGE_COMMUNICATION_REQUEST)) }, 600)
            // Exactly what the phone app plays while it rings, stopped after the first buzz
            "call" -> at.postDelayed({
                v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 1500, 2000), 0), VibrationAttributes.createForUsage(VibrationAttributes.USAGE_RINGTONE))
                at.postDelayed({ v.cancel() }, 1600)
            }, 600)
            "end" -> finish()
        }
    }
}
