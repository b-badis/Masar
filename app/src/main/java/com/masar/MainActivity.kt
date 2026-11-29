package com.masar

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.masar.data.external.ExternalDestinationParser
import com.masar.data.places.PoiCategory
import com.masar.ui.app.MainViewModel
import com.masar.ui.app.MasarApp
import com.masar.ui.app.PlacesMode
import com.masar.ui.app.SearchTarget
import com.masar.ui.theme.MasarTheme
import com.masar.widget.FavoritesWidget

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        viewModelFactory {
            initializer { MainViewModel((application as MasarApplication).container) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MasarTheme {
                MasarApp(viewModel)
            }
        }
        if (savedInstanceState == null) handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Liens d'adresse (geo:, cartes) et textes partagés depuis une autre appli (FEATURES M2, M3). */
    private fun handleIntent(intent: Intent?) {
        if (handleShortcut(intent?.action)) return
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
    private fun handleShortcut(action: String?): Boolean {
        when (action) {
            FavoritesWidget.ACTION_GO_HOME -> viewModel.onShortcut(SearchTarget.HOME)
            FavoritesWidget.ACTION_GO_WORK -> viewModel.onShortcut(SearchTarget.WORK)
            ACTION_AROUND_FUEL -> viewModel.openPlaces(PlacesMode.AROUND_ME, PoiCategory.FUEL)
            ACTION_GO_CAR -> viewModel.goToCar()
            else -> return false
        }
        return true
    }

    private companion object {
        const val ACTION_AROUND_FUEL = "com.masar.action.AROUND_FUEL"
        const val ACTION_GO_CAR = "com.masar.action.GO_CAR"
    }
}
