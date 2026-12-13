package com.thefirmwarehub.fm1.data.market

import android.content.Context
import com.thefirmwarehub.fm1.domain.model.BundleCatalog
import com.thefirmwarehub.fm1.domain.model.EngineSpec
import com.thefirmwarehub.fm1.domain.model.Firmware
import com.thefirmwarehub.fm1.domain.model.ShellSpec
import kotlinx.serialization.json.Json

/** The catalogue shipped in assets: works offline, is the fallback of the API. */
class CatalogAssetSource(private val context: Context, private val json: Json) {

    fun engines(): List<EngineSpec> = load<EnginesFile>("catalog/engines.json")?.engines.orEmpty()

    fun shells(): List<ShellSpec> = load<ShellsFile>("catalog/shells.json")?.shells.orEmpty()

    fun firmwares(): List<Firmware> = load<CatalogFile>("catalog/marketplace.json")?.firmwares.orEmpty()

    private inline fun <reified T> load(path: String): T? = runCatching {
        context.assets.open(path).bufferedReader().use { it.readText() }
            .let { text -> json.decodeFromString<T>(text) }
    }.getOrNull()

    @kotlinx.serialization.Serializable
    data class EnginesFile(val source: String? = null, val engines: List<EngineSpec> = emptyList())

    @kotlinx.serialization.Serializable
    data class ShellsFile(val shells: List<ShellSpec> = emptyList())
}