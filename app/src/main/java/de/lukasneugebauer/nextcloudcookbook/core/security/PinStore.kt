package de.lukasneugebauer.nextcloudcookbook.core.security

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import timber.log.Timber
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

interface PinStore {
    suspend fun getPin(host: String): String?

    suspend fun setPin(
        host: String,
        pin: String,
    )

    suspend fun removePin(host: String)
}

// TODO: Add unit tests covering normalization and persistence behaviour.

private const val PIN_DATA_STORE_NAME = "trusted_cert_pins"

private val Context.pinDataStore by preferencesDataStore(name = PIN_DATA_STORE_NAME)

@Singleton
class DataStorePinStore
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : PinStore {
        override suspend fun getPin(host: String): String? {
            val normalizedHost = normalizeHostForPinning(host)
            if (normalizedHost.isBlank()) return null

            val key = stringPreferencesKey(normalizedHost)
            return context.pinDataStore
                .data
                .catch { throwable ->
                    if (throwable is IOException) {
                        Timber.e(throwable, "Failed to read pin store")
                        emit(emptyPreferences())
                    } else {
                        throw throwable
                    }
                }
                .first()[key]
        }

        override suspend fun setPin(
            host: String,
            pin: String,
        ) {
            val normalizedHost = normalizeHostForPinning(host)
            if (normalizedHost.isBlank()) return

            val key = stringPreferencesKey(normalizedHost)
            context.pinDataStore.edit { preferences ->
                preferences[key] = pin
            }
        }

        override suspend fun removePin(host: String) {
            val normalizedHost = normalizeHostForPinning(host)
            if (normalizedHost.isBlank()) return

            val key = stringPreferencesKey(normalizedHost)
            context.pinDataStore.edit { preferences ->
                preferences.remove(key)
            }
        }
    }
