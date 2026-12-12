package com.masar.ui.app

import com.masar.data.notes.RoadNoteType
import com.masar.data.places.PoiCategory
import com.masar.data.search.SearchRepository

/** Ce que l'on peut demander à la voix (bouton micro), en français, en anglais ou en arabe. */
sealed interface VoiceCommand {
    /** [addStop] : « ajoute une station » en route, le meilleur lieu devant moi devient une étape. */
    data class Places(val category: PoiCategory, val cheapest: Boolean = false, val addStop: Boolean = false) :
        VoiceCommand
    data class Report(val type: RoadNoteType) : VoiceCommand
    data object GoHome : VoiceCommand
    data object GoWork : VoiceCommand
    data object Stop : VoiceCommand
    data object OtherRoutes : VoiceCommand
    data object Mute : VoiceCommand
    data object Unmute : VoiceCommand
    data object Overview : VoiceCommand

    /** « Il reste combien ? » : temps, distance et heure d'arrivée, dits à voix haute. */
    data object Remaining : VoiceCommand

    /** « Reviens sur le trajet principal » : rejoindre l'itinéraire choisi au départ. */
    data object MainRoute : VoiceCommand

    /** Rien de connu : on cherche le texte comme une destination (« Tour Eiffel »). */
    data class Search(val text: String) : VoiceCommand
}

/**
 * Lecture des phrases dites (« station la moins chère », « signale un accident », « rentre à la maison »).
 * Par mots-clés, sans accent ni majuscule : simple et prévisible. Logique pure, testée.
 */
object VoiceCommandParser {

    private val rules: List<Pair<List<String>, (String) -> VoiceCommand>> = listOf(
        listOf(
            "il reste",
            "reste combien",
            "combien de temps",
            "combien reste",
            "heure d'arrivee",
            "heure arrivee",
            "encore loin",
            "on arrive quand",
            "how long",
            "how far",
            "time left",
            "كم بقي",
            "كم باقي",
            "وقت الوصول",
        ) to { _ -> VoiceCommand.Remaining },
        listOf(
            "trajet principal",
            "itineraire principal",
            "itineraire initial",
            "itineraire de depart",
            "route principale",
            "main route",
            "original route",
            "المسار الرئيسي",
        ) to { _ -> VoiceCommand.MainRoute },
        listOf("accident") to { _ -> VoiceCommand.Report(RoadNoteType.ACCIDENT) },
        listOf("bouchon", "embouteillage", "traffic jam", "ازدحام") to
            { _ -> VoiceCommand.Report(RoadNoteType.TRAFFIC_JAM) },
        listOf("travaux", "chantier", "roadworks", "road works", "اشغال", "أشغال") to
            { _ -> VoiceCommand.Report(RoadNoteType.WORKS) },
        listOf("police", "controle", "شرطة") to { _ -> VoiceCommand.Report(RoadNoteType.POLICE) },
        listOf("route fermee", "road closed", "طريق مغلق") to { _ -> VoiceCommand.Report(RoadNoteType.ROAD_CLOSED) },
        listOf("danger", "obstacle", "hazard", "خطر") to { _ -> VoiceCommand.Report(RoadNoteType.DANGER) },
        listOf("arrete", "arreter", "stop", "termine", "توقف") to { _ -> VoiceCommand.Stop },
        listOf("autre itineraire", "autres itineraires", "autre route", "other route", "مسار آخر") to
            { _ -> VoiceCommand.OtherRoutes },
        listOf("vue d'ensemble", "vue ensemble", "overview", "tout le trajet") to { _ -> VoiceCommand.Overview },
        listOf("reactive le son", "remets le son", "unmute", "son") to { _ -> VoiceCommand.Unmute },
        listOf("silence", "muet", "tais", "mute", "اسكت") to { _ -> VoiceCommand.Mute },
        listOf("maison", "home", "chez moi", "المنزل", "الدار") to { _ -> VoiceCommand.GoHome },
        listOf("travail", "boulot", "bureau", "work", "العمل") to { _ -> VoiceCommand.GoWork },
        listOf("station", "essence", "carburant", "gazole", "diesel", "fuel", "petrol", "gas", "بنزين", "محطة") to
            { text -> VoiceCommand.Places(PoiCategory.FUEL, cheapest = CHEAP.any { it in text }) },
        listOf("parking", "garer", "stationner", "موقف") to
            { text -> VoiceCommand.Places(PoiCategory.PARKING, cheapest = CHEAP.any { it in text }) },
        listOf("mosquee", "mosque", "priere", "مسجد", "جامع") to { _ -> VoiceCommand.Places(PoiCategory.MOSQUE) },
        listOf("pharmacie", "pharmacy", "صيدلية") to { _ -> VoiceCommand.Places(PoiCategory.PHARMACY) },
        listOf("boulangerie", "bakery", "pain", "مخبزة") to { _ -> VoiceCommand.Places(PoiCategory.BAKERY) },
        listOf("supermarche", "courses", "supermarket", "مغازة") to
            { _ -> VoiceCommand.Places(PoiCategory.SUPERMARKET) },
        listOf("hopital", "urgences", "hospital", "مستشفى") to { _ -> VoiceCommand.Places(PoiCategory.HOSPITAL) },
    )

    private val ADD_STOP = listOf(
        "ajoute",
        "ajouter",
        "rajoute",
        "passe par",
        "passer par",
        "etape",
        "add",
        "أضف",
        "اضف",
    )
    private val CHEAP = listOf("moins cher", "moins chere", "pas cher", "cheapest", "cheap", "ارخص", "أرخص")
    private val FILLER = Regex("^(masar|massar|mesar|مسار)[ ,]+")

    fun parse(spoken: String): VoiceCommand? {
        val text = SearchRepository.normalize(spoken).replace(FILLER, "").trim()
        if (text.isBlank()) return null
        // « l'itinéraire » : l'apostrophe sépare les mots comme une espace.
        val padded = " ${text.replace(APOSTROPHES, " ")} "
        fun matches(keywords: List<String>) = keywords.any { keyword ->
            padded.contains(" ${SearchRepository.normalize(keyword).replace(APOSTROPHES, " ")}")
        }
        // « Ajoute une station », « add a fuel stop » : un lieu, même si « stop » ressemble à « arrête ».
        if (matches(ADD_STOP)) {
            rules.firstNotNullOfOrNull { (keywords, build) ->
                (build(text) as? VoiceCommand.Places)?.takeIf { matches(keywords) }
            }?.let { return it.copy(addStop = true) }
        }
        rules.forEach { (keywords, build) ->
            if (matches(keywords)) return build(text)
        }
        return VoiceCommand.Search(spoken.trim().replace(Regex("^(?i)(masar|massar|mesar)[ ,]+"), ""))
    }
}

private val APOSTROPHES = Regex("['’]")
