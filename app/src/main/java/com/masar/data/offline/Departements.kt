package com.masar.data.offline

import java.text.Normalizer

/**
 * Départements de France métropolitaine et leur région (identifiants des cartes hors ligne) : la recherche
 * « Gironde », « 33 » ou « Lyon » (via son code postal) trouve la carte « Nouvelle-Aquitaine »,
 * « Auvergne-Rhône-Alpes »…
 */
object Departements {
    private const val ARA = "auvergne-rhone-alpes"
    private const val BFC = "bourgogne-franche-comte"
    private const val BRE = "bretagne"
    private const val CVL = "centre-val-de-loire"
    private const val COR = "corse"
    private const val GES = "grand-est"
    private const val HDF = "hauts-de-france"
    private const val IDF = "ile-de-france"
    private const val NOR = "normandie"
    private const val NAQ = "nouvelle-aquitaine"
    private const val OCC = "occitanie"
    private const val PDL = "pays-de-la-loire"
    private const val PAC = "provence-alpes-cote-d-azur"

    /** Code → (nom, région). */
    val all: Map<String, Pair<String, String>> = mapOf(
        "01" to ("Ain" to ARA), "02" to ("Aisne" to HDF), "03" to ("Allier" to ARA),
        "04" to ("Alpes-de-Haute-Provence" to PAC), "05" to ("Hautes-Alpes" to PAC), "06" to ("Alpes-Maritimes" to PAC),
        "07" to ("Ardèche" to ARA), "08" to ("Ardennes" to GES), "09" to ("Ariège" to OCC), "10" to ("Aube" to GES),
        "11" to ("Aude" to OCC), "12" to ("Aveyron" to OCC), "13" to ("Bouches-du-Rhône" to PAC),
        "14" to ("Calvados" to NOR), "15" to ("Cantal" to ARA), "16" to ("Charente" to NAQ),
        "17" to ("Charente-Maritime" to NAQ), "18" to ("Cher" to CVL), "19" to ("Corrèze" to NAQ),
        "2A" to ("Corse-du-Sud" to COR), "2B" to ("Haute-Corse" to COR), "21" to ("Côte-d'Or" to BFC),
        "22" to ("Côtes-d'Armor" to BRE), "23" to ("Creuse" to NAQ), "24" to ("Dordogne" to NAQ),
        "25" to ("Doubs" to BFC),
        "26" to ("Drôme" to ARA), "27" to ("Eure" to NOR), "28" to ("Eure-et-Loir" to CVL),
        "29" to ("Finistère" to BRE),
        "30" to ("Gard" to OCC), "31" to ("Haute-Garonne" to OCC), "32" to ("Gers" to OCC), "33" to ("Gironde" to NAQ),
        "34" to ("Hérault" to OCC), "35" to ("Ille-et-Vilaine" to BRE), "36" to ("Indre" to CVL),
        "37" to ("Indre-et-Loire" to CVL), "38" to ("Isère" to ARA), "39" to ("Jura" to BFC), "40" to ("Landes" to NAQ),
        "41" to ("Loir-et-Cher" to CVL), "42" to ("Loire" to ARA), "43" to ("Haute-Loire" to ARA),
        "44" to ("Loire-Atlantique" to PDL), "45" to ("Loiret" to CVL), "46" to ("Lot" to OCC),
        "47" to ("Lot-et-Garonne" to NAQ), "48" to ("Lozère" to OCC), "49" to ("Maine-et-Loire" to PDL),
        "50" to ("Manche" to NOR), "51" to ("Marne" to GES), "52" to ("Haute-Marne" to GES), "53" to ("Mayenne" to PDL),
        "54" to ("Meurthe-et-Moselle" to GES), "55" to ("Meuse" to GES), "56" to ("Morbihan" to BRE),
        "57" to ("Moselle" to GES), "58" to ("Nièvre" to BFC), "59" to ("Nord" to HDF), "60" to ("Oise" to HDF),
        "61" to ("Orne" to NOR), "62" to ("Pas-de-Calais" to HDF), "63" to ("Puy-de-Dôme" to ARA),
        "64" to ("Pyrénées-Atlantiques" to NAQ), "65" to ("Hautes-Pyrénées" to OCC),
        "66" to ("Pyrénées-Orientales" to OCC),
        "67" to ("Bas-Rhin" to GES), "68" to ("Haut-Rhin" to GES), "69" to ("Rhône" to ARA),
        "70" to ("Haute-Saône" to BFC),
        "71" to ("Saône-et-Loire" to BFC), "72" to ("Sarthe" to PDL), "73" to ("Savoie" to ARA),
        "74" to ("Haute-Savoie" to ARA), "75" to ("Paris" to IDF), "76" to ("Seine-Maritime" to NOR),
        "77" to ("Seine-et-Marne" to IDF), "78" to ("Yvelines" to IDF), "79" to ("Deux-Sèvres" to NAQ),
        "80" to ("Somme" to HDF), "81" to ("Tarn" to OCC), "82" to ("Tarn-et-Garonne" to OCC), "83" to ("Var" to PAC),
        "84" to ("Vaucluse" to PAC), "85" to ("Vendée" to PDL), "86" to ("Vienne" to NAQ),
        "87" to ("Haute-Vienne" to NAQ),
        "88" to ("Vosges" to GES), "89" to ("Yonne" to BFC), "90" to ("Territoire de Belfort" to BFC),
        "91" to ("Essonne" to IDF), "92" to ("Hauts-de-Seine" to IDF), "93" to ("Seine-Saint-Denis" to IDF),
        "94" to ("Val-de-Marne" to IDF), "95" to ("Val-d'Oise" to IDF),
    )

