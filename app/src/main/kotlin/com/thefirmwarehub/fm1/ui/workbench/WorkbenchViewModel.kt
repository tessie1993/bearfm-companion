package com.thefirmwarehub.fm1.ui.workbench

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thefirmwarehub.fm1.data.firmware.FirmwareRepository
import com.thefirmwarehub.fm1.data.firmware.FirmwareFileStore
import com.thefirmwarehub.fm1.data.market.CatalogAssetSource
import com.thefirmwarehub.fm1.data.market.MarketplaceClient
import com.thefirmwarehub.fm1.data.store.SettingsStore
import com.thefirmwarehub.fm1.domain.ShellComposer
import com.thefirmwarehub.fm1.domain.model.BuildIssue
import com.thefirmwarehub.fm1.domain.model.BuildPackage
import com.thefirmwarehub.fm1.domain.model.BuildRecipe
import com.thefirmwarehub.fm1.domain.model.EngineSpec
import com.thefirmwarehub.fm1.domain.model.Severity
import com.thefirmwarehub.fm1.domain.model.ShellSpec
import com.thefirmwarehub.fm1.domain.model.TrackBinding
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class WorkbenchViewModel @Inject constructor(
    assets: CatalogAssetSource,
    private val composer: ShellComposer,
    private val repository: FirmwareRepository,
    private val client: MarketplaceClient,
    private val settings: SettingsStore,
    private val fileStore: FirmwareFileStore,
) : ViewModel() {

    val shells: List<ShellSpec> = assets.shells()
    val engines: List<EngineSpec> = assets.engines()
    val enginesById: Map<String, EngineSpec> = engines.associateBy { it.id }

    var shellId by mutableStateOf(shells.firstOrNull()?.id ?: "felucca")
        private set
    var name by mutableStateOf("")
        private set

    /** track index -> binding. */
    private val bindings = mutableStateMapOf<Int, TrackBinding>()
    private val fx = mutableStateMapOf<String, Int>()
    private val _issues = MutableStateFlow<List<BuildIssue>>(emptyList())
    val issues: StateFlow<List<BuildIssue>> = _issues.asStateFlow()

    private val _publishing = MutableStateFlow(false)
    val publishing: StateFlow<Boolean> = _publishing.asStateFlow()

    private val _saved = MutableStateFlow<String?>(null)
    val saved: StateFlow<String?> = _saved.asStateFlow()

    val shell: ShellSpec get() = shells.firstOrNull { it.id == shellId } ?: shells.first()

    init {
        recompute()
    }

    fun selectShell(id: String) {
        shellId = id
        recompute()
    }

    fun updateName(value: String) {
        name = value
        recompute()
    }

    fun bindingsList(): List<TrackBinding> =
        (0 until shell.tracks).mapNotNull { bindings[it] }

    fun engineFor(track: Int): EngineSpec? =
        bindings[track]?.let { enginesById[it.engineId] }

    fun bindEngine(track: Int, engineId: String) {
        val engine = enginesById[engineId] ?: return
        val preset = bindings[track]?.presetIndex ?: 0
        bindings[track] = TrackBinding(
            track = track,
            engineId = engineId,
            presetIndex = if (preset in engine.presets.indices) preset else 0,
        )
        recompute()
    }

    fun clearTrack(track: Int) {
        bindings.remove(track)
        recompute()
    }

    fun bindPreset(track: Int, presetIndex: Int) {
        val b = bindings[track] ?: return
        bindings[track] = b.copy(presetIndex = presetIndex)
        recompute()
    }

    fun setOverride(track: Int, label: String, value: Int) {
        val b = bindings[track] ?: return
        val next = b.overrides.toMutableMap().apply { put(label, value) }
        bindings[track] = b.copy(overrides = next)
        recompute()
    }

    fun fxValue(send: String): Int = fx[send] ?: 0

    fun setFx(send: String, value: Int) {
        fx[send] = value
        recompute()
    }

    private fun recipe(): BuildRecipe = BuildRecipe(
        id = UUID.randomUUID().toString(),
        name = name.ifBlank { "Untitled build" },
        shellId = shell.id,
        tracks = bindingsList(),
        fx = fx.toMap(),
        createdAt = System.currentTimeMillis(),
    )

    private fun recompute() {
        _issues.value = composer.validate(shell, recipe())
    }

    val canCompose: Boolean get() = issues.value.none { it.severity == Severity.ERROR }

    /** Saves the composed build to the library as a recipe package. */
    fun save() {
        val pkg = composer.compose(shell, recipe()) ?: run {
            _saved.value = null
            return
        }
        viewModelScope.launch {
            val file = fileStore.tempFile("build-${pkg.recipe.id}")
            file.writeText(pkg.recipeJson)
            repository.addBuild(pkg, file)
            _saved.value = pkg.recipe.name
        }
    }

    /** Publishes the build to our hosting, which turns it into firmware. */
    fun publish() {
        val pkg = composer.compose(shell, recipe()) ?: return
        viewModelScope.launch {
            _publishing.value = true
            val base = settings.load().marketplaceUrl
            val result = client.publishRecipe(base, "build-${pkg.recipe.id}.hubrecipe", pkg.recipeJson)
            _publishing.value = false
            _saved.value = if (result.isSuccess && result.getOrNull() == true) {
                "published: ${pkg.recipe.name}"
            } else {
                null
            }
        }
    }

    /** The recipe a build would save right now. */
    fun previewRecipe(): BuildRecipe = recipe()
}