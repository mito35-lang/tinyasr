package com.tinyasr.whatsapp.audio

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import java.io.File
import java.nio.ByteOrder

/** Decodes OPUS/OGG (and other formats) to 16 kHz mono 16-bit PCM. */
object AudioDecoder {

    private const val TAG = "AudioDecoder"
    private const val TARGET_RATE = 16000

    fun decodeToPcm16kMono(path: String, output: File): Boolean {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(path)
            val track = (0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/")
            }
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()

            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var isFloat = false
            var resampler = Resampler(rate, TARGET_RATE)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            output.outputStream().buffered().use { out ->
                while (!outputDone) {
                    if (!inputDone) {
                        val index = decoder.dequeueInputBuffer(10_000)
                        if (index >= 0) {
                            val size = extractor.readSampleData(decoder.getInputBuffer(index)!!, 0)
                            if (size < 0) {
                                decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }

                    val index = decoder.dequeueOutputBuffer(info, 10_000)
                    if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val f = decoder.outputFormat
                        rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        isFloat = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                        resampler = Resampler(rate, TARGET_RATE)
                    } else if (index >= 0) {
                        val buffer = decoder.getOutputBuffer(index)!!
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        buffer.order(ByteOrder.nativeOrder())
                        val bytesPerSample = if (isFloat) 4 else 2
                        val frames = info.size / bytesPerSample / channels
                        repeat(frames) {
                            var sum = 0f
                            repeat(channels) {
                                sum += if (isFloat) buffer.float * 32767f else buffer.short.toFloat()
                            }
                            resampler.push(sum / channels) { sample ->
                                val v = sample.toInt().coerceIn(-32768, 32767)
                                out.write(v and 0xff)
                                out.write((v shr 8) and 0xff)
                            }
                        }
                        decoder.releaseOutputBuffer(index, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "decode failed", e)
            false
        } finally {
            codec?.release()
            extractor.release()
        }
    }

    /** Averaging resampler: each output sample is the mean of the input span it covers. */
    private class Resampler(private val from: Int, private val to: Int) {
        private var filled = 0
        private var acc = 0f

        fun push(sample: Float, emit: (Float) -> Unit) {
            var left = to
            while (left > 0) {
                val take = minOf(left, from - filled)
                acc += sample * take
                filled += take
                left -= take
                if (filled == from) {
                    emit(acc / from)
                    acc = 0f
                    filled = 0
                }
            }
        }
    }
}
