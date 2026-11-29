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
import com.masar.ui.app.MainViewModel
import com.masar.ui.app.MasarApp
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
        when (intent?.action) {
            FavoritesWidget.ACTION_GO_HOME -> return viewModel.onShortcut(SearchTarget.HOME)
            FavoritesWidget.ACTION_GO_WORK -> return viewModel.onShortcut(SearchTarget.WORK)
        }
        val destination = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.dataString?.let(ExternalDestinationParser::fromUri)
            Intent.ACTION_SEND -> intent.getStringExtra(
                Intent.EXTRA_TEXT,
            )?.let(ExternalDestinationParser::fromSharedText)
            else -> null
        } ?: return
        viewModel.handleExternal(destination)
    }
}
