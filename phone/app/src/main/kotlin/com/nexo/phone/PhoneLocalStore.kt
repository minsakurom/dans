package com.nexo.phone

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nexo.core.sync.SyncCodec
import com.nexo.core.sync.WatchSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.util.UUID

internal val Context.phonePreferences by preferencesDataStore(name = "phone_preferences")

data class CachedWatchSnapshot(val snapshot: WatchSnapshot, val receivedAtEpochMillis: Long)

/** Phone-owned preferences and sanitized last-known watch state. */
class PhoneLocalStore(private val context: Context) {
    private val snapshotKey = stringPreferencesKey("watch_snapshot_v1")
    private val identityKey = stringPreferencesKey("installation_id")
    private val receivedAtKey = androidx.datastore.preferences.core.longPreferencesKey("watch_snapshot_received_at")

    val cachedSnapshot: Flow<CachedWatchSnapshot?> = context.phonePreferences.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }.map { prefs ->
        prefs[snapshotKey]?.let { raw ->
            runCatching { SyncCodec.decodeSnapshot(raw.encodeToByteArray()) }.getOrNull()?.let { snapshot ->
                CachedWatchSnapshot(snapshot, prefs[receivedAtKey] ?: 0L)
            }
        }
    }

    suspend fun saveSnapshot(snapshot: WatchSnapshot) {
        context.phonePreferences.edit {
            it[snapshotKey] = SyncCodec.encodeSnapshot(snapshot).decodeToString()
            it[receivedAtKey] = System.currentTimeMillis()
        }
    }

    suspend fun installationId(): String {
        var id: String? = null
        context.phonePreferences.edit { prefs ->
            id = prefs[identityKey]
            if (id == null) {
                id = UUID.randomUUID().toString()
                prefs[identityKey] = id!!
            }
        }
        return requireNotNull(id)
    }
}
