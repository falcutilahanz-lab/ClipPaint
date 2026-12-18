package com.clippaint.studio.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.util.Base64
import com.clippaint.studio.audio.AudioEngine
import com.clippaint.studio.models.AUDIO_MAX_LANES
import com.clippaint.studio.models.AUDIO_TRACK_COLORS
import com.clippaint.studio.models.AudioTrackData
import com.clippaint.studio.models.BlendModeType
import com.clippaint.studio.models.FrameData
import com.clippaint.studio.models.KeyframeData
import com.clippaint.studio.models.LayerData
import com.clippaint.studio.models.LoopRange
import com.clippaint.studio.models.PaperConfig
import com.clippaint.studio.models.PaperTexture
import com.clippaint.studio.models.ProjectFolder
import com.clippaint.studio.models.ProjectSummary
import com.clippaint.studio.models.STUDIO_PAD
import com.clippaint.studio.models.WobbleConfig
import com.clippaint.studio.models.newUid
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

data class LoadedProjectPayload(
    val id: String,
    val name: String,
    val width: Int,
    val height: Int,
    val fps: Int,
    val ranges: List<LoopRange>,
    val paper: PaperConfig,
    val wobble: WobbleConfig,
    val gridDivs: Int,
    val audioTracks: List<AudioTrackData>,
    val frames: List<FrameData>
)

class ProjectRepository(private val context: Context, private val audioEngine: AudioEngine) {
    private val rootDir = File(context.filesDir, "clippaint_projects").apply { mkdirs() }
    private val projectsDir = File(rootDir, "items").apply { mkdirs() }
    private val thumbsDir = File(rootDir, "thumbs").apply { mkdirs() }
    private val foldersFile = File(rootDir, "folders.json")
    private val indexFile = File(rootDir, "index.json")

