package com.thefirmwarehub.fm1.protocol

/**
 * The Felucca firmware package (.fwsc) — the format the hub serves and the
 * FM-1's update loader reads. Ported from `tools/fm1_install.py`.
 *
 * The file on disk is the *raw* package: the update image plus 20 marker
 * bytes spread through its first 640 bytes that carry the package identity
 * ("FM-1_906"). The [logicalImage] is what the device asks for during an
 * update; [product] is the identity it reports after a successful install.
 */
class FwscPackage internal constructor(
    val raw: ByteArray,
    val image: ByteArray,
    val product: String,
    val board: String?,
) {
    val sizeBytes: Long get() = raw.size.toLong()
}

sealed interface PackageParseResult {
    data class Success(val pkg: FwscPackage) : PackageParseResult
    data class Failure(val reason: String) : PackageParseResult
}

object FwscParser {

    /** The blocks of 0x30 bytes; the marker at +0x2F carries the identity. */
    private const val BLOCKS = 20
    private const val BLK = 0x30
    private const val KEEP = 0x2F
    private const val MARKER_EMPTY = 0x7D

    private val LOADER_MARK = "FELUCCA-LOADER-1".toByteArray(Charsets.ISO_8859_1)

    private const val SMK_MODEL = """(ota-)?(SMK-37([ +].*)?|MKE-P37|STARRYKEY-37.*)"""
    private val SMK_MODEL_RE = Regex(SMK_MODEL, RegexOption.IGNORE_CASE)
    private val SMK_FAMILY_RE =
        Regex("""SMK-37[ +].*|MKE-P37|STARRYKEY-37.*""", RegexOption.IGNORE_CASE)

    // BTIF / USR placement identifies the board the image is laid out for.
    private val LAYOUT = mapOf(
        "smk" to (0xC0000L to (0xF4000L to 0xA000L)),
        "fm1" to (0xE9000L to (0xEA000L to 0x12000L))
    )

    const val FINISH_CHECK = FeluccaSysex.FINISH_CHECK
    const val FINISH_WRITE = FeluccaSysex.FINISH_WRITE
    const val REFUSED_AT = FeluccaSysex.REFUSED_AT

    fun parse(raw: ByteArray, force: Boolean = false): PackageParseResult {
        if (raw.size < BLOCKS * BLK) {
            return PackageParseResult.Failure("not an FM-1 package (too short)")
        }
        val product = try {
            productOf(raw)
        } catch (e: Exception) {
            return PackageParseResult.Failure("not an FM-1 package (bad identity head)")
        }
        if (!Regex("""[^_]+_\d+""").matches(product)) {
            return PackageParseResult.Failure("not an FM-1 package (identity $product)")
        }
        if (!raw.containsMarker(LOADER_MARK) && !force) {
            return PackageParseResult.Failure(
                "no Felucca update loader in this package; only Felucca's own packages are installed"
            )
        }
        val image = logicalImage(raw)
        packageDamage(image)?.let {
            return PackageParseResult.Failure("damaged package ($it); download it again")
        }
        return PackageParseResult.Success(FwscPackage(raw, image, product, packageBoard(image)))
    }

    /** The package identity ("FM-1_906"): one marker byte after each of the first 20 blocks. */
    fun productOf(raw: ByteArray): String {
        val sb = StringBuilder()
        for (i in 0 until BLOCKS) {
            val m = raw[i * BLK + KEEP].toInt() and 0xFF
            if (m != MARKER_EMPTY) sb.append(((m - i - 1) and 0xFF).toChar())
        }
        return sb.toString()
    }

    /** The image the device reads during an update: the package without the 20 marker bytes. */
    fun logicalImage(raw: ByteArray): ByteArray {
        val out = ByteArray(raw.size - BLOCKS)
        for (i in 0 until BLOCKS) {
            raw.copyInto(out, i * KEEP, i * BLK, i * BLK + KEEP)
        }
        raw.copyInto(out, BLOCKS * KEEP, BLOCKS * BLK)
        return out
    }

    fun modelOf(text: String): String = text.split("_")[0].removePrefix("ota-")

    fun sameKeyboard(a: String, b: String): Boolean {
        val ma = modelOf(a)
        val mb = modelOf(b)
        if (ma == mb) return true
        return SMK_FAMILY_RE.matches(ma) && SMK_FAMILY_RE.matches(mb)
    }

