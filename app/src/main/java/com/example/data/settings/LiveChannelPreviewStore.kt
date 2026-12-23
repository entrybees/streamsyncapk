package com.example.data.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.view.TextureView
import androidx.media3.ui.PlayerView
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class LiveChannelSnapshot(
    val channelKey: String,
    val streamUrl: String = "",
    val filePath: String,
    val capturedAtMs: Long
)

/**
 * Passively caches compact 16:9 "last seen on TV" preview frames for live IPTV channels.
 * Captures frames directly from the existing TextureView-backed PlayerView without opening
 * extra IPTV connections or interrupting playback.
 */
object LiveChannelPreviewStore {
    private const val DIR_NAME = "live_channel_previews"
    private const val INDEX_FILE_NAME = "index.json"
    private const val SNAPSHOT_WIDTH = 426
    private const val SNAPSHOT_HEIGHT = 240
    private const val JPEG_QUALITY = 82
    private const val MAX_CACHED_SNAPSHOTS = 64

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val indexLock = Any()

    @Volatile
    private var loadedDirPath: String? = null

    private val _snapshots = MutableStateFlow<Map<String, LiveChannelSnapshot>>(emptyMap())
    val snapshots: StateFlow<Map<String, LiveChannelSnapshot>> = _snapshots.asStateFlow()

    fun ensureLoaded(context: Context) {
        val dir = previewDir(context)
        if (loadedDirPath == dir.absolutePath) return
        ioScope.launch {
            loadFromDisk(dir)
        }
    }

    internal fun loadFromDisk(dir: File) {
        synchronized(indexLock) {
            if (loadedDirPath == dir.absolutePath && _snapshots.value.isNotEmpty()) return
            val parsed = readIndex(dir)
            _snapshots.value = parsed
            loadedDirPath = dir.absolutePath
        }
    }

    /**
     * Grabs a 16:9 snapshot from the active TextureView on the main thread, then validates
     * luminance and saves it atomically on [Dispatchers.IO]. Returns true if a real non-black
     * frame was saved.
     */
    suspend fun captureFromPlayerView(
        context: Context,
        channelKey: String,
        streamUrl: String,
        playerView: PlayerView?
    ): Boolean {
        val cleanKey = channelKey.trim()
        if (cleanKey.isEmpty() || playerView == null) return false

        val bitmap = withContext(Dispatchers.Main.immediate) {
            val textureView = playerView.videoSurfaceView as? TextureView
            if (textureView == null || !textureView.isAvailable || textureView.width <= 0 || textureView.height <= 0) {
                null
            } else {
                runCatching {
                    textureView.getBitmap(SNAPSHOT_WIDTH, SNAPSHOT_HEIGHT)
                }.getOrNull()
            }
        } ?: return false

        return withContext(Dispatchers.IO) {
            try {
                saveBitmapSnapshot(
                    dir = previewDir(context),
                    channelKey = cleanKey,
                    streamUrl = streamUrl.trim(),
                    bitmap = bitmap
                )
            } finally {
                if (!bitmap.isRecycled) {
                    bitmap.recycle()
                }
            }
        }
    }

    /**
     * Non-suspending fire-and-forget capture safe to invoke from DisposableEffect onDispose
     * right before the player view is switched or detached.
     */
    fun captureFromPlayerViewAsync(
        context: Context,
        channelKey: String,
        streamUrl: String,
        playerView: PlayerView?
    ) {
        val cleanKey = channelKey.trim()
        if (cleanKey.isEmpty() || playerView == null) return
        val textureView = playerView.videoSurfaceView as? TextureView ?: return
        if (!textureView.isAvailable || textureView.width <= 0 || textureView.height <= 0) return
        val bitmap = runCatching {
            textureView.getBitmap(SNAPSHOT_WIDTH, SNAPSHOT_HEIGHT)
        }.getOrNull() ?: return
        val dir = previewDir(context)
        val cleanUrl = streamUrl.trim()

        ioScope.launch {
            try {
                saveBitmapSnapshot(
                    dir = dir,
                    channelKey = cleanKey,
                    streamUrl = cleanUrl,
                    bitmap = bitmap
                )
            } finally {
                if (!bitmap.isRecycled) {
                    bitmap.recycle()
                }
            }
        }
    }

