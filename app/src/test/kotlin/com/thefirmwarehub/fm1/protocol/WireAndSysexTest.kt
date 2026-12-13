package com.thefirmwarehub.fm1.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The wire format is the update protocol's contract with the firmware — these
 * tests pin it against the reference implementation (`tools/fm1_install.py`).
 */
class WireAndSysexTest {

    @Test
    fun `pack7 and unpack7 round-trip every byte value`() {
        val data = ByteArray(256) { it.toByte() }
        assertArrayEquals(data, Wire7.unpack7(Wire7.pack7(data)))
    }

    @Test
    fun `pack7 carries high bytes in low bits, little endian`() {
        // 16 bits -> ceil(16/7) = 3 chunks, exactly the MIDI packing the device reads.
        assertArrayEquals(
            byteArrayOf(0x73, 0x03, 0x00),
            Wire7.pack7(byteArrayOf(0xF3.toByte(), 0x01))
        )
        assertArrayEquals(
            byteArrayOf(0xF3.toByte(), 0x01),
            Wire7.unpack7(byteArrayOf(0x73, 0x03, 0x00))
        )
    }

    @Test
    fun `the handshake query is sent as documented`() {
        // F0 00 32 45 00 00 00 40 7F F7: every data byte already fits in 7 bits.
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x00, 0x32, 0x45, 0x00, 0x00, 0x00, 0x40, 0x7F, 0xF7.toByte()),
            FeluccaSysex.HS_QUERY
        )
    }

    @Test
    fun `a read request is a response with no data`() {
        // The device's request body is exactly the response header: 15 bytes.
        val sysex = FeluccaSysex.buildResponse(0x1234, ByteArray(0), flags = 1)
        val request = FeluccaSysex.parseRequest(sysex)
        assertEquals(FeluccaSysex.ReadRequest(flags = 1, addr = 0x1234L, len = 0L), request)
    }

    @Test
    fun `a corrupted read request is refused`() {
        val sysex = FeluccaSysex.buildResponse(0x1000, ByteArray(0), flags = 0)
        val good = FeluccaSysex.parseRequest(sysex)
        assertEquals(FeluccaSysex.ReadRequest(flags = 0, addr = 0x1000L, len = 0L), good)
        sysex[10] = (sysex[10] + 1).toByte() // flip a body byte, keep the checksum stale
        assertNull(FeluccaSysex.parseRequest(sysex))
    }

    @Test
    fun `an identity answers with its text, model and version`() {
        val text = "FM-1_906"
        val body = byteArrayOf(0x00, 0x59, 0x11, 0, 0, 0) +
            text.padEnd(27, '\u0000').toByteArray(Charsets.ISO_8859_1) + byteArrayOf(0)
        assertEquals(34, body.size)
        val sysex = byteArrayOf(0xF0.toByte()) + Wire7.pack7(body) + byteArrayOf(0xF7.toByte())
        val identity = FeluccaSysex.parseIdentity(sysex)
        assertEquals("FM-1_906", identity?.text)
        assertEquals("FM-1", identity?.model)
        assertEquals(906, identity?.version)
        assertTrue(identity?.isLoader == false)

        val loaderText = "ota-FM-1_906"
        val loaderBody = byteArrayOf(0x00, 0x59, 0x11, 0, 0, 0) +
            loaderText.padEnd(27, '\u0000').toByteArray(Charsets.ISO_8859_1) + byteArrayOf(0)
        val loaderSysex = byteArrayOf(0xF0.toByte()) + Wire7.pack7(loaderBody) + byteArrayOf(0xF7.toByte())
        assertTrue(FeluccaSysex.parseIdentity(loaderSysex)!!.isLoader)
    }

    @Test
    fun `only FM-1 family ports are ever probed`() {
        assertTrue(FeluccaSysex.isFamilyPort("FM-1 MIDI 1"))
        assertTrue(FeluccaSysex.isFamilyPort("FM1"))
        assertTrue(FeluccaSysex.isFamilyPort("SMK-37 Pro"))
        assertTrue(FeluccaSysex.isFamilyPort("ota-FM-1_9XX"))
        assertTrue(!FeluccaSysex.isFamilyPort("Keystation 61e"))
        assertTrue(!FeluccaSysex.isFamilyPort("Orbit"))
    }
}