    fun isOwnLoader(identity: String): Boolean =
        Regex("""ota-(FM-1|SMK-37 Pro|SMK-37 Elite|MKE-P37)_9\d\d""", RegexOption.IGNORE_CASE)
            .matches(identity)

    /**
     * Why image must not be written to a device reporting [model], before
     * anything is sent: an FM-1 image on an SMK-37, or an SMK-37 image
     * anywhere else. Nothing is sent when this answers.
     */
    fun boardRefusal(model: String, pkg: FwscPackage): String? {
        val board = pkg.board
        val smk = SMK_MODEL_RE.matches(model)
        if (smk && board == "fm1") {
            return "this package is for the FM-1; the device is an SMK-37 ($model): nothing was sent"
        }
        if (!smk && board == "smk") {
            return "this package is for the SMK-37; the device reports $model: nothing was sent"
        }
        return null
    }

    // ---------------------------------------------------------- package ---

    /** CRC-16/XMODEM, as the package and the device use. */
    fun crc16(data: ByteArray, crc: Int = 0): Int {
        var c = crc
        for (b in data) {
            c = c xor ((b.toInt() and 0xFF) shl 8)
            repeat(8) {
                c = if ((c and 0x8000) != 0) ((c shl 1) xor 0x1021) else (c shl 1)
                c = c and 0xFFFF
            }
        }
        return c
    }

    /** The JieLi ENC stream cipher (its own inverse). */
    private fun encDec(b: ByteArray): ByteArray {
        val out = b.copyOf()
        var key = 0xFFFF
        for (i in out.indices) {
            out[i] = (out[i].toInt() xor (key and 0xFF)).toByte()
            key = ((key shl 1) xor (if ((key and 0x8000) != 0) 0x1021 else 0)) and 0xFFFF
        }
        return out
    }

    /** What is wrong with the update image, or null (the device only checks the
     *  loader before it rewrites, so damaged files are caught here). */
    fun packageDamage(image: ByteArray): String? {
        if (image.size < 0x40) return "too short"
        val hdr = encDec(image.copyOfRange(0, 0x40))
        if (crc16(hdr.copyOfRange(2, 0x40)) != u16le(hdr, 0)) return "header CRC"
        val count = u16le(hdr, 8)
        if (count !in 1..8 || image.size < 0x40 + 0x50 * count) return "file list"
        val lst = image.copyOfRange(0x40, 0x40 + 0x50 * count)
        if (crc16(lst) != u16le(hdr, 2)) return "file list CRC"
        for (i in 0 until count) {
            val e = encDec(lst.copyOfRange(i * 0x50, (i + 1) * 0x50))
            val off = u32le(e, 8).toInt()
            val size = u32le(e, 12).toInt()
            val dcrc = u16le(e, 4)
            val nameBytes = e.copyOfRange(0x40, 0x50)
            var len = 0
            while (len < nameBytes.size && nameBytes[len] != 0x00.toByte()) len++
            val name = String(nameBytes, 0, len, Charsets.US_ASCII)
            if (off < 0 || size < 0 || off + size > image.size) return "$name: cut short"
            if (crc16(image.copyOfRange(off, off + size)) != dcrc) return "$name: CRC"
        }
        return null
    }

    data class PackageFile(val type: Int, val offset: Int, val size: Int, val usrAt: Long, val usrSize: Long)

    /** The UFW file list: [(type, offset, size, USR target, USR size)]. */
    fun packageFiles(image: ByteArray): List<PackageFile> {
        if (image.size < 0x40) return emptyList()
        val out = ArrayList<PackageFile>()
        val count = minOf(u16le(encDec(image.copyOfRange(0, 0x40)), 8), 11)
        for (i in 0 until count) {
            if (0x90 + i * 0x50 > image.size) break
            val e = encDec(image.copyOfRange(0x40 + i * 0x50, 0x90 + i * 0x50))
            out.add(
                PackageFile(
                    type = u16le(e, 0),
                    offset = u32le(e, 8).toInt(),
                    size = u32le(e, 12).toInt(),
                    usrAt = u32le(e, 0x1C),
                    usrSize = u32le(e, 0x20)
                )
            )
        }
        return out
    }

