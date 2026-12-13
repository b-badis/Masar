package com.masar.core.crash

import android.content.Context
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Journal de diagnostic local : événements du guidage (recalculs, pertes du GPS, sauts ignorés, voix, micro,
 * batterie). Jamais de position ni d'adresse ; rien n'est envoyé, l'utilisateur peut le partager lui-même
 * (Réglages › Journal de diagnostic). Tronqué pour rester petit.
 */
object DiagnosticLog {
    private const val FILE_NAME = "diagnostic.log"
    private const val MAX_SIZE_BYTES = 48 * 1024
    private const val KEEP_BYTES = 32 * 1024

    @Volatile private var file: File? = null

    /** Écritures hors du fil principal (le micro et la voix rapportent depuis celui-ci). */
    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor()

    fun install(context: Context) {
        file = File(context.applicationContext.filesDir, FILE_NAME)
    }

    fun add(event: String) {
        val target = file ?: return
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())
        writer.execute { write(target, date, event) }
    }

    @Synchronized
    private fun write(target: File, date: String, event: String) {
        try {
            target.appendText("$date  $event\n")
            if (target.length() > MAX_SIZE_BYTES) target.writeText(target.readText().takeLast(KEEP_BYTES))
        } catch (ignored: IOException) {
            // Journal facultatif : une écriture ratée ne doit jamais gêner le guidage.
        }
    }

    private val counts = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /** Événement fréquent (saut du GPS…) : compté, puis noté une seule fois par [flushCounts]. */
    fun count(event: String) {
        counts.merge(event, 1, Int::plus)
    }

    /** Fin du trajet : une ligne par événement compté (« saut du GPS ignoré ×12 »). */
    fun flushCounts() {
        val snapshot = counts.toMap()
        counts.clear()
        snapshot.forEach { (event, n) -> add("$event ×$n") }
    }

    @Synchronized
    fun read(): String = try {
        file?.takeIf { it.exists() }?.readText().orEmpty()
    } catch (ignored: IOException) {
        ""
    }

    @Synchronized
    fun clear() {
        file?.delete()
    }
}
