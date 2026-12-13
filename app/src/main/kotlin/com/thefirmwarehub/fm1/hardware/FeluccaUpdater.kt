package com.thefirmwarehub.fm1.hardware

import com.thefirmwarehub.fm1.protocol.FeluccaSysex
import com.thefirmwarehub.fm1.protocol.FwscPackage
import com.thefirmwarehub.fm1.protocol.FwscParser
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the updater tells the UI (the Device screen and flash cards). */
sealed interface InstallEvent {
    data class Scanning(val portFilter: String?) : InstallEvent
    data class Connected(val identity: String, val port: String) : InstallEvent
    data class Checking(val reads: Int) : InstallEvent
    data class Writing(val percent: Int) : InstallEvent
    data object LoaderStarting : InstallEvent
    data object Rebooting : InstallEvent
    data class Done(val identity: String) : InstallEvent
    data class Failed(val code: FailedCode, val message: String) : InstallEvent
}

enum class FailedCode {
    NOT_FOUND, PORT_LOST, DEVICE_STOPPED, NO_LOADER, NO_RETURN,
    IDENTITY_MISMATCH, WRONG_MODEL, FOREIGN_LOADER, ADDONS_IN_WAY, BAD_PACKAGE, CANCELLED
}

/** Everything the Device screen knows about the connected FM-1. */
data class DeviceStatus(
    val connected: Boolean = false,
    val identity: String? = null,
    val portName: String? = null,
    val inUpdateMode: Boolean = false,
    val addons: List<FeluccaSysex.Addon> = emptyList(),
)

/**
 * The install state machine, ported from `tools/fm1_install.py`'s Updater:
 *
 *   1. [check]   the running firmware reads parts of the package, verifies it
 *                carries the Felucca loader and reboots into it;
 *   2. [write]   the loader reads the whole image through SysEx read requests
 *                and writes flash; about a minute;
 *   3. [verify]  the FM-1 restarts and reports the package's identity.
 *
 * Nothing is sent before the package is known to fit: the board layout is read
 * from the package itself, a device already in another firmware's loader is
 * refused, and fm1-dock's add-ons are asked where the image would reach.
 */
