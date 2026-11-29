package com.masar.data.offline

import android.content.Context
import android.net.Uri
import com.masar.core.common.AppError
import com.masar.core.common.Outcome
import com.masar.core.geo.GeoPoint
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
data class PackInfo(
    val region: String,
    val label: String,
    val file: String,
    val bytes: Long = 0,
    val generated: String = "",
    /** « france », « tunisia » : « Toute la France » télécharge tout le groupe. */
    val group: String = "",
    /** Emprise [sud, ouest, nord, est] ; vide pour les anciens packs (alors lus pour savoir ce qu'ils couvrent). */
    val bbox: List<Double> = emptyList(),
) {
    /** Le pack peut contenir ce point (emprise élargie de 0,05° pour les lieux en bordure). */
    fun mayCover(point: GeoPoint): Boolean = bbox.size != PACK_BBOX_SIZE ||
        point.latitude in bbox[SOUTH] - PACK_MARGIN_DEG..bbox[NORTH] + PACK_MARGIN_DEG &&
        point.longitude in bbox[WEST] - PACK_MARGIN_DEG..bbox[EAST] + PACK_MARGIN_DEG
}

private const val PACK_BBOX_SIZE = 4
private const val SOUTH = 0
private const val WEST = 1
private const val NORTH = 2
private const val EAST = 3
private const val PACK_MARGIN_DEG = 0.05

@Serializable
private data class PackCatalog(val version: Int = 1, val packs: List<PackInfo> = emptyList())

/**
 * Packs de données hors ligne (FEATURES L1) : catalogue et fichiers publiés par la CI dans la release
 * « data » du dépôt (GitHub héberge gratuitement), téléchargés à la demande, gardés sur le téléphone.
 * Un pack n'est lu en mémoire qu'à sa première utilisation.
 */
