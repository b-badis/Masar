package com.masar

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.masar.core.locale.AppLanguage
import com.masar.core.locale.AppLocale
import com.masar.data.external.ExternalDestinationParser
import com.masar.data.places.PoiCategory
import com.masar.ui.app.MainViewModel
import com.masar.ui.app.MasarApp
import com.masar.ui.app.PlacesMode
import com.masar.ui.app.SearchTarget
import com.masar.ui.theme.MasarTheme
import com.masar.widget.FavoritesWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        viewModelFactory {
            initializer { MainViewModel((application as MasarApplication).container) }
        }
    }

    /** Configuration affichée, gardée dans la langue choisie après une rotation ou un passage en mode nuit. */
    private var configuration by mutableStateOf<Configuration?>(null)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        AppLocale.reapplyDefault()
        configuration = AppLocale.localized(newConfig)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val config = configuration ?: AppLocale.localized(LocalConfiguration.current)
            CompositionLocalProvider(LocalConfiguration provides config) {
                MasarTheme {
                    MasarApp(viewModel, onLanguage = ::changeLanguage)
                }
            }
        }
        if (savedInstanceState == null) handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun changeLanguage(language: AppLanguage) {
        if (language == AppLocale.current) return
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { AppLocale.save(applicationContext, language) }
            AppLocale.restart(this@MainActivity)
        }
    }

    /** Liens d'adresse (geo:, cartes) et textes partagés depuis une autre appli (FEATURES M2, M3). */
    private fun handleIntent(intent: Intent?) {
        if (handleShortcut(intent)) return
        val destination = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.dataString?.let(ExternalDestinationParser::fromUri)
            Intent.ACTION_SEND -> intent.getStringExtra(
                Intent.EXTRA_TEXT,
            )?.let(ExternalDestinationParser::fromSharedText)
            else -> null
        } ?: return
        viewModel.handleExternal(destination)
    }

    /** Widget et raccourcis de l'icône : true si l'action a été traitée. */
    private fun handleShortcut(intent: Intent?): Boolean {
        when (intent?.action) {
            FavoritesWidget.ACTION_GO_HOME -> viewModel.onShortcut(SearchTarget.HOME)
            FavoritesWidget.ACTION_GO_WORK -> viewModel.onShortcut(SearchTarget.WORK)
            ACTION_AROUND_FUEL -> viewModel.openPlaces(PlacesMode.AROUND_ME, PoiCategory.FUEL)
            ACTION_GO_CAR -> viewModel.goToCar()
            ACTION_SEARCH -> viewModel.goToQueryOrSearch(intent?.getStringExtra(EXTRA_QUERY))
            else -> return false
        }
        return true
    }

    private companion object {
        const val ACTION_AROUND_FUEL = "com.masar.action.AROUND_FUEL"
        const val ACTION_GO_CAR = "com.masar.action.GO_CAR"
        const val ACTION_SEARCH = "com.masar.action.SEARCH"
        const val EXTRA_QUERY = "query"
    }
}
