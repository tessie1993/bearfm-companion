package com.thefirmwarehub.fm1.data.store

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** Persisted settings (a small JSON file in the app's private storage). */
@Serializable
data class SettingsData(
    /** The marketplace API base; defaults to the public hub, replaceable. */
    val marketplaceUrl: String = DEFAULT_MARKETPLACE_URL,
    /** Fragment of the MIDI port name to pin, blank = first FM-1-family port. */
    val devicePort: String = "",
    /** Ask before any write to the device. */
    val confirmFlash: Boolean = true,
    val warnAddons: Boolean = true,
    val lastCatalogRefresh: Long = 0L,
) {
    companion object {
        const val DEFAULT_MARKETPLACE_URL = "https://thefirmwarehub.com/api/"
    }
}

class SettingsStore(context: Context) {

    private val file = File(context.filesDir, "settings.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun load(): SettingsData {
        if (!file.exists()) return SettingsData()
        return runCatching { json.decodeFromString(SettingsData.serializer(), file.readText()) }
            .getOrDefault(SettingsData())
    }

    fun save(data: SettingsData) {
        runCatching { file.writeText(json.encodeToString(SettingsData.serializer(), data)) }
    }
}