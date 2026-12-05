package com.masar.data.trips

import android.content.Context
import com.masar.navigation.TripQualityReport
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** Bilans des 20 derniers trajets, dans un fichier privé de l'appli. Jamais envoyés. */
class TripQualityStore(context: Context) {
    private val file = File(context.applicationContext.filesDir, FILE_NAME)
    private val json = Json { ignoreUnknownKeys = true }
    private val _reports = MutableStateFlow<List<TripQualityReport>>(emptyList())
    val reports: StateFlow<List<TripQualityReport>> = _reports.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        _reports.value = runCatching { json.decodeFromString<List<TripQualityReport>>(file.readText()) }
            .getOrDefault(emptyList())
    }

    suspend fun add(report: TripQualityReport) = withContext(Dispatchers.IO) {
        val updated = (listOf(report) + _reports.value).take(MAX_REPORTS)
        _reports.value = updated
        runCatching { file.writeText(json.encodeToString(updated)) }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        _reports.value = emptyList()
        file.delete()
    }

    private companion object {
        const val FILE_NAME = "trip-quality.json"
        const val MAX_REPORTS = 20
    }
}
