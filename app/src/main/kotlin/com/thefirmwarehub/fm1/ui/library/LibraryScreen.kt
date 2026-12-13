package com.thefirmwarehub.fm1.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.thefirmwarehub.fm1.data.db.LibraryKind
import com.thefirmwarehub.fm1.ui.components.EmptyState
import com.thefirmwarehub.fm1.ui.components.FavoriteToggle
import com.thefirmwarehub.fm1.ui.components.MetaChip
import com.thefirmwarehub.fm1.ui.components.formatSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Everything stored on the phone: marketplace firmwares, your builds, imports. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    onOpenDevice: () -> Unit,
    snackbar: androidx.compose.material3.SnackbarHostState,
    scope: CoroutineScope,
    vm: LibraryViewModel = hiltViewModel(),
) {
    val items by vm.items.collectAsState()
    val flashing by vm.flashController.installing.collectAsState()
    val flashingId by vm.flashController.installingId.collectAsState()

    Scaffold(
        topBar = { TopAppBar(title = { Text("Library") }) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = "Stored firmwares. Flash writes straight to the FM-1 over USB — " +
                    "the package is verified first and nothing is sent until every check passes.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            if (items.isEmpty()) {
                EmptyState(
                    title = "Nothing stored yet",
                    subtitle = "Download from the Marketplace, or compose one in the Workbench.",
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(items, key = { it.id }) { item ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp),
                                )
                                FavoriteToggle(
                                    favorite = item.favorite,
                                    onToggle = { vm.toggleFavorite(item) },
                                )
                                IconButton(onClick = {
                                    vm.remove(item)
                                    scope.launch { snackbar.showSnackbar("Removed ${item.name}") }
                                }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete")
                                }
                            }
                            Text(
                                text = "${item.maker} · v${item.version} · ${item.license}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(vertical = 8.dp),
                            ) {
                                MetaChip(
                                    when (item.kind) {
                                        LibraryKind.MARKET -> "marketplace"
                                        LibraryKind.BUILD -> "your build"
                                        LibraryKind.IMPORT -> "imported"
                                    }
                                )
                                if (item.packageProduct != null) MetaChip(item.packageProduct)
                                MetaChip(formatSize(item.sizeBytes))
                                if (item.installed) {
                                    MetaChip(
                                        "on device",
                                        container = MaterialTheme.colorScheme.primaryContainer,
                                        content = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                            if (item.kind == LibraryKind.BUILD) {
                                Text(
                                    text = "A composed build: a recipe our hosting turns into firmware. " +
                                        "Publish it from the Workbench, then install the built package.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 12.dp),
                            ) {
                                val busy = flashing && flashingId == item.id
                                OutlinedButton(
                                    onClick = { onOpenDevice() },
                                ) { Text("Device") }
                                OutlinedButton(
                                    enabled = !flashing && item.packageProduct != null,
                                    onClick = { vm.flash(item, null) },
                                ) { Text(if (busy) "Flashing…" else "Flash to FM-1") }
                            }
                        }
                    }
                }
            }
        }
    }
}