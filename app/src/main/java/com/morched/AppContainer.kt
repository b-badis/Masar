package com.morched

import android.content.Context
import com.morched.core.network.HttpClients
import com.morched.data.external.CalendarRepository
import com.morched.data.external.ContactAddressReader
import com.morched.data.external.ShortLinkResolver
import com.morched.data.location.LocationRepository
import com.morched.data.notes.RoadNotesStore
import com.morched.data.places.PlacesRepository
import com.morched.data.prefs.PreferencesStore
import com.morched.data.routing.RoutingRepository
import com.morched.data.routing.ValhallaRoutingRepository
import com.morched.data.search.BanPlaceSource
import com.morched.data.search.BusinessPlaceSource
import com.morched.data.search.PhotonPlaceSource
import com.morched.data.search.Place
import com.morched.data.search.PlaceKind
import com.morched.data.search.SearchRepository
import com.morched.navigation.InstructionLanguage
import com.morched.navigation.NavigationEngine
import com.morched.navigation.NavigationService
import java.util.Locale
import kotlinx.coroutines.Dispatchers

/**
 * Point unique de création des dépendances (injection manuelle, sans bibliothèque : appli plus légère).
 * Ne contient que des objets liés à l'application, jamais à un écran.
 */
@Suppress("InjectDispatcher") // Racine de composition : c'est ici que les dispatchers sont choisis.
class AppContainer(context: Context) {

    private val appContext = context.applicationContext
    val io = Dispatchers.IO
    val clock: () -> Long = System::currentTimeMillis

    private val httpClient = HttpClients.create(userAgent = "Morched/${BuildConfig.VERSION_NAME} (Android)")

    val preferences = PreferencesStore(appContext, io)
    val notes = RoadNotesStore(appContext, io, clock)
    val location = LocationRepository(appContext)
    val places = PlacesRepository(httpClient)
    val calendar = CalendarRepository(appContext, io)
    val contacts = ContactAddressReader(appContext, io)
    val shortLinks = ShortLinkResolver(httpClient, io)

    val search = SearchRepository(
        sources = listOf(
            BanPlaceSource(httpClient),
            BusinessPlaceSource(httpClient),
            PhotonPlaceSource(httpClient, language = { photonLanguage() }),
        ),
    )

    val routing: RoutingRepository = ValhallaRoutingRepository(
        client = httpClient,
        language = { InstructionLanguage.valhallaCode() },
    )

    val navigation = NavigationEngine(
        context = appContext,
        locationRepository = location,
        routing = routing,
        notes = notes,
        worker = Dispatchers.Default.limitedParallelism(1),
        main = Dispatchers.Main,
        onCarParked = { point ->
            preferences.setParkedCar(Place.of(appContext.getString(R.string.my_car), "", point, PlaceKind.FAVORITE))
        },
        speedToleranceKmh = { preferences.settings.value.speedToleranceKmh },
    )

    fun startNavigationService() = NavigationService.start(appContext)

    /** Photon ne propose pas l'arabe : français par défaut. */
    private fun photonLanguage(): String = if (Locale.getDefault().language == "en") "en" else "fr"
}
