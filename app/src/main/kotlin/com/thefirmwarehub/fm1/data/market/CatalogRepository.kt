package com.thefirmwarehub.fm1.data.market

import com.thefirmwarehub.fm1.data.store.SettingsStore
import com.thefirmwarehub.fm1.domain.model.Firmware
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The merged catalogue: our marketplace (own hosting), with the bundled list offline. */
class CatalogRepository(
    private val assets: CatalogAssetSource,
    private val client: MarketplaceClient,
    private val settings: SettingsStore,
) {
    private val _firmwares = MutableStateFlow<List<Firmware>>(emptyList())
    val firmwares: StateFlow<List<Firmware>> = _firmwares.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun ensureLoaded() {
        if (_firmwares.value.isEmpty()) _firmwares.value = assets.firmwares()
    }

    /** Refresh from our hosting; a failure keeps the last good list. */
    suspend fun refresh(): Boolean {
        val url = settings.load().marketplaceUrl
        val result = client.catalog(url)
        return if (result.isSuccess) {
            val remote = result.getOrThrow()
            if (remote.isNotEmpty()) _firmwares.value = remote
            settings.save(settings.load().copy(lastCatalogRefresh = System.currentTimeMillis()))
            _lastError.value = null
            true
        } else {
            _firmwares.value = assets.firmwares()
            _lastError.value = result.exceptionOrNull()?.message ?: "the marketplace did not answer"
            false
        }
    }
}