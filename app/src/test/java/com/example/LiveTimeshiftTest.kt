package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.media3.ui.AspectRatioFrameLayout
import com.example.data.model.IptvChannel
import com.example.ui.components.LocalIsTv
import com.example.ui.playback.LiveTimeshiftProxy
import com.example.ui.playback.LiveTimeshiftUiState
import com.example.ui.playback.MpegTsTimeshiftSegmenter
import com.example.ui.playback.TimeshiftStallWatchdog
import com.example.ui.screens.LiveTvPlayerHudOverlay
import com.example.ui.screens.formatTimeshiftClock
import com.example.ui.theme.StreamSyncTheme
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.nio.file.Files
import java.util.concurrent.Executors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LiveTimeshiftTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun segmenter_syncsExtractsPmtAndPrependsPatPmtWithPcrDuration() {
        val tempDir = Files.createTempDirectory("ts_seg_test").toFile()
        try {
            val emitted = mutableListOf<MpegTsTimeshiftSegmenter.SegmentMeta>()
            val segmenter = MpegTsTimeshiftSegmenter(
                outputDir = tempDir,
                firstSegmentTargetMs = 1_000L,
                normalSegmentTargetMs = 2_000L,
                maxSegmentDurationMs = 3_500L,
                onSegmentReady = { emitted.add(it) }
            )

            val streamBytes = ByteArrayOutputStream().apply {
                // Leading noise bytes to verify 0x47 sync recovery
                write(byteArrayOf(0x11, 0x22, 0x33, 0x44))
                // PAT pointing to PMT PID 0x0100
                write(buildPatPacket(pmtPid = 0x0100))
                write(buildPmtPacket(pmtPid = 0x0100))
                // 80 video packets spanning PCR 0ms -> 1500ms
                for (i in 0 until 80) {
                    write(
                        buildVideoPacket(
                            pid = 0x0101,
                            pcr90k = i * 1_800L, // 20ms per packet -> 1,580ms
                            randomAccess = (i == 0)
                        )
                    )
                }
                // Keyframe triggers cut for segment 0, starts segment 1 (with cached PAT/PMT prepended!)
                write(buildVideoPacket(pid = 0x0101, pcr90k = 80 * 1_800L, randomAccess = true))
                for (i in 81 until 210) {
                    write(buildVideoPacket(pid = 0x0101, pcr90k = i * 1_800L, randomAccess = false))
                }
                // Another keyframe triggers cut for segment 1
                write(buildVideoPacket(pid = 0x0101, pcr90k = 210 * 1_800L, randomAccess = true))
            }.toByteArray()

            segmenter.feed(streamBytes)
            segmenter.close()

            assertTrue("Expected at least 2 segments, got ${emitted.size}", emitted.size >= 2)
            assertTrue("Seg 0 duration should be ~1.5s, was ${emitted[0].durationMs}", emitted[0].durationMs in 1_000L..2_000L)
            assertTrue("Seg 1 duration should be ~2.5s, was ${emitted[1].durationMs}", emitted[1].durationMs in 2_000L..3_200L)

            // Verify segment 1 starts with prepended PAT (PID 0) and PMT (PID 0x0100)
            val seg1Bytes = emitted[1].file.readBytes()
            assertEquals(0x47, seg1Bytes[0].toInt() and 0xFF)
            val firstPid = ((seg1Bytes[1].toInt() and 0x1F) shl 8) or (seg1Bytes[2].toInt() and 0xFF)
            val secondPid = ((seg1Bytes[188 + 1].toInt() and 0x1F) shl 8) or (seg1Bytes[188 + 2].toInt() and 0xFF)
            assertEquals("Segment 1 must start with cached PAT (PID 0)", 0, firstPid)
            assertEquals("Segment 1 must follow PAT with cached PMT", 0x0100, secondPid)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun storageBudget_protectsFireTvFreeSpaceAndRejectsLowStorage() {
        val twoHundredMb = LiveTimeshiftProxy.MIN_FREE_STORAGE_BYTES
        // Below 200 MB floor -> 0 budget
        assertEquals(0L, LiveTimeshiftProxy.computeEffectiveByteBudget(10, twoHundredMb - 1024L))
        // Only 210 MB free -> 10 MB headroom (below 24 MB minimum usable)
        assertTrue(
            LiveTimeshiftProxy.computeEffectiveByteBudget(10, twoHundredMb + 10L * 1024 * 1024) <
                LiveTimeshiftProxy.MIN_USABLE_BUDGET_BYTES
        )
        // 1 GB free with 10 min setting -> capped at 300 MB
        assertEquals(
            300L * 1024 * 1024,
            LiveTimeshiftProxy.computeEffectiveByteBudget(10, 1024L * 1024 * 1024)
        )
        // Off (0 min) -> 0 budget
        assertEquals(0L, LiveTimeshiftProxy.computeEffectiveByteBudget(0, 4L * 1024 * 1024 * 1024))
    }

    @Test
    fun hlsPlaylistHelpers_parseLiveAndRejectEncryptedOrVod() {
        val master = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=1200000
            low/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=4800000
            hd/index.m3u8
        """.trimIndent()
        assertEquals(
            "http://iptv.example.com/live/hd/index.m3u8",
            LiveTimeshiftProxy.pickBestHlsVariantUrl("http://iptv.example.com/live/master.m3u8", master)
        )

        val liveMedia = """
            #EXTM3U
            #EXT-X-TARGETDURATION:4
            #EXT-X-MEDIA-SEQUENCE:10
            #EXTINF:3.200,
            chunk_10.ts
            #EXTINF:3.100,
            chunk_11.ts
        """.trimIndent()
        assertTrue(LiveTimeshiftProxy.isSupportedLiveTsHlsPlaylist(liveMedia))
        val parsed = LiveTimeshiftProxy.parseMediaHlsPlaylist("http://iptv.example.com/live/hd/index.m3u8", liveMedia)
        assertEquals(4_000L, parsed.targetDurationMs)
        assertEquals(2, parsed.segments.size)
        assertEquals("http://iptv.example.com/live/hd/chunk_10.ts", parsed.segments[0].url)
        assertEquals(3_200L, parsed.segments[0].durationMs)

        // Encrypted, fMP4, and VOD playlists must return false so ExoPlayer handles them directly
        assertFalse(LiveTimeshiftProxy.isSupportedLiveTsHlsPlaylist("$liveMedia\n#EXT-X-ENDLIST"))
        assertFalse(LiveTimeshiftProxy.isSupportedLiveTsHlsPlaylist("#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"k.key\"\n"))
        assertFalse(LiveTimeshiftProxy.isSupportedLiveTsHlsPlaylist("#EXTM3U\n#EXT-X-MAP:URI=\"init.mp4\"\n"))
    }

    @Test
    fun proxy_endToEndStreamsLocalMpegTsAndCleansDiskOnStop() {
        val cacheRoot = Files.createTempDirectory("ts_proxy_e2e").toFile()
        val upstreamServer = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val serverExec = Executors.newSingleThreadExecutor()
        val proxy = LiveTimeshiftProxy(
            cacheRootDir = cacheRoot,
            maxMinutes = 5,
            availableStorageBytesProvider = { 2L * 1024 * 1024 * 1024 }
        )

        try {
            val payload = ByteArrayOutputStream().apply {
                write(buildPatPacket(pmtPid = 0x0100))
                write(buildPmtPacket(pmtPid = 0x0100))
                for (i in 0 until 95) {
                    write(buildVideoPacket(pid = 0x0101, pcr90k = i * 1_800L, randomAccess = (i == 0 || i == 80)))
                }
                for (i in 95 until 220) {
                    write(buildVideoPacket(pid = 0x0101, pcr90k = i * 1_800L, randomAccess = (i == 215)))
                }
            }.toByteArray()

            serverExec.execute {
                runCatching {
                    upstreamServer.accept().use { client ->
                        // Consume request headers
                        val br = client.getInputStream().bufferedReader()
                        while (true) {
                            val line = br.readLine()
                            if (line.isNullOrEmpty()) break
                        }
                        val out = client.getOutputStream()
                        out.write("HTTP/1.1 200 OK\r\nContent-Type: video/mp2t\r\nConnection: close\r\n\r\n".toByteArray())
                        out.write(payload)
                        out.flush()
                        // Hold stream open briefly while proxy serves clients
                        Thread.sleep(1_000L)
                    }
                }
            }

            val upstreamUrl = "http://127.0.0.1:${upstreamServer.localPort}/live/channel1.ts"
            val result = proxy.start(upstreamUrl, readyTimeoutMs = 5_000L)
            assertTrue("Expected Ready result, got $result", result is LiveTimeshiftProxy.StartResult.Ready)
            val localUrl = (result as LiveTimeshiftProxy.StartResult.Ready).localPlaylistUrl

            // Fetch local HLS playlist over 127.0.0.1
            val playlistConn = (URL(localUrl).openConnection() as HttpURLConnection)
            assertEquals(200, playlistConn.responseCode)
            val m3u8 = playlistConn.inputStream.bufferedReader().readText()
            assertTrue(m3u8.contains("#EXTM3U"))
            assertTrue(m3u8.contains("seg_0.ts"))

            // Fetch seg_0.ts and verify MPEG-TS sync byte
            val segUrl = localUrl.replace("live.m3u8", "seg_0.ts")
            val segConn = (URL(segUrl).openConnection() as HttpURLConnection)
            assertEquals(200, segConn.responseCode)
            val segBytes = segConn.inputStream.readBytes()
            assertTrue(segBytes.size >= 188 * 64)
            assertEquals(0x47, segBytes[0].toInt() and 0xFF)

            val snap = proxy.snapshot()
            assertTrue(snap.isActive)
            assertTrue(snap.bufferedDurationMs >= 1_000L)

            // Stop proxy and confirm temporary files are removed
            proxy.stop()
            assertTrue(
                "Session cache directory should be cleaned on stop",
                cacheRoot.listFiles().orEmpty().isEmpty()
            )
        } finally {
            proxy.stop()
            runCatching { upstreamServer.close() }
            serverExec.shutdownNow()
            cacheRoot.deleteRecursively()
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w960dp-h540dp-xhdpi")
    fun liveTvHud_displaysTimeshiftControlsAndBehindLiveStateOnTvViewport() {
        var rewindClicks = 0
        var forwardClicks = 0
        var jumpLiveClicks = 0
        val playPauseFocus = FocusRequester()
        val channel = IptvChannel(
            channelKey = "ch_news",
            sourceId = "src_1",
            sourceName = "Live",
            name = "Morning News HD",
            groupTitle = "News",
            logoUrl = "",
            channelNumber = 12,
            streamUrl = "http://example.com/live/12.ts"
        )
        val timeshift = LiveTimeshiftUiState(
            enabled = true,
            isActive = true,
            isBehindLive = true,
            behindLiveMs = 105_000L,
            bufferedDurationMs = 300_000L,
            playbackPositionInBufferMs = 195_000L,
            maxDurationMs = 600_000L
        )

        composeRule.setContent {
            StreamSyncTheme {
                CompositionLocalProvider(LocalIsTv provides true) {
                    LiveTvPlayerHudOverlay(
                        channel = channel,
                        fallbackTitle = channel.name,
                        fallbackSubtitle = channel.groupTitle,
                        nowMs = System.currentTimeMillis(),
                        isPlaying = false,
                        isFavorite = false,
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT,
                        hasPreviousChannel = true,
                        canZapChannels = true,
                        showGuideAction = true,
                        showMultiViewAction = true,
                        showFavoriteAction = true,
                        playPauseFocusRequester = playPauseFocus,
                        onBack = {},
                        onTogglePlayPause = {},
                        onPrevChannel = {},
                        onNextChannel = {},
                        onOpenGuide = {},
                        onLastChannel = {},
                        onOpenMultiView = {},
                        onToggleFavorite = {},
                        onCycleAspectRatio = {},
                        timeshiftState = timeshift,
                        timeshiftSeekStepSeconds = 15,
                        onRewindTimeshift = { rewindClicks++ },
                        onForwardTimeshift = { forwardClicks++ },
                        onJumpToLive = { jumpLiveClicks++ }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("live_hud_timeshift_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("live_timeshift_buffer_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("player_live_rewind_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("player_live_forward_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("player_live_jump_live_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals(1, rewindClicks)
        assertEquals(1, forwardClicks)
        assertEquals(1, jumpLiveClicks)
        assertEquals("1:45", formatTimeshiftClock(105_000L))
        assertNotNull(composeRule.onNodeWithTag("live_timeshift_offset_label"))
    }

    @Test
    fun segmenter_flagsPcrDiscontinuityAndIgnoresNormal33BitWraparound() {
        val mod = 1L shl 33
        // Normal 40ms step & normal 33-bit PCR wraparound must NOT trigger discontinuity
        assertFalse(MpegTsTimeshiftSegmenter.isClockDiscontinuity(90_000L, 93_600L))
        assertFalse(MpegTsTimeshiftSegmenter.isClockDiscontinuity(mod - 9_000L, 9_000L))
        // Commercial splice (+15s forward jump or backward reset to 0) MUST trigger discontinuity
        assertTrue(MpegTsTimeshiftSegmenter.isClockDiscontinuity(90_000L * 100L, 90_000L * 115L))
        assertTrue(MpegTsTimeshiftSegmenter.isClockDiscontinuity(90_000L * 100L, 90_000L * 5L))

        val tempDir = Files.createTempDirectory("ts_disc_test").toFile()
        try {
            val emitted = mutableListOf<MpegTsTimeshiftSegmenter.SegmentMeta>()
            val segmenter = MpegTsTimeshiftSegmenter(
                outputDir = tempDir,
                firstSegmentTargetMs = 1_000L,
                normalSegmentTargetMs = 2_000L,
                maxSegmentDurationMs = 5_000L,
                onSegmentReady = { emitted.add(it) }
            )

            val streamBytes = ByteArrayOutputStream().apply {
                write(buildPatPacket(pmtPid = 0x0100))
                write(buildPmtPacket(pmtPid = 0x0100))
                // Segment 0: normal PCR 0 -> 1500ms
                for (i in 0 until 80) {
                    write(buildVideoPacket(pid = 0x0101, pcr90k = i * 1_800L, randomAccess = (i == 0)))
                }
                // Sudden commercial splice: PCR resets backwards to 100ms!
                for (i in 0 until 130) {
                    write(buildVideoPacket(pid = 0x0101, pcr90k = 9_000L + i * 1_800L, randomAccess = (i == 0)))
                }
                write(buildVideoPacket(pid = 0x0101, pcr90k = 9_000L + 130 * 1_800L, randomAccess = true))
            }.toByteArray()

            segmenter.feed(streamBytes)
            segmenter.close()

            assertTrue("Expected at least 2 segments, got ${emitted.size}", emitted.size >= 2)
            assertFalse("Initial segment 0 should not carry a discontinuity tag", emitted[0].hasDiscontinuityBefore)
            assertTrue("Post-splice segment 1 must be tagged with hasDiscontinuityBefore", emitted[1].hasDiscontinuityBefore)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun segmenter_detectsH264IdrKeyframeWithoutRandomAccessFlag() {
        val packet = ByteArray(188) { 0x00 }
        // PES header at offset 4: start code 00 00 01 E0 (video), header_data_len = 5
        packet[4] = 0x00
        packet[5] = 0x00
        packet[6] = 0x01
        packet[7] = 0xE0.toByte()
        packet[12] = 0x05 // pes_header_data_length = 5 -> ES starts at 4 + 9 + 5 = 18
        // Annex-B start code + H.264 IDR NAL (0x65 -> nal_unit_type = 5)
        packet[18] = 0x00
        packet[19] = 0x00
        packet[20] = 0x00
        packet[21] = 0x01
        packet[22] = 0x65
        assertTrue(MpegTsTimeshiftSegmenter.detectVideoKeyframeBoundary(packet, 4, 188))

        // Non-IDR P-frame (0x41 -> nal_unit_type = 1) must return false
        packet[22] = 0x41
        assertFalse(MpegTsTimeshiftSegmenter.detectVideoKeyframeBoundary(packet, 4, 188))
    }

    @Test
    fun proxy_preservesHlsDiscontinuityAndIncrementsDiscontinuitySequence() {
        val upstreamPlaylist = """
            #EXTM3U
            #EXT-X-TARGETDURATION:4
            #EXTINF:3.000,
            a.ts
            #EXT-X-DISCONTINUITY
            #EXTINF:3.500,
            b.ts
        """.trimIndent()
        val parsed = LiveTimeshiftProxy.parseMediaHlsPlaylist("http://example.com/live/index.m3u8", upstreamPlaylist)
        assertEquals(2, parsed.segments.size)
        assertFalse(parsed.segments[0].hasDiscontinuityBefore)
        assertTrue(parsed.segments[1].hasDiscontinuityBefore)

        val cacheRoot = Files.createTempDirectory("ts_disc_proxy").toFile()
        val proxy = LiveTimeshiftProxy(
            cacheRootDir = cacheRoot,
            maxMinutes = 1,
            availableStorageBytesProvider = { 2L * 1024 * 1024 * 1024 }
        )
        try {
            val f0 = File(cacheRoot, "seg_0.ts").apply { writeBytes(ByteArray(1024)) }
            val f1 = File(cacheRoot, "seg_1.ts").apply { writeBytes(ByteArray(1024)) }
            proxy.addSegmentAndEvict(
                MpegTsTimeshiftSegmenter.SegmentMeta(0L, "seg_0.ts", f0, 3_000L, 1024L, hasDiscontinuityBefore = false),
                null
            )
            proxy.addSegmentAndEvict(
                MpegTsTimeshiftSegmenter.SegmentMeta(1L, "seg_1.ts", f1, 3_500L, 1024L, hasDiscontinuityBefore = true),
                null
            )
            val m3u8 = proxy.renderPlaylist()
            assertTrue(m3u8.contains("#EXT-X-TARGETDURATION:6"))
            assertTrue(m3u8.contains("#EXT-X-DISCONTINUITY-SEQUENCE:0"))
            assertTrue(m3u8.contains("#EXT-X-DISCONTINUITY\n#EXTINF:3.500,\nseg_1.ts"))
        } finally {
            proxy.stop()
            cacheRoot.deleteRecursively()
        }
    }

    @Test
    fun stallWatchdog_autoNudgesOnlyWhenStuckWithHealthyBuffer() {
        val watchdog = TimeshiftStallWatchdog()

        // Normal playback -> never nudges
        assertEquals(
            null,
            watchdog.evaluate(
                nowMs = 1_000L,
                isTimeshiftActive = true,
                playWhenReady = true,
                isPlaying = true,
                isBuffering = false,
                currentPositionMs = 20_000L,
                playableWindowMs = 60_000L,
                upstreamHealthy = true
            )
        )

        // User paused -> never nudges
        assertEquals(
            null,
            watchdog.evaluate(
                nowMs = 10_000L,
                isTimeshiftActive = true,
                playWhenReady = false,
                isPlaying = false,
                isBuffering = true,
                currentPositionMs = 20_000L,
                playableWindowMs = 60_000L,
                upstreamHealthy = true
            )
        )

        // Low buffer ahead (genuinely waiting on network) -> never nudges
        assertEquals(
            null,
            watchdog.evaluate(
                nowMs = 20_000L,
                isTimeshiftActive = true,
                playWhenReady = true,
                isPlaying = false,
                isBuffering = true,
                currentPositionMs = 58_000L,
                playableWindowMs = 60_000L,
                upstreamHealthy = true
            )
        )

        // Stuck buffering at 20s with 40s healthy buffer ahead: starts timer at t=30s, nudges at t=35s
        assertEquals(
            null,
            watchdog.evaluate(
                nowMs = 30_000L,
                isTimeshiftActive = true,
                playWhenReady = true,
                isPlaying = false,
                isBuffering = true,
                currentPositionMs = 20_000L,
                playableWindowMs = 60_000L,
                upstreamHealthy = true
            )
        )
        val nudgeTarget = watchdog.evaluate(
            nowMs = 35_000L,
            isTimeshiftActive = true,
            playWhenReady = true,
            isPlaying = false,
            isBuffering = true,
            currentPositionMs = 20_000L,
            playableWindowMs = 60_000L,
            upstreamHealthy = true
        )
        assertEquals(22_500L, nudgeTarget)

        // Cooldown prevents immediate repeat nudge
        assertEquals(
            null,
            watchdog.evaluate(
                nowMs = 40_000L,
                isTimeshiftActive = true,
                playWhenReady = true,
                isPlaying = false,
                isBuffering = true,
                currentPositionMs = 22_500L,
                playableWindowMs = 65_000L,
                upstreamHealthy = true
            )
        )
    }

    private fun buildPatPacket(pmtPid: Int): ByteArray {
        val p = ByteArray(188) { 0xFF.toByte() }
        p[0] = 0x47
        p[1] = 0x40 // payload_unit_start_indicator = 1, PID = 0
        p[2] = 0x00
        p[3] = 0x10 // payload only
        p[4] = 0x00 // pointer field
        p[5] = 0x00 // table_id = PAT
        p[6] = 0xB0.toByte()
        p[7] = 13 // section_length = 13 (5 header + 4 program + 4 CRC)
        p[8] = 0x00
        p[9] = 0x01
        p[10] = 0xC1.toByte()
        p[11] = 0x00
        p[12] = 0x00
        // Program 1 -> pmtPid
        p[13] = 0x00
        p[14] = 0x01
        p[15] = (0xE0 or ((pmtPid ushr 8) and 0x1F)).toByte()
        p[16] = (pmtPid and 0xFF).toByte()
        return p
    }

    private fun buildPmtPacket(pmtPid: Int): ByteArray {
        val p = ByteArray(188) { 0xFF.toByte() }
        p[0] = 0x47
        p[1] = (0x40 or ((pmtPid ushr 8) and 0x1F)).toByte()
        p[2] = (pmtPid and 0xFF).toByte()
        p[3] = 0x10
        p[4] = 0x00
        p[5] = 0x02 // table_id = PMT
        return p
    }

    private fun buildVideoPacket(pid: Int, pcr90k: Long, randomAccess: Boolean): ByteArray {
        val p = ByteArray(188) { 0x00 }
        p[0] = 0x47
        p[1] = ((if (randomAccess) 0x40 else 0x00) or ((pid ushr 8) and 0x1F)).toByte()
        p[2] = (pid and 0xFF).toByte()
        p[3] = 0x30 // adaptation + payload
        p[4] = 0x07 // adaptation length = 7 (1 flags + 6 PCR)
        p[5] = ((if (randomAccess) 0x40 else 0x00) or 0x10).toByte() // random_access + PCR flag
        p[6] = ((pcr90k ushr 25) and 0xFF).toByte()
        p[7] = ((pcr90k ushr 17) and 0xFF).toByte()
        p[8] = ((pcr90k ushr 9) and 0xFF).toByte()
        p[9] = ((pcr90k ushr 1) and 0xFF).toByte()
        p[10] = (((pcr90k and 0x01) shl 7) or 0x7E).toByte()
        p[11] = 0x00
        return p
    }
}
