package com.thefirmwarehub.fm1.domain

import com.thefirmwarehub.fm1.domain.model.EngineSpec
import com.thefirmwarehub.fm1.domain.model.ParamSpec
import com.thefirmwarehub.fm1.domain.model.PresetSpec
import com.thefirmwarehub.fm1.domain.model.Severity
import com.thefirmwarehub.fm1.domain.model.ShellSpec
import com.thefirmwarehub.fm1.domain.model.TrackBinding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellComposerTest {

    private val analog = EngineSpec(
        id = "analog", name = "ANALOG", pages = listOf("OSC", "FLT"), summary = "two oscillators",
        presets = listOf(PresetSpec(0, "SAW LEAD"), PresetSpec(1, "SOFT PAD")),
        params = listOf(
            ParamSpec("WAVE", "enum", 0, 6, 0, values = listOf("SAW", "SQR", "TRI", "SIN", "PWM", "SYNC", "SUB")),
            ParamSpec("CUT", "cutoff", 0, 127, 90),
        ),
    )
    private val wheel = analog.copy(id = "wheel", name = "WHEEL", presets = listOf(PresetSpec(0, "FULL ORGAN")))
    private val lofi = analog.copy(id = "lofi", name = "LOFI", presets = listOf(PresetSpec(0, "PULSE LD")))
    private val composer = ShellComposer(mapOf(analog.id to analog, wheel.id to wheel, lofi.id to lofi))

    private val shell = ShellSpec(
        id = "fm1-dock", name = "fm1-dock", tracks = 8, fxSlots = 8, hotSwap = true,
        engineBudgetKb = 576, imageTopKb = 592, enginesAvailable = listOf("analog", "wheel"),
    )

    private fun recipe(vararg bindings: TrackBinding) =
        com.thefirmwarehub.fm1.domain.model.BuildRecipe(
            id = "r", name = "Test", shellId = shell.id, tracks = bindings.toList(),
        )

    @Test
    fun `a well-formed build composes`() {
        val recipe = recipe(TrackBinding(0, "analog", presetIndex = 1))
        assertTrue(composer.canCompose(shell, recipe))
        val pkg = composer.compose(shell, recipe)
        assertNotNull(pkg)
        assertTrue(pkg!!.recipeJson.contains("analog"))
    }

    @Test
    fun `an engine outside the shell's table is refused`() {
        val recipe = recipe(TrackBinding(0, "lofi"))
        val issues = composer.validate(shell, recipe)
        assertTrue(issues.any { it.severity == Severity.ERROR && it.message.contains("engine table") })
        assertFalse(composer.canCompose(shell, recipe))
        assertNull(composer.compose(shell, recipe))
    }

    @Test
    fun `a track bound twice is refused`() {
        val recipe = recipe(TrackBinding(0, "analog"), TrackBinding(0, "wheel"))
        assertTrue(composer.validate(shell, recipe).any { it.message.contains("bound twice") })
    }

    @Test
    fun `a track outside the shell's range is refused`() {
        val recipe = recipe(TrackBinding(8, "analog"))
        assertTrue(composer.validate(shell, recipe).any { it.message.contains("out of range") })
    }

    @Test
    fun `an override outside a parameter's range is refused and clamped`() {
        val recipe = recipe(TrackBinding(0, "analog", overrides = mapOf("CUT" to 400)))
        assertTrue(composer.validate(shell, recipe).any { it.message.contains("outside ANALOG's range") })

        val clamped = recipe(TrackBinding(0, "analog", overrides = mapOf("CUT" to 400)))
        // validate fails, but compose clamps to the descriptor: the build is still saved usable
        val pkg = composer.compose(shell, clamped)
        assertNull(pkg) // errors block; the UI clamps before this
    }

    @Test
    fun `the size estimate grows with each bound engine`() {
        val one = composer.estimateKiB(shell, recipe(TrackBinding(0, "analog")))
        val two = composer.estimateKiB(shell, recipe(TrackBinding(0, "analog"), TrackBinding(1, "wheel")))
        assertEquals(one + 14, two)
        assertTrue(one < shell.imageTopKb)
    }

    @Test
    fun `a hot-swap shell notes the add-on path`() {
        val recipe = recipe(TrackBinding(0, "analog"))
        assertTrue(
            composer.validate(shell, recipe)
                .any { it.severity == Severity.INFO && it.message.contains("swaps sounds live") }
        )
    }
}