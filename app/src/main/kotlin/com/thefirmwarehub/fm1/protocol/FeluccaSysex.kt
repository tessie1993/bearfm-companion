package com.thefirmwarehub.fm1.protocol

import kotlin.math.max
import kotlin.math.min

/**
 * The Felucca update wire protocol, ported from `tools/fm1_install.py` and the
 * firmware's `src/ota.c`.
 *
 * During an update the FM-1 is the *asker*: it sends SysEx read requests
 * against a logical image (the package without its 20 marker bytes) and the
 * host answers. Two steps use the same traffic:
 *
 *   step 1, [check] the running firmware reads parts of the package, verifies
 *          the loader and reboots into it;
 *   step 2, [write] the loader ("ota-FM-1_9xx") reads the whole image, writes
 *          flash and reboots; the firmware reports its new identity.
 */
object FeluccaSysex {

    /** "Who is there?" — any FM-1-family firmware answers with its identity. */
    val HS_QUERY: ByteArray =
        byteArrayOf(0xF0.toByte(), 0x00, 0x32, 0x45, 0x00, 0x00, 0x00, 0x40, 0x7F, 0xF7.toByte())

    /** "Start the update" — sent before serving either step. */
    val UPGRADE: ByteArray =
        byteArrayOf(0xF0.toByte(), 0x22, 0x24, 0x35, 0x7F, 0xF7.toByte())

    /** The device asks for these pseudo-addresses when a step is done. */
    const val FINISH_CHECK = 0xE0000000L
    const val FINISH_WRITE = 0xF0000000L

    /** ota.c OTA_REFUSED_AT: the device refuses the package (add-ons in the way). */
    const val REFUSED_AT = 0xF2000000L

    /** Largest read the firmware ever asks for. */
    const val MAXDATA = 512

    /** fm1-dock's own SysEx manufacturer id (tools/hbdeploy.py). */
    val DOCK_MAN: ByteArray = byteArrayOf(0x7D, 0x48, 0x42)

    /** A device identity, e.g. "FM-1_906" (firmware) or "ota-FM-1_9xx" (loader). */
    data class Identity(val text: String, val model: String, val version: Int) {
        val isLoader: Boolean get() = model.lowercase().startsWith("ota-")
    }

    /** One read request from the device. */
    data class ReadRequest(val flags: Int, val addr: Long, val len: Long)

    private val IDENTITY_RE = Regex("""([^_]+)_(\d+)""")

    fun parseRequest(sysex: ByteArray): ReadRequest? {
        if (sysex.size < 2) return null
        if (sysex[0] != 0xF0.toByte() || sysex[sysex.size - 1] != 0xF7.toByte()) return null
        val u = Wire7.unpack7(sysex.copyOfRange(1, sysex.size - 1))
        if (u.size != 15) return null
        if (u[0] != 0x00.toByte() || u[1] != 0x59.toByte() || u[2] != 0x30.toByte()) return null
        var sum = 0L
        for (i in 6 until 14) sum += (u[i].toLong() and 0xFF)
        if ((sum.inv() and 0xFF) != (u[14].toLong() and 0xFF)) return null
        val flags = u[6].toInt() and 0xFF
        val addr = le32(u, 7)
        val len = le24(u, 11)
        return ReadRequest(flags, addr, len)
    }

    /** The answer to a read request: header + the bytes at [addr]. */
    fun buildResponse(addr: Long, data: ByteArray, flags: Int): ByteArray {
        val n = data.size
        val body = ArrayList<Byte>(n + 18)
        body.add(0x00); body.add(0x59); body.add(0x30)
        body.add(((n + 8) and 0xFF).toByte())
        body.add((((n + 8) shr 8) and 0xFF).toByte())
        body.add(0x00)
        body.add((flags and 0xFF).toByte())
        for (i in 0 until 4) body.add(((addr shr (8 * i)) and 0xFF).toByte())
        body.add((n and 0xFF).toByte())
        body.add(((n shr 8) and 0xFF).toByte())
        body.add(0x00)
        for (b in data) body.add(b)
        var sum = 0L
        for (i in 6 until body.size) sum += (body[i].toLong() and 0xFF)
        body.add((sum.inv() and 0xFF).toByte())
        val packed = Wire7.pack7(body.toByteArray())
        val out = ByteArray(packed.size + 2)
        out[0] = 0xF0.toByte()
        packed.copyInto(out, destinationOffset = 1)
        out[out.size - 1] = 0xF7.toByte()
        return out
    }