    /** Grandes villes → département, pour chercher « Lyon » ou « Marseille » directement. */
    private val cities: Map<String, String> = mapOf(
        "Paris" to "75", "Marseille" to "13", "Lyon" to "69", "Toulouse" to "31", "Nice" to "06", "Nantes" to "44",
        "Montpellier" to "34", "Strasbourg" to "67", "Bordeaux" to "33", "Lille" to "59", "Rennes" to "35",
        "Reims" to "51", "Toulon" to "83", "Saint-Étienne" to "42", "Le Havre" to "76", "Grenoble" to "38",
        "Dijon" to "21", "Angers" to "49", "Nîmes" to "30", "Villeurbanne" to "69", "Clermont-Ferrand" to "63",
        "Le Mans" to "72", "Aix-en-Provence" to "13", "Brest" to "29", "Tours" to "37", "Amiens" to "80",
        "Limoges" to "87", "Annecy" to "74", "Perpignan" to "66", "Metz" to "57", "Besançon" to "25",
        "Orléans" to "45", "Rouen" to "76", "Mulhouse" to "68", "Caen" to "14", "Nancy" to "54", "Argenteuil" to "95",
        "Montreuil" to "93", "Avignon" to "84", "Poitiers" to "86", "La Rochelle" to "17", "Pau" to "64",
        "Bayonne" to "64", "Ajaccio" to "2A", "Bastia" to "2B", "Cannes" to "06", "Calais" to "62",
        "Versailles" to "78", "Saint-Denis" to "93", "Lorient" to "56", "Vannes" to "56", "Quimper" to "29",
        "Chambéry" to "73", "Valence" to "26", "Troyes" to "10", "Béziers" to "34", "Colmar" to "68",
    )

    /** Région d'un code postal (« 69003 » → Auvergne-Rhône-Alpes ; Corse : 200xx-201xx et 202xx-206xx). */
    fun regionOfPostcode(postcode: String): String? {
        val code = postcode.trim().takeIf { it.length == POSTCODE_LENGTH && it.all(Char::isDigit) } ?: return null
        if (code.startsWith("20")) return COR
        return all[code.take(2)]?.second
    }

    /**
     * Régions correspondant à une recherche : nom de région (via [labels]), nom ou numéro de département,
     * code postal. Accents, tirets et majuscules ignorés.
     */
    fun matchingRegions(query: String, labels: Map<String, String>): Set<String> {
        val q = normalize(query)
        if (q.isEmpty()) return labels.keys
        val result = mutableSetOf<String>()
        labels.forEach { (id, label) -> if (normalize(label).contains(q) || normalize(id).contains(q)) result += id }
        all.forEach { (code, value) ->
            if (normalize(code) == q || normalize(value.first).contains(q)) result += value.second
        }
        cities.forEach { (city, code) -> if (normalize(city).startsWith(q)) all[code]?.let { result += it.second } }
        regionOfPostcode(query)?.let { result += it }
        return result
    }

    private fun normalize(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase()
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()

    private const val POSTCODE_LENGTH = 5
}
