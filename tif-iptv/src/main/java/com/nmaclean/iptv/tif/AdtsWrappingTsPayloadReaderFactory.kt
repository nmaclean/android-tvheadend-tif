package com.nmaclean.iptv.tif

import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.TimestampAdjuster
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import androidx.media3.extractor.ts.TsPayloadReader
import androidx.media3.extractor.ts.TsPayloadReader.EsInfo
import androidx.media3.extractor.ts.TsPayloadReader.TrackIdGenerator
import java.io.ByteArrayOutputStream

@OptIn(UnstableApi::class)
class AdtsWrappingTsPayloadReaderFactory(
    flags: Int = DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES
) : TsPayloadReader.Factory {

    private val delegate = DefaultTsPayloadReaderFactory(flags)

    override fun createInitialPayloadReaders() = delegate.createInitialPayloadReaders()

    override fun createPayloadReader(streamType: Int, esInfo: EsInfo): TsPayloadReader? {
        val baseReader = delegate.createPayloadReader(streamType, esInfo) ?: return null
        if (streamType != TsExtractor.TS_STREAM_TYPE_AAC_LATM) {
            return baseReader
        }
        return AdtsWrappingPayloadReader(baseReader)
    }

    private class AdtsWrappingPayloadReader(
        private val delegate: TsPayloadReader
    ) : TsPayloadReader {

        private var adtsTrackOutput: AdtsTrackOutput? = null

        override fun init(
            timestampAdjuster: TimestampAdjuster,
            extractorOutput: ExtractorOutput,
            idGenerator: TrackIdGenerator
        ) {
            val wrappedOutput = object : ExtractorOutput by extractorOutput {
                override fun track(id: Int, type: Int): TrackOutput {
                    val original = extractorOutput.track(id, type)
                    return if (type == C.TRACK_TYPE_AUDIO) {
                        AdtsTrackOutput(original).also { adtsTrackOutput = it }
                    } else {
                        original
                    }
                }
            }
            delegate.init(timestampAdjuster, wrappedOutput, idGenerator)
        }

        override fun seek() {
            adtsTrackOutput?.resetBuffer()
            delegate.seek()
        }

        override fun consume(data: ParsableByteArray, flags: Int) {
            if ((flags and TsPayloadReader.FLAG_PAYLOAD_UNIT_START_INDICATOR) != 0) {
                adtsTrackOutput?.resetBuffer()
            }
            delegate.consume(data, flags)
        }
    }

    private class AdtsTrackOutput(
        private val delegate: TrackOutput
    ) : TrackOutput {

        private var profile = 2 // AAC-LC default
        private var sampleRateIndex = 3 // 48000 Hz default
        private var channelConfig = 2 // Stereo default
        private var frameCount = 0
        private val frameBuffer = ByteArrayOutputStream()

        fun resetBuffer() {
            frameBuffer.reset()
        }

        override fun format(format: Format) {
            val asc = format.initializationData.firstOrNull()
            if (asc != null && asc.size >= 2) {
                val b0 = asc[0].toInt() and 0xFF
                val b1 = asc[1].toInt() and 0xFF
                profile = (b0 shr 3) and 0x1F
                sampleRateIndex = ((b0 and 0x07) shl 1) or ((b1 shr 7) and 0x01)
                channelConfig = (b1 shr 3) and 0x0F
            }
            Log.i(
                TAG,
                "AdtsTrackOutput format: profile=$profile, sampleRateIndex=$sampleRateIndex, channelConfig=$channelConfig"
            )
            val adtsFormat = format.buildUpon()
                .setSampleMimeType(MimeTypes.AUDIO_AAC)
                .setInitializationData(emptyList())
                .build()
            delegate.format(adtsFormat)
        }

        override fun sampleData(
            input: DataReader,
            length: Int,
            allowEndOfInput: Boolean,
            sampleDataPart: Int
        ): Int {
            val temp = ByteArray(length)
            val read = input.read(temp, 0, length)
            if (read > 0) frameBuffer.write(temp, 0, read)
            return read
        }

        override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
            val temp = ByteArray(length)
            data.readBytes(temp, 0, length)
            frameBuffer.write(temp, 0, length)
        }

        override fun sampleMetadata(
            timeUs: Long,
            flags: Int,
            size: Int,
            offset: Int,
            cryptoData: TrackOutput.CryptoData?
        ) {
            val rawAac = frameBuffer.toByteArray()
            frameBuffer.reset()
            if (rawAac.isEmpty()) return

            val hasAdts = rawAac.size >= 2 &&
                (rawAac[0].toInt() and 0xFF) == 0xFF &&
                (rawAac[1].toInt() and 0xF0) == 0xF0

            val outBytes = if (hasAdts) {
                rawAac
            } else {
                val fullLength = rawAac.size + 7
                val adtsHeader = ByteArray(7).apply {
                    this[0] = 0xFF.toByte()
                    this[1] = 0xF1.toByte()
                    this[2] = (((profile - 1) shl 6) or (sampleRateIndex shl 2) or (channelConfig shr 2)).toByte()
                    this[3] = (((channelConfig and 0x03) shl 6) or (fullLength shr 11)).toByte()
                    this[4] = ((fullLength shr 3) and 0xFF).toByte()
                    this[5] = (((fullLength and 0x07) shl 5) or 0x1F).toByte()
                    this[6] = 0xFC.toByte()
                }
                adtsHeader + rawAac
            }

            val packet = ParsableByteArray(outBytes)
            delegate.sampleData(packet, outBytes.size)
            delegate.sampleMetadata(timeUs, flags, outBytes.size, 0, cryptoData)
            if (frameCount == 0 || frameCount % 50 == 0) {
                Log.d(TAG, "AdtsTrackOutput frame #$frameCount: timeUs=$timeUs, rawSize=${rawAac.size}, outSize=${outBytes.size}")
            }
            frameCount++
        }

        companion object {
            private const val TAG = "AdtsTrackOutput"
        }
    }
}
