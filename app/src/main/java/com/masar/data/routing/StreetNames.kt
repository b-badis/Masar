package com.masar.data.routing

/**
 * Noms de rue lisibles : OpenStreetMap donne souvent plusieurs noms (« A1/TAH 1/ط س 1/الطريق السريعة… » en
 * Tunisie). On garde un seul nom, en alphabet latin s'il y en a un (lisible et prononçable en français).
 */
object StreetNames {

    fun preferred(names: List<String>): String? =
        names.firstOrNull { name -> name.any { it.isLetterOrDigit() } && name.none { it.code in ARABIC } }
            ?: names.firstOrNull()

    /** Remplace la liste « nom1/nom2/… » de Valhalla par le nom retenu, et corrige l'accord de « 1er sortie ». */
    fun clean(text: String?, names: List<String>): String? {
        if (text == null) return null
        var result = text
        val best = preferred(names)
        if (best != null && names.size > 1) result = result.replace(names.joinToString("/"), best)
        return result.replace(FIRST_EXIT, "1re sortie")
    }

    private val ARABIC = 0x0600..0x06FF
    private val FIRST_EXIT = Regex("""\b1er sortie""")
}
