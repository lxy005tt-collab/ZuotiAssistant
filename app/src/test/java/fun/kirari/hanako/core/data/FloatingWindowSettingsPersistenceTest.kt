package `fun`.kirari.hanako.core.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingWindowSettingsPersistenceTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun olderSettingsLoadNewDefaultsWithoutChangingCaptureOrLegacyPreferences() {
        val settings = json.decodeFromString<AppSettings>(
            """{"screenCaptureMethod":"SHIZUKU_ADB","automation":{"bubbleMenuEnabled":false},"trustAllHttpsCertificates":true}"""
        ).normalize()
        assertEquals(FloatingWindowSettings(), settings.floatingWindow)
        assertEquals(ScreenCaptureMethod.SHIZUKU_ADB, settings.screenCaptureMethod)
        assertFalse(settings.automation.bubbleMenuEnabled)
        assertTrue(settings.overlayStealthEnabled)
        assertTrue(settings.providers.none { it.allowTestCertificate })
        val url = "https://dev.example.test/api"
        val provider = ModelProviderConfig(baseUrl = url, testCertificateBaseUrl = url)
        assertTrue(provider.allowTestCertificate)
        assertFalse(provider.copy(baseUrl = "https://other.example.test/api").allowTestCertificate)
        assertFalse(ModelProviderConfig(baseUrl = url).allowTestCertificate)
        assertFalse(provider.copy(baseUrl = "http://localhost", testCertificateBaseUrl = "http://localhost").allowTestCertificate)
    }

    @Test
    fun editedDisplaySettingsSurvivePersistenceAlongsideCaptureChoice() {
        val display = FloatingWindowSettings(85, 70, 20, typewriterEnabled = false, closeOnOutsideTap = false,
            hiddenTools = setOf("web", "region", "bank"))
        val settings = AppSettings(floatingWindow = display, screenCaptureMethod = ScreenCaptureMethod.SHIZUKU_ADB)
        val restored = json.decodeFromString<AppSettings>(json.encodeToString(settings)).normalize()
        assertEquals(display, restored.floatingWindow)
        assertEquals(ScreenCaptureMethod.SHIZUKU_ADB, restored.screenCaptureMethod)
    }

    @Test
    fun importedOutOfRangeDisplaySettingsCannotHideOrOversizeTheWindow() {
        val restored = json.decodeFromString<AppSettings>(
            """{"floatingWindow":{"sizePercent":0,"backgroundOpacityPercent":-1,"answerTextSizeSp":1000}}"""
        ).normalize()
        assertEquals(60, restored.floatingWindow.sizePercent)
        assertEquals(60, restored.floatingWindow.backgroundOpacityPercent)
        assertEquals(22, restored.floatingWindow.answerTextSizeSp)
    }

    @Test
    fun turningStealthOffSurvivesRestartAndResettingAppearanceDoesNotEnableIt() {
        val settings = AppSettings(overlayStealthEnabled = false,
            floatingWindow = FloatingWindowSettings(sizePercent = 90))
        val restored = json.decodeFromString<AppSettings>(json.encodeToString(settings)).normalize()
        assertFalse(restored.overlayStealthEnabled)
        assertFalse(restored.copy(floatingWindow = FloatingWindowSettings()).normalize().overlayStealthEnabled)
    }
}