class FeluccaUpdater(
    private val transport: MidiTransport,
    private val delays: Delays = Delays(),
) {
    /** Seconds; the tests shorten them. */
    data class Delays(
        val startMs: Long = 2_000,
        val replyMs: Long = 10,
        val loaderMs: Long = 3_000,
        val retryMs: Long = 1_000,
        val pollMs: Long = 1_000,
        val idleCheckMs: Long = 8_000,
        val idleWriteMs: Long = 180_000,
        val waitLoaderMs: Long = 30_000,
        val waitRebootMs: Long = 40_000,
    )

    private val _status = MutableStateFlow(DeviceStatus())
    val status: StateFlow<DeviceStatus> = _status.asStateFlow()

    @Volatile private var activeLink: MidiLink? = null

    fun disconnect() {
        activeLink?.close()
        activeLink = null
        _status.value = DeviceStatus()
    }

    /** Ask the connected device who it is and which add-ons fm1-dock keeps. */
    suspend fun probe(portFilter: String? = null): DeviceStatus {
        val (link, identity) = transport.findAndIdentify(portFilter) ?: run {
            _status.value = DeviceStatus()
            return DeviceStatus()
        }
        activeLink?.close()
        activeLink = link
        val addons = listAddons(link).orEmpty()
        val status = DeviceStatus(
            connected = true,
            identity = identity,
            portName = link.portName,
            inUpdateMode = identity.startsWith("ota-"),
            addons = addons,
        )
        _status.value = status
        return status
    }

    /**
     * Install [pkg]. Reports each step through [onEvent] and returns the
     * identity the FM-1 reports at the end; throws [InstallException] with the
     * mapped failure when anything goes wrong.
     */
    suspend fun install(
        pkg: FwscPackage,
        portFilter: String? = null,
        onEvent: suspend (InstallEvent) -> Unit,
    ): String {
        onEvent(InstallEvent.Scanning(portFilter))
        val (link, identity) = transport.findAndIdentify(portFilter)
            ?: fail(FailedCode.NOT_FOUND, "FM-1 not found (USB data cable? another app using it?)")
        activeLink?.close()
        activeLink = link
        onEvent(InstallEvent.Connected(identity, link.portName))
        val connecting = DeviceStatus(
            connected = true, identity = identity, portName = link.portName,
            inUpdateMode = identity.startsWith("ota-"),
        )
        _status.value = connecting

        val model = identity.substringBefore('_')
        FwscParser.boardRefusal(model, pkg)?.let { refusal ->
            link.close(); disconnect()
            fail(FailedCode.WRONG_MODEL, refusal)
        }
        if (!FwscParser.sameKeyboard(identity, pkg.product)) {
            link.close(); disconnect()
            fail(FailedCode.WRONG_MODEL, "the device is $identity, the package is for ${pkg.product}")
        }
        if (identity.startsWith("ota-") && !FwscParser.isOwnLoader(identity)) {
            link.close(); disconnect()
            fail(
                FailedCode.FOREIGN_LOADER,
                "the FM-1 is in the update mode of another firmware ($identity): finish that update " +
                    "with its own updater, then install again"
            )
        }
        if (!identity.startsWith("ota-")) {
            val imageEnd = FwscParser.packageEnd(pkg.image)
            val inWay = listAddons(link)
                ?.filter { it.kind == 2 || it.kind == 4 }
                ?.filter { (it.xipAt - 0x02000000L + 0x4000L) in 0x4000L until imageEnd }
                ?.map { it.name }
            if (!inWay.isNullOrEmpty()) {
                link.close(); disconnect()
                fail(
                    FailedCode.ADDONS_IN_WAY,
                    "this package's image reaches the add-ons ${inWay.joinToString(", ")}: they sit in " +
                        "the room it needs. Remove them first."
                )
            }
        }

        val loader: MidiLink
        if (identity.startsWith("ota-")) {
            // Already in update mode (an earlier install was cut off): only the write.
            onEvent(InstallEvent.Writing(0))
            loader = link
        } else {
            check(link, pkg, onEvent)
            onEvent(InstallEvent.LoaderStarting)
            loader = waitForLoader(portFilter)
                ?: run {
                    disconnect()
                    fail(
                        FailedCode.NO_LOADER,
                        "the update loader did not appear. Replug the USB cable and run the install again: " +
                            "the FM-1 stays in update mode until it is done"
                    )
                }
        }

        write(loader, pkg, onEvent)
        loader.close()

        onEvent(InstallEvent.Rebooting)
        val back = waitForNotLoader(portFilter)
            ?: run {
                disconnect()
                fail(FailedCode.NO_RETURN, "the FM-1 did not come back: power-cycle it")
            }
        val reported = transport.handshake(back, tries = 2)
        val reportedText = reported?.text
        back.close()
        _status.value = DeviceStatus(
            connected = reported != null,
            identity = reportedText,
            portName = back.portName,
            inUpdateMode = false,
        )
        if (reportedText != null && reportedText != pkg.product) {
            fail(
                FailedCode.IDENTITY_MISMATCH,
                "written, but the FM-1 reports $reportedText (expected ${pkg.product})"
            )
        }
        onEvent(InstallEvent.Done(reportedText ?: pkg.product))
        return reportedText ?: pkg.product
    }

    /** fm1-dock's LIST: the running firmware's add-ons, or null when not fm1-dock. */
    suspend fun listAddons(link: MidiLink): List<FeluccaSysex.Addon>? {
        link.drain()
        if (!link.send(FeluccaSysex.dockListRequest())) return null
        val deadline = System.currentTimeMillis() + LIST_MS
        val out = ArrayList<FeluccaSysex.Addon>()
        while (System.currentTimeMillis() < deadline) {
            val pkt = link.read(LIST_MS) ?: break
            if (pkt.size < 8 || pkt[1] != FeluccaSysex.DOCK_MAN[0] || pkt[2] != FeluccaSysex.DOCK_MAN[1] ||
                pkt[3] != FeluccaSysex.DOCK_MAN[2] || pkt[4] != 0x42.toByte() || pkt[5] != 0x11.toByte()
            ) continue
            when (val entries = FeluccaSysex.parseDockListReply(pkt)) {
                null -> continue
                else -> {
                    if (entries.isEmpty()) return out.ifEmpty { null }
                    out.addAll(entries)
                }
            }
        }
        return out.ifEmpty { null }
    }

    // ---------------------------------------------------------- internals ---

    private suspend fun check(
        link: MidiLink,
        pkg: FwscPackage,
        onEvent: suspend (InstallEvent) -> Unit,
    ) {
        link.send(FeluccaSysex.UPGRADE)
        delay(delays.startMs)
        var served = 0
        var finished = false
        var lost = false
        var last = System.currentTimeMillis()
        while (true) {
            val pkt = link.read(delays.pollMs)
            if (pkt == null) {
                if (link.lost) { lost = true; break }
                if (System.currentTimeMillis() - last > delays.idleCheckMs) break
                continue
            }
            val req = FeluccaSysex.parseRequest(pkt)
            if (req == null) continue
            last = System.currentTimeMillis()
            if (req.addr == FeluccaSysex.REFUSED_AT) {
                link.send(FeluccaSysex.buildResponse(req.addr, ByteArray(req.len.toInt()), req.flags))
                link.close()
                fail(
                    FailedCode.ADDONS_IN_WAY,
                    "the FM-1 refused the package: fm1-dock has add-ons where it goes. Nothing was written."
                )
                return
            }
            if (req.addr == FeluccaSysex.FINISH_CHECK || req.addr == FeluccaSysex.FINISH_WRITE) {
                link.send(FeluccaSysex.buildResponse(req.addr, SUCCESS, req.flags))
                if (req.addr == FeluccaSysex.FINISH_CHECK) { finished = true; break }
                continue
            }
            if (req.len > FeluccaSysex.MAXDATA || req.addr + req.len > pkg.image.size) {
                link.close()
                fail(FailedCode.BAD_PACKAGE, "the device asked for ${req.addr}+bytes outside the package")
            }
            delay(delays.replyMs)
            if (!link.send(FeluccaSysex.buildResponse(req.addr, slice(pkg.image, req), req.flags))) {
                lost = true; break
            }
            served++
            onEvent(InstallEvent.Checking(served))
        }
        link.close()
        if (!finished) {
            fail(
                if (lost) FailedCode.PORT_LOST else FailedCode.DEVICE_STOPPED,
                "the FM-1 ${if (lost) "was disconnected" else "stopped answering"} after $served requests; " +
                    "nothing was written"
            )
        }
        delay(delays.loaderMs)
    }

    private suspend fun write(
        link: MidiLink,
        pkg: FwscPackage,
        onEvent: suspend (InstallEvent) -> Unit,
    ) {
        link.send(FeluccaSysex.UPGRADE)
        delay(delays.startMs)
        var served = 0
        var finished = false
        var lost = false
        var last = System.currentTimeMillis()
        var lastPercent = -1
        while (true) {
            val pkt = link.read(delays.pollMs)
            if (pkt == null) {
                if (link.lost) { lost = true; break }
                if (System.currentTimeMillis() - last > delays.idleWriteMs) break
                continue
            }
            val req = FeluccaSysex.parseRequest(pkt)
            if (req == null) continue
            last = System.currentTimeMillis()
            if (req.addr == FeluccaSysex.FINISH_CHECK || req.addr == FeluccaSysex.FINISH_WRITE) {
                link.send(FeluccaSysex.buildResponse(req.addr, SUCCESS, req.flags))
                if (req.addr == FeluccaSysex.FINISH_WRITE) { finished = true; break }
                continue
            }
            if (req.len > FeluccaSysex.MAXDATA || req.addr + req.len > pkg.image.size) {
                link.close()
                fail(FailedCode.BAD_PACKAGE, "the device asked for ${req.addr}+bytes outside the package")
            }
            delay(delays.replyMs)
            if (!link.send(FeluccaSysex.buildResponse(req.addr, slice(pkg.image, req), req.flags))) {
                lost = true; break
            }
            served++
            val percent = ((req.addr + req.len) * 100 / pkg.image.size).toInt().coerceIn(0, 99)
            if (percent != lastPercent) {
                lastPercent = percent
                onEvent(InstallEvent.Writing(percent))
            }
        }
        onEvent(InstallEvent.Writing(100))
        link.close()
        if (!finished) {
            fail(
                if (lost) FailedCode.PORT_LOST else FailedCode.DEVICE_STOPPED,
                "the loader ${if (lost) "was disconnected" else "stopped answering"} after $served requests. " +
                    "Replug the USB cable and run the install again to finish."
            )
        }
    }

    private suspend fun waitForLoader(portFilter: String?): MidiLink? = waitFor(
        { it.startsWith("ota-") }, delays.waitLoaderMs, portFilter
    )

    private suspend fun waitForNotLoader(portFilter: String?): MidiLink? = waitFor(
        { !it.startsWith("ota-") }, delays.waitRebootMs, portFilter
    )

    private suspend fun waitFor(want: (String) -> Boolean, timeoutMs: Long, portFilter: String?): MidiLink? {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val found = transport.findAndIdentify(portFilter)
            if (found != null && want(found.second)) return found.first
            found?.first?.close()
            delay(delays.retryMs)
        }
        return null
    }

    private fun slice(image: ByteArray, req: FeluccaSysex.ReadRequest): ByteArray =
        image.copyOfRange(req.addr.toInt(), (req.addr + req.len).toInt())

    private fun fail(code: FailedCode, message: String): Nothing =
        throw InstallException(code, message)
}

class InstallException(val code: FailedCode, message: String) : Exception(message)

private val SUCCESS = "success\u0000".toByteArray(Charsets.ISO_8859_1)
private const val LIST_MS = 1_500L