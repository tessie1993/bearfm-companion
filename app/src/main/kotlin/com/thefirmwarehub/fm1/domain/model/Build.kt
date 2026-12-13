package com.thefirmwarehub.fm1.domain.model

import kotlinx.serialization.Serializable

/** One track's binding: an engine from the table, a preset start and overrides. */
@Serializable
data class TrackBinding(
    val track: Int,
    val engineId: String,
    val presetIndex: Int = 0,
    /** label -> value, clamped to each parameter's own range at compose time. */
    val overrides: Map<String, Int> = emptyMap(),
)

/** A composed firmware: a shell, its track bindings and the FX sends. */
@Serializable
data class BuildRecipe(
    val id: String,
    val name: String,
    val shellId: String,
    val tracks: List<TrackBinding> = emptyList(),
    /** send id (dist, chorus, delay, reverb) -> amount 0..127 */
    val fx: Map<String, Int> = emptyMap(),
    val notes: String = "",
    val createdAt: Long = 0L,
)

enum class Severity { ERROR, WARNING, INFO }

data class BuildIssue(
    val severity: Severity,
    val message: String,
    val track: Int? = null,
    val param: String? = null,
)

/** A finished build: the recipe plus what gets saved and published. */
data class BuildPackage(
    val recipe: BuildRecipe,
    val shellName: String,
    val estimatedKb: Int,
    val recipeJson: String,
)