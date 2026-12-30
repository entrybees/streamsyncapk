package com.example.ui.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.example.livetv.playback.Media3LivePlayback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Shared live IPTV playback session scoped above both the Live TV Guide preview and
 * the fullscreen [com.example.ui.screens.PlayerScreen].
 *
 * Uses strict surface ownership ([SurfaceOwner.FULLSCREEN] always overrides [SurfaceOwner.PREVIEW])
 * and Media3's official [PlayerView.switchTargetView] for instantaneous, flicker-free handoff.
 * Also manages an optional single-connection rolling local disk Timeshift buffer in fullscreen
 * so viewers can pause, rewind, fast-forward, and jump back to live without burning a second
 * IPTV connection slot or filling Fire TV storage.
 */
@OptIn(UnstableApi::class)
class LivePlaybackSession(
    context: Context
) {
    enum class SurfaceOwner {
        PREVIEW,
        FULLSCREEN
    }

    private val appContext = context.applicationContext
    private val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var player: ExoPlayer? = null
    private var activeView: PlayerView? = null
    private var activeOwner: SurfaceOwner? = null
    private var fullscreenClaimed: Boolean = false

    private var activeChannelKeyInternal: String? = null
    private var requestedStreamUrl: String? = null
    private var activeStreamUrl: String? = null
    private var fallbackStreamUrl: String = ""
    private var activeTitle: String = ""
    private var activePreferredAudioLanguage: String = "und"
    private var activeMuted: Boolean = false
    @Volatile
    private var sessionActive: Boolean = true
    private var triedFallback: Boolean = false
    private var wasPlayingBeforeBackground: Boolean = false
    private var isPausedForBackground: Boolean = false
    private var wasTimeshiftBeforeBackground: Boolean = false

    // Fullscreen rolling timeshift state
    private var timeshiftProxy: LiveTimeshiftProxy? = null
    private var timeshiftStartJob: Job? = null
    private var timeshiftConfiguredMinutes: Int = 0
    private var timeshiftActiveForChannelKey: String? = null
    private var timeshiftStatusNote: String? = null
    private var tuneGeneration: Long = 0L
    private val timelineWindow = Timeline.Window()
    private val timeshiftStallWatchdog = TimeshiftStallWatchdog()

    init {
        // Clear any orphaned timeshift folders from a previous unexpected app kill
        LiveTimeshiftProxy.cleanupAllCachedBuffers(appContext)
    }

    val isSessionActive: Boolean
        get() = sessionActive

    val hasActivePlayer: Boolean
        get() = player != null

    /**
     * Marks whether the Live TV session is currently allowed to own an active [ExoPlayer].
     * When set to `false` (for example when pressing Back from a Home pinned live channel),
     * playback stops immediately and any trailing preview `ensurePlaying` calls during
     * navigation exit transitions are ignored so background audio can never restart.
     */
    fun setSessionActive(active: Boolean) {
        sessionActive = active
        if (!active) {
            stopAndRelease()
        }
    }

    private val _activeChannelKey = MutableStateFlow<String?>(null)
    val activeChannelKey: StateFlow<String?> = _activeChannelKey.asStateFlow()

    private val _isBuffering = MutableStateFlow(false)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _timeshiftState = MutableStateFlow(LiveTimeshiftUiState())
    val timeshiftState: StateFlow<LiveTimeshiftUiState> = _timeshiftState.asStateFlow()

    private val sessionListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val playing = player?.isPlaying == true
            _isBuffering.value = playbackState == Player.STATE_BUFFERING && !playing
            if (playbackState == Player.STATE_READY) {
                _errorMessage.value = null
                _isBuffering.value = false
            }
            refreshTimeshiftState()
        }

        override fun onRenderedFirstFrame() {
            _isBuffering.value = false
        }

        override fun onIsPlayingChanged(playing: Boolean) {
            _isPlaying.value = playing
            if (playing) {
                _isBuffering.value = false
            }
            refreshTimeshiftState()
        }

        override fun onPlayerError(error: PlaybackException) {
            val currentPlayer = player ?: return

            // If user paused longer than the rolling timeshift window, recover smoothly to the live edge
            if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW && timeshiftProxy != null) {
                _errorMessage.value = null
                _isBuffering.value = true
                currentPlayer.seekToDefaultPosition()
                currentPlayer.prepare()
                currentPlayer.play()
                refreshTimeshiftState()
                return
            }

            // If the local timeshift proxy stream failed, gracefully fall back to direct playback
            val primaryUrl = requestedStreamUrl.orEmpty()
            if (timeshiftProxy != null && primaryUrl.isNotBlank()) {
                stopTimeshiftProxy(resetNote = false)
                activeStreamUrl = primaryUrl
                _errorMessage.value = null
                _isBuffering.value = true
                Media3LivePlayback.play(currentPlayer, primaryUrl, activeTitle)
                refreshTimeshiftState()
                return
            }

            if (!triedFallback && primaryUrl.isNotBlank()) {
                val alternate = resolveFallbackUrl(primaryUrl, fallbackStreamUrl)
                if (!alternate.isNullOrBlank() && alternate != activeStreamUrl) {
                    triedFallback = true
                    activeStreamUrl = alternate
                    _errorMessage.value = null
                    _isBuffering.value = true
                    Media3LivePlayback.play(currentPlayer, alternate, activeTitle)
                    return
                }
            }
            _isBuffering.value = false
            _isPlaying.value = false
            _errorMessage.value = error.localizedMessage ?: "Unable to play this live stream."
        }
    }

    /**
     * Returns the shared live [ExoPlayer], creating it lazily with fast-start live buffering.
     */
    fun getOrCreatePlayer(preferredAudioLanguage: String = "und"): ExoPlayer {
        val existing = player
        if (existing != null) return existing

        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)
            .setUserAgent("StreamSync/1.0 Android")

        val mediaSourceFactory = DefaultMediaSourceFactory(appContext)
            .setDataSourceFactory(httpFactory)

        // Low-latency live LoadControl: starts playback after ~450ms of buffer instead of
        // Media3's default 2,500ms, dramatically speeding up live channel zapping.
        val liveLoadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                4_000,   // minBufferMs
                20_000,  // maxBufferMs
                450,     // bufferForPlaybackMs (fast channel start)
                1_000    // bufferForPlaybackAfterRebufferMs
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        return ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(liveLoadControl)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus= */ true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                val paramsBuilder = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                if (preferredAudioLanguage != "und" && preferredAudioLanguage.isNotBlank()) {
                    paramsBuilder.setPreferredAudioLanguage(preferredAudioLanguage)
                }
                trackSelectionParameters = paramsBuilder.build()
                volume = 1f
                addListener(sessionListener)
            }
            .also { player = it }
    }

    /**
     * Marks whether fullscreen playback currently owns the video surface.
     * While `true`, guide preview attach calls are ignored so an exiting guide screen can
     * never steal the video surface from fullscreen.
     */
    fun setFullscreenActive(active: Boolean) {
        fullscreenClaimed = active
        if (active && activeOwner == SurfaceOwner.PREVIEW) {
            activeView?.player = null
            activeView = null
            activeOwner = null
        }
    }

    /**
     * Returns true if the shared player is already actively loaded and ready/playing for
     * the given channel or stream URL.
     */
    fun isChannelReady(channelKey: String, streamUrl: String): Boolean {
        val p = player ?: return false
        val sameChannel = (channelKey.isNotBlank() && activeChannelKeyInternal == channelKey) ||
            (streamUrl.isNotBlank() && (requestedStreamUrl == streamUrl || activeStreamUrl == streamUrl))
        if (!sameChannel) return false
        return p.playerError == null &&
            (p.playbackState == Player.STATE_READY || p.isPlaying)
    }

    /**
     * Ensures the shared player is playing the requested channel.
     * If the same channel is already tuned and healthy in the matching playback mode (direct vs.
     * fullscreen timeshift), does NOT reconnect or rebuffer.
     */
    fun ensurePlaying(
        channelKey: String,
        streamUrl: String,
        fallbackUrl: String = "",
        title: String = "",
        muted: Boolean = false,
        preferredAudioLanguage: String = "und",
        enableTimeshift: Boolean = false,
        timeshiftMinutes: Int = 0
    ): ExoPlayer? {
        if (!sessionActive || streamUrl.isBlank()) return null
        val exo = getOrCreatePlayer(preferredAudioLanguage)

        val effectiveChannelKey = channelKey.ifBlank { streamUrl }
        val wantTimeshift = enableTimeshift && timeshiftMinutes > 0
        val isSameChannel = (effectiveChannelKey == activeChannelKeyInternal) ||
            (requestedStreamUrl == streamUrl)
        val hasMatchingTimeshift = if (wantTimeshift) {
            (timeshiftProxy != null || timeshiftStartJob?.isActive == true) &&
                timeshiftActiveForChannelKey == effectiveChannelKey &&
                timeshiftConfiguredMinutes == timeshiftMinutes
        } else {
            timeshiftProxy == null && timeshiftStartJob?.isActive != true
        }
        val isHealthy = exo.playerError == null &&
            exo.playbackState != Player.STATE_IDLE &&
            exo.playbackState != Player.STATE_ENDED

        exo.volume = if (muted) 0f else 1f
        activeMuted = muted
        activePreferredAudioLanguage = preferredAudioLanguage

        if (isSameChannel && hasMatchingTimeshift && (isHealthy || timeshiftStartJob?.isActive == true)) {
            activeTitle = title.ifBlank { activeTitle }
            if (fallbackUrl.isNotBlank()) fallbackStreamUrl = fallbackUrl
            _errorMessage.value = null
            _isBuffering.value = exo.playbackState == Player.STATE_BUFFERING && !exo.isPlaying
            _isPlaying.value = exo.isPlaying
            if (isHealthy && !exo.playWhenReady && !wantTimeshift) {
                exo.playWhenReady = true
            }
            if (isHealthy && !exo.isPlaying && exo.playbackState == Player.STATE_READY && exo.playWhenReady) {
                exo.play()
            }
            refreshTimeshiftState()
            return exo
        }

        val hadExistingDirectStream = isSameChannel && timeshiftProxy == null && isHealthy
        tuneGeneration++
        val myGeneration = tuneGeneration

        stopTimeshiftProxy(resetNote = true)

        activeChannelKeyInternal = effectiveChannelKey
        requestedStreamUrl = streamUrl
        activeStreamUrl = streamUrl
        fallbackStreamUrl = fallbackUrl
        activeTitle = title
        triedFallback = false
        _activeChannelKey.value = activeChannelKeyInternal
        _errorMessage.value = null
        _isBuffering.value = true

        if (!wantTimeshift) {
            Media3LivePlayback.play(exo, streamUrl, title)
            refreshTimeshiftState()
            return exo
        }

        // Release any active direct socket FIRST so we never exceed a 1-connection IPTV limit
        runCatching { exo.stop() }
        runCatching { exo.clearMediaItems() }

        timeshiftConfiguredMinutes = timeshiftMinutes
        timeshiftActiveForChannelKey = effectiveChannelKey
        _timeshiftState.value = LiveTimeshiftUiState(
            enabled = true,
            isActive = false,
            maxDurationMs = timeshiftMinutes * 60_000L
        )

        timeshiftStartJob = sessionScope.launch {
            if (hadExistingDirectStream) {
                // Give upstream IPTV server a brief beat to tear down the previous preview socket
                delay(100L)
            }
            if (myGeneration != tuneGeneration || !sessionActive || isPausedForBackground) return@launch

            val proxy = LiveTimeshiftProxy(
                cacheRootDir = LiveTimeshiftProxy.cacheDirectory(appContext),
                maxMinutes = timeshiftMinutes
            )
            timeshiftProxy = proxy

            val startResult = withContext(Dispatchers.IO) {
                proxy.start(streamUrl)
            }

            if (myGeneration != tuneGeneration || !sessionActive || isPausedForBackground) {
                withContext(Dispatchers.IO) { proxy.stop() }
                if (timeshiftProxy === proxy) timeshiftProxy = null
                return@launch
            }

            val currentExo = player ?: return@launch
            when (startResult) {
                is LiveTimeshiftProxy.StartResult.Ready -> {
                    activeStreamUrl = startResult.localPlaylistUrl
                    timeshiftStatusNote = null
                    playLocalTimeshiftPlaylist(currentExo, startResult.localPlaylistUrl, title)
                    refreshTimeshiftState()
                }
                LiveTimeshiftProxy.StartResult.InsufficientStorage -> {
                    stopTimeshiftProxy(resetNote = false)
                    timeshiftStatusNote = "Low storage — playing live directly"
                    activeStreamUrl = streamUrl
                    Media3LivePlayback.play(currentExo, streamUrl, title)
                    refreshTimeshiftState()
                }
                LiveTimeshiftProxy.StartResult.UnsupportedStream,
                is LiveTimeshiftProxy.StartResult.UpstreamFailed -> {
                    stopTimeshiftProxy(resetNote = true)
                    activeStreamUrl = streamUrl
                    Media3LivePlayback.play(currentExo, streamUrl, title)
                    refreshTimeshiftState()
                }
            }
        }
        return exo
    }

    /**
     * Refreshes the observable [timeshiftState] based on the rolling buffer and ExoPlayer's
     * current live window position. Call periodically (e.g. every 500ms) while fullscreen is open.
     */
    fun refreshTimeshiftState() {
        val proxy = timeshiftProxy
        val exo = player
        if (proxy == null || exo == null) {
            _timeshiftState.value = LiveTimeshiftUiState(
                enabled = timeshiftConfiguredMinutes > 0,
                isActive = false,
                maxDurationMs = timeshiftConfiguredMinutes * 60_000L,
                statusNote = timeshiftStatusNote
            )
            return
        }

        val snap = proxy.snapshot()
        val timeline = exo.currentTimeline
        val windowDurationMs = if (!timeline.isEmpty && exo.currentMediaItemIndex in 0 until timeline.windowCount) {
            timeline.getWindow(exo.currentMediaItemIndex, timelineWindow)
            timelineWindow.durationMs.takeIf { it != C.TIME_UNSET && it > 0L } ?: snap.bufferedDurationMs
        } else {
            snap.bufferedDurationMs
        }
        val effectiveBufferedMs = maxOf(windowDurationMs, snap.bufferedDurationMs).coerceAtLeast(0L)
        val currentPosMs = exo.currentPosition.coerceIn(0L, effectiveBufferedMs)
        val rawBehindMs = (effectiveBufferedMs - currentPosMs).coerceAtLeast(0L)
        val isPaused = !exo.playWhenReady || (!exo.isPlaying && exo.playbackState == Player.STATE_READY)
        val isBehindLive = snap.isActive && (rawBehindMs >= BEHIND_LIVE_THRESHOLD_MS || (isPaused && rawBehindMs >= 2_500L))

        // Self-healing stall guard: if ExoPlayer is stuck spinning in STATE_BUFFERING despite
        // having >= 4.5s of healthy recorded segments ahead in the local timeshift buffer,
        // gently nudge forward ~2.5s to flush the decoder clock past any glitched IPTV splice.
        val nowMs = System.currentTimeMillis()
        val upstreamHealthy = snap.lastSegmentAddedAtMs <= 0L || (nowMs - snap.lastSegmentAddedAtMs) <= 15_000L
        val recoveryTargetMs = timeshiftStallWatchdog.evaluate(
            nowMs = nowMs,
            isTimeshiftActive = snap.isActive,
            playWhenReady = exo.playWhenReady,
            isPlaying = exo.isPlaying,
            isBuffering = exo.playbackState == Player.STATE_BUFFERING,
            currentPositionMs = currentPosMs,
            playableWindowMs = effectiveBufferedMs,
            upstreamHealthy = upstreamHealthy
        )
        if (recoveryTargetMs != null) {
            exo.seekTo(recoveryTargetMs)
            exo.play()
        }

        _timeshiftState.value = LiveTimeshiftUiState(
            enabled = true,
            isActive = snap.isActive,
            isBehindLive = isBehindLive,
            behindLiveMs = if (isBehindLive) rawBehindMs else 0L,
            bufferedDurationMs = effectiveBufferedMs,
            playbackPositionInBufferMs = currentPosMs,
            maxDurationMs = snap.maxDurationMs,
            statusNote = timeshiftStatusNote
        )
    }

    /**
     * Seeks backward or forward inside the local timeshift buffer by [deltaMs].
     * Returns true if timeshift is active and a seek was applied.
     */
    fun seekTimeshiftBy(deltaMs: Long): Boolean {
        val exo = player ?: return false
        val snap = timeshiftProxy?.snapshot() ?: return false
        if (!snap.isActive) return false

        val windowDurationMs = resolvePlayableWindowDurationMs(exo, snap.bufferedDurationMs)
        if (windowDurationMs <= 0L) return false

        val liveEdgeTargetMs = (windowDurationMs - LIVE_EDGE_MARGIN_MS).coerceAtLeast(0L)
        val currentPosMs = exo.currentPosition.coerceIn(0L, windowDurationMs)
        val desiredMs = (currentPosMs + deltaMs).coerceIn(0L, liveEdgeTargetMs)

        if (deltaMs > 0L && desiredMs >= liveEdgeTargetMs - 1_500L) {
            exo.seekTo(liveEdgeTargetMs)
        } else {
            exo.seekTo(desiredMs)
        }
        timeshiftStallWatchdog.reset()
        refreshTimeshiftState()
        return true
    }

    /**
     * Seeks to a normalized fraction (`0f` = oldest buffered moment, `1f` = live edge).
     */
    fun seekTimeshiftToFraction(fraction: Float): Boolean {
        val exo = player ?: return false
        val snap = timeshiftProxy?.snapshot() ?: return false
        if (!snap.isActive) return false

        val windowDurationMs = resolvePlayableWindowDurationMs(exo, snap.bufferedDurationMs)
        if (windowDurationMs <= 0L) return false

        val clamped = fraction.coerceIn(0f, 1f)
        if (clamped >= 0.98f) {
            return jumpToLive()
        }
        val liveEdgeTargetMs = (windowDurationMs - LIVE_EDGE_MARGIN_MS).coerceAtLeast(0L)
        val targetMs = (liveEdgeTargetMs * clamped).toLong().coerceIn(0L, liveEdgeTargetMs)
        exo.seekTo(targetMs)
        timeshiftStallWatchdog.reset()
        refreshTimeshiftState()
        return true
    }

    /**
     * Jumps immediately back to the live broadcast edge and resumes playback.
     */
    fun jumpToLive(): Boolean {
        val exo = player ?: return false
        val snap = timeshiftProxy?.snapshot()
        if (snap != null && snap.isActive) {
            val windowDurationMs = resolvePlayableWindowDurationMs(exo, snap.bufferedDurationMs)
            val liveEdgeTargetMs = (windowDurationMs - LIVE_EDGE_MARGIN_MS).coerceAtLeast(0L)
            if (liveEdgeTargetMs > 0L) {
                exo.seekTo(liveEdgeTargetMs)
            } else {
                exo.seekToDefaultPosition()
            }
            exo.playWhenReady = true
            exo.play()
            timeshiftStallWatchdog.reset()
            refreshTimeshiftState()
            return true
        }
        return false
    }

    /**
     * Safely transfers the shared live player to [view] using Media3's [PlayerView.switchTargetView].
     * Preview views cannot steal ownership while [SurfaceOwner.FULLSCREEN] is active.
     */
    fun attachView(view: PlayerView, owner: SurfaceOwner = SurfaceOwner.PREVIEW) {
        if (owner == SurfaceOwner.PREVIEW && (fullscreenClaimed || activeOwner == SurfaceOwner.FULLSCREEN)) {
            return
        }
        if (owner == SurfaceOwner.FULLSCREEN) {
            fullscreenClaimed = true
        }
        val exo = getOrCreatePlayer()
        val previous = activeView
        if (previous === view && view.player === exo) {
            activeOwner = owner
            return
        }
        if (previous !== null && previous !== view) {
            PlayerView.switchTargetView(exo, previous, view)
        } else {
            view.player = exo
        }
        activeView = view
        activeOwner = owner
    }

    /**
     * Detaches [view] ONLY if it is still the active view.
     */
    fun detachView(view: PlayerView, owner: SurfaceOwner = SurfaceOwner.PREVIEW) {
        if (owner == SurfaceOwner.FULLSCREEN) {
            fullscreenClaimed = false
        }
        if (activeView === view) {
            view.player = null
            activeView = null
            activeOwner = null
        }
    }

    fun setMuted(muted: Boolean) {
        activeMuted = muted
        player?.volume = if (muted) 0f else 1f
    }

    fun pauseForBackground() {
        val exo = player ?: return
        if (!isPausedForBackground) {
            wasPlayingBeforeBackground = exo.playWhenReady || exo.isPlaying
            wasTimeshiftBeforeBackground = timeshiftProxy != null || timeshiftStartJob?.isActive == true
            isPausedForBackground = true
        }
        exo.playWhenReady = false
        exo.pause()
        // Never keep pulling live IPTV bandwidth or holding a connection slot while app is backgrounded
        if (wasTimeshiftBeforeBackground) {
            val savedMinutes = timeshiftConfiguredMinutes
            stopTimeshiftProxy(resetNote = true)
            timeshiftConfiguredMinutes = savedMinutes
            runCatching { exo.stop() }
        }
    }

    fun resumeFromBackground(shouldResume: Boolean) {
        val exo = player ?: return
        val resumeRequested = isPausedForBackground && wasPlayingBeforeBackground
        val restoreTimeshift = isPausedForBackground && wasTimeshiftBeforeBackground
        val savedMinutes = timeshiftConfiguredMinutes
        isPausedForBackground = false
        wasPlayingBeforeBackground = false
        wasTimeshiftBeforeBackground = false

        val primaryUrl = requestedStreamUrl
        if (shouldResume && resumeRequested && !primaryUrl.isNullOrBlank()) {
            if (restoreTimeshift && savedMinutes > 0) {
                ensurePlaying(
                    channelKey = activeChannelKeyInternal.orEmpty(),
                    streamUrl = primaryUrl,
                    fallbackUrl = fallbackStreamUrl,
                    title = activeTitle,
                    muted = activeMuted,
                    preferredAudioLanguage = activePreferredAudioLanguage,
                    enableTimeshift = true,
                    timeshiftMinutes = savedMinutes
                )
            } else {
                exo.playWhenReady = true
                exo.play()
            }
        }
    }

    /**
     * Stops playback, releases the underlying [ExoPlayer], clears any local timeshift files,
     * and frees the IPTV connection slot.
     */
    fun stopAndRelease() {
        tuneGeneration++
        stopTimeshiftProxy(resetNote = true)
        fullscreenClaimed = false
        activeView?.player = null
        activeView = null
        activeOwner = null
        player?.let { exo ->
            exo.removeListener(sessionListener)
            runCatching { exo.volume = 0f }
            runCatching { exo.playWhenReady = false }
            runCatching { exo.stop() }
            runCatching { exo.release() }
        }
        player = null
        activeChannelKeyInternal = null
        requestedStreamUrl = null
        activeStreamUrl = null
        fallbackStreamUrl = ""
        activeTitle = ""
        triedFallback = false
        wasPlayingBeforeBackground = false
        isPausedForBackground = false
        wasTimeshiftBeforeBackground = false
        _activeChannelKey.value = null
        _isBuffering.value = false
        _isPlaying.value = false
        _errorMessage.value = null
        _timeshiftState.value = LiveTimeshiftUiState()
    }

    private fun stopTimeshiftProxy(resetNote: Boolean) {
        timeshiftStallWatchdog.reset()
        timeshiftStartJob?.cancel()
        timeshiftStartJob = null
        val oldProxy = timeshiftProxy
        timeshiftProxy = null
        timeshiftActiveForChannelKey = null
        timeshiftConfiguredMinutes = 0
        if (resetNote) timeshiftStatusNote = null
        if (oldProxy != null) {
            // Stop socket & delete disk files cleanly on IO thread so UI never blocks
            sessionScope.launch(Dispatchers.IO) {
                oldProxy.stop()
            }
        }
    }

    private fun playLocalTimeshiftPlaylist(exo: ExoPlayer, localPlaylistUrl: String, title: String) {
        timeshiftStallWatchdog.reset()
        // Lock min/max live playback speed to 1.0f so ExoPlayer never speeds up audio/video
        // trying to catch up to live while the user is intentionally watching behind live!
        // Keep a 3.5s live-edge target (slightly larger than our ~2.4s segments) so normal
        // upstream jitter never starves the live edge.
        val liveConfig = MediaItem.LiveConfiguration.Builder()
            .setTargetOffsetMs(3_500L)
            .setMinOffsetMs(2_000L)
            .setMaxOffsetMs(8_000L)
            .setMinPlaybackSpeed(1.0f)
            .setMaxPlaybackSpeed(1.0f)
            .build()
        val item = MediaItem.Builder()
            .setUri(Uri.parse(localPlaylistUrl))
            .setMediaId(title)
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .setLiveConfiguration(liveConfig)
            .build()
        exo.setMediaItem(item)
        exo.prepare()
        exo.play()
    }

    private fun resolvePlayableWindowDurationMs(exo: ExoPlayer, fallbackBufferedMs: Long): Long {
        val timeline = exo.currentTimeline
        val windowDurationMs = if (!timeline.isEmpty && exo.currentMediaItemIndex in 0 until timeline.windowCount) {
            timeline.getWindow(exo.currentMediaItemIndex, timelineWindow)
            timelineWindow.durationMs.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        } else {
            0L
        }
        return if (windowDurationMs > 0L) windowDurationMs else fallbackBufferedMs
    }

    private fun resolveFallbackUrl(primaryUrl: String, explicitFallback: String): String? {
        if (explicitFallback.isNotBlank() && explicitFallback != primaryUrl) {
            return explicitFallback
        }
        val base = primaryUrl.substringBefore('?')
        return when {
            base.endsWith(".ts", ignoreCase = true) -> base.dropLast(3) + ".m3u8"
            base.endsWith(".m3u8", ignoreCase = true) -> base.dropLast(5) + ".ts"
            else -> null
        }
    }

    companion object {
        private const val BEHIND_LIVE_THRESHOLD_MS = 6_000L
        private const val LIVE_EDGE_MARGIN_MS = 2_500L
    }
}

