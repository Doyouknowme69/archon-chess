package com.archon.chess

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup.LayoutParams
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * Pure Android crash diagnostic screen running in its own `:crash` process.
 * Deliberately uses zero Compose, zero JNI, zero JSON, and zero WorkManager.
 */
class CrashReportActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val logText = loadCrashText()
        val pad = dp(16)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0E1014"))
            setPadding(pad, dp(42), pad, dp(24))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }

        val title = TextView(this).apply {
            text = "ARCHON Chess hit a startup error"
            setTextColor(Color.parseColor("#E6B85C"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(0, 0, 0, dp(6))
        }
        root.addView(title)

        val subtitle = TextView(this).apply {
            text = "Copy the error log below and share it so we can fix it cleanly."
            setTextColor(Color.parseColor("#9AA1AE"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, 0, 0, dp(12))
        }
        root.addView(subtitle)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#171A21"))
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        val traceView = TextView(this).apply {
            text = logText
            setTextColor(Color.parseColor("#F4F5F7"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        scroll.addView(traceView)
        root.addView(scroll)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, 0)
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }

        val copyBtn = Button(this).apply {
            text = "Copy Error Log"
            setTextColor(Color.parseColor("#241B08"))
            setBackgroundColor(Color.parseColor("#E6B85C"))
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("ARCHON Crash Log", logText))
                Toast.makeText(this@CrashReportActivity, "Error log copied", Toast.LENGTH_SHORT).show()
            }
        }
        actions.addView(copyBtn)

        val restartBtn = Button(this).apply {
            text = "Restart App"
            setTextColor(Color.parseColor("#071E13"))
            setBackgroundColor(Color.parseColor("#38C985"))
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(8)
            }
            setOnClickListener {
                try {
                    File(filesDir, ArchonApp.CRASH_FILE_NAME).delete()
                } catch (_: Throwable) {
                }
                val restart = Intent(this@CrashReportActivity, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
                startActivity(restart)
                finish()
            }
        }
        actions.addView(restartBtn)

        root.addView(actions)
        setContentView(root)
    }

    private fun loadCrashText(): String {
        val fromExtra = intent?.getStringExtra(ArchonApp.EXTRA_CRASH_LOG)
        if (!fromExtra.isNullOrBlank()) return fromExtra
        return try {
            val file = File(filesDir, ArchonApp.CRASH_FILE_NAME)
            if (file.exists()) file.readText(Charsets.UTF_8) else "No saved crash report found."
        } catch (t: Throwable) {
            "Failed to read saved crash report: ${t.message}"
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()
}
