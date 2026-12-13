package com.thefirmwarehub.fm1.ui.market

import androidx.lifecycle.ViewModel
import com.thefirmwarehub.fm1.data.market.CatalogRepository
import com.thefirmwarehub.fm1.domain.model.Firmware
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

@HiltViewModel
class FirmwareDetailViewModel @Inject constructor(
    private val catalog: CatalogRepository,
) : ViewModel() {

    private val _firmware = MutableStateFlow<Firmware?>(null)
    val firmware: StateFlow<Firmware?> = _firmware.asStateFlow()

    private val _downloading = MutableStateFlow(false)
    val downloading: StateFlow<Boolean> = _downloading.asStateFlow()

    fun load(id: String) {
        catalog.ensureLoaded()
        _firmware.value = catalog.firmwares.value.firstOrNull { it.id == id }
    }
}