/**
 * Pure, testable stall watchdog for local Live TV Timeshift playback.
 *
 * Detects the specific "stuck spinner despite healthy rolling buffer" condition (e.g., an IPTV
 * stream splice or corrupt frame where ExoPlayer sits in `STATE_BUFFERING` at the same timestamp
 * while fresh segments continue filling the local buffer ahead) and returns a gentle forward seek
 * target (+2.5s) to flush the decoder clock cleanly.
 *
 * Never fires while playing normally, while paused by the user, or when the network/buffer ahead
 * is genuinely empty.
 */
internal class TimeshiftStallWatchdog(
    private val stallThresholdMs: Long = 4_500L,
    private val minBufferedAheadMs: Long = 4_500L,
    private val nudgeForwardMs: Long = 2_500L,
    private val liveEdgeMarginMs: Long = 2_500L,
    private val cooldownMs: Long = 12_000L,
    private val maxConsecutiveNudges: Int = 3
) {
    private var stallStartedAtMs: Long = -1L
    private var stalledPositionMs: Long = -1L
    private var lastNudgeAtMs: Long = 0L
    private var consecutiveNudgesWithoutProgress: Int = 0
    private var lastHealthyPositionMs: Long = -1L

    fun reset() {
        stallStartedAtMs = -1L
        stalledPositionMs = -1L
        lastNudgeAtMs = 0L
        consecutiveNudgesWithoutProgress = 0
        lastHealthyPositionMs = -1L
    }

    fun evaluate(
        nowMs: Long,
        isTimeshiftActive: Boolean,
        playWhenReady: Boolean,
        isPlaying: Boolean,
        isBuffering: Boolean,
        currentPositionMs: Long,
        playableWindowMs: Long,
        upstreamHealthy: Boolean
    ): Long? {
        if (!isTimeshiftActive || !playWhenReady) {
            stallStartedAtMs = -1L
            stalledPositionMs = -1L
            return null
        }

        if (isPlaying && !isBuffering) {
            if (lastHealthyPositionMs < 0L || kotlin.math.abs(currentPositionMs - lastHealthyPositionMs) > 500L) {
                consecutiveNudgesWithoutProgress = 0
            }
            lastHealthyPositionMs = currentPositionMs
            stallStartedAtMs = -1L
            stalledPositionMs = -1L
            return null
        }

        val bufferedAheadMs = (playableWindowMs - currentPositionMs).coerceAtLeast(0L)
        if (!isBuffering || !upstreamHealthy || bufferedAheadMs < minBufferedAheadMs) {
            stallStartedAtMs = -1L
            stalledPositionMs = -1L
            return null
        }

        if (stallStartedAtMs < 0L || kotlin.math.abs(currentPositionMs - stalledPositionMs) > 250L) {
            stallStartedAtMs = nowMs
            stalledPositionMs = currentPositionMs
            return null
        }

        if (nowMs - stallStartedAtMs < stallThresholdMs) return null
        if (lastNudgeAtMs > 0L && nowMs - lastNudgeAtMs < cooldownMs) return null
        if (consecutiveNudgesWithoutProgress >= maxConsecutiveNudges) return null

        val liveEdgeTargetMs = (playableWindowMs - liveEdgeMarginMs).coerceAtLeast(0L)
        val targetMs = (currentPositionMs + nudgeForwardMs).coerceAtMost(liveEdgeTargetMs)
        if (targetMs <= currentPositionMs + 500L) return null

        lastNudgeAtMs = nowMs
        consecutiveNudgesWithoutProgress++
        stallStartedAtMs = -1L
        stalledPositionMs = -1L
        return targetMs
    }
}
