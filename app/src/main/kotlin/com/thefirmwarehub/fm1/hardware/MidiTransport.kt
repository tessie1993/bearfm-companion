package com.thefirmwarehub.fm1.hardware

import android.content.Context
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiInputPort
import android.media.midi.MidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import com.thefirmwarehub.fm1.protocol.FeluccaSysex
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * One open USB-MIDI link to an FM-1-family device: the first MIDI port pair,
 * the SysEx queue and send/receive. The FM-1 is class-compliant USB-MIDI, so
 * the platform MidiManager drives it without drivers.
 *
 * The platform's direction: an [MidiInputPort] *is* a MidiReceiver — you send
 * into it — while an [MidiOutputPort] is a MidiSender you connect a receiver
 * to in order to listen.
 */
class MidiLink(
    private val manager: MidiManager,
    val deviceInfo: MidiDeviceInfo,
    val portName: String,
    private val device: MidiDevice,
    private val inPort: MidiInputPort,
    outPort: MidiOutputPort,
) {
    private val inbox = Channel<ByteArray>(Channel.UNLIMITED)

    @Volatile var open: Boolean = true
        private set

    init {
        outPort.connect(object : MidiReceiver() {
            override fun onSend(data: ByteArray, offset: Int, count: Int, timestamp: Long) {
                inbox.trySend(data.copyOfRange(offset, offset + count))
            }
        })
    }

    /** True when the port is gone (unplugged, or another app took the device). */
    val lost: Boolean
        get() = !open || manager.devices.none { it.id == deviceInfo.id }

    fun send(sysex: ByteArray): Boolean {
        if (!open) return false
        return try {
            inPort.send(sysex, 0, sysex.size, 0L)
            true
        } catch (e: IOException) {
            false
        }
    }

    /** The next packet of MIDI bytes, or null after [timeoutMs] of silence. */
    suspend fun read(timeoutMs: Long): ByteArray? {
        if (!open) return null
        val pkt = withTimeoutOrNull(timeoutMs) { inbox.receive() }
        if (pkt == null && lost) close()
        return pkt
    }

    fun drain() {
        while (inbox.tryReceive().isSuccess) { /* discard */ }
    }

    fun close() {
        if (!open) return
        open = false
        try { device.close() } catch (_: Exception) {}
        inbox.close()
    }
}

/**
 * USB-MIDI transport for the FM-1 family: port discovery by name
 * (never probe other gear), open/close links and the handshake.
 */
class MidiTransport(private val context: Context) {

    private val manager: MidiManager? = context.getSystemService(MidiManager::class.java)

    fun isAvailable(): Boolean = manager != null

    /** Every MIDI port whose name belongs to the FM-1 / SMK-37 family. */
    fun familyDevices(): List<MidiDeviceInfo> =
        manager?.devices?.filter { FeluccaSysex.isFamilyPort(portName(it)) } ?: emptyList()

    /** The FM-1 family's port names, for the Studio's port picker. */
    fun familyNames(): List<String> = familyDevices().map { portName(it) }

    fun allDeviceNames(): List<String> =
        manager?.devices?.map { portName(it) } ?: emptyList()

    /** Every MIDI port name, FM-1 family first, then USB, then the rest. */
    fun allNames(): List<String> =
        (manager?.devices?.toList() ?: emptyList())
            .sortedByDescending { priority(it) }
            .map { portName(it) }

    private fun priority(info: MidiDeviceInfo): Int = when {
        FeluccaSysex.isFamilyPort(portName(info)) -> 2
        info.type == MidiDeviceInfo.TYPE_USB -> 1
        else -> 0
    }

    private fun portName(info: MidiDeviceInfo): String =
        info.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "MIDI device ${info.id}"

    /** Open [info]; null when the device refuses (busy, or already opened). */
    fun open(info: MidiDeviceInfo): MidiLink? {
        val m = manager ?: return null
        val latch = CountDownLatch(1)
        val opened = arrayOfNulls<MidiLink>(1)
        m.openDevice(
            info,
            { device ->
                try {
                    if (device != null) {
                        val inPort: MidiInputPort = device.openInputPort(0)
                        val outPort: MidiOutputPort = device.openOutputPort(0)
                        opened[0] = MidiLink(m, info, portName(info), device, inPort, outPort)
                    }
                } catch (_: Exception) {
                } finally {
                    latch.countDown()
                }
            },
            null
        )
        latch.await(10, TimeUnit.SECONDS)
        return opened[0]
    }

    /** First family port (optionally filtered by a user-chosen name fragment)
     *  that answers the handshake; the FM-1 stays connected through the link. */
    suspend fun findAndIdentify(portFilter: String?): Pair<MidiLink, String>? {
        val wanted = familyDevices()
            .filter {
                portFilter.isNullOrBlank() ||
                    (it.properties.getString(MidiDeviceInfo.PROPERTY_NAME)
                        ?.contains(portFilter, ignoreCase = true) == true)
            }
            .ifEmpty { familyDevices() }
        for (info in wanted) {
            val link = open(info) ?: continue
            val identity = handshake(link)
            if (identity != null) return link to identity.text
            link.close()
        }
        return null
    }

    /**
     * Opens the first matching port of *any* MIDI device, with no FM-1
     * handshake: a controller or another synth can drive the Studio's
     * play-along even when no FM-1 is attached. FM-1 family ports are tried
     * first, then USB, then everything else.
     */
    suspend fun findAny(portFilter: String? = null): MidiLink? {
        val devices = manager?.devices?.toList() ?: return null
        val wanted = devices
            .filter {
                portFilter.isNullOrBlank() ||
                    portName(it).contains(portFilter, ignoreCase = true)
            }
            .ifEmpty { devices }
            .sortedByDescending { priority(it) }
        for (info in wanted) open(info)?.let { return it }
        return null
    }

    /** "Who is there?" — the identity SysEx, or null after [tries] tries. */
    suspend fun handshake(link: MidiLink, tries: Int = 3): FeluccaSysex.Identity? {
        link.drain()
        repeat(tries) {
            if (!link.send(FeluccaSysex.HS_QUERY)) return null
            val deadline = System.currentTimeMillis() + HANDSHAKE_MS
            while (System.currentTimeMillis() < deadline) {
                val pkt = link.read(HANDSHAKE_MS) ?: break
                FeluccaSysex.parseIdentity(pkt)?.let { return it }
            }
        }
        return null
    }

    companion object {
        const val HANDSHAKE_MS = 1_000L

        /** Human label for a MIDI port, for the device screen. */
        fun label(info: MidiDeviceInfo): String = buildString {
            append(info.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "MIDI device")
            append(
                when (info.type) {
                    MidiDeviceInfo.TYPE_USB -> " (USB)"
                    MidiDeviceInfo.TYPE_BLUETOOTH -> " (BLE)"
                    else -> ""
                }
            )
        }
    }
}