package com.masar.core.common

/** Erreurs attendues : elles sont affichées à l'utilisateur, jamais levées jusqu'à l'interface. */
sealed interface AppError {
    /** Pas de réseau, délai dépassé ou serveur injoignable. */
    data object Network : AppError

    /** Le serveur a répondu, mais aucun itinéraire n'existe entre ces deux points. */
    data object NoRoute : AppError

    /** Réponse inattendue ou illisible. */
    data object InvalidData : AppError

    /** Le service a répondu par une erreur (code du service ou code HTTP), à afficher pour le diagnostic. */
    data class Service(val code: Int) : AppError

    /** Position GPS inconnue (permission refusée ou pas encore de signal). */
    data object NoLocation : AppError
}

sealed interface Outcome<out T> {
    data class Success<T>(val value: T) : Outcome<T>

    data class Failure(val error: AppError) : Outcome<Nothing>
}
