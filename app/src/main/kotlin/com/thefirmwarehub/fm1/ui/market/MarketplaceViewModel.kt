package com.thefirmwarehub.fm1.ui.market

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thefirmwarehub.fm1.data.download.DownloadState
import com.thefirmwarehub.fm1.data.download.FirmwareDownloadManager
import com.thefirmwarehub.fm1.data.market.CatalogRepository
import com.thefirmwarehub.fm1.domain.model.Firmware
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MarketplaceViewModel @Inject constructor(
    private val catalog: CatalogRepository,
    private val downloads: FirmwareDownloadManager,
) : ViewModel() {

    val firmwares: StateFlow<List<Firmware>> = catalog.firmwares
    val error: StateFlow<String?> = catalog.lastError

    var query by mutableStateOf("")
    var kind by mutableStateOf<String?>(null)
    var openSourceOnly by mutableStateOf(false)

    private val jobs = mutableMapOf<String, DownloadState>()
    private val _downloads = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val downloads_: StateFlow<Map<String, DownloadState>> = _downloads

    val filtered: StateFlow<List<Firmware>> = firmwares
        .map { list ->
            list.filter { fw ->
                (query.isBlank() || fw.name.contains(query, true) || fw.maker.contains(query, true)) &&
                    (kind == null || fw.kinds.contains(kind)) &&
                    (!openSourceOnly || fw.openSource)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        catalog.ensureLoaded()
        refresh()
    }

    fun refresh() {
        viewModelScope.launch { catalog.refresh() }
    }

    /** Download from our own hosting; the job reports progress per firmware. */
    fun download(fw: Firmware) {
        if (jobs.containsKey(fw.id)) return
        viewModelScope.launch {
            val id = downloads.enqueue(fw)
            jobs[fw.id] = DownloadState(id, fw.id)
            _downloads.value = jobs.toMap()
            downloads.progress(id, fw.id).collect { state ->
                jobs[fw.id] = state
                _downloads.value = jobs.toMap()
                if (state.state.isFinished) {
                    if (!state.failed) jobs.remove(fw.id)
                    _downloads.value = jobs.toMap()
                }
            }
        }
    }

    fun dismiss(id: String) {
        jobs.remove(id)
        _downloads.value = jobs.toMap()
    }
}