    internal fun saveBitmapSnapshot(
        dir: File,
        channelKey: String,
        streamUrl: String = "",
        bitmap: Bitmap,
        capturedAtMs: Long = System.currentTimeMillis()
    ): Boolean {
        val cleanKey = channelKey.trim()
        if (cleanKey.isEmpty()) return false
        if (!isFrameMeaningful(bitmap)) return false

        return runCatching {
            if (!dir.exists()) dir.mkdirs()
            val fileName = "${sha256Prefix(cleanKey)}.jpg"
            val targetFile = File(dir, fileName)
            val tempFile = File(dir, "$fileName.tmp")

            FileOutputStream(tempFile).use { out ->
                val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                if (!ok) {
                    tempFile.delete()
                    return false
                }
                out.flush()
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            synchronized(indexLock) {
                val base = if (loadedDirPath == dir.absolutePath) {
                    _snapshots.value.toMutableMap()
                } else {
                    readIndex(dir).toMutableMap()
                }
                base[cleanKey] = LiveChannelSnapshot(
                    channelKey = cleanKey,
                    streamUrl = streamUrl,
                    filePath = targetFile.absolutePath,
                    capturedAtMs = capturedAtMs
                )
                val pruned = pruneOldSnapshots(dir, base)
                writeIndex(dir, pruned)
                _snapshots.value = pruned
                loadedDirPath = dir.absolutePath
            }
            true
        }.getOrDefault(false)
    }

    /**
     * Rejects pure-black shutter / fade-to-black frames by sampling a grid across the frame.
     */
    internal fun isFrameMeaningful(bitmap: Bitmap): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return false

        val cols = 6
        val rows = 4
        var sumLuma = 0.0
        var minLuma = 255.0
        var maxLuma = 0.0
        var count = 0

        for (r in 1..rows) {
            val y = ((h * r) / (rows + 1)).coerceIn(0, h - 1)
            for (c in 1..cols) {
                val x = ((w * c) / (cols + 1)).coerceIn(0, w - 1)
                val px = bitmap.getPixel(x, y)
                val luma = 0.2126 * AndroidColor.red(px) +
                    0.7152 * AndroidColor.green(px) +
                    0.0722 * AndroidColor.blue(px)
                sumLuma += luma
                if (luma < minLuma) minLuma = luma
                if (luma > maxLuma) maxLuma = luma
                count++
            }
        }
        if (count == 0) return false
        val avgLuma = sumLuma / count
        val contrast = maxLuma - minLuma
        return avgLuma >= 14.0 || contrast >= 24.0
    }

    fun resolveSnapshot(
        snapshots: Map<String, LiveChannelSnapshot>,
        channelKey: String,
        streamUrl: String = ""
    ): LiveChannelSnapshot? {
        snapshots[channelKey]?.takeIf { File(it.filePath).exists() }?.let { return it }
        if (streamUrl.isNotBlank()) {
            snapshots.values.firstOrNull {
                it.streamUrl.isNotBlank() && it.streamUrl == streamUrl && File(it.filePath).exists()
            }?.let { return it }
        }
        return null
    }

    internal fun clearForTests() {
        synchronized(indexLock) {
            _snapshots.value = emptyMap()
            loadedDirPath = null
        }
    }

    private fun previewDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME)

    private fun readIndex(dir: File): Map<String, LiveChannelSnapshot> {
        val indexFile = File(dir, INDEX_FILE_NAME)
        if (!indexFile.exists()) return emptyMap()
        return runCatching {
            val raw = indexFile.readText()
            val arr = JSONArray(raw)
            val result = LinkedHashMap<String, LiveChannelSnapshot>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val key = obj.optString("channelKey").trim()
                val fileName = obj.optString("fileName").trim()
                val capturedAt = obj.optLong("capturedAtMs", 0L)
                val streamUrl = obj.optString("streamUrl", "").trim()
                if (key.isEmpty() || fileName.isEmpty()) continue
                val file = File(dir, fileName)
                if (file.exists() && file.length() > 0L) {
                    result[key] = LiveChannelSnapshot(
                        channelKey = key,
                        streamUrl = streamUrl,
                        filePath = file.absolutePath,
                        capturedAtMs = capturedAt
                    )
                }
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun writeIndex(dir: File, map: Map<String, LiveChannelSnapshot>) {
        runCatching {
            val arr = JSONArray()
            map.values.forEach { snap ->
                arr.put(
                    JSONObject().apply {
                        put("channelKey", snap.channelKey)
                        put("streamUrl", snap.streamUrl)
                        put("fileName", File(snap.filePath).name)
                        put("capturedAtMs", snap.capturedAtMs)
                    }
                )
            }
            val target = File(dir, INDEX_FILE_NAME)
            val tmp = File(dir, "$INDEX_FILE_NAME.tmp")
            tmp.writeText(arr.toString())
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }
    }

    private fun pruneOldSnapshots(
        dir: File,
        map: MutableMap<String, LiveChannelSnapshot>
    ): Map<String, LiveChannelSnapshot> {
        if (map.size <= MAX_CACHED_SNAPSHOTS) return map.toMap()
        val sortedKeys = map.values
            .sortedByDescending { it.capturedAtMs }
            .map { it.channelKey }
        val keep = sortedKeys.take(MAX_CACHED_SNAPSHOTS).toSet()
        val removed = map.keys.filterNot { it in keep }
        removed.forEach { key ->
            val snap = map.remove(key)
            if (snap != null) {
                runCatching { File(snap.filePath).delete() }
            }
        }
        // Clean orphaned jpgs
        val keepFiles = map.values.map { File(it.filePath).name }.toSet()
        dir.listFiles()?.forEach { f ->
            if (f.name.endsWith(".jpg") && f.name !in keepFiles) {
                runCatching { f.delete() }
            }
        }
        return map.toMap()
    }

    private fun sha256Prefix(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }
}
