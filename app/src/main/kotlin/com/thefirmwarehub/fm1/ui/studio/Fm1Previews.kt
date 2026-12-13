package com.thefirmwarehub.fm1.ui.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.thefirmwarehub.fm1.domain.play.ModSource
import com.thefirmwarehub.fm1.domain.play.ModTarget
import com.thefirmwarehub.fm1.domain.play.PatchRoute

/**
 * Renderable previews of the FM-1 rack widgets, with fake data so they do not
 * need a ViewModel. `android preview render` turns these into PNGs.
 */
@Preview(name = "Rack", widthDp = 360, heightDp = 620, showBackground = true)
@Composable
private fun RackPreview() {
    MaterialTheme(colorScheme = Fm1Scheme) {
        Column(
            Modifier
                .fillMaxSize()
                .background(Fm1.Ground)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ModuleCard(
                title = "Synth Engine · FM",
                subtitle = "E.PIANO · alg 5 · fb 4",
                accent = Fm1.Cyan,
                running = true,
            ) {
                Wavetable3D(
                    levels = intArrayOf(99, 80, 66, 84, 52, 40),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp),
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    FmKnob("alg", 5, 1, 32, {})
                    FmKnob("fb", 4, 0, 7, {})
                    FmKnob("tone", 64, 0, 127, {})
                    FmKnob("vol", 100, 0, 127, {})
                }
            }
            ModuleCard(
                title = "Modular Patch Bay",
                subtitle = "2 of 4 cables · wheel 0",
                accent = Fm1.Amber,
                running = true,
            ) {
                PatchField(
                    routes = listOf(
                        PatchRoute(ModSource.LFO1, ModTarget.MOD_WHEEL, 35, true),
                        PatchRoute(ModSource.CELLS, ModTarget.BRIGHTNESS, 60, true),
                        PatchRoute(ModSource.PHYSICS, ModTarget.FEEDBACK, 50, false),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                )
            }
        }
    }
}

@Preview(name = "Controls", widthDp = 360, heightDp = 160, showBackground = true)
@Composable
private fun ControlsPreview() {
    MaterialTheme(colorScheme = Fm1Scheme) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(Fm1.Panel)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                StatusPill(true)
                StatusPill(false)
                LedMeter(0.7f)
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                FmKnob("rate", 4, 0, 7, {}, accent = Fm1.Magenta, valueText = "1/16")
                FmKnob("oct", 2, 1, 4, {}, accent = Fm1.Magenta)
                FmKnob("gate", 55, 5, 95, {}, accent = Fm1.Magenta, valueText = "55%")
                FmKnob("depth", 35, 0, 100, {}, accent = Fm1.Amber, valueText = "35%")
            }
        }
    }
}