    fun loadFolders(): MutableList<ProjectFolder> {
        if (!foldersFile.exists()) {
            val def = mutableListOf(ProjectFolder(name = "My Animations"))
            saveFolders(def)
            return def
        }
        return try {
            val arr = JSONArray(foldersFile.readText())
            val out = mutableListOf<ProjectFolder>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                out.add(ProjectFolder(obj.getString("id"), obj.getString("name")))
            }
            if (out.isEmpty()) out.add(ProjectFolder(name = "My Animations"))
            out
        } catch (_: Exception) {
            mutableListOf(ProjectFolder(name = "My Animations"))
        }
    }

    fun saveFolders(folders: List<ProjectFolder>) {
        val arr = JSONArray()
        for (f in folders) {
            arr.put(JSONObject().apply {
                put("id", f.id)
                put("name", f.name)
            })
        }
        foldersFile.writeText(arr.toString())
    }

    fun loadSummaries(): MutableList<ProjectSummary> {
        if (!indexFile.exists()) return mutableListOf()
        return try {
            val arr = JSONArray(indexFile.readText())
            val out = mutableListOf<ProjectSummary>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(
                    ProjectSummary(
                        id = o.getString("id"),
                        folderId = o.getString("folderId"),
                        name = o.getString("name"),
                        width = o.getInt("width"),
                        height = o.getInt("height"),
                        frameCount = o.getInt("frameCount"),
                        totalBeats = o.getInt("totalBeats"),
                        fps = o.getInt("fps"),
                        updatedAt = o.getLong("updatedAt"),
                        thumbPath = o.optString("thumbPath").ifBlank { null }
                    )
                )
            }
            out
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    fun saveSummaries(list: List<ProjectSummary>) {
        val arr = JSONArray()
        for (s in list) {
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("folderId", s.folderId)
                put("name", s.name)
                put("width", s.width)
                put("height", s.height)
                put("frameCount", s.frameCount)
                put("totalBeats", s.totalBeats)
                put("fps", s.fps)
                put("updatedAt", s.updatedAt)
                put("thumbPath", s.thumbPath ?: "")
            })
        }
        indexFile.writeText(arr.toString())
    }

    fun buildProjectJson(
        width: Int,
        height: Int,
        fps: Int,
        ranges: List<LoopRange>,
        paper: PaperConfig,
        wobble: WobbleConfig,
        gridDivs: Int,
        audioTracks: List<AudioTrackData>,
        frames: List<FrameData>
    ): String {
        val root = JSONObject()
        root.put("version", 2)
        root.put("width", width)
        root.put("height", height)
        root.put("pad", STUDIO_PAD)
        root.put("fps", fps)
        root.put("gridDivs", gridDivs)

        val rangesArr = JSONArray()
        for (r in ranges) {
            rangesArr.put(JSONObject().apply {
                put("start", r.startFrameId)
                put("end", r.endFrameId)
                put("value", r.value.toDouble())
                put("unit", r.unit)
            })
        }
        root.put("ranges", rangesArr)

        val paperObj = JSONObject().apply {
            put("color", String.format("#%06X", 0xFFFFFF and paper.color))
            put("texture", paper.texture.jsonValue)
            paper.bgImageBitmap?.let { bmp ->
                val baos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 88, baos)
                put("image", "data:image/jpeg;base64," + Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP))
            }
        }
        root.put("paper", paperObj)

        root.put("wobble", JSONObject().apply {
            put("enabled", wobble.enabled)
            put("intensity", wobble.intensity)
            put("speed", wobble.speed)
        })

        val audioArr = JSONArray()
        for (t in audioTracks) {
            audioArr.put(JSONObject().apply {
                put("id", t.id)
                put("name", t.name)
                put("color", String.format("#%06X", 0xFFFFFF and t.color))
                put("startBeat", t.startBeat.toDouble())
                put("volume", t.volume.toDouble())
                put("muted", t.muted)
                put("lane", t.lane)
                put("trimStart", t.trimStartSec.toDouble())
                put("trimEnd", t.trimEndSec.toDouble())
                put("wavDataUrl", audioEngine.pcmToWavDataUrl(t.pcmSamples, t.sampleRate))
            })
        }
        root.put("audioTracks", audioArr)

        val framesArr = JSONArray()
        for (f in frames) {
            val layersArr = JSONArray()
            for (l in f.layers) {
                val baos = ByteArrayOutputStream()
                l.bitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
                val b64 = "data:image/png;base64," + Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                val lo = JSONObject().apply {
                    put("id", l.id)
                    put("name", l.name)
                    put("visible", l.visible)
                    put("opacity", l.opacity.toDouble())
                    put("blendMode", l.blendMode.jsonValue)
                    put("alphaLock", l.alphaLock)
                    put("clippingMask", l.clippingMask)
                    put("isBlank", l.isBlank)
                    l.keyframe?.let { kf ->
                        put("kf", JSONObject().apply {
                            put("tx", kf.tx.toDouble())
                            put("ty", kf.ty.toDouble())
                            put("scale", kf.scale.toDouble())
                            put("rotation", kf.rotation.toDouble())
                        })
                    }
                    put("dataUrl", b64)
                }
                layersArr.put(lo)
            }
            framesArr.put(JSONObject().apply {
                put("id", f.id)
                put("hold", f.hold)
                put("layers", layersArr)
            })
        }
        root.put("frames", framesArr)
        return root.toString()
    }

    fun saveProjectLocal(
        summary: ProjectSummary,
        thumbnail: Bitmap?,
        jsonText: String
    ): ProjectSummary {
        val projFile = File(projectsDir, "${summary.id}.json")
        projFile.writeText(jsonText)

        var thumbPath = summary.thumbPath
        if (thumbnail != null) {
            val tf = File(thumbsDir, "${summary.id}.png")
            FileOutputStream(tf).use { thumbnail.compress(Bitmap.CompressFormat.PNG, 90, it) }
            thumbPath = tf.absolutePath
        }
        return summary.copy(thumbPath = thumbPath, updatedAt = System.currentTimeMillis())
    }

    fun loadProjectLocal(id: String, name: String): LoadedProjectPayload? {
        val projFile = File(projectsDir, "$id.json")
        if (!projFile.exists()) return null
        return parseProjectJson(id, name, projFile.readText())
    }

    fun deleteProjectLocal(id: String) {
        File(projectsDir, "$id.json").delete()
        File(thumbsDir, "$id.png").delete()
    }

    fun parseProjectJson(projectId: String, projectName: String, jsonText: String): LoadedProjectPayload {
        val root = JSONObject(jsonText)
        val width = root.getInt("width").coerceIn(64, 3840)
        val height = root.getInt("height").coerceIn(64, 3840)
        val fps = root.optInt("fps", 12).coerceIn(1, 60)
        val srcPad = root.optInt("pad", STUDIO_PAD)
        val gridDivs = root.optInt("gridDivs", 6).coerceIn(2, 32)
        val fullW = width + STUDIO_PAD * 2
        val fullH = height + STUDIO_PAD * 2

        val ranges = mutableListOf<LoopRange>()
        root.optJSONArray("ranges")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                ranges.add(
                    LoopRange(
                        startFrameId = o.getString("start"),
                        endFrameId = o.getString("end"),
                        value = o.optDouble("value", 3.0).toFloat(),
                        unit = o.optString("unit", "x")
                    )
                )
            }
        }

        val paperObj = root.optJSONObject("paper")
        val paperColor = try {
            Color.parseColor(paperObj?.optString("color", "#FFFFFF") ?: "#FFFFFF")
        } catch (_: Exception) {
            Color.WHITE
        }
        val paperTexture = PaperTexture.fromJson(paperObj?.optString("texture"))
        val bgBitmap = paperObj?.optString("image")?.takeIf { it.isNotBlank() }?.let { decodeDataUrlBitmap(it) }
        val paper = PaperConfig(color = paperColor, texture = paperTexture, bgImageBitmap = bgBitmap)

        val wobbleObj = root.optJSONObject("wobble")
        val wobble = WobbleConfig(
            enabled = wobbleObj?.optBoolean("enabled", false) ?: false,
            intensity = wobbleObj?.optInt("intensity", 4)?.coerceIn(1, 16) ?: 4,
            speed = wobbleObj?.optInt("speed", 6)?.coerceIn(1, 12) ?: 6
        )

        val audioTracks = mutableListOf<AudioTrackData>()
        root.optJSONArray("audioTracks")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val wavUrl = o.optString("wavDataUrl", "")
                if (wavUrl.isBlank()) continue
                val decoded = audioEngine.wavDataUrlToPcm(wavUrl) ?: continue
                val trackColor = try {
                    Color.parseColor(o.optString("color", ""))
                } catch (_: Exception) {
                    AUDIO_TRACK_COLORS[i % AUDIO_TRACK_COLORS.size]
                }
                val track = audioEngine.createTrackFromSamples(
                    name = o.optString("name", "Sound ${i + 1}"),
                    samples = decoded.first,
                    sampleRate = decoded.second,
                    startBeat = o.optDouble("startBeat", 0.0).toFloat(),
                    trackCount = i,
                    trimStartSec = o.optDouble("trimStart", 0.0).toFloat(),
                    trimEndSec = o.optDouble("trimEnd", decoded.first.size.toDouble() / decoded.second).toFloat(),
                    color = trackColor
                )
                track.volume = o.optDouble("volume", 1.0).toFloat().coerceIn(0f, 1f)
                track.muted = o.optBoolean("muted", false)
                track.lane = o.optInt("lane", 0).coerceIn(0, AUDIO_MAX_LANES - 1)
                audioTracks.add(track)
            }
        }

        val framesArr = root.getJSONArray("frames")
        val frames = mutableListOf<FrameData>()
        for (fi in 0 until framesArr.length()) {
            val fo = framesArr.getJSONObject(fi)
            val layersArr = fo.getJSONArray("layers")
            val layers = mutableListOf<LayerData>()
            for (li in 0 until layersArr.length()) {
                val lo = layersArr.getJSONObject(li)
                val bmp = Bitmap.createBitmap(fullW, fullH, Bitmap.Config.ARGB_8888)
                val dataUrl = lo.optString("dataUrl", "")
                if (dataUrl.isNotBlank()) {
                    decodeDataUrlBitmap(dataUrl)?.let { srcBmp ->
                        val c = Canvas(bmp)
                        if (srcPad == STUDIO_PAD && srcBmp.width == fullW && srcBmp.height == fullH) {
                            c.drawBitmap(srcBmp, 0f, 0f, null)
                        } else {
                            // Gracefully align projects imported from HTML (PAD=360) or different pad
                            val offset = (STUDIO_PAD - srcPad).toFloat()
                            c.drawBitmap(srcBmp, offset, offset, null)
                        }
                        srcBmp.recycle()
                    }
                }
                val kf = lo.optJSONObject("kf")?.let { ko ->
                    KeyframeData(
                        tx = ko.optDouble("tx", 0.0).toFloat(),
                        ty = ko.optDouble("ty", 0.0).toFloat(),
                        scale = ko.optDouble("scale", 1.0).toFloat(),
                        rotation = ko.optDouble("rotation", 0.0).toFloat()
                    )
                }
                layers.add(
                    LayerData(
                        id = lo.optString("id", newUid()),
                        name = lo.optString("name", "Layer ${li + 1}"),
                        visible = lo.optBoolean("visible", true),
                        opacity = lo.optDouble("opacity", 1.0).toFloat().coerceIn(0f, 1f),
                        blendMode = BlendModeType.fromJson(lo.optString("blendMode")),
                        alphaLock = lo.optBoolean("alphaLock", false),
                        clippingMask = lo.optBoolean("clippingMask", false),
                        isBlank = lo.optBoolean("isBlank", false),
                        keyframe = kf,
                        bitmap = bmp
                    )
                )
            }
            frames.add(
                FrameData(
                    id = fo.optString("id", newUid()),
                    hold = fo.optInt("hold", 1).coerceIn(1, 24),
                    layers = layers
                )
            )
        }

        return LoadedProjectPayload(
            id = projectId,
            name = projectName,
            width = width,
            height = height,
            fps = fps,
            ranges = ranges,
            paper = paper,
            wobble = wobble,
            gridDivs = gridDivs,
            audioTracks = audioTracks,
            frames = frames
        )
    }

    private fun decodeDataUrlBitmap(dataUrl: String): Bitmap? {
        val comma = dataUrl.indexOf(',')
        val b64 = if (comma >= 0) dataUrl.substring(comma + 1) else dataUrl
        return try {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }
}
