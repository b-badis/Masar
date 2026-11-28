package com.morched.data.notes

import android.content.Context
import com.morched.core.geo.GeoPoint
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

/**
 * Notes de route personnelles (FEATURES F1–F4 en usage personnel) : stockées dans un petit fichier JSON
 * sur le téléphone, jamais envoyées. Les notes expirées sont retirées à chaque lecture.
 */
class RoadNotesStore(context: Context, private val io: CoroutineDispatcher, private val clock: () -> Long) {

    private val file = File(context.applicationContext.filesDir, FILE_NAME)
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(RoadNote.serializer())
    private val mutex = Mutex()

    private val _notes = MutableStateFlow<List<RoadNote>>(emptyList())
    val notes: StateFlow<List<RoadNote>> = _notes.asStateFlow()

    suspend fun load() = mutex.withLock {
        val stored = withContext(io) { read() }
        val now = clock()
        _notes.value = stored.filterNot { it.isExpired(now) }
        if (_notes.value.size != stored.size) withContext(io) { write(_notes.value) }
    }

    suspend fun add(type: RoadNoteType, location: GeoPoint, bearing: Float?): RoadNote = mutex.withLock {
        val now = clock()
        val note = RoadNote(
            id = now,
            type = type,
            lat = location.latitude,
            lon = location.longitude,
            bearing = bearing,
            createdAt = now,
            expiresAt = now + type.lifetimeMillis,
        )
        _notes.value = _notes.value.filterNot { it.isExpired(now) } + note
        withContext(io) { write(_notes.value) }
        note
    }

    /** « Toujours là ? » → oui : la note est prolongée de sa durée de vie. */
    suspend fun confirm(id: Long) = update(id) { it.copy(expiresAt = clock() + it.type.lifetimeMillis) }

    /** « Plus là » ou annulation : la note est supprimée. */
    suspend fun remove(id: Long) = mutex.withLock {
        _notes.value = _notes.value.filterNot { it.id == id }
        withContext(io) { write(_notes.value) }
    }

    suspend fun clear() = mutex.withLock {
        _notes.value = emptyList()
        withContext(io) { file.delete() }
    }

    private suspend fun update(id: Long, transform: (RoadNote) -> RoadNote) = mutex.withLock {
        _notes.value = _notes.value.map { if (it.id == id) transform(it) else it }
        withContext(io) { write(_notes.value) }
    }

    private fun read(): List<RoadNote> = try {
        if (file.exists()) json.decodeFromString(serializer, file.readText()) else emptyList()
    } catch (ignored: IOException) {
        emptyList()
    } catch (ignored: SerializationException) {
        emptyList()
    } catch (ignored: IllegalArgumentException) {
        emptyList()
    }

    private fun write(notes: List<RoadNote>) {
        runCatching {
            val tmp = File(file.parentFile, "$FILE_NAME.tmp")
            tmp.writeText(json.encodeToString(serializer, notes))
            tmp.renameTo(file)
        }
    }

    private companion object {
        const val FILE_NAME = "road_notes.json"
    }
}