class OfflinePacksRepository(
    context: Context,
    client: OkHttpClient,
    private val io: CoroutineDispatcher,
    /** Dépôt public « masar-data » d'abord ; l'ancien emplacement en secours. */
    private val baseUrls: List<HttpUrl> = DEFAULT_BASE_URLS,
) {
    /** Adresse qui a servi le dernier catalogue : les packs sont téléchargés au même endroit. */
    @Volatile private var baseUrl: HttpUrl = baseUrls.first()

    private val appContext = context.applicationContext
    private val dir = File(appContext.filesDir, DIR_NAME)
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    /** Téléchargements : pas de délai global (fichiers de plusieurs Mo), mais lecture bornée. */
    private val downloadClient = client.newBuilder()
        .callTimeout(0, TimeUnit.SECONDS)
        .readTimeout(DOWNLOAD_READ_TIMEOUT_S, TimeUnit.SECONDS)
        .build()

    /** Packs lus en mémoire : les plus récemment utilisés seulement (toute la France ne tient pas en mémoire). */
    private val loaded = object : LinkedHashMap<String, OfflinePack>(MAX_LOADED + 1, LOAD_FACTOR, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, OfflinePack>?) = size > MAX_LOADED
    }

    private val _catalog = MutableStateFlow<List<PackInfo>>(emptyList())
    val catalog: StateFlow<List<PackInfo>> = _catalog.asStateFlow()

    private val _installed = MutableStateFlow<List<PackInfo>>(emptyList())
    val installed: StateFlow<List<PackInfo>> = _installed.asStateFlow()

    private val _downloading = MutableStateFlow<String?>(null)
    val downloading: StateFlow<String?> = _downloading.asStateFlow()

    /** Lit la liste des packs installés (métadonnées seulement). */
    suspend fun load() = withContext(io) {
        _installed.value = dir.listFiles { f -> f.name.endsWith(META_SUFFIX) }.orEmpty().mapNotNull { file ->
            runCatching { json.decodeFromString(PackInfo.serializer(), file.readText()) }.getOrNull()
        }.sortedBy { it.label }
    }

    suspend fun refreshCatalog(): Outcome<List<PackInfo>> = withContext(io) {
        var failure: Outcome.Failure = Outcome.Failure(AppError.Network)
        for (base in baseUrls) {
            when (val result = fetchCatalog(base)) {
                is Outcome.Success -> {
                    baseUrl = base
                    _catalog.value = result.value
                    return@withContext result
                }
                is Outcome.Failure -> failure = result
            }
        }
        failure
    }

    private fun fetchCatalog(base: HttpUrl): Outcome<List<PackInfo>> {
        val url = base.resolve(CATALOG_FILE) ?: return Outcome.Failure(AppError.InvalidData)
        return try {
            downloadClient.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (response.isSuccessful) {
                    Outcome.Success(
                        json.decodeFromString(PackCatalog.serializer(), response.body?.string().orEmpty()).packs,
                    )
                } else {
                    Outcome.Failure(AppError.Service(response.code))
                }
            }
        } catch (ignored: IOException) {
            Outcome.Failure(AppError.Network)
        } catch (ignored: SerializationException) {
            Outcome.Failure(AppError.InvalidData)
        }
    }

    /** Met à jour les packs installés plus anciens que ceux publiés ; silencieux en cas d'échec. */
    suspend fun updateInstalled() {
        if (_installed.value.isEmpty()) return
        val catalog = (refreshCatalog() as? Outcome.Success)?.value ?: return
        _installed.value.forEach { installed ->
            val latest = catalog.firstOrNull { it.region == installed.region } ?: return@forEach
            if (latest.generated > installed.generated) download(latest)
        }
    }

    /** Télécharge (ou met à jour) un pack, vérifie qu'il se lit, puis le remplace de façon atomique. */
    suspend fun download(info: PackInfo): Outcome<Unit> = withContext(io) {
        _downloading.value = info.region
        try {
            dir.mkdirs()
            val url = baseUrl.resolve(info.file) ?: return@withContext Outcome.Failure(AppError.InvalidData)
            val tmp = File(dir, "${info.region}.tmp")
            downloadClient.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) return@withContext Outcome.Failure(AppError.Service(response.code))
                val body = response.body ?: return@withContext Outcome.Failure(AppError.InvalidData)
                tmp.outputStream().use { out -> body.byteStream().copyTo(out) }
            }
            install(tmp, info)
            Outcome.Success(Unit)
        } catch (ignored: IOException) {
            Outcome.Failure(AppError.Network)
        } catch (ignored: IllegalArgumentException) {
            Outcome.Failure(AppError.InvalidData)
        } catch (ignored: SerializationException) {
            Outcome.Failure(AppError.InvalidData)
        } finally {
            _downloading.value = null
        }
    }

    /**
     * Importe un pack choisi par l'utilisateur (fichier .json.gz téléchargé depuis la page Releases, utile
     * quand le dépôt est privé et que l'appli ne peut pas le télécharger elle-même).
     */
    suspend fun import(open: () -> InputStream?): Outcome<PackInfo> = withContext(io) {
        try {
            dir.mkdirs()
            val tmp = File(dir, "import.tmp")
            val input = open() ?: return@withContext Outcome.Failure(AppError.InvalidData)
            input.use { stream -> tmp.outputStream().use { out -> stream.copyTo(out) } }
            val pack = OfflinePack.parse(readGzip(tmp))
            if (pack.region.isBlank() || !pack.region.all { it.isLetterOrDigit() || it == '-' }) {
                tmp.delete()
                return@withContext Outcome.Failure(AppError.InvalidData)
            }
            val info = PackInfo(
                region = pack.region,
                label = REGION_LABELS[pack.region] ?: pack.region,
                file = "pack-${pack.region}.json.gz",
                generated = pack.generated,
            )
            install(tmp, info, pack)
            Outcome.Success(info)
        } catch (ignored: IOException) {
            Outcome.Failure(AppError.InvalidData)
        } catch (ignored: IllegalArgumentException) {
            Outcome.Failure(AppError.InvalidData)
        } catch (ignored: SerializationException) {
            Outcome.Failure(AppError.InvalidData)
        }
    }

    suspend fun import(uri: Uri): Outcome<PackInfo> = import { appContext.contentResolver.openInputStream(uri) }

    /** Vérifie que le fichier se lit, puis remplace le pack de façon atomique. */
    private suspend fun install(tmp: File, info: PackInfo, parsed: OfflinePack? = null) {
        val pack = parsed ?: OfflinePack.parse(readGzip(tmp))
        val target = packFile(info.region)
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        File(dir, info.region + META_SUFFIX).writeText(
            json.encodeToString(PackInfo.serializer(), info.copy(bytes = target.length())),
        )
        mutex.withLock { loaded[info.region] = pack }
        load()
    }

    suspend fun delete(region: String) = withContext(io) {
        mutex.withLock { loaded.remove(region) }
        packFile(region).delete()
        File(dir, region + META_SUFFIX).delete()
        load()
    }

    /** Pack installé couvrant ce point, lu en mémoire au premier usage ; null s'il n'y en a pas. */
    suspend fun packFor(point: GeoPoint): OfflinePack? = packsNear(point).firstOrNull { it.covers(point) }

    /** Packs dont l'emprise contient ce point : seuls eux sont lus en mémoire. */
    suspend fun packsNear(point: GeoPoint): List<OfflinePack> = withContext(io) {
        mutex.withLock {
            _installed.value.filter { it.mayCover(point) }.mapNotNull { info -> loadLocked(info.region) }
        }
    }

    private fun loadLocked(region: String): OfflinePack? = loaded[region]
        ?: runCatching { OfflinePack.parse(readGzip(packFile(region))) }.getOrNull()?.also { loaded[region] = it }

    /**
     * Télécharge tous les packs d'un groupe (« Toute la France ») qui manquent ou ont une version plus récente ;
     * rend la première erreur, après avoir tenté tous les packs.
     */
    suspend fun downloadGroup(group: String): Outcome<Unit> {
        val catalog = _catalog.value.ifEmpty { (refreshCatalog() as? Outcome.Success)?.value.orEmpty() }
        var failure: Outcome.Failure? = null
        catalog.filter { it.group == group }.forEach { available ->
            val installed = _installed.value.firstOrNull { it.region == available.region }
            if (installed == null || available.generated > installed.generated) {
                (download(available) as? Outcome.Failure)?.let { failure = failure ?: it }
            }
        }
        return failure ?: Outcome.Success(Unit)
    }

    /** Supprime tous les packs installés d'un groupe. */
    suspend fun deleteGroup(group: String) {
        _installed.value.filter { it.group == group }.forEach { delete(it.region) }
    }

    private fun packFile(region: String) = File(dir, "$region.json.gz")

    private fun readGzip(file: File): String = GZIPInputStream(file.inputStream()).bufferedReader().use {
        it.readText()
    }

    private companion object {
        const val DIR_NAME = "packs"
        const val META_SUFFIX = ".info.json"
        const val CATALOG_FILE = "packs.json"
        const val DOWNLOAD_READ_TIMEOUT_S = 60L
        const val MAX_LOADED = 5
        const val LOAD_FACTOR = 0.75f
        val DEFAULT_BASE_URLS = listOf(
            "https://github.com/b-badis/masar-data/releases/download/data/".toHttpUrl(),
            "https://github.com/b-badis/Masar/releases/download/data/".toHttpUrl(),
        )
        val REGION_LABELS = mapOf("ile-de-france" to "Île-de-France", "tunisia" to "Tunisie")
    }
}