    fun parseIdentity(sysex: ByteArray): Identity? {
        if (sysex.size < 2) return null
        if (sysex[0] != 0xF0.toByte() || sysex[sysex.size - 1] != 0xF7.toByte()) return null
        val d = Wire7.unpack7(sysex.copyOfRange(1, sysex.size - 1))
        if (d.size != 34) return null
        if (d[0] != 0x00.toByte() || d[1] != 0x59.toByte() || d[2] != 0x11.toByte()) return null
        val text = String(d, 6, 27, Charsets.ISO_8859_1).trimEnd('\u0000')
        val m = IDENTITY_RE.matchEntire(text) ?: return null
        return Identity(text, m.groupValues[1], m.groupValues[2].toInt())
    }

    /** fm1-dock's LIST add-on record: (name, kind, xip address). */
    data class Addon(val name: String, val kind: Int, val xipAt: Long)

    /**
     * Ask a running fm1-dock which add-ons it keeps, where the package's image
     * would reach (fm1_install.py dock_list). Returns null when the device is
     * not fm1-dock or answers nothing.
     */
    fun parseDockListReply(sysex: ByteArray): List<Addon>? {
        if (sysex.size < 8) return null
        if (sysex[1] != DOCK_MAN[0] || sysex[2] != DOCK_MAN[1] || sysex[3] != DOCK_MAN[2]) return null
        if (sysex[4] != 0x42.toByte() || sysex[5] != 0x11.toByte()) return null
        val d = Wire7.unpack7(sysex.copyOfRange(6, sysex.size - 1))
        if (d.size < 6) return null
        var crc = 0L
        var i = d.size - 4
        while (i < d.size) { crc = crc or ((d[i].toLong() and 0xFF) shl (8 * (i - (d.size - 4)))); i++ }
        if (crc32(d.copyOfRange(0, d.size - 4)) != crc) return null
        val body = d.copyOfRange(0, d.size - 4)
        if (body.size >= 2 && body[1] == 0xFF.toByte()) return emptyList()
        if (body.size < 40) return emptyList()
        val nameBytes = body.copyOfRange(16, 40)
        var len = 0
        while (len < nameBytes.size && nameBytes[len] != 0x00.toByte()) len++
        val name = String(nameBytes, 0, len, Charsets.ISO_8859_1)
        val at = le32(body, 12)
        return listOf(Addon(name, body[3].toInt() and 0xFF, at))
    }

    /** The request that asks fm1-dock for its add-on list (empty payload). */
    fun dockListRequest(): ByteArray {
        val packed = Wire7.pack7(crc32Le(ByteArray(0)))
        val out = ByteArray(packed.size + 8)
        out[0] = 0xF0.toByte()
        DOCK_MAN.copyInto(out, 1)
        out[4] = 0x02
        out[5] = 0x11
        packed.copyInto(out, 6)
        out[out.size - 1] = 0xF7.toByte()
        return out
    }

    /** Port-name filter: only ever probe the FM-1 / SMK-37 family. */
    private val PORT_RE =
        Regex("""fm-?1|fmini|update|smk|elite|mke-p37|starry|felucca|ota|composite|sinco|usb-midi""",
            RegexOption.IGNORE_CASE)

    fun isFamilyPort(name: String): Boolean = PORT_RE.containsMatchIn(name)

    fun le32(b: ByteArray, off: Int): Long =
        (b[off].toLong() and 0xFF) or
            ((b[off + 1].toLong() and 0xFF) shl 8) or
            ((b[off + 2].toLong() and 0xFF) shl 16) or
            ((b[off + 3].toLong() and 0xFF) shl 24)

    fun le24(b: ByteArray, off: Int): Long =
        (b[off].toLong() and 0xFF) or
            ((b[off + 1].toLong() and 0xFF) shl 8) or
            ((b[off + 2].toLong() and 0xFF) shl 16)

    fun crc32(data: ByteArray): Long {
        val c = java.util.zip.CRC32()
        c.update(data)
        return c.value
    }

    private fun crc32Le(data: ByteArray): ByteArray {
        val v = crc32(data)
        return byteArrayOf(
            (v and 0xFF).toByte(), ((v shr 8) and 0xFF).toByte(),
            ((v shr 16) and 0xFF).toByte(), ((v shr 24) and 0xFF).toByte()
        )
    }
}

/** Helpers shared with the package parser. */
internal fun u16le(b: ByteArray, off: Int): Int =
    (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)

internal fun u32le(b: ByteArray, off: Int): Long =
    (b[off].toLong() and 0xFF) or ((b[off + 1].toLong() and 0xFF) shl 8) or
        ((b[off + 2].toLong() and 0xFF) shl 16) or ((b[off + 3].toLong() and 0xFF) shl 24)

internal fun clamp(v: Int, lo: Int, hi: Int) = max(lo, min(hi, v))