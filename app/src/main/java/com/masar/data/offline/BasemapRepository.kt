package com.masar.data.offline

import android.content.Context
import com.masar.core.common.AppError
import com.masar.core.common.Outcome
import com.masar.core.geo.GeoPoint
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** Fond de carte d'une région : fichier PMTiles et rectangle couvert [sud, ouest, nord, est]. */
@Serializable
data class MapInfo(
    val region: String,
    val label: String,
    val file: String,
    val bytes: Long = 0,
    val bbox: List<Double> = emptyList(),
    val generated: String = "",
) {
    fun covers(point: GeoPoint): Boolean = bbox.size == BBOX_SIZE &&
        point.latitude in bbox[SOUTH]..bbox[NORTH] &&
        point.longitude in bbox[WEST]..bbox[EAST]
}

private const val BBOX_SIZE = 4
private const val SOUTH = 0
private const val WEST = 1
private const val NORTH = 2
private const val EAST = 3

@Serializable
private data class MapCatalog(
    val version: Int = 1,
    val assets: String = "map-assets.zip",
    val assetsBytes: Long = 0,
    val maps: List<MapInfo> = emptyList(),
)

/**
 * Fond de carte hors ligne (FEATURES L1) : extraits Protomaps par région publiés dans la release « basemap » du
 * dépôt public masar-data, avec polices et icônes. Une fois téléchargée, la carte s'affiche sans réseau.
 */
