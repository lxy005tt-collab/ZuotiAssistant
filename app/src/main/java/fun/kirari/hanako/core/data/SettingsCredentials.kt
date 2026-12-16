package `fun`.kirari.hanako.core.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val KEY_ALIAS = "hanako.settings.credentials"
private const val IV_SIZE = 12

private fun deviceKey(create: Boolean): SecretKey {
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
    check(create) { "无法访问本机密钥" }
    val spec = KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .build()
    return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        .apply { init(spec) }.generateKey()
}

@Serializable
private data class Credentials(val models: Map<String, String>, val search: String)

internal fun AppSettings.hasInlineCredentials() =
    providers.any { it.apiKey.isNotEmpty() } || webSearch.provider.apiKey.isNotEmpty()

/** The settings JSON and this encrypted field are always committed in a single DataStore edit. */
internal class SettingsCredentials(private val key: (Boolean) -> SecretKey = ::deviceKey) {
    private var cachedValue: Credentials? = null
    private var cachedBytes: ByteArray? = null

    @Synchronized
    fun separate(settings: AppSettings): Pair<AppSettings, ByteArray?> {
        if (!settings.hasInlineCredentials()) {
            cachedValue = null
            cachedBytes = null
            return settings to null
        }
        val credentials = Credentials(settings.providers.filter { it.apiKey.isNotEmpty() }
            .associate { it.id to it.apiKey }, settings.webSearch.provider.apiKey)
        val encoded = cachedBytes?.takeIf { cachedValue == credentials }
            ?: seal(Json.encodeToString(credentials), "credentials")
        val safe = settings.copy(
            providers = settings.providers.map { it.copy(apiKey = "") },
            webSearch = settings.webSearch.copy(provider = settings.webSearch.provider.copy(apiKey = ""))
        )
        // Verify new ciphertext before ever dropping the previous representation.
        check(restore(safe, encoded) == settings)
        return safe to encoded.copyOf()
    }

    @Synchronized
    fun restore(settings: AppSettings, bytes: ByteArray?): AppSettings {
        if (bytes == null) return settings
        check(!settings.hasInlineCredentials())
        val stored = cachedValue?.takeIf { cachedBytes?.contentEquals(bytes) == true } ?: run {
            val value = Json.decodeFromString<Credentials>(open(bytes, "credentials"))
            cachedValue = value
            cachedBytes = bytes.copyOf()
            value
        }
        check(stored.models.keys.all { id -> settings.providers.any { it.id == id } })
        return settings.copy(
            providers = settings.providers.map { it.copy(apiKey = stored.models[it.id].orEmpty()) },
            webSearch = settings.webSearch.copy(provider = settings.webSearch.provider.copy(apiKey = stored.search))
        )
    }

    fun seal(raw: String, purpose: String): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(true))
        cipher.updateAAD(purpose.toByteArray())
        check(cipher.iv.size == IV_SIZE)
        return cipher.iv + cipher.doFinal(raw.toByteArray())
    }

    fun open(bytes: ByteArray, purpose: String): String {
        require(bytes.size >= IV_SIZE + 16)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, bytes, 0, IV_SIZE))
        cipher.updateAAD(purpose.toByteArray())
        return cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE).decodeToString()
    }
}
