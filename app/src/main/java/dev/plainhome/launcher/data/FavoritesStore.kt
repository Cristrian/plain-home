package dev.plainhome.launcher.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.plainhome.launcher.logic.normalizeFavoriteKeys
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.favoritesDataStore by preferencesDataStore(name = "plain_home_favorites")

class FavoritesStore(private val context: Context) {
    private val mutex = Mutex()
    private val storageKey = stringPreferencesKey("favorite_components")

    val keys: Flow<List<String>> = context.favoritesDataStore.data.map { prefs ->
        normalizeFavoriteKeys(prefs[storageKey].orEmpty().lines())
    }

    suspend fun update(transform: (List<String>) -> List<String>) {
        mutex.withLock {
            val current = keys.first()
            val next = normalizeFavoriteKeys(transform(current))
            if (next == current) return
            context.favoritesDataStore.edit { prefs ->
                prefs[storageKey] = next.joinToString("\n")
            }
        }
    }
}
