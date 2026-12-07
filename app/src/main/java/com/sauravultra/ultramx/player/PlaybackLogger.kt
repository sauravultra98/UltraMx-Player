package com.sauravultra.ultramx.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PlaybackLogger {
    private const val FILE_NAME = "ultramx_playback.log"
    private const val MAX_LINES = 400
    private val lock = Any()
    private val timeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    fun log(context: Context, message: String) {
        val line = "${timeFmt.format(Date())} | $message"
        synchronized(lock) {
            try {
                val file = File(context.applicationContext.filesDir, FILE_NAME)
                val existing = if (file.exists()) file.readLines() else emptyList()
                val updated = (existing + line).takeLast(MAX_LINES)
                file.writeText(updated.joinToString("\n") + "\n")
            } catch (_: Exception) {
            }
        }
    }

    fun readAll(context: Context): String {
        synchronized(lock) {
            return try {
                val file = File(context.applicationContext.filesDir, FILE_NAME)
                if (!file.exists()) "No playback logs recorded yet."
                else file.readText().ifBlank { "No playback logs recorded yet." }
            } catch (e: Exception) {
                "Failed to read logs: ${e.localizedMessage}"
            }
        }
    }

    fun clear(context: Context) {
        synchronized(lock) {
            try {
                val file = File(context.applicationContext.filesDir, FILE_NAME)
                if (file.exists()) file.delete()
            } catch (_: Exception) {
            }
        }
    }

    fun copyToClipboard(context: Context) {
        val text = readAll(context)
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("UltraMx Playback Logs", text))
        Toast.makeText(context, "Playback logs copied to clipboard", Toast.LENGTH_SHORT).show()
    }
}
