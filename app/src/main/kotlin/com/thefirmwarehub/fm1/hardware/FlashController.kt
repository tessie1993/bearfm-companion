package com.thefirmwarehub.fm1.hardware

import com.thefirmwarehub.fm1.data.firmware.FirmwareRepository
import com.thefirmwarehub.fm1.data.firmware.LibraryItem
import com.thefirmwarehub.fm1.domain.model.Severity
import com.thefirmwarehub.fm1.protocol.FwscParser
import com.thefirmwarehub.fm1.protocol.PackageParseResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One place that flashes a firmware to the FM-1: any screen hands it a library
 * item and observes [events]. Nothing is written before the package parses and
 * the updater's own checks pass.
 */
@Singleton
class FlashController @Inject constructor(
    private val updater: FeluccaUpdater,
    private val repository: FirmwareRepository,
    private val live: LiveSession,
) {
    private val _events = MutableStateFlow<InstallEvent?>(null)
    val events: StateFlow<InstallEvent?> = _events.asStateFlow()

    private val _installing = MutableStateFlow(false)
    val installing: StateFlow<Boolean> = _installing.asStateFlow()

    private val _installingId = MutableStateFlow<String?>(null)
    val installingId: StateFlow<String?> = _installingId.asStateFlow()

    /** Flashes [item]; returns null when it started, or a human error up front. */
    suspend fun flash(item: LibraryItem, portFilter: String? = null): String? {
        if (_installing.value) return "another install is running"
        val parsed = FwscParser.parse(item.file.readBytes())
        val pkg = (parsed as? PackageParseResult.Success)?.pkg
            ?: return (parsed as? PackageParseResult.Failure)?.reason
                ?: "not a Felucca package"
        _installing.value = true
        _installingId.value = item.id
        _events.value = InstallEvent.Scanning(portFilter)
        // Flashing needs the port: the Studio's live link closes first.
        live.disconnect()
        return try {
            updater.install(pkg, portFilter) { event ->
                _events.value = event
                if (event is InstallEvent.Done) {
                    _installingId.value?.let { id ->
                        runCatching { repository.markInstalled(id, true) }
                    }
                }
            }
            _events.value = null
            null
        } catch (e: InstallException) {
            _events.value = InstallEvent.Failed(e.code, e.message ?: "failed")
            e.message
        } finally {
            _installing.value = false
            _installingId.value = null
        }
    }

    fun clearEvent() {
        _events.value = null
    }

    fun cancel() {
        updater.disconnect()
        _installing.value = false
        _installingId.value = null
    }
}

/** Severity helper for the UI. */
val Severity.isBlocking: Boolean get() = this == Severity.ERROR