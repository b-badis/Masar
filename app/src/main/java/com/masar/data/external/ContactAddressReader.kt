package com.masar.data.external

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Lit l'adresse choisie dans le sélecteur de contacts (FEATURES M5).
 * Le sélecteur accorde un accès temporaire à ce seul contact : aucune permission « Contacts » n'est nécessaire.
 */
class ContactAddressReader(context: Context, private val io: CoroutineDispatcher) {

    private val appContext = context.applicationContext

    suspend fun read(uri: Uri): String? = withContext(io) {
        runCatching {
            val cursor = appContext.contentResolver.query(
                uri,
                arrayOf(ContactsContract.CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS),
                null,
                null,
                null,
            ) ?: return@runCatching null
            try {
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } finally {
                cursor.close()
            }
        }.getOrNull()?.replace('\n', ' ')?.trim()?.ifEmpty { null }
    }
}
