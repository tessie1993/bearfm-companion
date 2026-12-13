package com.thefirmwarehub.fm1.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thefirmwarehub.fm1.data.firmware.FirmwareRepository
import com.thefirmwarehub.fm1.data.firmware.LibraryItem
import com.thefirmwarehub.fm1.hardware.FlashController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val repository: FirmwareRepository,
    val flashController: FlashController,
) : ViewModel() {

    val items: StateFlow<List<LibraryItem>> = repository.library
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun remove(item: LibraryItem) {
        viewModelScope.launch { repository.remove(item.id) }
    }

    fun toggleFavorite(item: LibraryItem) {
        viewModelScope.launch { repository.setFavorite(item.id, !item.favorite) }
    }

    /** Flashes a library item; failures arrive through FlashController.events. */
    fun flash(item: LibraryItem, portFilter: String?) {
        viewModelScope.launch { flashController.flash(item, portFilter) }
    }
}

/** Library build-open: the recipe of a build, pretty-printed for the detail. */
fun LibraryItem.recipeSummary(): String? = recipeJson