    /** The JieLi SFC cipher of the app area (32-byte blocks, its own inverse). */
    internal fun sfc(data: ByteArray, base: Long, key: Int = 0x980F): ByteArray {
        val out = data.copyOf()
        var i = 0
        while (i < out.size) {
            var k = (key xor (((base + i) shr 2).toInt() and 0xFFFF)) and 0xFFFF
            val end = minOf(i + 32, out.size)
            var j = i
            while (j < end) {
                out[j] = (out[j].toInt() xor (k and 0xFF)).toByte()
                k = ((k shl 1) xor (if ((k and 0x8000) != 0) 0x1021 else 0)) and 0xFFFF
                j++
            }
            i += 32
        }
        return out
    }

    /** flash.bin's region table: {name: (address, size)}. */
    fun regionTable(flash: ByteArray): Map<String, Pair<Long, Long>> {
        if (flash.size < 0x4120) return emptyMap()
        val t = sfc(flash.copyOfRange(0x4060, 0x4120), 0x60)
        val out = LinkedHashMap<String, Pair<Long, Long>>()
        var r = 0
        while (r < 0xC0) {
            val nameBytes = t.copyOfRange(r + 16, r + 32)
            var len = 0
            while (len < nameBytes.size && nameBytes[len].toInt() in 0x21..0x7E) len++
            if (len > 0) {
                out[String(nameBytes, 0, len, Charsets.US_ASCII)] =
                    u32le(t, r + 4) to u32le(t, r + 8)
            }
            r += 32
        }
        return out
    }

    /** "smk", "fm1" (any sign of the FM-1's layout) or null. */
    fun packageBoard(image: ByteArray): String? {
        val files = packageFiles(image)
        val fl = files.firstOrNull { it.type == 0 } ?: return null
        if (fl.offset + fl.size > image.size) return null
        val rt = regionTable(image.copyOfRange(fl.offset, fl.offset + fl.size))
        val usr = files.filter { it.type == 50 }.map { it.usrAt to it.usrSize }
        val (sBtif, sUsr) = LAYOUT.getValue("smk")
        val (fBtif, fUsr) = LAYOUT.getValue("fm1")
        if (rt["BTIF"]?.first == sBtif && rt["USR"] == sUsr && usr.all { it == sUsr }) return "smk"
        if (rt["BTIF"]?.first == fBtif || rt["USR"]?.first == fUsr.first || usr.any { it.first == fUsr.first }) {
            return "fm1"
        }
        return null
    }

    /** Where an image's writing reaches (a 4 KiB-aligned flash offset): the
     *  app area end, above which fm1-dock keeps its add-ons. */
    fun packageEnd(image: ByteArray): Long {
        val files = packageFiles(image)
        val fl = files.firstOrNull { it.type == 0 } ?: return 0x93000L
        val flash = image.copyOfRange(fl.offset, minOf(fl.offset + fl.size, image.size))
        return try {
            val top = if (packageBoard(image) == "smk") 0x70000L else 0x93000L
            val h = sfc(flash.copyOfRange(0x4000, 0x4020), 0)
            if (String(h.copyOfRange(16, 30), Charsets.US_ASCII).trimEnd('\u0000') != "app_area_head") return top
            if (crc16(h.copyOfRange(2, 32)) != u16le(h, 0)) return top
            val blk = u32le(h, 8).toInt()
            val c0 = blk and -32
            val c = sfc(
                flash.copyOfRange(0x4000 + c0, 0x4000 + c0 + 64), c0.toLong()
            ).copyOfRange(blk and 31, (blk and 31) + 64 - (blk and 31))
            if (crc16(c.copyOfRange(2, 32)) != u16le(c, 0)) return top
            if (String(c.copyOfRange(16, 20), Charsets.US_ASCII).trimEnd('\u0000') != "cfg") return top
            minOf(top, ((0x4000 + blk + u32le(c, 8) + 0xFFF) and -4096L))
        } catch (e: Exception) {
            if (packageBoard(image) == "smk") 0x70000L else 0x93000L
        }
    }

    private fun ByteArray.containsMarker(mark: ByteArray): Boolean {
        outer@ for (i in 0..size - mark.size) {
            for (j in mark.indices) if (this[i + j] != mark[j]) continue@outer
            return true
        }
        return false
    }
}