package com.nmaclean.tvheadend.player

/**
 * Parses LOAS/LATM (`AudioSyncStream` + `AudioMuxElement`) packets used by DVB-T2
 * broadcasters (e.g. UK Freeview HD) and extracts the raw AAC frame payload.
 */
internal class LoasLatmParser {
    private var hasConfig = false
    private var frameLengthType = 0

    fun isLoasPacket(buffer: ByteArray, offset: Int, length: Int): Boolean {
        if (length < 4 || offset + length > buffer.size) return false
        return buffer[offset] == 0x56.toByte() && (buffer[offset + 1].toInt() and 0xE0) == 0xE0
    }

    /**
     * Extracts raw AAC frame bytes from a LOAS `AudioSyncStream` packet, or returns null
     * if the packet is not valid LOAS/LATM or cannot be parsed.
     */
    fun extractRawAac(buffer: ByteArray, offset: Int, length: Int): ByteArray? {
        if (!isLoasPacket(buffer, offset, length)) return null
        val reader = BitReader(buffer, offset, length)
        val syncword = reader.readBits(11)
        if (syncword != 0x2B7) return null

        val muxLength = reader.readBits(13)
        if (muxLength <= 0 || 3 + muxLength > length) return null

        val useSameStreamMux = reader.readBit()
        if (useSameStreamMux == 0) {
            if (!parseStreamMuxConfig(reader)) return null
            hasConfig = true
        } else if (!hasConfig) {
            return null
        }

        if (frameLengthType != 0) return null

        var payloadLengthBytes = 0
        while (true) {
            if (reader.bitsLeft() < 8) return null
            val tmp = reader.readBits(8)
            payloadLengthBytes += tmp
            if (tmp != 255) break
        }

        if (payloadLengthBytes <= 0 || reader.bitsLeft() < payloadLengthBytes * 8) {
            return null
        }

        val out = ByteArray(payloadLengthBytes)
        for (i in 0 until payloadLengthBytes) {
            out[i] = reader.readBits(8).toByte()
        }
        return out
    }

    private fun parseStreamMuxConfig(reader: BitReader): Boolean {
        val audioMuxVersion = reader.readBit()
        val audioMuxVersionA = if (audioMuxVersion == 1) reader.readBit() else 0
        if (audioMuxVersionA != 0) return false

        if (audioMuxVersion == 1) {
            latmGetValue(reader) // taraBufferFullness
        }
        reader.skipBits(1) // allStreamsSameTimeFraming
        val numSubFrames = reader.readBits(6)
        val numProgram = reader.readBits(4)
        val numLayer = reader.readBits(3)
        if (numSubFrames != 0 || numProgram != 0 || numLayer != 0) {
            // Multi-program/multi-layer LATM not supported here
            return false
        }

        if (audioMuxVersion == 0) {
            skipAudioSpecificConfig(reader)
        } else {
            val ascLen = latmGetValue(reader).toInt()
            reader.skipBits(ascLen)
        }

        frameLengthType = reader.readBits(3)
        when (frameLengthType) {
            0 -> reader.skipBits(8) // latmBufferFullness
            1 -> reader.skipBits(9) // frameLength
            3, 4, 5 -> reader.skipBits(6) // CELPframeLengthTableIndex
            6, 7 -> reader.skipBits(1) // HVXCframeLengthTableIndex
            else -> return false
        }

        val otherDataPresent = reader.readBit()
        if (otherDataPresent == 1) {
            if (audioMuxVersion == 1) {
                latmGetValue(reader) // otherDataLenBits
            } else {
                while (true) {
                    val esc = reader.readBit()
                    reader.skipBits(8)
                    if (esc == 0) break
                }
            }
        }

        val crcCheckPresent = reader.readBit()
        if (crcCheckPresent == 1) {
            reader.skipBits(8)
        }
        return reader.bitsLeft() >= 0
    }

    private fun skipAudioSpecificConfig(reader: BitReader) {
        var audioObjectType = reader.readBits(5)
        if (audioObjectType == 31) {
            audioObjectType = 32 + reader.readBits(6)
        }
        val samplingFreqIndex = reader.readBits(4)
        if (samplingFreqIndex == 15) {
            reader.skipBits(24)
        }
        reader.skipBits(4) // channelConfiguration

        var extensionAudioObjectType = 0
        if (audioObjectType == 5 || audioObjectType == 29) {
            extensionAudioObjectType = 5
            val extSamplingFreqIndex = reader.readBits(4)
            if (extSamplingFreqIndex == 15) {
                reader.skipBits(24)
            }
            audioObjectType = reader.readBits(5)
            if (audioObjectType == 31) {
                audioObjectType = 32 + reader.readBits(6)
            }
        }

        // GASpecificConfig for AAC (AOT 1, 2, 3, 4, 6, 7, 17, 19, 20, 21, 22, 23)
        reader.skipBits(1) // frameLengthFlag
        val dependsOnCoreCoder = reader.readBit()
        if (dependsOnCoreCoder == 1) {
            reader.skipBits(14)
        }
        val extensionFlag = reader.readBit()
        if (extensionFlag == 1 && audioObjectType >= 17) {
            reader.skipBits(3)
        }
        if (extensionAudioObjectType != 5 && reader.bitsLeft() >= 16) {
            val syncExt = reader.peekBits(11)
            if (syncExt == 0x2B7) {
                reader.skipBits(11)
                val extAot = reader.readBits(5)
                if (extAot == 5) {
                    val sbrPresent = reader.readBit()
                    if (sbrPresent == 1) {
                        val extFreqIdx = reader.readBits(4)
                        if (extFreqIdx == 15) reader.skipBits(24)
                        if (reader.bitsLeft() >= 12 && reader.peekBits(11) == 0x548) {
                            reader.skipBits(12) // syncExtensionType + psPresentFlag
                        }
                    }
                }
            }
        }
    }

    private fun latmGetValue(reader: BitReader): Long {
        val bytesForValue = reader.readBits(2)
        var value = 0L
        for (i in 0..bytesForValue) {
            value = (value shl 8) or reader.readBits(8).toLong()
        }
        return value
    }

    private class BitReader(
        private val data: ByteArray,
        private val startOffset: Int,
        length: Int
    ) {
        private var bytePos = startOffset
        private var bitPos = 0
        private val endOffset = startOffset + length

        fun bitsLeft(): Int = ((endOffset - bytePos) * 8) - bitPos

        fun readBit(): Int = readBits(1)

        fun skipBits(n: Int) {
            val totalBits = bitPos + n
            bytePos += totalBits / 8
            bitPos = totalBits % 8
        }

        fun peekBits(n: Int): Int {
            val savedByte = bytePos
            val savedBit = bitPos
            val v = readBits(n)
            bytePos = savedByte
            bitPos = savedBit
            return v
        }

        fun readBits(n: Int): Int {
            var remaining = n
            var result = 0
            while (remaining > 0) {
                if (bytePos >= endOffset) return result
                val bitsInCurrentByte = 8 - bitPos
                val take = minOf(remaining, bitsInCurrentByte)
                val shift = bitsInCurrentByte - take
                val mask = (1 shl take) - 1
                val bits = (data[bytePos].toInt() ushr shift) and mask
                result = (result shl take) or bits
                remaining -= take
                bitPos += take
                if (bitPos == 8) {
                    bitPos = 0
                    bytePos++
                }
            }
            return result
        }
    }
}
