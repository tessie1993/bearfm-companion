package com.thefirmwarehub.fm1.ui.device

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thefirmwarehub.fm1.data.firmware.FirmwareRepository
import com.thefirmwarehub.fm1.data.firmware.LibraryItem
import com.thefirmwarehub.fm1.data.store.SettingsStore
import com.thefirmwarehub.fm1.hardware.DeviceStatus
import com.thefirmwarehub.fm1.hardware.FeluccaUpdater
import com.thefirmwarehub.fm1.hardware.FlashController
import com.thefirmwarehub.fm1.hardware.InstallEvent
import com.thefirmwarehub.fm1.hardware.LiveSession
import com.thefirmwarehub.fm1.hardware.MidiTransport
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DeviceViewModel @Inject constructor(
    private val updater: FeluccaUpdater,
    private val transport: MidiTransport,
    private val live: LiveSession,
    private val controller: FlashController,
    private val repository: FirmwareRepository,
    private val settings: SettingsStore,
) : ViewModel() {

    val status: StateFlow<DeviceStatus> = updater.status
    val installing: StateFlow<Boolean> = controller.installing
    val installingId: StateFlow<String?> = controller.installingId
    val event: StateFlow<InstallEvent?> = controller.events

    private val _ports = MutableStateFlow<List<String>>(emptyList())
    val ports: StateFlow<List<String>> = _ports.asStateFlow()

    fun probe() {
        viewModelScope.launch {
            // Only one owner may hold the FM-1's port: the Studio releases it first.
            live.disconnect()
            updater.probe(settings.load().devicePort.ifBlank { null })
            _ports.value = transport.allDeviceNames()
        }
    }

    fun scanPorts() {
        _ports.value = transport.allDeviceNames()
    }

    fun setPort(name: String) {
        val s = settings.load()
        settings.save(s.copy(devicePort = name))
        probe()
    }

    fun disconnect() {
        updater.disconnect()
        live.disconnect()
    }

    fun clearEvent() {
        controller.clearEvent()
    }

    fun cancel() {
        controller.cancel()
    }

    /** "Back to official": reflashes M-VAVE's own V15 from the library. */
    fun restoreOfficial() {
        viewModelScope.launch {
            val item = repository.item(OFFICIAL_ID) ?: return@launch
            controller.flash(item, null)
        }
    }

    val installed: StateFlow<LibraryItem?> = repository.library
        .map { list -> list.firstOrNull { it.installed } ?: list.firstOrNull() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        const val OFFICIAL_ID = "fw-official-v15"
    }
}