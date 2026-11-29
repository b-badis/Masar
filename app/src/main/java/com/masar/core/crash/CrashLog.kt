package com.masar.core.crash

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

    /** Présent quand l'appli s'est fermée sur une erreur depuis la dernière ouverture. */
    private const val PENDING_NAME = "crash.pending"
    private const val MAX_SIZE_BYTES = 64 * 1024

    fun install(context: Context) {
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                append(file, thread, throwable)
                File(file.parentFile, PENDING_NAME).writeText(trace(throwable))
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun read(context: Context): String {
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        return if (file.exists()) file.readText() else ""
    }

    /** Trace du dernier plantage pas encore signalé (proposée au lancement suivant), ou null. */
    fun pending(context: Context): String? = File(context.applicationContext.filesDir, PENDING_NAME).takeIf {
        it.exists()
    }?.readText()?.takeIf { it.isNotBlank() }

    /** Le plantage a été partagé ou ignoré : on ne le propose plus. */
    fun dismissPending(context: Context) {
        File(context.applicationContext.filesDir, PENDING_NAME).delete()
    }

    private fun trace(throwable: Throwable): String =
        StringWriter().also { throwable.printStackTrace(PrintWriter(it)) }.toString()

    private fun append(file: File, thread: Thread, throwable: Throwable) {
        val trace = trace(throwable)
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())
        val entry = "=== $date [${thread.name}] ===\n$trace\n"
        val content = (if (file.exists()) file.readText() else "") + entry
        file.writeText(content.takeLast(MAX_SIZE_BYTES))
    }
}
