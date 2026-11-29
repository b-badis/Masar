package com.masar.data.search

/**
 * Recherche dans mes lieux (Maison, Travail, historique) avant le réseau : instantanée, tolérante aux fautes
 * (« mosqué », « boulangerei ») et aux accents. Classement : nombre de trajets, puis récence.
 */
object LocalMatcher {

    private const val MIN_LENGTH_FOR_TYPO = 4
    private const val MAX_RESULTS = 4

    fun match(query: String, places: List<Place>, tripCounts: Map<String, Int> = emptyMap()): List<Place> {
        val words = SearchRepository.normalize(query).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        return places
            .filter { place ->
                val haystack = SearchRepository.normalize(place.name + " " + place.address).split(Regex("[\\s,.-]+"))
                words.all { word -> haystack.any { token -> matches(word, token) } }
            }
            .withIndex()
            .sortedWith(compareByDescending<IndexedValue<Place>> { tripCounts[it.value.name] ?: 0 }.thenBy { it.index })
            .map { it.value }
            .take(MAX_RESULTS)
    }

    /** Début de mot, ou une faute (lettre en trop, en moins, changée, inversée) pour les mots assez longs. */
    internal fun matches(word: String, token: String): Boolean {
        if (token.startsWith(word)) return true
        if (word.length < MIN_LENGTH_FOR_TYPO) return false
        val prefix = token.take(word.length + 1)
        return distance(word, prefix) <= 1 || distance(word, token.take(word.length)) <= 1
    }

    private fun isTransposition(a: String, b: String, i: Int, j: Int) =
        i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]

    /** Distance de Damerau-Levenshtein (version restreinte). */
    internal fun distance(a: String, b: String): Int {
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) {
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
                if (isTransposition(a, b, i, j)) {
                    d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
                }
            }
        }
        return d[a.length][b.length]
    }
}
