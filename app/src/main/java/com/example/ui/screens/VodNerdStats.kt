package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.EmeraldSuccess
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Live playback telemetry snapshot collected from Media3 ExoPlayer and BandwidthMeter
 * for the "Stats for Nerds" section inside the VOD Info overlay.
 */
data class VodNerdStats(
    val videoBitrateBps: Long = 0L,
    val videoBitrateIsEstimated: Boolean = false,
    val audioBitrateBps: Long = 0L,
    val resolutionWidth: Int = 0,
    val resolutionHeight: Int = 0,
    val frameRateFps: Float = 0f,
    val videoCodecDetail: String = "",
    val videoDecoderName: String = "",
    val audioCodecDetail: String = "",
    val audioSampleRateHz: Int = 0,
    val audioChannelCount: Int = 0,
    val bufferAheadMs: Long = 0L,
    val droppedFrames: Int = 0,
    val renderedFrames: Int = 0,
    val networkSpeedMbps: Double = 0.0,
    val fileSizeBytes: Long? = null,
    val playbackSpeed: Float = 1.0f
)

private val FILE_SIZE_REGEX = Regex("""(\d+(?:\.\d+)?)\s*(GiB|GB|MiB|MB)""", RegexOption.IGNORE_CASE)
private val CONTENT_RANGE_TOTAL_REGEX = Regex("""bytes\s+\d+-\d+/(\d+)""", RegexOption.IGNORE_CASE)

/**
 * Extracts total stream size in bytes from HTTP response headers (`Content-Range` total
 * takes priority over per-chunk `Content-Length`, and tiny non-media responses < 5 MB are ignored).
 */
internal fun parseContentLengthFromHeaders(headers: Map<*, List<*>?>): Long? {
    if (headers.isEmpty()) return null
    val contentRange = headers.entries
        .firstOrNull { (k, _) -> (k as? String)?.equals("Content-Range", ignoreCase = true) == true }
        ?.value
        ?.firstNotNullOfOrNull { (it as? String)?.takeIf { s -> s.isNotBlank() } }
    if (!contentRange.isNullOrBlank()) {
        val total = CONTENT_RANGE_TOTAL_REGEX.find(contentRange)?.groupValues?.getOrNull(1)?.toLongOrNull()
        if (total != null && total >= 5L * 1024L * 1024L) {
            return total
        }
    }
    val contentLength = headers.entries
        .firstOrNull { (k, _) -> (k as? String)?.equals("Content-Length", ignoreCase = true) == true }
        ?.value
        ?.firstNotNullOfOrNull { (it as? String)?.takeIf { s -> s.isNotBlank() } }
        ?.trim()
        ?.toLongOrNull()
    return contentLength?.takeIf { it >= 5L * 1024L * 1024L }
}

/**
 * Secondary fallback to parse file size (e.g., "18.4 GB" or "950 MB") from a Stremio stream description
 * when a server omits Content-Length/Content-Range headers.
 */
internal fun parseFileSizeBytesFromText(text: String): Long? {
    val match = FILE_SIZE_REGEX.find(text) ?: return null
    val value = match.groupValues.getOrNull(1)?.toDoubleOrNull() ?: return null
    val unit = match.groupValues.getOrNull(2)?.lowercase(Locale.US) ?: return null
    val multiplier = when (unit) {
        "gib" -> 1024.0 * 1024.0 * 1024.0
        "gb" -> 1_000_000_000.0
        "mib" -> 1024.0 * 1024.0
        "mb" -> 1_000_000.0
        else -> return null
    }
    val bytes = (value * multiplier).toLong()
    return bytes.takeIf { it >= 5L * 1024L * 1024L }
}

/**
 * Resolves the best available video bitrate in bits per second.
 * Prefers exact ExoPlayer track bitrate; falls back to container average bitrate
 * calculated from actual file size and media duration for MKV/MP4 progressive streams.
 */
internal fun resolveEffectiveVideoBitrate(
    formatBitrateBps: Long,
    totalContentBytes: Long?,
    durationMs: Long,
    audioBitrateBps: Long
): Pair<Long, Boolean> {
    if (formatBitrateBps > 0L) {
        return formatBitrateBps to false
    }
    if (totalContentBytes != null && totalContentBytes > 0L && durationMs >= 10_000L) {
        val totalBps = ((totalContentBytes.toDouble() * 8.0 * 1000.0) / durationMs.toDouble()).toLong()
        val videoOnly = if (audioBitrateBps in 1L until totalBps) {
            (totalBps - audioBitrateBps).coerceAtLeast(totalBps / 2L)
        } else {
            totalBps
        }
        if (videoOnly > 0L) {
            return videoOnly to true
        }
    }
    return 0L to false
}

