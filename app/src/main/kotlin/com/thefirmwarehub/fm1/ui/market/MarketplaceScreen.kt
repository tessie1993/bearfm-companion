package com.thefirmwarehub.fm1.ui.market

import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.thefirmwarehub.fm1.data.download.DownloadState
import com.thefirmwarehub.fm1.domain.model.Firmware
import com.thefirmwarehub.fm1.ui.components.ActionChip
import com.thefirmwarehub.fm1.ui.components.EmptyState
import com.thefirmwarehub.fm1.ui.components.MetaChip
import com.thefirmwarehub.fm1.ui.components.formatSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private val KINDS = listOf("synth", "groovebox", "sampler", "drums", "controller", "ambient", "addon")

/**
 * The marketplace: our own hosting of firmwares for the FM-1. Open-source
 * packages are mirrored here and install in one tap; closed firmwares are link
 * cards that send you to their maker.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketplaceScreen(
    onOpenFirmware: (String) -> Unit,
    onOpenDevice: () -> Unit,
    onOpenLibrary: () -> Unit,
    snackbar: androidx.compose.material3.SnackbarHostState,
    scope: CoroutineScope,
    vm: MarketplaceViewModel = hiltViewModel(),
) {
    val list by vm.filtered.collectAsState()
    val downloads by vm.downloads_.collectAsState()
    val error by vm.error.collectAsState()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Firmware Marketplace") },
                actions = {
                    IconButton(onClick = { vm.refresh() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh catalogue")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            OutlinedTextField(
                value = vm.query,
                onValueChange = { vm.query = it },
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text("Search firmwares and makers") },
                singleLine = true,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ActionChip(
                    text = "Open source",
                    selected = vm.openSourceOnly,
                    onClick = { vm.openSourceOnly = !vm.openSourceOnly },
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KINDS.take(4).forEach { kind ->
                    ActionChip(
                        text = kind,
                        selected = vm.kind == kind,
                        onClick = { vm.kind = if (vm.kind == kind) null else kind },
                    )
                }
            }
            error?.let {
                Text(
                    text = "Offline: showing the bundled catalogue ($it)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            if (list.isEmpty()) {
                EmptyState(
                    title = "Nothing here yet",
                    subtitle = "No firmware matches the filter — clear the search or pull to refresh.",
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(list, key = { it.id }) { fw ->
                    FirmwareListCard(
                        firmware = fw,
                        download = downloads[fw.id],
                        onOpen = { onOpenFirmware(fw.id) },
                        onDownload = { vm.download(fw) },
                        onOpenLink = { url ->
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
                                )
                            }.onFailure {
                                scope.launch { snackbar.showSnackbar("No app can open $url") }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun FirmwareListCard(
    firmware: Firmware,
    download: DownloadState?,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
    onOpenLink: (String) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = firmware.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                )
                if (firmware.official) MetaChip("official")
            }
            Text(
                text = "${firmware.maker} · v${firmware.version}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = firmware.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetaChip(firmware.license)
                if (firmware.sizeBytes > 0) MetaChip(formatSize(firmware.sizeBytes))
                firmware.kinds.firstOrNull()?.let { MetaChip(it) }
                if (!firmware.hosted) MetaChip("link card")
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    download != null && download.running -> {
                        CircularProgressIndicator(modifier = Modifier.padding(4.dp))
                        val pct = if (download.fraction >= 0f) "${(download.fraction * 100).toInt()}%" else ""
                        Text("Downloading $pct", style = MaterialTheme.typography.bodySmall)
                    }
                    download != null && download.failed -> Text(
                        "Download failed: ${download.error ?: "unknown"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    download != null && download.done -> Text(
                        "Added to your library",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    else -> OutlinedButton(onClick = onOpen) {
                        Text("Details")
                    }
                }
                when {
                    firmware.linkOnly -> Button(onClick = { onOpenLink(firmware.url) }) {
                        Text("Maker's page")
                    }
                    download == null || download.failed -> Button(onClick = onDownload) {
                        Text(if (download != null) "Retry" else "Install")
                    }
                    else -> Unit
                }
            }
            if (download != null && download.running && download.fraction >= 0f) {
                LinearProgressIndicator(
                    progress = { download.fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                )
            }
        }
    }
}