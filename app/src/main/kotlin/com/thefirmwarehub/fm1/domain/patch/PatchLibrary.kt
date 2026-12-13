/**
 * Patch-bay data for the Studio: the cables, LFO settings and macro knobs of
 * one patch, a handful of factory patches and a small JSON codec.
 * Pure Kotlin so the model, codec and clamping are unit-tested without a device.
 */
package com.thefirmwarehub.fm1.domain.patch

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One cable in the patch bay: a modulation [source] plugged into a [target]
 * slot at a [depth] (0..100, 50 is neutral) with an [on] switch.
 */
@Serializable
data class PatchCable(
    val source: String,
    val target: Int,
    val depth: Int = 50,
    val on: Boolean = true,
) {
    /** This cable with [depth] kept in 0..100 and [target] in 0..127. */
    fun clamped(): PatchCable = copy(
        target = target.coerceIn(0, 127),
        depth = depth.coerceIn(0, 100),
    )
}

/**
 * A whole Studio patch: its [name], the [cables] in the bay, two LFO settings
 * and the four macro knob values (0..127, 64 is centre).
 */
@Serializable
data class StudioPatch(
    val name: String,
    val cables: List<PatchCable> = emptyList(),
    val lfo1Wave: String = "SINE",
    val lfo1Rate: Int = 3,
    val lfo2Wave: String = "TRIANGLE",
    val lfo2Rate: Int = 5,
    val macros: List<Int> = List(4) { 64 },
)

/**
 * Factory patches and the helpers that keep a patch legal: a pretty JSON
 * codec, renaming and range clamping.
 */
object PatchLibrary {

    private val pretty = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    private val lenient = Json {
        ignoreUnknownKeys = true
    }

    /** The factory patches, each named for the sound it makes. */
    val builtIn: List<StudioPatch> = listOf(
        StudioPatch(
            name = "Coalescence",
            cables = listOf(
                PatchCable("LFO 1", target = 12, depth = 62),
                PatchCable("LFO 2", target = 48, depth = 34),
                PatchCable("Macro 1", target = 74, depth = 80),
            ),
            lfo1Wave = "SINE",
            lfo1Rate = 3,
            lfo2Wave = "TRIANGLE",
            lfo2Rate = 5,
            macros = listOf(80, 64, 40, 64),
        ),
        StudioPatch(
            name = "Strange Organism",
            cables = listOf(
                PatchCable("Envelope", target = 22, depth = 88),
                PatchCable("LFO 2", target = 60, depth = 41),
                PatchCable("Velocity", target = 91, depth = 27),
                PatchCable("Random", target = 103, depth = 18),
            ),
            lfo1Wave = "SQUARE",
            lfo1Rate = 6,
            lfo2Wave = "SINE",
            lfo2Rate = 2,
            macros = listOf(64, 100, 20, 64),
        ),
        StudioPatch(
            name = "Shrub",
            cables = listOf(
                PatchCable("LFO 1", target = 8, depth = 25),
                PatchCable("Aftertouch", target = 55, depth = 70),
            ),
            lfo1Wave = "TRIANGLE",
            lfo1Rate = 9,
            lfo2Wave = "SQUARE",
            lfo2Rate = 1,
            macros = listOf(30, 64, 64, 90),
        ),
        StudioPatch(
            name = "Tidal Memory",
            cables = listOf(
                PatchCable("LFO 2", target = 16, depth = 58),
                PatchCable("Macro 2", target = 44, depth = 66),
                PatchCable("Envelope", target = 120, depth = 90),
            ),
            lfo1Wave = "SINE",
            lfo1Rate = 1,
            lfo2Wave = "TRIANGLE",
            lfo2Rate = 4,
            macros = listOf(64, 64, 110, 10),
        ),
        StudioPatch(
            name = "Paper Lanterns",
            cables = listOf(
                PatchCable("Mod Wheel", target = 33, depth = 45),
                PatchCable("LFO 1", target = 77, depth = 52),
                PatchCable("Velocity", target = 5, depth = 36),
            ),
            lfo1Wave = "SQUARE",
            lfo1Rate = 4,
            lfo2Wave = "SINE",
            lfo2Rate = 7,
            macros = listOf(50, 25, 75, 100),
        ),
        StudioPatch(
            name = "Slow Meridian",
            cables = listOf(
                PatchCable("LFO 2", target = 100, depth = 12),
                PatchCable("Aftertouch", target = 64, depth = 84),
            ),
            lfo1Wave = "TRIANGLE",
            lfo1Rate = 2,
            lfo2Wave = "SINE",
            lfo2Rate = 8,
            macros = listOf(64, 64, 64, 64),
        ),
    )

    /** Encodes [patch] as pretty JSON, keeping every default field. */
    fun encode(patch: StudioPatch): String =
        pretty.encodeToString(StudioPatch.serializer(), patch)

    /** Decodes a patch from [json], ignoring unknown keys; null on any parse error. */
    fun decode(json: String): StudioPatch? = runCatching {
        lenient.decodeFromString(StudioPatch.serializer(), json)
    }.getOrNull()

    /**
     * [patch] renamed to [name], trimmed. A blank [name] keeps the old one.
     */
    fun rename(patch: StudioPatch, name: String): StudioPatch {
        val trimmed = name.trim()
        return if (trimmed.isEmpty()) patch else patch.copy(name = trimmed)
    }

    /** [patch] with every cable and every macro clamped into its legal range. */
    fun sanitize(patch: StudioPatch): StudioPatch = patch.copy(
        cables = patch.cables.map { it.clamped() },
        macros = patch.macros.map { it.coerceIn(0, 127) },
    )
}