internal fun formatBitrate(bps: Long, estimated: Boolean = false): String {
    if (bps <= 0L) return "--"
    val prefix = if (estimated) "~" else ""
    val suffix = if (estimated) " avg" else ""
    return when {
        bps >= 1_000_000L -> String.format(Locale.US, "%s%.2f Mbps%s", prefix, bps / 1_000_000.0, suffix)
        bps >= 1_000L -> String.format(Locale.US, "%s%d kbps%s", prefix, (bps / 1_000.0).roundToInt(), suffix)
        else -> "$prefix$bps bps$suffix"
    }
}

internal fun formatResolutionAndFps(width: Int, height: Int, fps: Float): String {
    val res = if (width > 0 && height > 0) "$width × $height" else "--"
    if (fps <= 0f) return res
    val rounded = fps.roundToInt().toFloat()
    val fpsStr = if (abs(fps - rounded) < 0.005f) {
        String.format(Locale.US, "%d fps", rounded.toInt())
    } else {
        String.format(Locale.US, "%.2f fps", fps)
    }
    return if (res == "--") fpsStr else "$res @ $fpsStr"
}

internal fun formatBufferAhead(bufferAheadMs: Long): String {
    val safeSec = (bufferAheadMs.coerceAtLeast(0L) / 1000.0)
    return if (safeSec >= 60.0) {
        val mins = (safeSec / 60.0).toInt()
        val remSec = (safeSec % 60.0).roundToInt()
        "+${mins}m ${remSec}s"
    } else {
        String.format(Locale.US, "+%.1f s", safeSec)
    }
}

internal fun formatNetworkSpeedMbps(speedMbps: Double): String {
    if (speedMbps <= 0.0) return "--"
    return if (speedMbps >= 100.0) {
        String.format(Locale.US, "%.0f Mbps", speedMbps)
    } else {
        String.format(Locale.US, "%.1f Mbps", speedMbps)
    }
}

internal fun formatFileSizeBytes(bytes: Long?): String {
    if (bytes == null || bytes <= 0L) return "--"
    val gb = bytes / 1_073_741_824.0
    return if (gb >= 1.0) {
        String.format(Locale.US, "%.2f GB", gb)
    } else {
        val mb = bytes / 1_048_576.0
        String.format(Locale.US, "%.0f MB", mb)
    }
}

internal fun formatDecoderLabel(decoderName: String): String {
    val clean = decoderName.trim()
    if (clean.isEmpty()) return ""
    val lower = clean.lowercase(Locale.US)
    val isSoftware = lower.contains("c2.android.") ||
        lower.contains("omx.google.") ||
        lower.contains(".sw.") ||
        lower.contains("ffmpeg")
    val prefix = if (isSoftware) "SW" else "HW"
    val compactName = clean.removeSuffix(".decoder")
    return "$prefix • $compactName"
}

internal fun formatAudioStatsLine(stats: VodNerdStats): String {
    val parts = mutableListOf<String>()
    if (stats.audioCodecDetail.isNotBlank()) parts += stats.audioCodecDetail
    val channels = when {
        stats.audioChannelCount >= 8 -> "7.1"
        stats.audioChannelCount >= 6 -> "5.1"
        stats.audioChannelCount == 2 -> "2.0"
        stats.audioChannelCount == 1 -> "1.0"
        else -> null
    }
    if (channels != null && parts.none { it.contains(channels) }) {
        parts += channels
    }
    if (stats.audioSampleRateHz > 0) {
        val khz = stats.audioSampleRateHz / 1000.0
        val khzStr = if (abs(khz - khz.roundToInt()) < 0.05) {
            "${khz.roundToInt()} kHz"
        } else {
            String.format(Locale.US, "%.1f kHz", khz)
        }
        parts += khzStr
    }
    if (stats.audioBitrateBps > 0L) {
        parts += formatBitrate(stats.audioBitrateBps)
    }
    return parts.joinToString(" • ").ifBlank { "--" }
}