class BasemapRepository(
    context: Context,
    client: OkHttpClient,
    private val io: CoroutineDispatcher,
    private val baseUrl: HttpUrl = "https://github.com/b-badis/masar-data/releases/download/basemap/".toHttpUrl(),
) {
    private val dir = File(context.applicationContext.filesDir, "basemap")
    private val assetsDir = File(dir, "assets")
    private val json = Json { ignoreUnknownKeys = true }
    private val client = client.newBuilder()
        .callTimeout(0, TimeUnit.SECONDS)
        .readTimeout(READ_TIMEOUT_S, TimeUnit.SECONDS)
        .build()
    private var catalogAssets: Pair<String, Long>? = null

    private val _catalog = MutableStateFlow<List<MapInfo>>(emptyList())
    val catalog: StateFlow<List<MapInfo>> = _catalog.asStateFlow()

    private val _installed = MutableStateFlow<List<MapInfo>>(emptyList())
    val installed: StateFlow<List<MapInfo>> = _installed.asStateFlow()

    private val _downloading = MutableStateFlow<String?>(null)
    val downloading: StateFlow<String?> = _downloading.asStateFlow()

    suspend fun load() = withContext(io) {
        _installed.value = dir.listFiles { f -> f.name.endsWith(META_SUFFIX) }.orEmpty().mapNotNull { file ->
            runCatching { json.decodeFromString(MapInfo.serializer(), file.readText()) }.getOrNull()
        }.filter { File(dir, it.file).exists() }
    }

    suspend fun refreshCatalog(): Outcome<List<MapInfo>> = withContext(io) {
        val text = get(CATALOG) ?: return@withContext Outcome.Failure(AppError.Network)
        try {
            val catalog = json.decodeFromString(MapCatalog.serializer(), text)
            catalogAssets = catalog.assets to catalog.assetsBytes
            _catalog.value = catalog.maps
            Outcome.Success(catalog.maps)
        } catch (ignored: SerializationException) {
            Outcome.Failure(AppError.InvalidData)
        }
    }

    /** Télécharge la carte (et, la première fois, polices et icônes), puis la rend disponible. */
    suspend fun download(info: MapInfo): Outcome<Unit> = withContext(io) {
        _downloading.value = info.region
        try {
            dir.mkdirs()
            if (!File(assetsDir, "styles").exists()) {
                downloadAssets()
                    ?: return@withContext Outcome.Failure(AppError.Network)
            }
            val target = File(dir, info.file)
            if (!downloadTo(info.file, target)) return@withContext Outcome.Failure(AppError.Network)
            File(
                dir,
                info.region + META_SUFFIX,
            ).writeText(json.encodeToString(MapInfo.serializer(), info.copy(bytes = target.length())))
            load()
            Outcome.Success(Unit)
        } finally {
            _downloading.value = null
        }
    }

    /**
     * Cartes installées dont une version plus récente est publiée (reconstruites chaque semaine depuis
     * OpenStreetMap) : téléchargées à nouveau, l'ancienne reste affichée jusqu'à la fin. Renvoie leur nombre.
     */
    suspend fun updateOutdated(): Int {
        load()
        if (_installed.value.isEmpty() || refreshCatalog() !is Outcome.Success) return 0
        val newer = _installed.value.mapNotNull { installed ->
            _catalog.value.firstOrNull { it.region == installed.region }
                ?.takeIf { it.generated.isNotBlank() && it.generated > installed.generated }
        }
        return newer.count { download(it) is Outcome.Success }
    }

    suspend fun delete(region: String) = withContext(io) {
        _installed.value.firstOrNull { it.region == region }?.let { File(dir, it.file).delete() }
        File(dir, region + META_SUFFIX).delete()
        load()
        if (_installed.value.isEmpty()) assetsDir.deleteRecursively()
    }

    /**
     * Style MapLibre pour une carte installée couvrant [point] : sources, polices et icônes pointent vers les
     * fichiers du téléphone. Null : pas de carte hors ligne ici (on garde le fond de carte en ligne).
     */
    suspend fun localStyle(point: GeoPoint, dark: Boolean, language: String): String? = withContext(io) {
        val map = _installed.value.firstOrNull { it.covers(point) } ?: return@withContext null
        val lang = if (language in setOf("fr", "en", "ar")) language else "fr"
        val template = File(assetsDir, "styles/style-${if (dark) "dark" else "light"}-$lang.json")
        if (!template.exists()) return@withContext null
        template.readText()
            .replace("\"PMTILES\"", "\"pmtiles://file://${File(dir, map.file).absolutePath}\"")
            .replace("GLYPHS/", "file://${File(assetsDir, "fonts").absolutePath}/")
            .replace("SPRITE/", "file://${File(assetsDir, "sprites").absolutePath}/")
    }

    private fun downloadAssets(): Unit? {
        val (name, _) = catalogAssets ?: ("map-assets.zip" to 0L)
        val zip = File(dir, "assets.tmp")
        if (!downloadTo(name, zip)) return null
        val tmpDir = File(dir, "assets.new").apply {
            deleteRecursively()
            mkdirs()
        }
        ZipInputStream(zip.inputStream().buffered()).use { input -> unzip(input, tmpDir) }
        zip.delete()
        assetsDir.deleteRecursively()
        return if (tmpDir.renameTo(assetsDir)) Unit else null
    }

    private fun unzip(input: ZipInputStream, into: File) {
        val root = into.canonicalPath
        generateSequence { input.nextEntry }.forEach { entry ->
            val out = File(into, entry.name).canonicalFile
            // Aucun chemin ne doit sortir du dossier (archive malveillante).
            if (!out.path.startsWith(root)) return@forEach
            if (entry.isDirectory) {
                out.mkdirs()
            } else {
                out.parentFile?.mkdirs()
                out.outputStream().use { input.copyTo(it) }
            }
        }
    }

    private fun downloadTo(name: String, target: File): Boolean {
        val url = baseUrl.resolve(name) ?: return false
        val tmp = File(target.parentFile, target.name + ".part")
        return try {
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                val body = response.body
                if (!response.isSuccessful) return false
                tmp.outputStream().use { out -> body.byteStream().copyTo(out) }
            }
            tmp.renameTo(target) ||
                run {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
        } catch (ignored: IOException) {
            tmp.delete()
            false
        }
    }

    private fun get(name: String): String? = try {
        val url = baseUrl.resolve(name) ?: return null
        client.newCall(Request.Builder().url(url).build()).execute().use {
            if (it.isSuccessful) it.body.string() else null
        }
    } catch (ignored: IOException) {
        null
    }

    private companion object {
        const val CATALOG = "basemaps.json"
        const val META_SUFFIX = ".map.json"
        const val READ_TIMEOUT_S = 60L
    }
}
