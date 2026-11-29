package com.masar.navigation.tunnel

import android.content.Context
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Mémoire des balises apprises, dans un petit fichier JSON sur le téléphone (aucun envoi). */
class BeaconStore(context: Context, private val io: CoroutineDispatcher) {

    private val file = File(context.applicationContext.filesDir, FILE_NAME)
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(BeaconRecord.serializer())
    private val mutex = Mutex()

    private val _beacons = MutableStateFlow<List<BeaconRecord>>(emptyList())
    val beacons: StateFlow<List<BeaconRecord>> = _beacons.asStateFlow()

    suspend fun load() = mutex.withLock { _beacons.value = withContext(io) { read() } }

    fun inTunnel(tunnelKey: String): List<BeaconRecord> = _beacons.value.filter { it.tunnelKey == tunnelKey }

    /** Remplace les balises d'un tunnel par leur version à jour après un passage. */
    suspend fun replaceTunnel(tunnelKey: String, updated: List<BeaconRecord>) = mutex.withLock {
        _beacons.value = _beacons.value.filterNot { it.tunnelKey == tunnelKey } + updated
        withContext(io) { write(_beacons.value) }
    }

    /** Restauration d'une sauvegarde (changement de téléphone). */
    suspend fun replaceAll(records: List<BeaconRecord>) = mutex.withLock {
        _beacons.value = records
        withContext(io) { write(records) }
    }

    suspend fun clear() = mutex.withLock {
        _beacons.value = emptyList()
        withContext(io) { file.delete() }
    }

    private fun read(): List<BeaconRecord> = try {
        if (file.exists()) json.decodeFromString(serializer, file.readText()) else emptyList()
    } catch (ignored: IOException) {
        emptyList()
    } catch (ignored: SerializationException) {
        emptyList()
    } catch (ignored: IllegalArgumentException) {
        emptyList()
    }

    private fun write(records: List<BeaconRecord>) {
        runCatching {
            val tmp = File(file.parentFile, "$FILE_NAME.tmp")
            tmp.writeText(json.encodeToString(serializer, records))
            tmp.renameTo(file)
        }
    }

    private companion object {
        const val FILE_NAME = "tunnel_beacons.json"
    }
}
