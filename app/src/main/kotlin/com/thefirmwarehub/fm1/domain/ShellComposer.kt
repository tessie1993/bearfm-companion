package com.thefirmwarehub.fm1.domain

import com.thefirmwarehub.fm1.domain.model.BuildIssue
import com.thefirmwarehub.fm1.domain.model.BuildPackage
import com.thefirmwarehub.fm1.domain.model.BuildRecipe
import com.thefirmwarehub.fm1.domain.model.EngineSpec
import com.thefirmwarehub.fm1.domain.model.Severity
import com.thefirmwarehub.fm1.domain.model.ShellSpec
import kotlinx.serialization.json.Json

/**
 * The Workbench's brain: combine engines inside a shell, the way Felucca's
 * engine table and fm1-dock's module slots do, and refuse what will not run.
 *
 * Every rule here mirrors a constraint of the real firmware:
 *
 *  - a shell has a fixed number of tracks and one engine per track slot;
 *  - the engine must be in the shell's own engine table (the engines are
 *    compiled into the shell, so a shell built without WHEEL cannot play it);
 *  - a parameter override stays inside its descriptor's range and the values
 *    an enum names;
 *  - the image has a flash budget: the app area ends where fm1-dock keeps its
 *    add-ons (see FwscParser.packageEnd), so a build that grows past the
 *    shell's engine budget is refused, not shipped;
 *  - a hot-swap shell (fm1-dock) can also take the build as an add-on while
 *    running, and that path has its own room (hence the warning).
 */
class ShellComposer(private val engines: Map<String, EngineSpec>) {

    /** KiB a track's engine costs in the image (engine table + presets). */
    private val engineKiB = 14

    fun validate(shell: ShellSpec, recipe: BuildRecipe): List<BuildIssue> {
        val issues = mutableListOf<BuildIssue>()
        for (binding in recipe.tracks) {
            if (binding.track < 0 || binding.track >= shell.tracks) {
                issues.add(
                    BuildIssue(
                        Severity.ERROR,
                        "Track ${binding.track + 1} is out of range: ${shell.name} has ${shell.tracks}",
                        track = binding.track,
                    )
                )
                continue
            }
            if (recipe.tracks.count { it.track == binding.track } > 1) {
                issues.add(
                    BuildIssue(
                        Severity.ERROR,
                        "Track ${binding.track + 1} is bound twice: one engine per track",
                        track = binding.track,
                    )
                )
            }
            val engine = engines[binding.engineId]
            if (engine == null) {
                issues.add(
                    BuildIssue(
                        Severity.ERROR,
                        "${binding.engineId} is not in the engine catalogue",
                        track = binding.track,
                    )
                )
                continue
            }
            if (binding.engineId !in shell.enginesAvailable) {
                issues.add(
                    BuildIssue(
                        Severity.ERROR,
                        "${engine.name} is not in ${shell.name}'s engine table: the shell was built " +
                            "without it (${shell.enginesAvailable.joinToString { it.uppercase() }})",
                        track = binding.track,
                    )
                )
            }
            if (binding.presetIndex !in engine.presets.indices && engine.presets.isNotEmpty()) {
                issues.add(
                    BuildIssue(
                        Severity.ERROR,
                        "Preset ${binding.presetIndex} does not exist in ${engine.name} " +
                            "(${engine.presets.size} presets)",
                        track = binding.track,
                    )
                )
            }
            for ((label, value) in binding.overrides) {
                val spec = engine.params.firstOrNull { it.label == label }
                if (spec == null) {
                    issues.add(
                        BuildIssue(
                            Severity.WARNING,
                            "${engine.name} has no parameter $label; the override is dropped",
                            track = binding.track, param = label,
                        )
                    )
                } else if (value < spec.min || value > spec.max) {
                    issues.add(
                        BuildIssue(
                            Severity.ERROR,
                            "$label = $value is outside ${engine.name}'s range ${spec.min}..${spec.max}",
                            track = binding.track, param = label,
                        )
                    )
                } else if (spec.format == "enum" && value > spec.values.lastIndex) {
                    issues.add(
                        BuildIssue(
                            Severity.ERROR,
                            "$label = $value names no value in ${engine.name}",
                            track = binding.track, param = label,
                        )
                    )
                }
            }
        }
        for ((send, amount) in recipe.fx) {
            if (amount !in 0..127) {
                issues.add(
                    BuildIssue(Severity.ERROR, "FX send $send = $amount is outside 0..127", param = send)
                )
            }
        }
        val estimated = estimateKiB(shell, recipe)
        if (estimated > shell.engineBudgetKiB()) {
            issues.add(
                BuildIssue(
                    Severity.ERROR,
                    "The build is ${estimated} KiB: ${shell.name}'s app area ends at " +
                        "${shell.imageTopKb} KiB, with ${shell.engineBudgetKiB()} KiB for engines"
                )
            )
        }
        if (shell.hotSwap) {
            issues.add(
                BuildIssue(
                    Severity.INFO,
                    "${shell.name} swaps sounds live: the build also fits an add-on slot while it runs"
                )
            )
        }
        return issues
    }

    fun estimateKiB(shell: ShellSpec, recipe: BuildRecipe): Int =
        (shell.imageTopKb - shell.engineBudgetKb) + recipe.tracks.size * engineKiB

    fun canCompose(shell: ShellSpec, recipe: BuildRecipe): Boolean =
        validate(shell, recipe).none { it.severity == Severity.ERROR }

    /** Clamps every override to its descriptor and produces the saved package. */
    fun compose(shell: ShellSpec, recipe: BuildRecipe): BuildPackage? {
        if (!canCompose(shell, recipe)) return null
        val clamped = recipe.copy(
            tracks = recipe.tracks.map { binding ->
                val engine = engines[binding.engineId] ?: return@map binding
                binding.copy(
                    overrides = binding.overrides.mapValues { (label, value) ->
                        val spec = engine.params.firstOrNull { it.label == label }
                        if (spec == null) value else value.coerceIn(spec.min, spec.max)
                    }
                )
            }
        )
        return BuildPackage(
            recipe = clamped,
            shellName = shell.name,
            estimatedKb = estimateKiB(shell, clamped),
            recipeJson = RECIPE_JSON.encodeToString(BuildRecipe.serializer(), clamped),
        )
    }

    /** Parses a saved recipe back (library entries of kind BUILD). */
    fun parseRecipe(json: String): BuildRecipe? =
        runCatching { RECIPE_JSON.decodeFromString(BuildRecipe.serializer(), json) }.getOrNull()

    private val RECIPE_JSON = Json { ignoreUnknownKeys = true; prettyPrint = false }
}

private fun ShellSpec.engineBudgetKiB(): Int = engineBudgetKb