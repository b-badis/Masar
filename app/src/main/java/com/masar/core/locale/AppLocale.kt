package com.masar.core.locale

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Process
import androidx.core.content.edit
import java.util.Locale

/** Langue de l'appli choisie dans les Réglages ; SYSTEM suit la langue du téléphone. */
enum class AppLanguage(val tag: String?, val nativeName: String) {
    SYSTEM(null, ""),
    FRENCH("fr", "Français"),
    ENGLISH("en", "English"),
    ARABIC("ar", "العربية"),
    ;

    val locale: Locale? get() = tag?.let(Locale::forLanguageTag)

    companion object {
        fun fromTag(tag: String?): AppLanguage = entries.firstOrNull { it.tag != null && it.tag == tag } ?: SYSTEM
    }
}

/**
 * Applique la langue choisie à toute l'appli : contexte de l'application et de l'activité (textes, sens
 * de lecture, chiffres) et Locale.getDefault() (voix, instructions d'itinéraire, recherche).
 * Lue une seule fois, de façon synchrone, avant la création de l'appli.
 */
object AppLocale {
    private const val PREFS = "masar_language"
    private const val KEY = "language"

    @Volatile var current: AppLanguage = AppLanguage.SYSTEM
        private set

    private var loaded = false

    /** Langue du téléphone, mémorisée avant toute modification de Locale.getDefault(). */
    private var systemLocale: Locale = Locale.getDefault()

    /** À appeler dans attachBaseContext de l'application et de l'activité. */
    fun wrap(base: Context): Context {
        if (!loaded) {
            systemLocale = base.resources.configuration.locales[0] ?: Locale.getDefault()
            current = AppLanguage.fromTag(base.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null))
            loaded = true
        }
        val locale = current.locale ?: return base
        Locale.setDefault(locale)
        return base.createConfigurationContext(localized(base.resources.configuration))
    }

    /** Configuration du système avec la langue choisie (à réappliquer après une rotation ou un changement de thème). */
    fun localized(config: Configuration): Configuration {
        val locale = current.locale ?: return config
        return Configuration(config).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
    }

    /** Android remet Locale.getDefault() à la langue du téléphone à chaque changement de configuration. */
    fun reapplyDefault() {
        current.locale?.let(Locale::setDefault)
    }

    /** Enregistre la langue (sur le disque, hors du fil principal). */
    @SuppressLint("ApplySharedPref") // Écriture immédiate : l'appli est relancée juste après.
    fun save(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit(commit = true) { putString(KEY, language.tag) }
        current = language
        if (language == AppLanguage.SYSTEM) Locale.setDefault(systemLocale)
    }

    /**
     * Relance l'appli dans la nouvelle langue : la voix, les instructions et la recherche sont créées
     * au démarrage. Un guidage en cours reprend tout seul à la réouverture.
     */
    fun restart(activity: Activity) {
        val intent = activity.packageManager.getLaunchIntentForPackage(activity.packageName) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        activity.startActivity(intent)
        activity.finishAffinity()
        Process.killProcess(Process.myPid())
    }
}
