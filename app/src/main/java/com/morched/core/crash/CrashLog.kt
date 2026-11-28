package com.morched.core.crash

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Journal local des plantages (usage personnel, aucun service tiers).
 * Le fichier est consultable depuis l'appli ; il est tronqué pour rester petit.
 */
object CrashLog {

    private const val FILE_NAME = "crash.log"
    private const val MAX_SIZE_BYTES = 64 * 1024

    fun install(context: Context) {
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { append(file, thread, throwable) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun read(context: Context): String {
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        return if (file.exists()) file.readText() else ""
    }

    private fun append(file: File, thread: Thread, throwable: Throwable) {
        val trace = StringWriter().also { throwable.printStackTrace(PrintWriter(it)) }.toString()
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())
        val entry = "=== $date [${thread.name}] ===\n$trace\n"
        val content = (if (file.exists()) file.readText() else "") + entry
        file.writeText(content.takeLast(MAX_SIZE_BYTES))
    }
}
