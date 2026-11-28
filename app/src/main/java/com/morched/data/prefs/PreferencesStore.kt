package com.morched.data.prefs

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.morched.data.routing.RouteOptions
import com.morched.data.search.Place
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Données de l'utilisateur, stockées uniquement sur le téléphone : options d'itinéraire, favoris, historique. */
class PreferencesStore(context: Context, private val io: CoroutineDispatcher) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences by lazy {
        appContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
    }
    private val json = Json { ignoreUnknownKeys = true }

    private val _routeOptions = MutableStateFlow(RouteOptions())
    val routeOptions: StateFlow<RouteOptions> = _routeOptions.asStateFlow()

    private val _home = MutableStateFlow<Place?>(null)
    val home: StateFlow<Place?> = _home.asStateFlow()

    private val _work = MutableStateFlow<Place?>(null)
    val work: StateFlow<Place?> = _work.asStateFlow()

    private val _history = MutableStateFlow<List<Place>>(emptyList())
    val history: StateFlow<List<Place>> = _history.asStateFlow()

    private val _voiceEnabled = MutableStateFlow(true)
    val voiceEnabled: StateFlow<Boolean> = _voiceEnabled.asStateFlow()

    /** Lecture initiale hors du fil principal (docs/QUALITE.md §3.2). */
    suspend fun load() = withContext(io) {
        _routeOptions.value = RouteOptions(
            avoidTolls = prefs.getBoolean(KEY_AVOID_TOLLS, false),
            avoidHighways = prefs.getBoolean(KEY_AVOID_HIGHWAYS, false),
            avoidFerries = prefs.getBoolean(KEY_AVOID_FERRIES, false),
        )
        _home.value = readPlace(KEY_HOME)
        _work.value = readPlace(KEY_WORK)
        _history.value = readHistory()
        _voiceEnabled.value = prefs.getBoolean(KEY_VOICE, true)
    }

    suspend fun setRouteOptions(options: RouteOptions) {
        _routeOptions.value = options
        write {
            putBoolean(KEY_AVOID_TOLLS, options.avoidTolls)
            putBoolean(KEY_AVOID_HIGHWAYS, options.avoidHighways)
            putBoolean(KEY_AVOID_FERRIES, options.avoidFerries)
        }
    }

    suspend fun setHome(place: Place?) {
        _home.value = place
        write { putPlace(KEY_HOME, place) }
    }

    suspend fun setWork(place: Place?) {
        _work.value = place
        write { putPlace(KEY_WORK, place) }
    }

    suspend fun setVoiceEnabled(enabled: Boolean) {
        _voiceEnabled.value = enabled
        write { putBoolean(KEY_VOICE, enabled) }
    }

    suspend fun addToHistory(place: Place) {
        val updated = (
            listOf(place) + _history.value.filterNot {
                it.name == place.name && it.address == place.address
            }
            )
            .take(MAX_HISTORY)
        _history.value = updated
        write { putString(KEY_HISTORY, json.encodeToString(ListSerializer(Place.serializer()), updated)) }
    }

    suspend fun removeFromHistory(place: Place) {
        val updated = _history.value - place
        _history.value = updated
        write { putString(KEY_HISTORY, json.encodeToString(ListSerializer(Place.serializer()), updated)) }
    }

    private suspend fun write(block: SharedPreferences.Editor.() -> Unit) = withContext(io) {
        prefs.edit(action = block)
    }

    private fun SharedPreferences.Editor.putPlace(key: String, place: Place?) {
        if (place == null) remove(key) else putString(key, json.encodeToString(Place.serializer(), place))
    }

    private fun readPlace(key: String): Place? = prefs.getString(key, null)?.let {
        try {
            json.decodeFromString(Place.serializer(), it)
        } catch (ignored: SerializationException) {
            null
        } catch (ignored: IllegalArgumentException) {
            null
        }
    }

    private fun readHistory(): List<Place> = prefs.getString(KEY_HISTORY, null)?.let {
        try {
            json.decodeFromString(ListSerializer(Place.serializer()), it)
        } catch (ignored: SerializationException) {
            emptyList()
        } catch (ignored: IllegalArgumentException) {
            emptyList()
        }
    } ?: emptyList()

    private companion object {
        const val FILE_NAME = "morched_prefs"
        const val KEY_AVOID_TOLLS = "avoid_tolls"
        const val KEY_AVOID_HIGHWAYS = "avoid_highways"
        const val KEY_AVOID_FERRIES = "avoid_ferries"
        const val KEY_HOME = "home"
        const val KEY_WORK = "work"
        const val KEY_HISTORY = "history"
        const val KEY_VOICE = "voice"
        const val MAX_HISTORY = 8
    }
}
