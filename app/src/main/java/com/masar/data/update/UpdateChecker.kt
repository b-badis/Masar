package com.masar.data.update

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.masar.core.network.execute
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/** Version plus récente publiée sur GitHub : numéro de build, libellé et fichier pour ce téléphone. */
data class AvailableUpdate(val build: Int, val label: String, val apkUrl: String, val bytes: Long)

/**
 * Mises à jour de la version de test (publiée sur GitHub, hors Play Store) : vérifie la dernière version,
 * télécharge l'APK adapté au processeur du téléphone, puis Android demande « Installer ? ». Rien n'est
 * installé sans l'accord de l'utilisateur ; ses données sont gardées (même signature).
 */
class UpdateChecker(
    private val client: OkHttpClient,
    private val io: CoroutineDispatcher,
    private val releaseUrl: String = RELEASE_URL,
) {
    /**
     * Nouvelle version si elle est plus récente que [currentBuild] ; succès vide si Masar est à jour ;
     * échec si la vérification n'a pas pu se faire (pas de réseau, GitHub indisponible).
     */
    suspend fun check(currentBuild: Int, abis: List<String> = Build.SUPPORTED_ABIS.toList()): Result<AvailableUpdate?> =
        withContext(io) {
            try {
                val response = client.execute(
                    Request.Builder().url(releaseUrl).header("Accept", "application/vnd.github+json").build(),
                )
                if (!response.isSuccessful) {
                    Result.failure(IOException("HTTP ${response.code}"))
                } else {
                    Result.success(parse(response.body, currentBuild, abis))
                }
            } catch (e: IOException) {
                Result.failure(e)
            } catch (e: SerializationException) {
                Result.failure(e)
            } catch (e: IllegalArgumentException) {
                Result.failure(e)
            }
        }

    /**
     * Client du téléchargement : sans limite de durée totale (16 Mo sur une connexion mobile dépassent
     * largement les 20 s des autres requêtes), mais coupé si plus rien n'arrive pendant 30 s.
     */
    private val downloadClient by lazy {
        client.newBuilder()
            .callTimeout(0, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(DOWNLOAD_READ_TIMEOUT_S, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    /** Télécharge l'APK dans le cache de l'appli ([onProgress] : 0 à 1) ; le fichier, ou null en cas d'échec. */
    suspend fun download(context: Context, update: AvailableUpdate, onProgress: (Float) -> Unit = {}): File? =
        withContext(io) {
            // Déjà téléchargée (installateur fermé sans installer) : pas de second téléchargement.
            downloaded(context, update)?.let { return@withContext it }
            val dir = File(context.cacheDir, UPDATES_DIR).apply { mkdirs() }
            val file = File(dir, "masar-${update.build}.apk")
            val partial = File(dir, "masar-${update.build}.part")
            try {
                downloadClient.newCall(Request.Builder().url(update.apkUrl).build()).execute().use { response ->
                    val body = response.body
                    if (!response.isSuccessful) return@withContext null
                    val total = body.contentLength().takeIf { it > 0 } ?: update.bytes
                    partial.outputStream().use { out ->
                        body.byteStream().use { input -> copy(input, out, total, onProgress) }
                    }
                }
                dir.listFiles()?.filter { it != partial }?.forEach { it.delete() }
                if (partial.renameTo(file)) file else null
            } catch (ignored: IOException) {
                partial.delete()
                null
            }
        }

    /** L'APK de cette version, s'il est déjà entièrement téléchargé. */
    fun downloaded(context: Context, update: AvailableUpdate): File? =
        File(File(context.cacheDir, UPDATES_DIR), "masar-${update.build}.apk")
            .takeIf { it.isFile && it.length() > 0 && (update.bytes <= 0 || it.length() == update.bytes) }

    private fun copy(input: java.io.InputStream, out: java.io.OutputStream, total: Long, onProgress: (Float) -> Unit) {
        val buffer = ByteArray(BUFFER_BYTES)
        var done = 0L
        var lastShown = -1
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
            done += read
            val percent = if (total > 0) (done * PERCENT / total).toInt() else 0
            if (percent != lastShown) {
                lastShown = percent
                onProgress(percent / PERCENT.toFloat())
            }
        }
    }

    companion object {
        private const val DOWNLOAD_READ_TIMEOUT_S = 30L
        private const val BUFFER_BYTES = 64 * 1024
        private const val PERCENT = 100L
        const val RELEASE_URL = "https://api.github.com/repos/b-badis/Masar/releases/tags/dev"
        const val UPDATES_DIR = "updates"
        private val json = Json { ignoreUnknownKeys = true }
        private val VERSION = Regex("""Version \*\*(\d+\.\d+\.(\d+))-""")

        internal fun parse(body: String, currentBuild: Int, abis: List<String>): AvailableUpdate? {
            val release = json.decodeFromString(Release.serializer(), body)
            val match = VERSION.find(release.body) ?: return null
            val build = match.groupValues[2].toIntOrNull()?.takeIf { it > currentBuild } ?: return null
            return assetFor(release.assets, abis)?.let { AvailableUpdate(build, match.groupValues[1], it.url, it.size) }
        }

        /** Le fichier pour ce processeur : arm64 (téléphones récents), armv7 (anciens), x86_64 (émulateur). */
        private fun assetFor(assets: List<Asset>, abis: List<String>): Asset? {
            val apks = assets.filter { it.name.endsWith(".apk") }
            for (abi in abis) {
                val key = when (abi) {
                    "arm64-v8a" -> "arm64"
                    "armeabi-v7a" -> "armv7"
                    "x86_64" -> "x86_64"
                    else -> continue
                }
                apks.firstOrNull { it.name.contains(key) }?.let { return it }
            }
            return null
        }

        /** Ouvre l'installateur d'Android sur l'APK téléchargé (l'utilisateur confirme). */
        fun install(context: Context, apk: File): Boolean {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching { context.startActivity(intent) }.isSuccess
        }

        /** Android 8+ : l'utilisateur doit autoriser Masar à installer des applis (une seule fois). */
        fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

        fun openInstallPermission(context: Context) {
            val intent = Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                .setData("package:${context.packageName}".toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }

    @Serializable
    internal data class Release(val body: String = "", val assets: List<Asset> = emptyList())

    @Serializable
    internal data class Asset(
        val name: String = "",
        @kotlinx.serialization.SerialName("browser_download_url") val url: String = "",
        val size: Long = 0,
    )
}
