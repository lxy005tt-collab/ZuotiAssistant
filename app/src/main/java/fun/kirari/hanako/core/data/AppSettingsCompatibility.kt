package `fun`.kirari.hanako.core.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject

/** Remove the retired gateway before enum decoding so other saved settings remain readable. */
internal fun Json.decodeCompatibleAppSettings(raw: String): AppSettings {
    val root = parseToJsonElement(raw).jsonObject.toMutableMap()
    root.remove("kirari")
    val removedProviderIds = mutableSetOf("__kirari_network__")
    (root["providers"] as? JsonArray)?.let { providers ->
        root["providers"] = JsonArray(providers.filterNot { entry ->
            val provider = entry as? JsonObject ?: return@filterNot false
            val id = (provider["id"] as? JsonPrimitive)?.contentOrNull
            val kind = (provider["kind"] as? JsonPrimitive)?.contentOrNull
            val removed = id == "__kirari_network__" || kind == "KIRARI_NETWORK"
            if (removed && id != null) removedProviderIds += id
            removed
        })
    }
    if ((root["selectedProviderId"] as? JsonPrimitive)?.contentOrNull in removedProviderIds) {
        root["selectedProviderId"] = JsonNull
    }
    for (key in listOf("textModelSelection", "visionModelSelection", "ocrModelSelection")) {
        val selection = root[key] as? JsonObject ?: continue
        if ((selection["providerId"] as? JsonPrimitive)?.contentOrNull in removedProviderIds) {
            // Gateway model identifiers must not be sent to an unrelated custom provider.
            root[key] = JsonObject(emptyMap())
        }
    }
    return decodeFromJsonElement<AppSettings>(JsonObject(root)).normalize()
}

// Missing preferences denote a fresh install. Unreadable or newer data must remain untouched.
internal fun Json.readStoredSettings(raw: String?): AppSettings? {
    if (raw == null) return AppSettings().normalize()
    return runCatching { decodeCompatibleAppSettings(raw) }.getOrNull()
        ?.takeIf { it.schemaVersion <= StorageSchema.CURRENT_APP_DATA_VERSION }
}

internal fun Json.recoverStoredSettings(raw: String): AppSettings? {
    val root = runCatching { parseToJsonElement(raw).jsonObject }.getOrNull() ?: return null
    fun repairRoute(entry: kotlinx.serialization.json.JsonElement): kotlinx.serialization.json.JsonElement {
        val obj = entry as? JsonObject ?: return entry
        val route = (obj["route"] as? JsonPrimitive)?.contentOrNull
        val routes = `fun`.kirari.hanako.core.model.ProcessingRoute.values()
        if (routes.any { it.name == route }) return entry
        return JsonObject(obj + ("route" to JsonPrimitive(routes.first().name)))
    }
    val repaired = root.toMutableMap()
    (root["history"] as? JsonArray)?.let { repaired["history"] = JsonArray(it.map(::repairRoute)) }
    root["lastResult"]?.let { repaired["lastResult"] = repairRoute(it) }
    return Json(this) { coerceInputValues = true }.readStoredSettings(JsonObject(repaired).toString())
}
