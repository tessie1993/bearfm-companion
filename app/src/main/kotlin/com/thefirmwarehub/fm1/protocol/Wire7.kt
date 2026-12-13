package com.thefirmwarehub.fm1.protocol

/**
 * The 7-bit MIDI packing the FM-1's update protocol uses (SysEx data must fit
 * in 7 bits). Ported byte-for-byte from `tools/fm1_install.py` (Felucca):
 *
 *   pack7   : bytes -> 7-bit chunks, low bits first
 *   unpack7 : 7-bit chunks -> bytes
 */
object Wire7 {

    fun pack7(data: ByteArray): ByteArray {
        val out = ArrayList<Byte>(data.size + data.size / 7 + 1)
        var acc = 0L
        var nb = 0
        for (raw in data) {
            acc = acc or ((raw.toLong() and 0xFF) shl nb)
            nb += 8
            while (nb >= 7) {
                out.add((acc and 0x7F).toByte())
                acc = acc shr 7
                nb -= 7
            }
        }
        if (nb > 0) out.add((acc and 0x7F).toByte())
        return out.toByteArray()
    }

    fun unpack7(s: ByteArray): ByteArray {
        val out = ArrayList<Byte>(s.size + s.size / 7)
        var acc = 0L
        var nb = 0
        for (raw in s) {
            acc = acc or ((raw.toLong() and 0x7F) shl nb)
            nb += 7
            while (nb >= 8) {
                out.add((acc and 0xFF).toByte())
                acc = acc shr 8
                nb -= 8
            }
        }
        return out.toByteArray()
    }
}