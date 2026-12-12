package com.masar.navigation

/**
 * Annonces en cours, pour rendre la main à la musique seulement quand la dernière est finie (deux phrases
 * à la suite : la musique ne remonte pas entre les deux). Logique pure, testée.
 */
class VoiceFocus {
    private val speaking = mutableSetOf<String>()
    private var counter = 0

    /** Nouvelle annonce ; [flush] : elle remplace celles en cours (interrompues). Renvoie son identifiant. */
    @Synchronized
    fun begin(flush: Boolean): String {
        if (flush) speaking.clear()
        val id = "masar-${++counter}"
        speaking += id
        return id
    }

    /** Annonce finie, interrompue ou en erreur ; vrai quand plus rien n'est en cours. */
    @Synchronized
    fun end(id: String?): Boolean {
        id?.let(speaking::remove)
        return speaking.isEmpty()
    }

    @Synchronized
    fun isSpeaking(): Boolean = speaking.isNotEmpty()
}
