package `fun`.kirari.hanako.core.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import `fun`.kirari.hanako.core.debug.AppDebugLogStore
import `fun`.kirari.hanako.core.model.migrateBase64ToFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "hanako_settings")

class SettingsStore(private val context: Context) {
    private val tag = "HanakoSettingsStore"
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val credentials = SettingsCredentials()

    private fun decode(raw: String?, secrets: ByteArray?): AppSettings? {
        if (raw == null && secrets != null) return null
        val saved = json.readStoredSettings(raw) ?: return null
        return runCatching { credentials.restore(saved, secrets) }.getOrNull()
    }

    private fun MutablePreferences.save(settings: AppSettings): Boolean {
        val (safe, encrypted) = try {
            credentials.separate(settings)
        } catch (error: Exception) {
            // Keystore may be unavailable while the device is locked. Never fall back to plaintext.
            _readError.value = true
            return false
        }
        this[SETTINGS_KEY] = json.encodeToString(AppSettings.serializer(), safe)
        if (encrypted == null) remove(CREDENTIALS_KEY) else this[CREDENTIALS_KEY] = encrypted
        remove(REMOVED_AUTH_SESSION_KEY)
        return true
    }

    private val _readError = MutableStateFlow(false)
    val readError = _readError.asStateFlow()

    val settings: Flow<AppSettings> = context.dataStore.data
        .map { preferences ->
            val raw = preferences[SETTINGS_KEY]
            val secrets = preferences[CREDENTIALS_KEY]
            val current = decode(raw, secrets)
            if (current == null) {
                _readError.value = true
                return@map AppSettings().normalize()
            }
            val migrated = migrateHistoryImages(context, current)
            if (migrated != current || (secrets == null && current.hasInlineCredentials())) {
                persistMigrated(raw, secrets, migrated)
            }
            migrated
        }
        // This stream also decodes history and may migrate screenshot files.
        // Keep that work off the UI collector during startup and page switches.
        .flowOn(Dispatchers.IO)

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { preferences ->
            if (_readError.value) return@edit
            val currentRaw = preferences[SETTINGS_KEY]
            val current = decode(currentRaw, preferences[CREDENTIALS_KEY]) ?: run {
                _readError.value = true
                return@edit
            }
            val updated = transform(current).normalize()
            AppDebugLogStore.i(
                tag,
                "update lastResultId=${updated.lastResult?.id} historySize=${updated.history.size} latestHistoryId=${updated.history.firstOrNull()?.id}"
            )
            preferences.save(updated)
        }
    }

    suspend fun read(): AppSettings = settings.first()

    suspend fun recover(): Boolean {
        var recovered = false
        context.dataStore.edit { preferences ->
            val raw = preferences[SETTINGS_KEY] ?: return@edit
            val secrets = preferences[CREDENTIALS_KEY]
            val repaired = json.readStoredSettings(raw) ?: json.recoverStoredSettings(raw) ?: return@edit
            val restored = credentials.restore(repaired, secrets)
            val snapshot = credentials.seal(raw, "recovery")
            check(credentials.open(snapshot, "recovery") == raw)
            val backup = java.io.File.createTempFile("settings-", ".bin", context.noBackupFilesDir)
            java.io.DataOutputStream(backup.outputStream()).use { output ->
                output.writeInt(snapshot.size)
                output.write(snapshot)
                if (secrets != null) output.write(secrets)
            }
            check(preferences.save(restored))
            check(decode(preferences[SETTINGS_KEY], preferences[CREDENTIALS_KEY]) != null)
            recovered = true
        }
        if (recovered) _readError.value = false
        return recovered
    }

    private suspend fun persistMigrated(raw: String?, secrets: ByteArray?, settings: AppSettings) {
        context.dataStore.edit { preferences ->
            if (_readError.value || preferences[SETTINGS_KEY] != raw || !preferences[CREDENTIALS_KEY].contentEquals(secrets)) return@edit
            preferences.save(settings)
        }
    }

    companion object {
        private val CREDENTIALS_KEY = byteArrayPreferencesKey("protected_provider_keys")
        private val SETTINGS_KEY = stringPreferencesKey("app_settings")
        private val REMOVED_AUTH_SESSION_KEY = stringPreferencesKey("pending_kirari_auth_session")

        private fun migrateHistoryImages(context: Context, settings: AppSettings): AppSettings {
            val needsMigration = settings.history.any { it.screenshotBase64 != null && it.screenshotPath == null } ||
                (settings.lastResult?.let { it.screenshotBase64 != null && it.screenshotPath == null } == true)
            if (!needsMigration) return settings

            val migratedHistory = settings.history.map { result ->
                migrateBase64ToFile(context, result)
            }
            val migratedLastResult = settings.lastResult?.let { migrateBase64ToFile(context, it) }
            return settings.copy(history = migratedHistory, lastResult = migratedLastResult)
        }
    }
}
