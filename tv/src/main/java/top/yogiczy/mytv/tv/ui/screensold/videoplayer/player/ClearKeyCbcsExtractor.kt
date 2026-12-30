package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.ParserException
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.TimestampAdjuster
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.extractor.mp4.Track
import androidx.media3.extractor.text.SubtitleParser
import top.yogiczy.mytv.core.data.media.CbcsSampleDecryptor
import java.io.EOFException
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.util.UUID

/** Extracts fragmented MP4 with an explicit inline ClearKey license. */
@OptIn(UnstableApi::class)
internal class ClearKeyCbcsExtractor(
    subtitleParserFactory: SubtitleParser.Factory,
    flags: Int,
    timestampAdjuster: TimestampAdjuster?,
    captions: List<Format>,
    private val keys: Map<UUID, ByteArray>,
    emsgOutput: TrackOutput? = null,
    private val fallbackKey: ByteArray? = null,
    private val explicitIv: ByteArray? = null,
    private val fallbackIvProvider: (() -> ByteArray?)? = null,
) : FragmentedMp4Extractor(subtitleParserFactory, flags, timestampAdjuster, null, captions, emsgOutput) {
    private val cbcsTracks = mutableMapOf<String, Int>()
    private val outputs = mutableMapOf<Int, CbcsTrackOutput>()

    override fun modifyTrack(track: Track?): Track? {
        val parsed = super.modifyTrack(track) ?: return null
        val id = parsed.format.id ?: return parsed
        val encryption = parsed.getSampleDescriptionEncryptionBox(0)
        if (encryption?.schemeType == C.CENC_TYPE_cbcs) cbcsTracks[id] = parsed.nalUnitLengthFieldLength
        else cbcsTracks.remove(id)
        return parsed
    }

    override fun init(output: ExtractorOutput) {
        super.init(object : ExtractorOutput by output {
            override fun track(id: Int, type: Int): TrackOutput {
                val track = output.track(id, type)
                return if (type == C.TRACK_TYPE_AUDIO || type == C.TRACK_TYPE_VIDEO)
                    outputs.getOrPut(id) { CbcsTrackOutput(track, cbcsTracks, keys, fallbackKey, explicitIv, fallbackIvProvider) }
                else track
            }
        })
    }

    override fun seek(position: Long, timeUs: Long) {
        outputs.values.forEach(CbcsTrackOutput::reset)
        super.seek(position, timeUs)
    }
}

@OptIn(UnstableApi::class)
private class CbcsTrackOutput(
    private val output: TrackOutput,
    private val cbcsTracks: Map<String, Int>,
    private val keys: Map<UUID, ByteArray>,
    private val fallbackKey: ByteArray?,
    private val explicitIv: ByteArray?,
    private val fallbackIvProvider: (() -> ByteArray?)?,
) : TrackOutput by output {
    private var cbcsNalLength: Int? = null
    private val decryptor by lazy { CbcsSampleDecryptor() }
    private val outputBytes = ParsableByteArray()
    private var buffer = ByteArray(0)
    private var size = 0
    private var encryptionSize = 0

    override fun format(format: Format) {
        cbcsNalLength = cbcsTracks[format.id]
        output.format(if (cbcsNalLength != null) format.buildUpon().setDrmInitData(null).build() else format)
    }

    override fun durationUs(durationUs: Long) = output.durationUs(durationUs)

    override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
        if (cbcsNalLength == null || (encryptionSize == 0 && sampleDataPart != TrackOutput.SAMPLE_DATA_PART_ENCRYPTION)) {
            output.sampleData(data, length, sampleDataPart)
            return
        }
        reserve(length)
        data.readBytes(buffer, size, length)
        size += length
        if (sampleDataPart == TrackOutput.SAMPLE_DATA_PART_ENCRYPTION) encryptionSize += length
    }

    override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int): Int {
        if (encryptionSize == 0) return output.sampleData(input, length, allowEndOfInput, sampleDataPart)
        reserve(length)
        val read = input.read(buffer, size, length)
        if (read == C.RESULT_END_OF_INPUT) {
            if (!allowEndOfInput) throw EOFException()
        } else {
            size += read
        }
        return read
    }

    override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {
        if (cbcsNalLength == null || cryptoData == null) {
            output.sampleMetadata(timeUs, flags, size, offset, cryptoData)
            return
        }
        try {
            if (cbcsNalLength != 0 && cbcsNalLength != 4) {
                throw ParserException.createForUnsupportedContainerFeature("CBCS requires four-byte video NAL lengths")
            }
            require(offset == 0 && size == this.size && cryptoData.cryptoMode == C.CRYPTO_MODE_AES_CBC &&
                flags and C.BUFFER_FLAG_HAS_SUPPLEMENTAL_DATA == 0) { "Unsupported CBCS sample layout" }
            val id = ByteBuffer.wrap(cryptoData.encryptionKey)
            require(id.remaining() == 16) { "Invalid CBCS key ID" }
            val key = keys[UUID(id.long, id.long)] ?: fallbackKey
                ?: throw ParserException.createForUnsupportedContainerFeature("No matching inline ClearKey for CBCS sample")
            decryptor.decrypt(
                buffer,
                encryptionSize,
                size,
                key,
                cryptoData.encryptedBlocks,
                cryptoData.clearBlocks,
                overrideIv = explicitIv,
                fallbackIv = fallbackIvProvider?.invoke(),
            )
            val clearSize = size - encryptionSize
            outputBytes.reset(buffer, size)
            outputBytes.setPosition(encryptionSize)
            output.sampleData(outputBytes, clearSize, TrackOutput.SAMPLE_DATA_PART_MAIN)
            output.sampleMetadata(timeUs, flags and C.BUFFER_FLAG_ENCRYPTED.inv(), clearSize, 0, null)
        } catch (ex: IllegalArgumentException) {
            throw ParserException.createForMalformedContainer("Invalid CBCS sample", ex)
        } catch (ex: GeneralSecurityException) {
            throw ParserException.createForMalformedContainer("Unable to decrypt CBCS sample", ex)
        } finally {
            reset()
        }
    }

    fun reset() {
        size = 0
        encryptionSize = 0
    }

    private fun reserve(length: Int) {
        if (length < 0 || length > MAX_SAMPLE_BYTES - size) {
            throw ParserException.createForMalformedContainer("CBCS sample exceeds size limit", null)
        }
        val needed = size + length
        if (needed > buffer.size) buffer = buffer.copyOf(maxOf(needed, (buffer.size * 2).coerceAtMost(MAX_SAMPLE_BYTES)))
    }

    private companion object {
        const val MAX_SAMPLE_BYTES = 32 * 1024 * 1024
    }
}
