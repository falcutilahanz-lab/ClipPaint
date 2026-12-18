package com.clippaint.studio.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.clippaint.studio.audio.AudioEngine
import com.clippaint.studio.engine.Compositor
import com.clippaint.studio.models.AudioTrackData
import com.clippaint.studio.models.FrameData
import com.clippaint.studio.models.PaperConfig
import com.clippaint.studio.models.SpriteLayout
import com.clippaint.studio.models.WobbleConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

class ExportManager(
    private val context: Context,
    private val compositor: Compositor,
    private val audioEngine: AudioEngine
) {
    private val exportDir: File
        get() = File(context.cacheDir, "exports").apply { mkdirs() }

    /**
     * Copies an exported file into the phone's public Gallery (Movies/ClipPaint for videos,
     * Pictures/ClipPaint for images/GIFs) so it shows up in Photos / Gallery apps.
     * Returns true when saved. Needs Android 10+ (no storage permission required there).
     */
    fun saveToGallery(file: File, mimeType: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return try {
            val isVideo = mimeType.startsWith("video/")
            val collection = if (isVideo) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "ClipPaint_$stamp.${file.extension}")
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    (if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES) + "/ClipPaint"
                )
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(collection, values) ?: return false
            val written = resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { it.copyTo(out) }
                true
            } ?: false
            if (!written) {
                resolver.delete(uri, null, null)
                return false
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun shareFile(file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun exportSingleFramePng(
        frames: List<FrameData>,
        frameIndex: Int,
        canvasWidth: Int,
        canvasHeight: Int,
        paper: PaperConfig,
        wobble: WobbleConfig
    ): File {
        val bmp = compositor.cropCanvasBitmap(frames, frameIndex, canvasWidth, canvasHeight, paper, includeBg = true, wobble = wobble, wobbleSeed = frameIndex + 1)
        val file = File(exportDir, "frame-${frameIndex + 1}.png")
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return file
    }

    fun exportSpriteSheet(
        frames: List<FrameData>,
        canvasWidth: Int,
        canvasHeight: Int,
        fps: Int,
        paper: PaperConfig,
        layout: SpriteLayout,
        transparentBg: Boolean
    ): Pair<File, File> {
        val count = max(1, frames.size)
        val cols = if (layout == SpriteLayout.STRIP) count else ceil(sqrt(count.toDouble())).toInt()
        val rows = if (layout == SpriteLayout.STRIP) 1 else ceil(count.toDouble() / cols).toInt()
        val sheet = Bitmap.createBitmap(cols * canvasWidth, rows * canvasHeight, Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet)

        val meta = JSONObject().apply {
            put("width", sheet.width)
            put("height", sheet.height)
            put("frameWidth", canvasWidth)
            put("frameHeight", canvasHeight)
            put("fps", fps)
        }
        val arr = JSONArray()
        for (i in frames.indices) {
            val dx = (i % cols) * canvasWidth
            val dy = (i / cols) * canvasHeight
            val fb = compositor.cropCanvasBitmap(frames, i, canvasWidth, canvasHeight, paper, includeBg = !transparentBg)
            c.drawBitmap(fb, dx.toFloat(), dy.toFloat(), null)
            fb.recycle()
            arr.put(JSONObject().apply {
                put("index", i)
                put("x", dx)
                put("y", dy)
                put("w", canvasWidth)
                put("h", canvasHeight)
                put("hold", frames[i].hold)
            })
        }
        meta.put("frames", arr)

        val pngFile = File(exportDir, "spritesheet-${cols}x${rows}.png")
        val jsonFile = File(exportDir, "spritesheet-${cols}x${rows}.json")
        FileOutputStream(pngFile).use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        jsonFile.writeText(meta.toString(2))
        sheet.recycle()
        return pngFile to jsonFile
    }

    fun exportProjectJson(jsonText: String, projectName: String): File {
        val safe = projectName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "clippaint-project" }
        val file = File(exportDir, "$safe.json")
        file.writeText(jsonText)
        return file
    }

    fun exportGif(
        frames: List<FrameData>,
        frameOrder: List<Int>,
        canvasWidth: Int,
        canvasHeight: Int,
        fps: Int,
        paper: PaperConfig,
        wobble: WobbleConfig,
        onProgress: (Int, String) -> Unit
    ): File {
        // Cap GIF dimensions slightly for crisp fast encoding on mobile while preserving aspect ratio
        val maxDim = 960
        val scale = min(1f, maxDim.toFloat() / max(canvasWidth, canvasHeight))
        val outW = max(16, (canvasWidth * scale).roundToInt())
        val outH = max(16, (canvasHeight * scale).roundToInt())

        val encoder = OfflineGifEncoder(outW, outH)
        encoder.start()
        val order = frameOrder.ifEmpty { frames.indices.toList() }
        val pixels = IntArray(outW * outH)

        for (i in order.indices) {
            val fIdx = order[i]
            val f = frames[fIdx]
            val fullBmp = compositor.cropCanvasBitmap(
                frames, fIdx, canvasWidth, canvasHeight, paper,
                includeBg = true, wobble = wobble, wobbleSeed = i + 1
            )
            val scaled = if (fullBmp.width != outW || fullBmp.height != outH) {
                Bitmap.createScaledBitmap(fullBmp, outW, outH, true).also { fullBmp.recycle() }
            } else fullBmp
            scaled.getPixels(pixels, 0, outW, 0, 0, outW, outH)
            val delayCs = max(2, ((f.hold * 100f) / max(1, fps)).roundToInt())
            encoder.addFrame(pixels, delayCs)
            scaled.recycle()
            onProgress(((i + 1) * 95) / order.size, "Encoding frame ${i + 1}/${order.size}...")
        }

        val outFile = File(exportDir, "clippaint-${canvasWidth}x${canvasHeight}.gif")
        FileOutputStream(outFile).use { it.write(encoder.finish()) }
        onProgress(100, "Done")
        return outFile
    }

    fun exportMp4(
        frames: List<FrameData>,
        beatList: List<Int>,
        canvasWidth: Int,
        canvasHeight: Int,
        fps: Int,
        paper: PaperConfig,
        wobble: WobbleConfig,
        audioTracks: List<AudioTrackData>,
        onProgress: (Int, String) -> Unit
    ): File {
        // Ensure even dimensions required by H.264 encoders
        val maxDim = 1280
        val scale = min(1f, maxDim.toFloat() / max(canvasWidth, canvasHeight))
        var encW = max(64, (canvasWidth * scale).roundToInt())
        var encH = max(64, (canvasHeight * scale).roundToInt())
        if (encW % 2 != 0) encW++
        if (encH % 2 != 0) encH++

        val outFile = File(exportDir, "clippaint-animation.mp4")
        if (outFile.exists()) outFile.delete()

        val videoMime = MediaFormat.MIMETYPE_VIDEO_AVC
        val vFormat = MediaFormat.createVideoFormat(videoMime, encW, encH).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, max(1_500_000, encW * encH * 4))
            setInteger(MediaFormat.KEY_FRAME_RATE, fps.coerceIn(1, 60))
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val videoEncoder = MediaCodec.createEncoderByType(videoMime)
        videoEncoder.configure(vFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        videoEncoder.start()

        val totalBeats = max(1, beatList.size)
        val totalDurationSec = totalBeats.toFloat() / max(1, fps)
        val mixedPcm = audioEngine.mixTracksToPcm(audioTracks, fps, 0f, totalDurationSec)
        val hasAudio = mixedPcm.isNotEmpty()

        var audioEncoder: MediaCodec? = null
        if (hasAudio) {
            val aFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, AudioEngine.SAMPLE_RATE, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            audioEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).also {
                it.configure(aFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                it.start()
            }
        }

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        var videoTrackIdx = -1
        var audioTrackIdx = -1
        val vInfo = MediaCodec.BufferInfo()
        val aInfo = MediaCodec.BufferInfo()

        val pendingVideo = mutableListOf<Pair<ByteArray, MediaCodec.BufferInfo>>()
        val pendingAudio = mutableListOf<Pair<ByteArray, MediaCodec.BufferInfo>>()

        fun tryStartMuxer() {
            if (!muxerStarted && videoTrackIdx >= 0 && (!hasAudio || audioTrackIdx >= 0)) {
                muxer.start()
                muxerStarted = true
                for ((data, bi) in pendingVideo) {
                    muxer.writeSampleData(videoTrackIdx, ByteBuffer.wrap(data), bi)
                }
                pendingVideo.clear()
                for ((data, bi) in pendingAudio) {
                    muxer.writeSampleData(audioTrackIdx, ByteBuffer.wrap(data), bi)
                }
                pendingAudio.clear()
            }
        }

        fun drainEncoder(enc: MediaCodec, info: MediaCodec.BufferInfo, isVideo: Boolean, eos: Boolean) {
            while (true) {
                val outIdx = enc.dequeueOutputBuffer(info, if (eos) 10_000L else 0L)
                when {
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!eos) break
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (isVideo) videoTrackIdx = muxer.addTrack(enc.outputFormat)
                        else audioTrackIdx = muxer.addTrack(enc.outputFormat)
                        tryStartMuxer()
                    }
                    outIdx >= 0 -> {
                        val outBuf = enc.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val copy = ByteArray(info.size)
                            outBuf.get(copy)
                            val bi = MediaCodec.BufferInfo().apply {
                                set(0, copy.size, info.presentationTimeUs, info.flags)
                            }
                            if (muxerStarted) {
                                val tIdx = if (isVideo) videoTrackIdx else audioTrackIdx
                                muxer.writeSampleData(tIdx, ByteBuffer.wrap(copy), bi)
                            } else {
                                if (isVideo) pendingVideo.add(copy to bi)
                                else pendingAudio.add(copy to bi)
                            }
                        }
                        enc.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            }
        }

        val argbPixels = IntArray(encW * encH)
        val frameDurationUs = 1_000_000L / max(1, fps)
        val yuvBuffer = ByteArray(encW * encH * 3 / 2)

        for (b in beatList.indices) {
            val fIdx = beatList[b]
            val fullBmp = compositor.cropCanvasBitmap(
                frames, fIdx, canvasWidth, canvasHeight, paper,
                includeBg = true, wobble = wobble, wobbleSeed = b + 1
            )
            val scaled = if (fullBmp.width != encW || fullBmp.height != encH) {
                Bitmap.createScaledBitmap(fullBmp, encW, encH, true).also { fullBmp.recycle() }
            } else fullBmp
            scaled.getPixels(argbPixels, 0, encW, 0, 0, encW, encH)
            scaled.recycle()
            encodeArgbToNv12(yuvBuffer, argbPixels, encW, encH)

            val inIdx = videoEncoder.dequeueInputBuffer(10_000)
            if (inIdx >= 0) {
                val inBuf = videoEncoder.getInputBuffer(inIdx)
                inBuf?.clear()
                inBuf?.put(yuvBuffer)
                videoEncoder.queueInputBuffer(inIdx, 0, yuvBuffer.size, b * frameDurationUs, 0)
            }
            drainEncoder(videoEncoder, vInfo, isVideo = true, eos = false)
            onProgress(((b + 1) * 80) / totalBeats, "Encoding video frame ${b + 1}/$totalBeats...")
        }

        // End video stream
        val vEosIdx = videoEncoder.dequeueInputBuffer(10_000)
        if (vEosIdx >= 0) {
            videoEncoder.queueInputBuffer(vEosIdx, 0, 0, totalBeats * frameDurationUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        }
        drainEncoder(videoEncoder, vInfo, isVideo = true, eos = true)

        // Feed mixed PCM into AAC encoder
        if (audioEncoder != null) {
            onProgress(88, "Muxing audio...")
            val pcmBytes = ByteBuffer.allocate(mixedPcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (s in mixedPcm) pcmBytes.putShort(s)
            val rawAudio = pcmBytes.array()
            var offset = 0
            val chunkSize = 2048
            var sampleOffset = 0L
            while (offset < rawAudio.size) {
                val inIdx = audioEncoder.dequeueInputBuffer(10_000)
                if (inIdx >= 0) {
                    val inBuf = audioEncoder.getInputBuffer(inIdx) ?: continue
                    inBuf.clear()
                    val len = min(chunkSize, min(inBuf.remaining(), rawAudio.size - offset))
                    inBuf.put(rawAudio, offset, len)
                    val ptsUs = (sampleOffset * 1_000_000L) / AudioEngine.SAMPLE_RATE
                    audioEncoder.queueInputBuffer(inIdx, 0, len, ptsUs, 0)
                    offset += len
                    sampleOffset += (len / 2)
                }
                drainEncoder(audioEncoder, aInfo, isVideo = false, eos = false)
            }
            val aEosIdx = audioEncoder.dequeueInputBuffer(10_000)
            if (aEosIdx >= 0) {
                val ptsUs = (sampleOffset * 1_000_000L) / AudioEngine.SAMPLE_RATE
                audioEncoder.queueInputBuffer(aEosIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            }
            drainEncoder(audioEncoder, aInfo, isVideo = false, eos = true)
            audioEncoder.stop()
            audioEncoder.release()
        }

        videoEncoder.stop()
        videoEncoder.release()
        if (muxerStarted) {
            muxer.stop()
        }
        muxer.release()
        onProgress(100, "Done")
        return outFile
    }

    private fun encodeArgbToNv12(yuv: ByteArray, argb: IntArray, width: Int, height: Int) {
        val frameSize = width * height
        var yIndex = 0
        var uvIndex = frameSize
        var index = 0
        for (j in 0 until height) {
            for (i in 0 until width) {
                val c = argb[index++]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yuv[yIndex++] = y.coerceIn(0, 255).toByte()
                if (j % 2 == 0 && i % 2 == 0 && uvIndex + 1 < yuv.size) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    yuv[uvIndex++] = u.coerceIn(0, 255).toByte()
                    yuv[uvIndex++] = v.coerceIn(0, 255).toByte()
                }
            }
        }
    }
}

/**
 * Built-in Offline LZW GIF89a Encoder with Median-Cut 256-color quantization.
 */
class OfflineGifEncoder(private val width: Int, private val height: Int) {
    private val out = ByteArrayOutputStream()

    private fun writeByte(b: Int) = out.write(b and 0xFF)
    private fun writeShort(v: Int) {
        writeByte(v and 0xFF)
        writeByte((v shr 8) and 0xFF)
    }
    private fun writeStr(s: String) {
        for (ch in s) writeByte(ch.code)
    }

    fun start() {
        writeStr("GIF89a")
        writeShort(width)
        writeShort(height)
        writeByte(0x70)
        writeByte(0)
        writeByte(0)
        writeByte(0x21)
        writeByte(0xFF)
        writeByte(11)
        writeStr("NETSCAPE2.0")
        writeByte(3)
        writeByte(1)
        writeShort(0)
        writeByte(0)
    }

    private fun quantize(argb: IntArray): Pair<Array<IntArray>, ByteArray> {
        val total = width * height
        val step = max(1, total / 10_000)
        val samples = ArrayList<IntArray>()
        var i = 0
        while (i < total) {
            val c = argb[i]
            samples.add(intArrayOf(Color.red(c), Color.green(c), Color.blue(c)))
            i += step
        }
        val buckets = mutableListOf<List<IntArray>>(samples)
        while (buckets.size < 256) {
            var splitIdx = -1
            var maxRange = -1
            var splitCh = 0
            for (b in buckets.indices) {
                val bk = buckets[b]
                if (bk.size < 2) continue
                var rMin = 255; var rMax = 0
                var gMin = 255; var gMax = 0
                var bMin = 255; var bMax = 0
                for (p in bk) {
                    if (p[0] < rMin) rMin = p[0]; if (p[0] > rMax) rMax = p[0]
                    if (p[1] < gMin) gMin = p[1]; if (p[1] > gMax) gMax = p[1]
                    if (p[2] < bMin) bMin = p[2]; if (p[2] > bMax) bMax = p[2]
                }
                val rr = rMax - rMin
                val gr = gMax - gMin
                val br = bMax - bMin
                val m = max(rr, max(gr, br))
                if (m > maxRange) {
                    maxRange = m
                    splitIdx = b
                    splitCh = if (m == rr) 0 else if (m == gr) 1 else 2
                }
            }
            if (splitIdx == -1 || maxRange == 0) break
            val target = buckets.removeAt(splitIdx).sortedBy { it[splitCh] }
            val mid = target.size ushr 1
            buckets.add(target.subList(0, mid))
            buckets.add(target.subList(mid, target.size))
        }

        val palette = Array(256) { idx ->
            if (idx < buckets.size && buckets[idx].isNotEmpty()) {
                val bk = buckets[idx]
                var rs = 0; var gs = 0; var bs = 0
                for (p in bk) { rs += p[0]; gs += p[1]; bs += p[2] }
                intArrayOf(rs / bk.size, gs / bk.size, bs / bk.size)
            } else {
                intArrayOf(0, 0, 0)
            }
        }

        val cache = IntArray(32768) { -1 }
        val indexed = ByteArray(total)
        for (pIdx in 0 until total) {
            val c = argb[pIdx]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val key = ((r shr 3) shl 10) or ((g shr 3) shl 5) or (b shr 3)
            var mapped = cache[key]
            if (mapped == -1) {
                var bestDist = Int.MAX_VALUE
                var bestIdx = 0
                for (pal in 0 until 256) {
                    val dr = r - palette[pal][0]
                    val dg = g - palette[pal][1]
                    val db = b - palette[pal][2]
                    val d = dr * dr + dg * dg + db * db
                    if (d < bestDist) {
                        bestDist = d
                        bestIdx = pal
                    }
                }
                cache[key] = bestIdx
                mapped = bestIdx
            }
            indexed[pIdx] = mapped.toByte()
        }
        return palette to indexed
    }

    fun addFrame(argb: IntArray, delayCs: Int) {
        val (palette, indexed) = quantize(argb)
        writeByte(0x21)
        writeByte(0xF9)
        writeByte(4)
        writeByte(0x04)
        writeShort(max(1, delayCs))
        writeByte(0)
        writeByte(0)
        writeByte(0x2C)
        writeShort(0)
        writeShort(0)
        writeShort(width)
        writeShort(height)
        writeByte(0x87)
        for (i in 0 until 256) {
            writeByte(palette[i][0])
            writeByte(palette[i][1])
            writeByte(palette[i][2])
        }
        writeByte(8)
        lzwEncode(indexed, 8)
        writeByte(0)
    }

    private fun lzwEncode(indexed: ByteArray, minCodeSize: Int) {
        val clearCode = 1 shl minCodeSize
        val eoiCode = clearCode + 1
        var codeSize = minCodeSize + 1
        var nextCode = eoiCode + 1
        val dict = HashMap<Int, Int>(4096)
        var bitBuf = 0
        var bitCount = 0
        val subBlock = ByteArray(255)
        var subLen = 0

        fun flushSubBlock() {
            if (subLen > 0) {
                writeByte(subLen)
                out.write(subBlock, 0, subLen)
                subLen = 0
            }
        }

        fun writeBits(code: Int, size: Int) {
            bitBuf = bitBuf or (code shl bitCount)
            bitCount += size
            while (bitCount >= 8) {
                subBlock[subLen++] = (bitBuf and 0xFF).toByte()
                if (subLen == 255) flushSubBlock()
                bitBuf = bitBuf ushr 8
                bitCount -= 8
            }
        }

        writeBits(clearCode, codeSize)
        var prefix = indexed[0].toInt() and 0xFF
        for (i in 1 until indexed.size) {
            val k = indexed[i].toInt() and 0xFF
            val key = (prefix shl 12) or k
            val found = dict[key]
            if (found != null) {
                prefix = found
            } else {
                writeBits(prefix, codeSize)
                if (nextCode < 4096) {
                    dict[key] = nextCode++
                    if (nextCode > (1 shl codeSize) && codeSize < 12) codeSize++
                } else {
                    writeBits(clearCode, codeSize)
                    dict.clear()
                    codeSize = minCodeSize + 1
                    nextCode = eoiCode + 1
                }
                prefix = k
            }
        }
        writeBits(prefix, codeSize)
        writeBits(eoiCode, codeSize)
        if (bitCount > 0) subBlock[subLen++] = (bitBuf and 0xFF).toByte()
        flushSubBlock()
    }

    fun finish(): ByteArray {
        writeByte(0x3B)
        return out.toByteArray()
    }
}
