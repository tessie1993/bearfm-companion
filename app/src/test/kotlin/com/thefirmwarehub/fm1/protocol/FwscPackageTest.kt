package com.thefirmwarehub.fm1.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The .fwsc package format, pinned against `tools/fm1_install.py`. */
class FwscPackageTest {

    /** A raw package whose first 20 markers spell "FM-1_906". */
    private fun samplePackage(): ByteArray {
        val raw = ByteArray(20 * 0x30 + 0x40) { 'A'.code.toByte() }
        // markers: char + i + 1 at each block's KEEP byte; 0x7D = no char
        val product = "FM-1_906"
        for (i in 0 until 20) {
            val marker = if (i < product.length) (product[i].code + i + 1) and 0xFF else 0x7D
            raw[i * 0x30 + 0x2F] = marker.toByte()
        }
        return raw
    }

    @Test
    fun `the marker bytes carry the package identity`() {
        assertEquals("FM-1_906", FwscParser.productOf(samplePackage()))
    }

    @Test
    fun `the logical image is the package without its markers`() {
        val raw = samplePackage()
        val image = FwscParser.logicalImage(raw)
        assertEquals(raw.size - 20, image.size)
        // the image starts exactly where the package does (marker-free prefix)
        assertArrayEquals(raw.copyOfRange(0, 0x2F), image.copyOfRange(0, 0x2F))
        // ... and skips each marker byte afterwards
        assertArrayEquals(raw.copyOfRange(0x30, 0x5F), image.copyOfRange(0x2F, 0x5E))
    }

    @Test
    fun `a package without the Felucca loader is refused`() {
        val raw = samplePackage()
        val result = FwscParser.parse(raw)
        assertTrue(result is PackageParseResult.Failure)
        assertTrue((result as PackageParseResult.Failure).reason.contains("loader"))
        // ... and with force it is accepted past the marker check, where the
        // image check still refuses this synthetic shape
        val forced = FwscParser.parse(raw, force = true)
        assertTrue(forced is PackageParseResult.Failure)
        assertTrue((forced as PackageParseResult.Failure).reason.contains("damaged"))
    }

    @Test
    fun `models describe the same keyboard`() {
        assertTrue(FwscParser.sameKeyboard("FM-1_906", "FM-1_915"))
        assertTrue(FwscParser.sameKeyboard("SMK-37 Pro_100", "SMK-37 Elite_101"))
        assertFalse(FwscParser.sameKeyboard("FM-1_906", "SMK-37 Pro_100"))
    }

    @Test
    fun `an FM-1 board layout is recognised`() {
        // BTIF at 0xE9000 (the FM-1's placement) with a matching region table.
        val flash = ByteArray(0x4120)
        val plain = sfcRegion(flash, 0xE9000L to 0x12000L, "BTIF")
        val table = FwscParser.regionTable(plain)
        assertEquals(0xE9000L, table["BTIF"]?.first)
    }

    @Test
    fun `crc16 matches the XMODEM value`() {
        // CRC-16/XMODEM of "123456789" is 0x31C3, the standard check value.
        assertEquals(0x31C3, FwscParser.crc16("123456789".toByteArray(Charsets.US_ASCII)))
    }

    @Test
    fun `a foreign loader is recognised`() {
        assertTrue(FwscParser.isOwnLoader("ota-FM-1_906"))
        assertFalse(FwscParser.isOwnLoader("ota-BAUDFM-1_1"))
        assertFalse(FwscParser.isOwnLoader("FM-1_906"))
    }

    private fun sfcRegion(flash: ByteArray, placement: Pair<Long, Long>, name: String): ByteArray {
        // ripgrep-free helper: encrypt a single region entry the way the app area does
        val out = flash.copyOf()
        val t = ByteArray(0xC0)
        // address at r+4, size at r+8, name at r+16
        val r = 0
        writeLe32(t, r + 4, placement.first)
        writeLe32(t, r + 8, placement.second)
        name.toByteArray(Charsets.US_ASCII).copyInto(t, r + 16)
        // the SFC cipher is its own inverse; the table starts at 0x4060 with base 0x60
        val enc = FwscParser.sfc(t, 0x60)
        enc.copyInto(out, 0x4060)
        return out
    }

    private fun writeLe32(b: ByteArray, off: Int, value: Long) {
        for (i in 0 until 4) b[off + i] = ((value shr (8 * i)) and 0xFF).toByte()
    }
}