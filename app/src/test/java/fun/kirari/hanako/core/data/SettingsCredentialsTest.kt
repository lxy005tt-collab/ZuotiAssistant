package `fun`.kirari.hanako.core.data

import javax.crypto.KeyGenerator
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class SettingsCredentialsTest {
    @Test
    fun encryptedKeysSurviveRestartAndReorderingWithoutEnteringTheSettingsJson() {
        val key = KeyGenerator.getInstance("AES").generateKey()
        val a = ModelProviderConfig(id = "a", apiKey = "example-value-a")
        val b = ModelProviderConfig(id = "b", apiKey = "example-value-b")
        val search = SearchProviderConfig(apiKey = "example-value-search")
        val original = AppSettings(providers = listOf(a, b), webSearch = WebSearchSettings(provider = search))
        val (safe, data) = SettingsCredentials { key }.separate(original)
        assertFalse(Json.encodeToString(safe).contains("example-value-"))
        val afterRestart = SettingsCredentials { key }
        val restored = afterRestart.restore(safe.copy(providers = safe.providers.reversed()), requireNotNull(data))
        assertEquals(listOf(b, a), restored.providers)
        assertEquals(search, restored.webSearch.provider)
        assertNull(afterRestart.separate(safe).second)
        val corrupt = data.copyOf().apply { this[lastIndex] = (last().toInt() xor 1).toByte() }
        assertTrue(runCatching { afterRestart.restore(safe, corrupt) }.isFailure)
        assertEquals(original, afterRestart.restore(safe, data))
    }
}
