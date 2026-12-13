package com.thefirmwarehub.fm1.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.thefirmwarehub.fm1.ui.device.DeviceScreen
import com.thefirmwarehub.fm1.ui.groove.GrooveboxScreen
import com.thefirmwarehub.fm1.ui.library.LibraryScreen
import com.thefirmwarehub.fm1.ui.market.MarketplaceScreen
import com.thefirmwarehub.fm1.ui.market.FirmwareDetailScreen
import com.thefirmwarehub.fm1.ui.studio.StudioScreen
import com.thefirmwarehub.fm1.ui.workbench.WorkbenchScreen
import kotlinx.serialization.Serializable

/** Top-level destinations of the app. */
enum class TopLevel(val label: String, val icon: ImageVector) {
    MARKET("Market", Icons.Filled.Storefront),
    WORKBENCH("Workbench", Icons.Filled.Extension),
    STUDIO("Studio", Icons.Filled.GraphicEq),
    GROOVEBOX("Groovebox", Icons.Filled.GridView),
    LIBRARY("Library", Icons.Filled.VideoLibrary),
    DEVICE("FM-1", Icons.Filled.DeveloperBoard),
}

@Serializable data object Market : NavKey
@Serializable data object Workbench : NavKey
@Serializable data object Studio : NavKey
@Serializable data object Groovebox : NavKey
@Serializable data object Library : NavKey
@Serializable data object Device : NavKey
@Serializable data class FirmwareDetail(val firmwareId: String) : NavKey

private fun TopLevel.key(): NavKey = when (this) {
    TopLevel.MARKET -> Market
    TopLevel.WORKBENCH -> Workbench
    TopLevel.STUDIO -> Studio
    TopLevel.GROOVEBOX -> Groovebox
    TopLevel.LIBRARY -> Library
    TopLevel.DEVICE -> Device
}

/**
 * The app shell: an adaptive NavigationSuiteScaffold (navigation bar on
 * phones, navigation rail on tablets and foldables, per the adaptive
 * navigation guide) around a Navigation 3 back stack.
 */
@Composable
fun FirmwareHubApp() {
    val backStack = rememberNavBackStack(Market)
    var current by rememberSaveable { mutableStateOf(TopLevel.MARKET) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun switchTop(destination: TopLevel) {
        if (destination == current) return
        current = destination
        backStack.clear()
        backStack.add(destination.key())
    }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            TopLevel.entries.forEach { destination ->
                item(
                    icon = { Icon(destination.icon, contentDescription = destination.label) },
                    label = {
                        Text(
                            destination.label,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 10.sp,
                        )
                    },
                    selected = destination == current,
                    onClick = { switchTop(destination) },
                )
            }
        }
    ) {
        SnackbarHost(hostState = snackbar, modifier = Modifier.padding())
        NavDisplay(
            backStack = backStack,
            onBack = { backStack.removeLastOrNull() },
            entryProvider = entryProvider {
                entry<Market> {
                    MarketplaceScreen(
                        onOpenFirmware = { id -> backStack.add(FirmwareDetail(id)) },
                        onOpenDevice = { switchTop(TopLevel.DEVICE) },
                        onOpenLibrary = { switchTop(TopLevel.LIBRARY) },
                        snackbar = snackbar,
                        scope = scope,
                    )
                }
                entry<Workbench> {
                    WorkbenchScreen(
                        onOpenLibrary = { switchTop(TopLevel.LIBRARY) },
                        snackbar = snackbar,
                        scope = scope,
                    )
                }
                entry<Studio> { StudioScreen() }
                entry<Groovebox> { GrooveboxScreen() }
                entry<Library> {
                    LibraryScreen(
                        onOpenDevice = { switchTop(TopLevel.DEVICE) },
                        snackbar = snackbar,
                        scope = scope,
                    )
                }
                entry<Device> { DeviceScreen(snackbar = snackbar) }
                entry<FirmwareDetail> { key ->
                    FirmwareDetailScreen(
                        firmwareId = key.firmwareId,
                        onBack = { backStack.removeLastOrNull() },
                        onOpenLibrary = { switchTop(TopLevel.LIBRARY) },
                        snackbar = snackbar,
                        scope = scope,
                    )
                }
            },
        )
    }
}