package com.clippaint.studio.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaRecorder
import android.net.Uri
import android.util.Base64
import com.clippaint.studio.models.AUDIO_TRACK_COLORS
import com.clippaint.studio.models.AudioTrackData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class AudioEngine {
    companion object {
        const val SAMPLE_RATE = 44100
        const val MAX_IMPORT_SECONDS = 300 // cap imported audio at 5 min to avoid OutOfMemory
    }

    private var audioRecord: AudioRecord? = null
    private var recordingJob: Job? = null
    private var recordedSamples = ShortArray(0)
    @Volatile var isRecording: Boolean = false
        private set

    private var playbackTrack: AudioTrack? = null
    private var playbackJob: Job? = null
    private var previewTrack: AudioTrack? = null

    @SuppressLint("MissingPermission")
    fun startRecording(
        scope: CoroutineScope,
        onLevels: (FloatArray, Long) -> Unit,
        onError: (String) -> Unit
    ): Boolean {
        if (isRecording) return false
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            onError("Microphone buffer unavailable")
            return false
        }
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                max(minBuf * 2, SAMPLE_RATE / 4)
            )
        } catch (e: Exception) {
            onError(e.message ?: "Unable to initialize microphone")
            return false
        }
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            onError("Microphone permission denied or unavailable")
            return false
        }
        audioRecord = recorder
        isRecording = true
        recorder.startRecording()
        val startMs = System.currentTimeMillis()
        val buffer = ShortArray(1024)
        val outStream = ByteArrayOutputStream()
        val levels = FloatArray(100)

        recordingJob = scope.launch(Dispatchers.IO) {
            try {
                while (isActive && isRecording) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        val byteBuf = ByteBuffer.allocate(read * 2).order(ByteOrder.LITTLE_ENDIAN)
                        var peak = 0
                        for (i in 0 until read) {
                            val s = buffer[i]
                            byteBuf.putShort(s)
                            val a = abs(s.toInt())
                            if (a > peak) peak = a
                        }
                        outStream.write(byteBuf.array())
                        System.arraycopy(levels, 1, levels, 0, levels.size - 1)
                        levels[levels.size - 1] = (peak / 32768f).coerceIn(0f, 1f)
                        onLevels(levels.copyOf(), System.currentTimeMillis() - startMs)
                    }
                }
            } finally {
                val bytes = outStream.toByteArray()
                val sampleCount = bytes.size / 2
                val samples = ShortArray(sampleCount)
                ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples)
                recordedSamples = samples
            }
        }
        return true
    }

    suspend fun stopRecording(): ShortArray {
        isRecording = false
        try {
            audioRecord?.stop()
        } catch (_: Exception) {}
        recordingJob?.join()
        recordingJob = null
        try {
            audioRecord?.release()
        } catch (_: Exception) {}
        audioRecord = null
        return recordedSamples
    }

    fun cancelRecording() {
        isRecording = false
        recordingJob?.cancel()
        recordingJob = null
        try {
            audioRecord?.stop()
        } catch (_: Exception) {}
        try {
            audioRecord?.release()
        } catch (_: Exception) {}
        audioRecord = null
        recordedSamples = ShortArray(0)
    }

    fun buildWaveformPeaks(samples: ShortArray, barCount: Int = 100): FloatArray {
        if (samples.isEmpty() || barCount <= 0) return FloatArray(max(1, barCount))
        val peaks = FloatArray(barCount)
        val step = max(1, samples.size / barCount)
        for (i in 0 until barCount) {
            val start = i * step
            val end = min(samples.size, start + step)
            var m = 0f
            var k = start
            val stride = max(1, (end - start) / 64)
            while (k < end) {
                val v = abs(samples[k].toInt()) / 32768f
                if (v > m) m = v
                k += stride
            }
            peaks[i] = m.coerceIn(0f, 1f)
        }
        return peaks
    }

    fun createTrackFromSamples(
        name: String,
        samples: ShortArray,
        sampleRate: Int,
        startBeat: Float,
        trackCount: Int,
        trimStartSec: Float = 0f,
        trimEndSec: Float? = null,
        color: Int? = null
    ): AudioTrackData {
        val duration = if (sampleRate > 0) samples.size.toFloat() / sampleRate else 0.1f
        val safeEnd = (trimEndSec ?: duration).coerceIn(0.05f, max(0.05f, duration))
        val safeStart = trimStartSec.coerceIn(0f, max(0f, safeEnd - 0.05f))
        return AudioTrackData(
            name = name,
            color = color ?: AUDIO_TRACK_COLORS[trackCount % AUDIO_TRACK_COLORS.size],
            startBeat = max(0f, startBeat),
            volume = 1f,
            muted = false,
            trimStartSec = safeStart,
            trimEndSec = safeEnd,
            durationSec = max(0.05f, duration),
            sampleRate = sampleRate,
            pcmSamples = samples,
            waveformPeaks = buildWaveformPeaks(samples, 100)
        )
    }

    fun decodeAudioUri(context: Context, uri: Uri): Pair<ShortArray, Int>? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = f
                    break
                }
            }
            if (trackIndex < 0 || format == null) return null
            extractor.selectTrack(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else SAMPLE_RATE
            val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1

            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            // Grow a ShortArray directly (no ByteArrayOutputStream + toByteArray copies) and cap length
            val maxSamples = sampleRate * MAX_IMPORT_SECONDS
            var mono = ShortArray(sampleRate * 10)
            var monoLen = 0
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx) ?: continue
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val chunk = ByteArray(info.size)
                        outBuf.get(chunk)
                        val sb = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val count = sb.remaining()
                        val frames = count / max(1, channels)
                        if (monoLen + frames > mono.size) {
                            mono = mono.copyOf(max(mono.size * 2, monoLen + frames))
                        }
                        for (fIdx in 0 until frames) {
                            var sum = 0
                            for (ch in 0 until channels) {
                                sum += sb.get(fIdx * channels + ch).toInt()
                            }
                            mono[monoLen++] = (sum / max(1, channels)).coerceIn(-32768, 32767).toShort()
                        }
                        if (monoLen >= maxSamples) {
                            monoLen = maxSamples
                            outputDone = true
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }
            codec.stop()
            codec.release()

            val samples = mono.copyOf(monoLen)
            mono = ShortArray(0)
            if (sampleRate != SAMPLE_RATE && samples.isNotEmpty()) {
                resample(samples, sampleRate, SAMPLE_RATE) to SAMPLE_RATE
            } else {
                samples to sampleRate
            }
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        } finally {
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    private fun resample(input: ShortArray, fromRate: Int, toRate: Int): ShortArray {
        val ratio = fromRate.toDouble() / toRate.toDouble()
        val outLen = max(1, (input.size / ratio).roundToInt())
        val out = ShortArray(outLen)
        for (i in 0 until outLen) {
            val pos = i * ratio
            val i0 = pos.toInt().coerceIn(0, input.size - 1)
            val i1 = min(i0 + 1, input.size - 1)
            val frac = (pos - i0).toFloat()
            out[i] = (input[i0] + (input[i1] - input[i0]) * frac).roundToInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    fun mixTracksToPcm(
        tracks: List<AudioTrackData>,
        fps: Int,
        startBeat: Float = 0f,
        durationSec: Float? = null
    ): ShortArray {
        val active = tracks.filter { !it.muted && it.pcmSamples.isNotEmpty() }
        if (active.isEmpty()) return ShortArray(0)
        val safeFps = max(1, fps)
        val startOffsetSec = startBeat / safeFps

        var totalSec = durationSec ?: 0f
        if (durationSec == null) {
            for (t in active) {
                val clipDur = (t.trimEndSec - t.trimStartSec).coerceAtLeast(0.05f)
                val endSec = t.startBeat / safeFps + clipDur - startOffsetSec
                if (endSec > totalSec) totalSec = endSec
            }
        }
        if (totalSec <= 0f) return ShortArray(0)

        val totalSamples = max(1, (totalSec * SAMPLE_RATE).roundToInt())
        val mix = FloatArray(totalSamples)

        for (t in active) {
            val tStartIdx = (t.trimStartSec * t.sampleRate).roundToInt().coerceIn(0, t.pcmSamples.size)
            val tEndIdx = (t.trimEndSec * t.sampleRate).roundToInt().coerceIn(tStartIdx, t.pcmSamples.size)
            val clipStartSec = t.startBeat / safeFps - startOffsetSec
            val destStart = (clipStartSec * SAMPLE_RATE).roundToInt()
            val vol = t.volume.coerceIn(0f, 1.5f)
            val clipLen = tEndIdx - tStartIdx
            for (i in 0 until clipLen) {
                val dst = destStart + i
                if (dst in 0 until totalSamples) {
                    mix[dst] += (t.pcmSamples[tStartIdx + i] / 32768f) * vol
                }
            }
        }

        val out = ShortArray(totalSamples)
        for (i in 0 until totalSamples) {
            out[i] = (mix[i].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
        }
        return out
    }

    fun playFromBeat(scope: CoroutineScope, tracks: List<AudioTrackData>, fps: Int, startBeat: Float) {
        stopPlayback()
        val pcm = mixTracksToPcm(tracks, fps, startBeat)
        if (pcm.isEmpty()) return
        val bytes = shortsToBytes(pcm)
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(max(minBuf, SAMPLE_RATE / 4))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        playbackTrack = track
        track.play()
        playbackJob = scope.launch(Dispatchers.IO) {
            var offset = 0
            val chunk = 4096
            while (isActive && offset < bytes.size) {
                val len = min(chunk, bytes.size - offset)
                val written = track.write(bytes, offset, len)
                if (written <= 0) break
                offset += written
            }
        }
    }

    fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        try {
            playbackTrack?.stop()
        } catch (_: Exception) {}
        try {
            playbackTrack?.release()
        } catch (_: Exception) {}
        playbackTrack = null
    }

    fun previewSlice(scope: CoroutineScope, samples: ShortArray, sampleRate: Int, startSec: Float, endSec: Float) {
        stopPreview()
        if (samples.isEmpty()) return
        val sIdx = (startSec * sampleRate).roundToInt().coerceIn(0, samples.size)
        val eIdx = (endSec * sampleRate).roundToInt().coerceIn(sIdx, samples.size)
        if (eIdx <= sIdx) return
        val slice = samples.copyOfRange(sIdx, eIdx)
        val bytes = shortsToBytes(slice)
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(max(minBuf, sampleRate / 4))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        previewTrack = track
        track.play()
        scope.launch(Dispatchers.IO) {
            var offset = 0
            val chunk = 4096
            while (isActive && offset < bytes.size && previewTrack === track) {
                val len = min(chunk, bytes.size - offset)
                val written = track.write(bytes, offset, len)
                if (written <= 0) break
                offset += written
            }
        }
    }

    fun stopPreview() {
        try {
            previewTrack?.stop()
        } catch (_: Exception) {}
        try {
            previewTrack?.release()
        } catch (_: Exception) {}
        previewTrack = null
    }

    fun pcmToWavDataUrl(samples: ShortArray, sampleRate: Int = SAMPLE_RATE): String {
        val wavBytes = encodeWavBytes(samples, sampleRate)
        return "data:audio/wav;base64," + Base64.encodeToString(wavBytes, Base64.NO_WRAP)
    }

    fun wavDataUrlToPcm(dataUrl: String): Pair<ShortArray, Int>? {
        val comma = dataUrl.indexOf(',')
        val b64 = if (comma >= 0) dataUrl.substring(comma + 1) else dataUrl
        return try {
            val wav = Base64.decode(b64, Base64.DEFAULT)
            if (wav.size <= 44) return null
            val header = ByteBuffer.wrap(wav, 0, 44).order(ByteOrder.LITTLE_ENDIAN)
            val rate = header.getInt(24).takeIf { it > 0 } ?: SAMPLE_RATE
            val pcmLen = (wav.size - 44) / 2
            val samples = ShortArray(pcmLen)
            ByteBuffer.wrap(wav, 44, pcmLen * 2).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples)
            samples to rate
        } catch (_: Exception) {
            null
        }
    }

    private fun shortsToBytes(samples: ShortArray): ByteArray {
        val buf = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples) buf.putShort(s)
        return buf.array()
    }

    fun encodeWavBytes(samples: ShortArray, sampleRate: Int = SAMPLE_RATE): ByteArray {
        val dataSize = samples.size * 2
        val buf = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt(36 + dataSize)
        buf.put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putInt(16)
        buf.putShort(1) // PCM
        buf.putShort(1) // mono
        buf.putInt(sampleRate)
        buf.putInt(sampleRate * 2)
        buf.putShort(2) // block align
        buf.putShort(16) // bits per sample
        buf.put("data".toByteArray(Charsets.US_ASCII))
        buf.putInt(dataSize)
        for (s in samples) buf.putShort(s)
        return buf.array()
    }
}
