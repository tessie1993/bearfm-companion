package com.thefirmwarehub.fm1.ui.device

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.thefirmwarehub.fm1.hardware.InstallEvent
import com.thefirmwarehub.fm1.ui.components.MetaChip
import com.thefirmwarehub.fm1.ui.components.SectionHeader
import com.thefirmwarehub.fm1.ui.components.StatRow

/** The FM-1 itself: who is connected, what runs, and how an install is going. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceScreen(
    snackbar: androidx.compose.material3.SnackbarHostState,
    vm: DeviceViewModel = hiltViewModel(),
) {
    val status by vm.status.collectAsState()
    val event by vm.event.collectAsState()
    val installing by vm.installing.collectAsState()

    Scaffold(
        topBar = { TopAppBar(title = { Text("FM-1") }) },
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (status.connected) Icons.Filled.Cable else Icons.Filled.LinkOff,
                            contentDescription = null,
                            tint = if (status.connected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = if (status.connected) status.identity ?: "FM-1" else "Not connected",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 8.dp),
                        )
                        if (status.connected && status.inUpdateMode) {
                            MetaChip(
                                "update mode",
                                container = MaterialTheme.colorScheme.errorContainer,
                                content = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                    if (status.connected) {
                        Text(
                            text = status.portName ?: "USB MIDI",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    } else {
                        Text(
                            text = "Plug the FM-1 into the phone with a USB data cable and press Connect. " +
                                "The update runs over USB-MIDI, like the web installer.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 12.dp),
                    ) {
                        Button(onClick = { vm.probe() }) { Text("Connect") }
                        OutlinedButton(onClick = { vm.disconnect() }) { Text("Disconnect") }
                    }
                }
            }

            if (event != null || installing) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        SectionHeader("Install")
                        Text(
                            text = describe(event),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        val percent = (event as? InstallEvent.Writing)?.percent
                        if (percent != null) {
                            LinearProgressIndicator(
                                progress = { percent / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                            )
                        }
                        (event as? InstallEvent.Failed)?.let { failed ->
                            Text(
                                text = "${failed.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                            OutlinedButton(
                                onClick = { vm.clearEvent() },
                                modifier = Modifier.padding(top = 8.dp),
                            ) { Text("Dismiss") }
                        }
                    }
                }
            }

            if (status.addons.isNotEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        SectionHeader("Add-ons on this FM-1")
                        status.addons.forEach { addon ->
                            StatRow(addon.name, "kind ${addon.kind} · ${addon.xipAt.toString(16)}")
                        }
                        Text(
                            text = "fm1-dock keeps add-ons in the room an image needs. A package that " +
                                "would reach them is refused before anything is written.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SectionHeader("Back to official V15")
                    Text(
                        text = "M-VAVE's own firmware, unchanged, in one tap. The way back after any " +
                            "custom firmware — download it from the Marketplace first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = { vm.restoreOfficial() },
                        modifier = Modifier.padding(top = 8.dp),
                    ) { Text("Restore official V15") }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SectionHeader("Stuck FM-1")
                    Text(
                        text = "No installer finds the FM-1? Its bootloader sits in ROM — nothing can " +
                            "overwrite it. Hold OCT− while switching on (USB rescue), or hold PLAY with " +
                            "m-bootloader installed, then install again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun describe(event: InstallEvent?): String = when (event) {
    null -> "Preparing…"
    is InstallEvent.Scanning -> "Looking for the FM-1…"
    is InstallEvent.Connected -> "Connected: ${event.identity} on ${event.port}"
    is InstallEvent.Checking -> "Checking the package (${event.reads} reads)"
    is InstallEvent.Writing -> "Writing ${event.percent}%"
    is InstallEvent.LoaderStarting -> "Switching to update mode"
    is InstallEvent.Rebooting -> "Restarting the FM-1…"
    is InstallEvent.Done -> "Done: the FM-1 runs ${event.identity}"
    is InstallEvent.Failed -> "Failed"
}