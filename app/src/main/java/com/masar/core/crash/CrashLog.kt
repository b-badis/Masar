package com.masar.core.crash

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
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

    /** Date de la dernière fermeture déjà notée. */
    private const val EXIT_MARKER_NAME = "exit.last"
    private const val MAX_EXITS = 10
    private const val ANR_TRACE_LINES = 40
    private const val KILOBYTES_PER_MEGABYTE = 1024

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

    /**
     * Fermetures de l'appli que le gestionnaire d'erreurs ne voit pas (Android 11+) : appli figée (ANR), plantage
     * natif, mémoire saturée, ou tuée en arrière-plan par le système ou l'optimisation de batterie du fabricant.
     * Ajoutées au journal une seule fois chacune. À appeler hors du fil principal.
     */
    fun recordExitReasons(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val app = context.applicationContext
        val manager = app.getSystemService(ActivityManager::class.java) ?: return
        val marker = File(app.filesDir, EXIT_MARKER_NAME)
        val since = marker.takeIf { it.exists() }?.readText()?.trim()?.toLongOrNull() ?: 0L
        val exits = runCatching { manager.getHistoricalProcessExitReasons(null, 0, MAX_EXITS) }
            .getOrNull().orEmpty()
            .filter { it.timestamp > since }
        if (exits.isEmpty()) return
        marker.writeText(exits.maxOf { it.timestamp }.toString())
        val entries = exits.sortedBy { it.timestamp }.mapNotNull { exit ->
            val label = exitLabel(exit.reason) ?: return@mapNotNull null
            val date = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date(exit.timestamp))
            val details = listOfNotNull(
                "importance ${exit.importance}",
                exit.description?.takeIf { it.isNotBlank() },
                "mémoire ${exit.pss / KILOBYTES_PER_MEGABYTE} Mo".takeIf { exit.pss > 0 },
            ).joinToString(" · ")
            val anr = if (exit.reason == ApplicationExitInfo.REASON_ANR) anrExcerpt(exit) else ""
            "=== $date [fermeture : $label] ===\n$details\n$anr"
        }
        if (entries.isEmpty()) return
        val file = File(app.filesDir, FILE_NAME)
        val content = (if (file.exists()) file.readText() else "") + entries.joinToString("\n", postfix = "\n")
        file.writeText(content.takeLast(MAX_SIZE_BYTES))
    }

    /** Raison de fermeture digne du journal, ou null (fermeture normale, mise à jour, arrêt demandé). */
    fun exitLabel(reason: Int): String? = when (reason) {
        ApplicationExitInfo.REASON_ANR -> "appli figée (ANR)"
        ApplicationExitInfo.REASON_CRASH -> "plantage"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "plantage natif"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "mémoire saturée"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "ressources excessives"
        ApplicationExitInfo.REASON_SIGNALED -> "tuée par le système"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "échec au démarrage"
        ApplicationExitInfo.REASON_FREEZER -> "gelée en arrière-plan"
        ApplicationExitInfo.REASON_OTHER -> "fermée par le système"
        ApplicationExitInfo.REASON_UNKNOWN -> "raison inconnue"
        else -> null
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.R)
    private fun anrExcerpt(exit: ApplicationExitInfo): String = runCatching {
        exit.traceInputStream?.bufferedReader()?.use { reader ->
            reader.lineSequence().take(ANR_TRACE_LINES).joinToString("\n", postfix = "\n")
        }
    }.getOrNull().orEmpty()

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
