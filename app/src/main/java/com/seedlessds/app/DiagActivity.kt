package com.seedlessds.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

/** Temporary crash viewer. Runs in its own process so it survives an app crash. */
class DiagActivity : Activity() {
    private lateinit var output: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        output = TextView(this).apply {
            textSize = 11f
            setTextIsSelectable(true)
            text = "1. Tekan BUKA APLIKASI.\n2. Setelah menutup sendiri, buka lagi ikon ini.\n3. Tekan SALIN LOG lalu kirim ke chat."
        }
        fun button(label: String, action: () -> Unit) = Button(this).apply {
            text = label
            setOnClickListener { action() }
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            addView(button("BUKA APLIKASI") {
                File(filesDir, CRASH_FILE).delete()
                startActivity(Intent(this@DiagActivity, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            })
            addView(button("SALIN LOG") {
                val log = report()
                output.text = log
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("log", log))
                Toast.makeText(this@DiagActivity, "Log disalin", Toast.LENGTH_SHORT).show()
            })
            addView(ScrollView(this@DiagActivity).apply { addView(output) })
        }
        setContentView(root)
    }

    private fun report(): String {
        val device = "${Build.MANUFACTURER} ${Build.MODEL} Android ${Build.VERSION.RELEASE} " +
            "(sdk ${Build.VERSION.SDK_INT}) abi=${Build.SUPPORTED_ABIS.joinToString()}"
        val java = runCatching { File(filesDir, CRASH_FILE).readText().take(6000) }
            .getOrDefault("(tidak ada crash Java tercatat)")
        val system = runCatching {
            val lines = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-v", "brief", "-t", "1500"))
                .inputStream.bufferedReader().readLines()
            val important = Regex("AndroidRuntime|FATAL|Fatal signal|^F/|^E/|UnsatisfiedLink|dlopen|linker")
            lines.filter { important.containsMatchIn(it) }.takeLast(80).joinToString("\n")
        }.getOrElse { "logcat gagal: $it" }
        return "$device\n\n== CRASH JAVA ==\n$java\n\n== LOGCAT ==\n$system"
    }

    companion object {
        const val CRASH_FILE = "diag-crash.txt"

        fun record(context: Context) {
            val file = File(context.filesDir, CRASH_FILE)
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, error ->
                runCatching { file.writeText("thread ${thread.name}\n${error.stackTraceToString()}") }
                previous?.uncaughtException(thread, error)
            }
        }
    }
}
