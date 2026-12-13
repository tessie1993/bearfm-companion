package com.thefirmwarehub.fm1.domain.model

import kotlinx.serialization.Serializable

/** One firmware on the marketplace (mirrored on our own hosting, or a link card). */
@Serializable
data class Firmware(
    val id: String,
    val name: String,
    val maker: String,
    val version: String,
    val license: String,
    val openSource: Boolean = true,
    /** False: a link card (its maker installs it), we host nothing. */
    val hosted: Boolean = true,
    val linkOnly: Boolean = false,
    val official: Boolean = false,
    val sizeBytes: Long = 0,
    val kinds: List<String> = emptyList(),
    /** fm1, smk37 ... — which hardware the package is laid out for. */
    val boards: List<String> = emptyList(),
    val summary: String = "",
    /** The shell it runs on; null for a whole firmware with its own base. */
    val shell: String? = null,
    val engines: List<String> = emptyList(),
    val rating: Double = 0.0,
    val downloads: Int = 0,
    val url: String = "",
)

/** One engine parameter, as the firmware's own table describes it. */
@Serializable
data class ParamSpec(
    val label: String,
    /** enum | int | pct | bipct | time | lfohz | cutoff | db | semi | bpm | note | onoff | oct | steps */
    val format: String,
    val min: Int,
    val max: Int,
    val def: Int,
    val values: List<String> = emptyList(),
    val unit: String? = null,
)

@Serializable
data class PresetSpec(val index: Int, val name: String)

/** One sound engine of the Felucca-Engines table. */
@Serializable
data class EngineSpec(
    val id: String,
    val name: String,
    val pages: List<String> = emptyList(),
    val summary: String = "",
    val poly: Int = 8,
    val presets: List<PresetSpec> = emptyList(),
    val params: List<ParamSpec> = emptyList(),
)

/** The shell a recipe is built into: the base firmware engines plug into. */
@Serializable
data class ShellSpec(
    val id: String,
    val name: String,
    val version: String = "",
    val maker: String = "",
    val license: String = "",
    val summary: String = "",
    /** Parts (tracks) the shell has. */
    val tracks: Int = 8,
    val fxSlots: Int = 0,
    /** fm1-dock: swap sounds while running, no reflashing. */
    val hotSwap: Boolean = false,
    /** KiB the image may grow into before it reaches the add-ons. */
    val engineBudgetKb: Int = 520,
    val imageTopKb: Int = 592,
    val addonSlots: Boolean = false,
    val enginesAvailable: List<String> = emptyList(),
)

/** The bundled catalogue (engines, shells and the marketplace list). */
@Serializable
data class BundleCatalog(
    val engines: List<EngineSpec> = emptyList(),
    val shells: List<ShellSpec> = emptyList(),
    val firmwares: List<Firmware> = emptyList(),
)