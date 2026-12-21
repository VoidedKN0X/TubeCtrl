package com.vknxworks.tubectrl.data.settings

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class BackupFormatException(val newer: Boolean) : Exception()

/**
 * A TubeCtrl settings file, the same format as TubeCtrl for Linux ("tubectrl-settings" version 1:
 * {format, version, appVersion, createdAt, settings: {…the settings by their Linux names…}}), so a file from
 * either restores on the other. Never the app lock or its PIN, the library or the account. Unknown keys and
 * values the screens don't offer are left as they are; privacy settings only get stricter: the file can turn
 * the histories off and the hide switches on and make "Lock again" sooner, never the other way round.
 */
object SettingsBackups {
    const val FORMAT = "tubectrl-settings"
    const val VERSION = 1
    const val MAX_BYTES = 128 * 1024

    data class Restored(val settings: AppSettings, val wallpaperColour: Boolean?, val reduceTransparency: Boolean?, val createdAt: String?)

    /** The file's text. */
    fun write(s: AppSettings, wallpaperColour: Boolean, reduceTransparency: Boolean, appVersion: String, createdAt: String): String {
        val settings = SettingsJson.encodeToJsonElement(AppSettings.serializer(), s).jsonObject.toMutableMap()
        settings["wallpaper_colour"] = JsonPrimitive(wallpaperColour)
        settings["reduce_transparency"] = JsonPrimitive(reduceTransparency)
        val root = buildJsonObject {
            put("format", FORMAT)
            put("version", VERSION)
            put("appVersion", appVersion)
            put("createdAt", createdAt)
            put("settings", JsonObject(settings))
        }
        return SettingsJson.encodeToString(JsonObject.serializer(), root)
    }

    private fun kind(e: JsonElement): Int = when (e) {
        is JsonObject -> 0
        is kotlinx.serialization.json.JsonArray -> 1
        is kotlinx.serialization.json.JsonNull -> 5
        is JsonPrimitive -> when {
            e.isString -> 2
            e.content == "true" || e.content == "false" -> 3
            else -> 4
        }
    }

    /** [current] with the file's settings. Throws [BackupFormatException]. */
    fun read(text: String, current: AppSettings): Restored {
        val root = runCatching { SettingsJson.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: throw BackupFormatException(false)
        if ((root["format"] as? JsonPrimitive)?.contentOrNull != FORMAT) throw BackupFormatException(false)
        val version = (root["version"] as? JsonPrimitive)?.intOrNull ?: throw BackupFormatException(false)
        if (version > VERSION) throw BackupFormatException(true)
        if (version < 1) throw BackupFormatException(false)
        val settings = root["settings"] as? JsonObject ?: throw BackupFormatException(false)
        val merged = SettingsJson.encodeToJsonElement(AppSettings.serializer(), current).jsonObject.toMutableMap()
        for ((k, v) in settings) {
            if (k == "lock_timeout" || k == "browser_id") continue
            val cur = merged[k] ?: continue
            // Only values of the same kind (a number stays a number).
            if (kind(cur) == kind(v)) merged[k] = v
        }
        var p = runCatching { SettingsJson.decodeFromJsonElement(AppSettings.serializer(), JsonObject(merged)) }.getOrNull() ?: throw BackupFormatException(false)
        // Values the screens don't offer go back to what they were.
        if (p.qualityWifi !in QUALITIES) p = p.copy(qualityWifi = current.qualityWifi)
        if (p.qualityMobile !in QUALITIES) p = p.copy(qualityMobile = current.qualityMobile)
        if (SPEEDS.none { kotlin.math.abs(it - p.defaultSpeed) < 0.001 }) p = p.copy(defaultSpeed = current.defaultSpeed)
        if (p.codec !in CODECS) p = p.copy(codec = current.codec)
        if (p.captionSize !in CAPTION_SIZES) p = p.copy(captionSize = current.captionSize)
        if (p.seekStepSeconds !in SEEK_STEPS) p = p.copy(seekStepSeconds = current.seekStepSeconds)
        if (p.fallbackInstance.isNotEmpty() && !p.fallbackInstance.startsWith("https://")) p = p.copy(fallbackInstance = current.fallbackInstance)
        if (p.sbServer.isNotEmpty() && !p.sbServer.startsWith("https://")) p = p.copy(sbServer = current.sbServer)
        // Privacy only gets stricter.
        val lock = (settings["lock_timeout"] as? JsonPrimitive)?.contentOrNull?.let { n -> LockTimeout.entries.firstOrNull { it.name == n } }
        p = p.copy(
            lockTimeoutName = if (lock != null && lock.ordinal <= current.lockTimeout.ordinal) lock.name else current.lockTimeoutName,
            hideScreenshots = current.hideScreenshots || p.hideScreenshots,
            hideRecents = current.hideRecents || p.hideRecents,
            historyEnabled = current.historyEnabled && p.historyEnabled,
            searchHistory = current.searchHistory && p.searchHistory,
            ytHistorySync = current.ytHistorySync && p.ytHistorySync,
            accountFetch = current.accountFetch && p.accountFetch,
        )
        fun flag(k: String) = (settings[k] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull()
        val created = (root["createdAt"] as? JsonPrimitive)?.contentOrNull
        return Restored(p, flag("wallpaper_colour"), flag("reduce_transparency"), created)
    }
}