internal fun formatDroppedFramesLine(droppedFrames: Int, renderedFrames: Int): String {
    val safeDropped = droppedFrames.coerceAtLeast(0)
    val total = safeDropped + renderedFrames.coerceAtLeast(0)
    if (total <= 0) return "$safeDropped"
    val pct = (safeDropped.toDouble() * 100.0) / total.toDouble()
    return if (safeDropped == 0) {
        "0 / $total (0.0%)"
    } else {
        String.format(Locale.US, "%d / %d (%.1f%%)", safeDropped, total, pct)
    }
}

/**
 * Translucent, couch-readable "Stats for Nerds" grid shown inside [VodPlayerInfoPanel].
 */
@Composable
fun VodNerdStatsCard(
    stats: VodNerdStats,
    modifier: Modifier = Modifier
) {
    val bufferColor = when {
        stats.bufferAheadMs >= 8_000L -> EmeraldSuccess
        stats.bufferAheadMs >= 2_500L -> BroadcastAmber
        else -> Color(0xFFFF7A7A)
    }
    val droppedTotal = stats.droppedFrames + stats.renderedFrames
    val dropRatio = if (droppedTotal > 0) stats.droppedFrames.toFloat() / droppedTotal.toFloat() else 0f
    val droppedColor = when {
        stats.droppedFrames == 0 || dropRatio < 0.01f -> EmeraldSuccess
        dropRatio < 0.04f -> BroadcastAmber
        else -> Color(0xFFFF7A7A)
    }

    Surface(
        color = Color.White.copy(alpha = 0.06f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("player_nerd_stats_section")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(CinemaCyan)
                )
                Text(
                    text = "STATS FOR NERDS",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.0.sp,
                        fontSize = 11.sp
                    ),
                    color = CinemaCyan
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                NerdStatCell(
                    label = "VIDEO BITRATE",
                    value = formatBitrate(stats.videoBitrateBps, stats.videoBitrateIsEstimated),
                    valueColor = Color.White,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nerd_stat_video_bitrate")
                )
                NerdStatCell(
                    label = "RESOLUTION & FPS",
                    value = formatResolutionAndFps(
                        stats.resolutionWidth,
                        stats.resolutionHeight,
                        stats.frameRateFps
                    ),
                    valueColor = Color.White,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nerd_stat_resolution")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                NerdStatCell(
                    label = "VIDEO CODEC",
                    value = stats.videoCodecDetail.ifBlank { "--" },
                    secondaryValue = formatDecoderLabel(stats.videoDecoderName),
                    valueColor = Color.White,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nerd_stat_video_codec")
                )
                NerdStatCell(
                    label = "AUDIO STREAM",
                    value = formatAudioStatsLine(stats),
                    valueColor = Color.White,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nerd_stat_audio")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                NerdStatCell(
                    label = "BUFFER HEALTH",
                    value = formatBufferAhead(stats.bufferAheadMs),
                    valueColor = bufferColor,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nerd_stat_buffer")
                )
                NerdStatCell(
                    label = "DROPPED FRAMES",
                    value = formatDroppedFramesLine(stats.droppedFrames, stats.renderedFrames),
                    valueColor = droppedColor,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nerd_stat_dropped_frames")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                NerdStatCell(
                    label = "NETWORK SPEED",
                    value = formatNetworkSpeedMbps(stats.networkSpeedMbps),
                    valueColor = CinemaCyan,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nerd_stat_network_speed")
                )
                NerdStatCell(
                    label = if (stats.fileSizeBytes != null) "STREAM SIZE" else "PLAYBACK SPEED",
                    value = if (stats.fileSizeBytes != null) {
                        formatFileSizeBytes(stats.fileSizeBytes)
                    } else {
                        String.format(Locale.US, "%.2gx", stats.playbackSpeed)
                    },
                    valueColor = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nerd_stat_file_size")
                )
            }
        }
    }
}

@Composable
private fun NerdStatCell(
    label: String,
    value: String,
    valueColor: Color,
    secondaryValue: String = "",
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp
            ),
            color = Color.White.copy(alpha = 0.56f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.5.sp
            ),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (secondaryValue.isNotBlank()) {
            Text(
                text = secondaryValue,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                ),
                color = Color.White.copy(alpha = 0.58f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
