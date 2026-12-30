package com.example.ui.playback

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Pure, testable MPEG-TS (188-byte packet) rolling segmenter for Live TV Timeshift.
 *
 * - Synchronizes cleanly to MPEG-TS `0x47` packet boundaries.
 * - Caches the latest PAT (PID `0x0000`) and PMT (PID parsed from PAT) packets and prepends
 *   them at the start of every emitted `.ts` segment so Media3's `HlsMediaSource` can seek
 *   cleanly to any segment in the rolling buffer.
 * - Computes accurate segment durations from 90 kHz MPEG-TS PCR timestamps (falling back to
 *   PTS or monotonic wall-clock deltas) so server-side initial bursts never distort `#EXTINF`.
 */
internal class MpegTsTimeshiftSegmenter(
    private val outputDir: File,
    private val firstSegmentTargetMs: Long = 1_200L,
    private val normalSegmentTargetMs: Long = 2_400L,
    private val maxSegmentDurationMs: Long = 5_000L,
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() },
    private val onSegmentReady: (SegmentMeta) -> Unit
) {
    data class SegmentMeta(
        val sequence: Long,
        val fileName: String,
        val file: File,
        val durationMs: Long,
        val sizeBytes: Long,
        val hasDiscontinuityBefore: Boolean = false
    )

    private val syncBuffer = ByteArray(TS_PACKET_SIZE * 4)
    private var syncLen = 0
    private var synced = false
    private var hasEverSynced = false

    private var cachedPatPacket: ByteArray? = null
    private var pmtPid: Int = -1
    private var cachedPmtPacket: ByteArray? = null

    private var nextSequence = 0L
    private var currentFile: File? = null
    private var currentOut: FileOutputStream? = null
    private var currentBytes = 0L
    private var currentSegmentHasDiscontinuity = false
    private var pendingDiscontinuityOnNextSegment = false
    private var segmentStartWallMs = 0L
    private var segmentStartPcr90k: Long? = null
    private var segmentLastPcr90k: Long? = null
    private var segmentStartPts90k: Long? = null
    private var segmentLastPts90k: Long? = null
    private var lastObservedPcr90k: Long? = null
    private var packetScratch = ByteArray(TS_PACKET_SIZE)

    fun feed(data: ByteArray, length: Int = data.size) {
        if (length <= 0) return
        var offset = 0
        while (offset < length) {
            if (!synced) {
                val toCopy = minOf(length - offset, syncBuffer.size - syncLen)
                System.arraycopy(data, offset, syncBuffer, syncLen, toCopy)
                syncLen += toCopy
                offset += toCopy

                val syncOffset = findTsSyncOffset(syncBuffer, syncLen)
                if (syncOffset >= 0) {
                    if (hasEverSynced && (nextSequence > 0L || currentBytes >= MIN_SEGMENT_BYTES)) {
                        pendingDiscontinuityOnNextSegment = true
                    }
                    synced = true
                    hasEverSynced = true
                    val remaining = syncLen - syncOffset
                    if (syncOffset > 0 && remaining > 0) {
                        System.arraycopy(syncBuffer, syncOffset, syncBuffer, 0, remaining)
                    }
                    syncLen = remaining
                    drainAlignedFromSyncBuffer()
                } else if (syncLen >= TS_PACKET_SIZE * 2) {
                    // Keep trailing tail in case sync starts near end of buffer
                    val keep = TS_PACKET_SIZE * 2 - 1
                    System.arraycopy(syncBuffer, syncLen - keep, syncBuffer, 0, keep)
                    syncLen = keep
                }
            } else {
                // If we have buffered partial packet bytes, complete one 188-byte packet first
                if (syncLen > 0) {
                    val needed = TS_PACKET_SIZE - syncLen
                    val toCopy = minOf(needed, length - offset)
                    System.arraycopy(data, offset, syncBuffer, syncLen, toCopy)
                    syncLen += toCopy
                    offset += toCopy
                    if (syncLen == TS_PACKET_SIZE) {
                        if ((syncBuffer[0].toInt() and 0xFF) == TS_SYNC_BYTE) {
                            processPacket(syncBuffer, 0)
                            syncLen = 0
                        } else {
                            synced = false
                        }
                    }
                } else {
                    // Fast path: process full 188-byte packets directly from input buffer
                    while (offset + TS_PACKET_SIZE <= length) {
                        if ((data[offset].toInt() and 0xFF) == TS_SYNC_BYTE) {
                            processPacket(data, offset)
                            offset += TS_PACKET_SIZE
                        } else {
                            synced = false
                            break
                        }
                    }
                    if (synced && offset < length) {
                        val rem = length - offset
                        System.arraycopy(data, offset, syncBuffer, 0, rem)
                        syncLen = rem
                        offset = length
                    }
                }
            }
        }
    }

    fun close() {
        runCatching { currentOut?.flush() }
        runCatching { currentOut?.close() }
        currentOut = null
        currentFile?.let { file ->
            // Remove incomplete trailing file on shutdown
            if (file.exists()) runCatching { file.delete() }
        }
        currentFile = null
    }

    private fun drainAlignedFromSyncBuffer() {
        var pos = 0
        while (pos + TS_PACKET_SIZE <= syncLen) {
            if ((syncBuffer[pos].toInt() and 0xFF) == TS_SYNC_BYTE) {
                processPacket(syncBuffer, pos)
                pos += TS_PACKET_SIZE
            } else {
                synced = false
                break
            }
        }
        val rem = syncLen - pos
        if (pos > 0 && rem > 0) {
            System.arraycopy(syncBuffer, pos, syncBuffer, 0, rem)
        }
        syncLen = rem
    }

    private fun processPacket(buf: ByteArray, offset: Int) {
        val b1 = buf[offset + 1].toInt() and 0xFF
        val b2 = buf[offset + 2].toInt() and 0xFF
        val b3 = buf[offset + 3].toInt() and 0xFF

        val pid = ((b1 and 0x1F) shl 8) or b2
        val payloadUnitStart = (b1 and 0x40) != 0
        val adaptationControl = (b3 and 0x30) ushr 4
        val hasAdaptation = adaptationControl == 2 || adaptationControl == 3
        val hasPayload = adaptationControl == 1 || adaptationControl == 3

        var randomAccess = false
        var pcr90k: Long? = null
        var payloadOffset = offset + 4

        if (hasAdaptation) {
            val adaptLen = buf[offset + 4].toInt() and 0xFF
            if (adaptLen > 0 && offset + 5 < offset + TS_PACKET_SIZE) {
                val flags = buf[offset + 5].toInt() and 0xFF
                randomAccess = (flags and 0x40) != 0
                val hasPcr = (flags and 0x10) != 0
                if (hasPcr && adaptLen >= 7 && offset + 11 < offset + TS_PACKET_SIZE) {
                    pcr90k = parsePcrBase90k(buf, offset + 6)
                }
            }
            payloadOffset = offset + 5 + adaptLen
        }

        // Cache PAT and extract PMT PID
        if (pid == 0 && hasPayload && payloadUnitStart) {
            cachedPatPacket = buf.copyOfRange(offset, offset + TS_PACKET_SIZE)
            val parsedPmtPid = extractPmtPidFromPat(buf, offset, payloadOffset)
            if (parsedPmtPid in 1..0x1FFE) {
                pmtPid = parsedPmtPid
            }
        } else if (pid == pmtPid && pmtPid > 0 && hasPayload && payloadUnitStart) {
            cachedPmtPacket = buf.copyOfRange(offset, offset + TS_PACKET_SIZE)
        }

        // Parse PTS and inspect video PES start for H.264/HEVC keyframe NALs when RAI flag is absent
        var pts90k: Long? = null
        var isVideoKeyframe = randomAccess
        if (hasPayload && payloadUnitStart && pid != 0 && pid != pmtPid &&
            payloadOffset + 14 <= offset + TS_PACKET_SIZE
        ) {
            pts90k = parsePesPts90k(buf, payloadOffset)
            if (!isVideoKeyframe) {
                isVideoKeyframe = detectVideoKeyframeBoundary(buf, payloadOffset, offset + TS_PACKET_SIZE)
            }
        }

        // Detect sudden PCR clock jumps (commercial splices / encoder resets) so ExoPlayer gets an
        // explicit HLS #EXT-X-DISCONTINUITY instead of stalling on mismatched timestamps.
        val prevPcr = lastObservedPcr90k
        val hasPcrDiscontinuity = pcr90k != null && prevPcr != null && isClockDiscontinuity(prevPcr, pcr90k)
        if (hasPcrDiscontinuity) {
            if (currentOut != null && currentBytes >= MIN_SEGMENT_BYTES) {
                finalizeCurrentSegment()
            }
            if (nextSequence > 0L) {
                pendingDiscontinuityOnNextSegment = true
            }
        } else if (currentOut != null && shouldCutSegment(pid, isVideoKeyframe, payloadUnitStart)) {
            finalizeCurrentSegment()
        }

        // Open new segment lazily, prepending cached PAT + PMT so every segment is independently seekable
        if (currentOut == null) {
            openNewSegment(skipPat = (pid == 0), skipPmt = (pid == pmtPid))
        }

        // Update segment clocks
        if (pcr90k != null) {
            if (segmentStartPcr90k == null) segmentStartPcr90k = pcr90k
            segmentLastPcr90k = pcr90k
            lastObservedPcr90k = pcr90k
        }
        if (pts90k != null) {
            if (segmentStartPts90k == null) segmentStartPts90k = pts90k
            segmentLastPts90k = pts90k
        }

        currentOut?.write(buf, offset, TS_PACKET_SIZE)
        currentBytes += TS_PACKET_SIZE
    }

    private fun shouldCutSegment(pid: Int, isKeyframeBoundary: Boolean, payloadUnitStart: Boolean): Boolean {
        if (currentBytes < MIN_SEGMENT_BYTES) return false
        val targetMs = if (nextSequence == 0L) firstSegmentTargetMs else normalSegmentTargetMs
        val elapsedMs = estimateCurrentSegmentDurationMs()
        if (elapsedMs < targetMs) return false
        // Strongly prefer cutting on a real video keyframe or PAT; only fall back to generic PES
        // start if a channel has long GOPs without explicit keyframe markers.
        val isCleanBoundary = isKeyframeBoundary ||
            pid == 0 ||
            (payloadUnitStart && elapsedMs >= targetMs + 1_200L)
        return isCleanBoundary || elapsedMs >= maxSegmentDurationMs
    }

    private fun estimateCurrentSegmentDurationMs(): Long {
        val pcrDeltaMs = compute90kDeltaMs(segmentStartPcr90k, segmentLastPcr90k)
        if (pcrDeltaMs != null && pcrDeltaMs in 100L..15_000L) {
            return pcrDeltaMs
        }
        val ptsDeltaMs = compute90kDeltaMs(segmentStartPts90k, segmentLastPts90k)
        if (ptsDeltaMs != null && ptsDeltaMs in 100L..15_000L) {
            return ptsDeltaMs
        }
        return (nowMsProvider() - segmentStartWallMs).coerceAtLeast(0L)
    }

    private fun openNewSegment(skipPat: Boolean, skipPmt: Boolean) {
        if (!outputDir.exists()) outputDir.mkdirs()
        val seq = nextSequence
        val fileName = "seg_$seq.ts"
        val tempFile = File(outputDir, "$fileName.tmp")
        val out = FileOutputStream(tempFile)
        currentFile = tempFile
        currentOut = out
        currentBytes = 0L
        currentSegmentHasDiscontinuity = pendingDiscontinuityOnNextSegment && seq > 0L
        pendingDiscontinuityOnNextSegment = false
        segmentStartWallMs = nowMsProvider()
        segmentStartPcr90k = null
        segmentLastPcr90k = null
        segmentStartPts90k = null
        segmentLastPts90k = null

        // Prepend cached PAT & PMT so every .ts chunk can be decoded standalone after any seek
        if (!skipPat) {
            cachedPatPacket?.let { pat ->
                out.write(pat)
                currentBytes += TS_PACKET_SIZE
            }
        }
        if (!skipPmt) {
            cachedPmtPacket?.let { pmt ->
                out.write(pmt)
                currentBytes += TS_PACKET_SIZE
            }
        }
    }

    private fun finalizeCurrentSegment() {
        val out = currentOut ?: return
        val tempFile = currentFile ?: return
        val seq = nextSequence
        val durationMs = estimateCurrentSegmentDurationMs().coerceIn(500L, 12_000L)
        val sizeBytes = currentBytes
        val hadDiscontinuity = currentSegmentHasDiscontinuity

        runCatching { out.flush() }
        runCatching { out.close() }
        currentOut = null
        currentFile = null
        currentBytes = 0L
        currentSegmentHasDiscontinuity = false

        val finalName = "seg_$seq.ts"
        val finalFile = File(outputDir, finalName)
        val published = if (tempFile.renameTo(finalFile)) finalFile else tempFile
        nextSequence++

        onSegmentReady(
            SegmentMeta(
                sequence = seq,
                fileName = published.name,
                file = published,
                durationMs = durationMs,
                sizeBytes = sizeBytes,
                hasDiscontinuityBefore = hadDiscontinuity
            )
        )
    }

    companion object {
        const val TS_PACKET_SIZE = 188
        const val TS_SYNC_BYTE = 0x47
        private const val MIN_SEGMENT_BYTES = 188L * 64L // ~12 KB minimum sanity threshold
        private const val CLOCK_90K_MODULO = 1L shl 33

        /**
         * Finds the first offset where MPEG-TS `0x47` sync bytes align cleanly across packets.
         */
        fun findTsSyncOffset(buffer: ByteArray, length: Int): Int {
            if (length < TS_PACKET_SIZE) return -1
            val limit = minOf(length - 1, TS_PACKET_SIZE * 2)
            for (i in 0..limit) {
                if ((buffer[i].toInt() and 0xFF) != TS_SYNC_BYTE) continue
                val second = i + TS_PACKET_SIZE
                val third = i + TS_PACKET_SIZE * 2
                if (third < length) {
                    if ((buffer[second].toInt() and 0xFF) == TS_SYNC_BYTE &&
                        (buffer[third].toInt() and 0xFF) == TS_SYNC_BYTE
                    ) {
                        return i
                    }
                } else if (second < length) {
                    if ((buffer[second].toInt() and 0xFF) == TS_SYNC_BYTE) {
                        return i
                    }
                } else if (i == 0 && length >= TS_PACKET_SIZE) {
                    return 0
                }
            }
            return -1
        }

        fun looksLikeMpegTs(buffer: ByteArray, length: Int): Boolean {
            return findTsSyncOffset(buffer, length) >= 0
        }

        fun parsePcrBase90k(buf: ByteArray, offset: Int): Long {
            val b0 = buf[offset].toLong() and 0xFFL
            val b1 = buf[offset + 1].toLong() and 0xFFL
            val b2 = buf[offset + 2].toLong() and 0xFFL
            val b3 = buf[offset + 3].toLong() and 0xFFL
            val b4 = buf[offset + 4].toLong() and 0xFFL
            return (b0 shl 25) or (b1 shl 17) or (b2 shl 9) or (b3 shl 1) or ((b4 and 0x80L) ushr 7)
        }

        fun parsePesPts90k(buf: ByteArray, pesOffset: Int): Long? {
            if (buf[pesOffset].toInt() != 0 || buf[pesOffset + 1].toInt() != 0 || buf[pesOffset + 2].toInt() != 1) {
                return null
            }
            val ptsDtsFlags = (buf[pesOffset + 7].toInt() and 0xC0) ushr 6
            if (ptsDtsFlags != 2 && ptsDtsFlags != 3) return null
            val headerLen = buf[pesOffset + 8].toInt() and 0xFF
            if (headerLen < 5) return null
            val p = pesOffset + 9
            val b0 = buf[p].toLong() and 0x0EL
            val b1 = buf[p + 1].toLong() and 0xFFL
            val b2 = buf[p + 2].toLong() and 0xFEL
            val b3 = buf[p + 3].toLong() and 0xFFL
            val b4 = buf[p + 4].toLong() and 0xFEL
            return (b0 shl 29) or (b1 shl 22) or (b2 shl 14) or (b3 shl 7) or (b4 ushr 1)
        }

        fun extractPmtPidFromPat(buf: ByteArray, packetOffset: Int, payloadOffset: Int): Int {
            val packetEnd = packetOffset + TS_PACKET_SIZE
            if (payloadOffset >= packetEnd) return -1
            val pointerField = buf[payloadOffset].toInt() and 0xFF
            val tableStart = payloadOffset + 1 + pointerField
            if (tableStart + 12 > packetEnd) return -1
            val tableId = buf[tableStart].toInt() and 0xFF
            if (tableId != 0x00) return -1
            val sectionLen = ((buf[tableStart + 1].toInt() and 0x0F) shl 8) or
                (buf[tableStart + 2].toInt() and 0xFF)
            val entriesStart = tableStart + 8
            val entriesEnd = minOf(tableStart + 3 + sectionLen - 4, packetEnd)
            var idx = entriesStart
            while (idx + 4 <= entriesEnd) {
                val programNum = ((buf[idx].toInt() and 0xFF) shl 8) or (buf[idx + 1].toInt() and 0xFF)
                val pid = ((buf[idx + 2].toInt() and 0x1F) shl 8) or (buf[idx + 3].toInt() and 0xFF)
                if (programNum != 0 && pid in 1..0x1FFE) {
                    return pid
                }
                idx += 4
            }
            return -1
        }

        fun compute90kDeltaMs(start90k: Long?, end90k: Long?): Long? {
            if (start90k == null || end90k == null) return null
            val diff = if (end90k >= start90k) {
                end90k - start90k
            } else {
                // Handle 33-bit PCR wraparound
                (CLOCK_90K_MODULO - start90k) + end90k
            }
            if (diff > 90_000L * 30L) return null // Guard against clock discontinuity / channel splice
            return diff / 90L
        }

        /**
         * Returns true when consecutive monotonic 90 kHz PCR timestamps indicate a genuine stream
         * splice or clock reset (jumping forward > 4s or backward > 500ms after accounting for
         * normal 33-bit PCR wraparound).
         */
        fun isClockDiscontinuity(prev90k: Long, curr90k: Long): Boolean {
            val forwardDiff = if (curr90k >= prev90k) {
                curr90k - prev90k
            } else {
                (CLOCK_90K_MODULO - prev90k) + curr90k
            }
            // Normal forward progression (0..4s) or tiny backward jitter (<= 500ms) is continuous
            val maxNormalForward = 90_000L * 4L
            val maxNormalBackward = 90_000L / 2L
            if (forwardDiff <= maxNormalForward) return false
            if (forwardDiff >= CLOCK_90K_MODULO - maxNormalBackward) return false
            return true
        }

        /**
         * Lightweight scan of a video PES start packet (`00 00 01 E0..EF`) for H.264 IDR/SPS or
         * H.265/HEVC IRAP/VPS NAL start codes so segments still align cleanly on keyframes even
         * when an IPTV encoder omits the MPEG-TS `random_access_indicator` flag.
         */
        fun detectVideoKeyframeBoundary(buf: ByteArray, pesOffset: Int, packetEnd: Int): Boolean {
            if (pesOffset + 9 >= packetEnd) return false
            if (buf[pesOffset].toInt() != 0 || buf[pesOffset + 1].toInt() != 0 || buf[pesOffset + 2].toInt() != 1) {
                return false
            }
            val streamId = buf[pesOffset + 3].toInt() and 0xFF
            if (streamId !in 0xE0..0xEF) return false
            val pesHeaderDataLen = buf[pesOffset + 8].toInt() and 0xFF
            val esStart = pesOffset + 9 + pesHeaderDataLen
            if (esStart + 4 >= packetEnd) return false

            var i = esStart
            while (i + 3 < packetEnd) {
                if (buf[i].toInt() == 0 && buf[i + 1].toInt() == 0) {
                    val nalOffset = when {
                        buf[i + 2].toInt() == 1 -> i + 3
                        i + 4 < packetEnd && buf[i + 2].toInt() == 0 && buf[i + 3].toInt() == 1 -> i + 4
                        else -> -1
                    }
                    if (nalOffset in (esStart + 3) until packetEnd) {
                        val nalHeader = buf[nalOffset].toInt() and 0xFF
                        val avcNalType = nalHeader and 0x1F
                        // H.264 IDR slice (5) or SPS (7)
                        if (avcNalType == 5 || avcNalType == 7) return true
                        // H.265/HEVC IRAP (BLA/IDR/CRA = 16..21) or VPS/SPS (32..33) when forbidden_zero_bit == 0
                        if ((nalHeader and 0x80) == 0 && nalOffset + 1 < packetEnd) {
                            val hevcNalType = (nalHeader ushr 1) and 0x3F
                            val layerIdLow = buf[nalOffset + 1].toInt() and 0x07
                            if (layerIdLow > 0 && (hevcNalType in 19..21 || hevcNalType == 32 || hevcNalType == 33)) {
                                return true
                            }
                        }
                        i = nalOffset + 1
                        continue
                    }
                }
                i++
            }
            return false
        }
    }
}
