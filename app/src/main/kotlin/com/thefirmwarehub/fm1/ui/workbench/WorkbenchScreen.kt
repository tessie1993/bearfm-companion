package com.thefirmwarehub.fm1.ui.workbench

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.thefirmwarehub.fm1.domain.model.BuildIssue
import com.thefirmwarehub.fm1.domain.model.EngineSpec
import com.thefirmwarehub.fm1.domain.model.ParamSpec
import com.thefirmwarehub.fm1.domain.model.Severity
import com.thefirmwarehub.fm1.domain.model.TrackBinding
import com.thefirmwarehub.fm1.ui.components.ActionChip
import com.thefirmwarehub.fm1.ui.components.MetaChip
import com.thefirmwarehub.fm1.ui.components.SectionHeader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The Workbench: combine the shell, the engines and their presets into one
 * build — the way fm1-dock swaps modules while it runs — and refuse what will
 * not run before it ever reaches the device.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkbenchScreen(
    onOpenLibrary: () -> Unit,
    snackbar: androidx.compose.material3.SnackbarHostState,
    scope: CoroutineScope,
    vm: WorkbenchViewModel = hiltViewModel(),
) {
    val issues by vm.issues.collectAsState()
    val publishing by vm.publishing.collectAsState()
    val saved by vm.saved.collectAsState()
    val shell = vm.shell
    val blocking = issues.count { it.severity == Severity.ERROR }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Workbench") }) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SectionHeader("1 · The shell")
                    Text(shell.name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = shell.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(vertical = 8.dp),
                    ) {
                        MetaChip("${shell.tracks} tracks")
                        MetaChip("${shell.fxSlots} FX")
                        if (shell.hotSwap) {
                            MetaChip(
                                "hot swap",
                                container = MaterialTheme.colorScheme.secondaryContainer,
                                content = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                        MetaChip("${shell.engineBudgetKb} KiB for engines")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        vm.shells.forEach { candidate ->
                            ActionChip(
                                text = candidate.name,
                                selected = candidate.id == shell.id,
                                onClick = { vm.selectShell(candidate.id) },
                            )
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SectionHeader("2 · Compose")
                    OutlinedTextField(
                        value = vm.name,
                        onValueChange = { vm.updateName(it) },
                        label = { Text("Build name") },
                        placeholder = { Text("e.g. Organ + Chip Drums") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            SectionHeader("3 · Tracks")
            for (track in 0 until shell.tracks) {
                val binding = vm.bindingsList().firstOrNull { it.track == track }
                TrackCard(
                    track = track,
                    binding = binding,
                    available = vm.engines.filter { it.id in shell.enginesAvailable },
                    enginesById = vm.enginesById,
                    onBind = { engineId -> vm.bindEngine(track, engineId) },
                    onPreset = { preset -> vm.bindPreset(track, preset) },
                    onOverride = { label, value -> vm.setOverride(track, label, value) },
                    onClear = { vm.clearTrack(track) },
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SectionHeader("4 · FX sends")
                    listOf("dist" to "DIST", "chorus" to "CHORUS", "delay" to "DELAY", "reverb" to "REVERB")
                        .forEach { (id, label) ->
                            val value = vm.fxValue(id)
                            Slider(
                                value = value.toFloat(),
                                onValueChange = { vm.setFx(id, it.toInt()) },
                                valueRange = 0f..127f,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = "$label · $value",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SectionHeader("5 · Checks")
                    if (issues.isEmpty()) {
                        Text("Nothing bound yet: pick an engine for a track.", style = MaterialTheme.typography.bodyMedium)
                    }
                    issues.forEach { issue -> IssueRow(issue) }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SectionHeader("6 · Build")
                    Text(
                        text = "The build is a recipe package. Our hosting compiles it into a " +
                            "firmware; until then it stays a saved recipe, exactly as composed here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 12.dp),
                    ) {
                        Button(
                            enabled = blocking == 0,
                            onClick = {
                                vm.save()
                                scope.launch {
                                    snackbar.showSnackbar(
                                        saved?.let { "Saved: $saved" } ?: "Saved to the library"
                                    )
                                }
                            },
                        ) { Text("Save build") }
                        Button(
                            enabled = blocking == 0 && !publishing,
                            onClick = {
                                vm.publish()
                                scope.launch {
                                    snackbar.showSnackbar(
                                        if (publishing) "Publishing…" else "Publishing to the marketplace"
                                    )
                                }
                            },
                        ) { Text(if (publishing) "Publishing…" else "Publish") }
                        OutlinedButton(onClick = onOpenLibrary) { Text("Library") }
                    }
                    saved?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun fxOf(vm: WorkbenchViewModel, id: String): Int = vm.fxValue(id)

@Composable
private fun IssueRow(issue: BuildIssue) {
    val color = when (issue.severity) {
        Severity.ERROR -> MaterialTheme.colorScheme.error
        Severity.WARNING -> MaterialTheme.colorScheme.tertiary
        Severity.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        text = "${issue.severity.name.lowercase().replaceFirstChar { it.uppercase() }} · ${issue.message}",
        style = MaterialTheme.typography.bodySmall,
        color = color,
        modifier = Modifier.padding(vertical = 2.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackCard(
    track: Int,
    binding: TrackBinding?,
    available: List<EngineSpec>,
    enginesById: Map<String, EngineSpec>,
    onBind: (String) -> Unit,
    onPreset: (Int) -> Unit,
    onOverride: (String, Int) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Track ${track + 1}",
                style = MaterialTheme.typography.titleSmall,
            )
            if (binding == null) {
                if (available.isEmpty()) {
                    Text(
                        "This shell has no engines to combine.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                } else {
                    EngineDropdown(
                        options = available,
                        selectedId = null,
                        onSelect = onBind,
                    )
                }
            } else {
                val engine = enginesById[binding.engineId]
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    Text(
                        text = engine?.name ?: binding.engineId,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = engine?.summary.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(2f, fill = false),
                    )
                    OutlinedButton(onClick = onClear) { Text("Remove") }
                }
                if (engine != null && engine.presets.isNotEmpty()) {
                    PresetDropdown(
                        presets = engine.presets,
                        selectedIndex = binding.presetIndex,
                        onSelect = onPreset,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                if (engine != null && engine.params.isNotEmpty()) {
                    Text(
                        text = "Parameters",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                    )
                    engine.params.forEach { spec ->
                        ParamRow(
                            spec = spec,
                            value = binding.overrides[spec.label] ?: spec.def,
                            onValue = { value -> onOverride(spec.label, value) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EngineDropdown(
    options: List<EngineSpec>,
    selectedId: String?,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = options.firstOrNull { it.id == selectedId }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
    ) {
        OutlinedTextField(
            value = selected?.name ?: "Pick an engine",
            onValueChange = {},
            readOnly = true,
            label = { Text("Engine") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { engine ->
                androidx.compose.material3.DropdownMenuItem(
                    text = {
                        Column {
                            Text(engine.name)
                            Text(
                                engine.summary,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    },
                    onClick = {
                        onSelect(engine.id)
                        expanded = false
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PresetDropdown(
    presets: List<com.thefirmwarehub.fm1.domain.model.PresetSpec>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = presets.firstOrNull { it.index == selectedIndex }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = selected?.name ?: "Preset",
            onValueChange = {},
            readOnly = true,
            label = { Text("Preset") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            presets.forEach { preset ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(preset.name) },
                    onClick = {
                        onSelect(preset.index)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun ParamRow(
    spec: ParamSpec,
    value: Int,
    onValue: (Int) -> Unit,
) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${spec.label}${spec.unit?.let { " ($it)" } ?: ""}",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = when {
                    spec.format == "enum" && value in spec.values.indices -> spec.values[value]
                    spec.format == "enum" -> "$value"
                    else -> value.toString()
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        if (spec.format == "enum" && spec.values.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                spec.values.forEachIndexed { index, name ->
                    ActionChip(
                        text = name,
                        selected = value == index,
                        onClick = { onValue(index) },
                    )
                }
            }
        } else {
            Slider(
                value = value.toFloat().coerceIn(spec.min.toFloat(), spec.max.toFloat()),
                onValueChange = { onValue(it.toInt()) },
                valueRange = spec.min.toFloat()..spec.max.toFloat(),
            )
        }
    }
}