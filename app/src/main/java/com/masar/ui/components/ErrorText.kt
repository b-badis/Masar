package com.masar.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.masar.R
import com.masar.core.common.AppError

/** Message lisible pour chaque erreur : on ne parle de « connexion » que si c'est vraiment le réseau. */
@Composable
fun errorMessage(error: AppError, places: Boolean = false): String = when (error) {
    AppError.Network -> stringResource(R.string.error_network)
    AppError.NoRoute -> stringResource(R.string.error_no_route)
    AppError.InvalidData -> stringResource(R.string.error_invalid)
    AppError.NoLocation -> stringResource(R.string.error_no_location)
    is AppError.Service -> stringResource(
        if (places) R.string.error_places_service else R.string.error_service,
        error.code,
    )
}
