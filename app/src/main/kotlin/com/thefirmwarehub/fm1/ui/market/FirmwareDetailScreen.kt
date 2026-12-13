package com.thefirmwarehub.fm1.ui.market

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.thefirmwarehub.fm1.ui.components.EmptyState
import com.thefirmwarehub.fm1.ui.components.MetaChip
import com.thefirmwarehub.fm1.ui.components.SectionHeader
import com.thefirmwarehub.fm1.ui.components.StatRow
import com.thefirmwarehub.fm1.ui.components.formatSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** One firmware: what it is, what it runs on, and how it gets onto the FM-1. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FirmwareDetailScreen(
    firmwareId: String,
    onBack: () -> Unit,
    onOpenLibrary: () -> Unit,
    snackbar: androidx.compose.material3.SnackbarHostState,
    scope: CoroutineScope,
    vm: FirmwareDetailViewModel = hiltViewModel(),
) {
    val firmware by vm.firmware.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(firmwareId) { vm.load(firmwareId) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(firmware?.name ?: "Firmware") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            val fw = firmware
            if (fw == null) {
                EmptyState(
                    title = "Not in the catalogue",
                    subtitle = "This firmware is no longer on the marketplace.",
                    modifier = Modifier.padding(vertical = 24.dp),
                )
                return@Column
            }
            Text(
                text = "${fw.maker} · v${fw.version}",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 8.dp),
            ) {
                MetaChip(fw.license)
                if (fw.sizeBytes > 0) MetaChip(formatSize(fw.sizeBytes))
                fw.kinds.forEach { MetaChip(it) }
            }
            SectionHeader("What it does")
            Text(fw.summary, style = MaterialTheme.typography.bodyMedium)
            SectionHeader("Compatibility")
            StatRow("Boards", fw.boards.joinToString(", ").ifEmpty { "FM-1" })
            fw.shell?.let { StatRow("Shell", it) }
            if (fw.engines.isNotEmpty()) {
                StatRow("Engines", fw.engines.joinToString(", ") { it.uppercase() })
            }
            SectionHeader("Install")
            when {
                fw.linkOnly -> Text(
                    "Not mirrored here: ${fw.maker} installs this firmware from their own page. " +
                        "The app opens it for you.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                fw.hosted -> Text(
                    "Mirrored unchanged from ${fw.maker}'s release and checked byte for byte " +
                        "before anything is written. About a minute over USB; the FM-1 restarts " +
                        "as a different instrument.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 16.dp),
            ) {
                if (fw.linkOnly) {
                    Button(onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(fw.url)))
                        }.onFailure {
                            scope.launch { snackbar.showSnackbar("No app can open ${fw.url}") }
                        }
                    }) { Text("Open ${fw.maker}'s installer") }
                } else {
                    Button(onClick = {
                        scope.launch {
                            snackbar.showSnackbar("Download it from the Marketplace list, then flash it here")
                        }
                    }) { Text("Download") }
                    OutlinedButton(onClick = { onOpenLibrary() }) { Text("Open library") }
                }
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Firmware belongs to its makers", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Each firmware is its author's, under its own licence (${fw.license}). " +
                            "Questions and bugs go to the maker. Nothing locks you out: the FM-1's " +
                            "bootloader is in ROM, and Official V15 always brings it back.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}