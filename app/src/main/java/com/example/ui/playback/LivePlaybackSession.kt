package com.example.ui.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.example.livetv.playback.Media3LivePlayback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared live IPTV playback session scoped above both the Live TV Guide preview and
 * the fullscreen [com.example.ui.screens.PlayerScreen].
 *
 * Uses strict surface ownership ([SurfaceOwner.FULLSCREEN] always overrides [SurfaceOwner.PREVIEW])
 * and Media3's official [PlayerView.switchTargetView] for instantaneous, flicker-free handoff
 * with zero reconnect, zero black-screen surface stealing, and zero 1-second pause.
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

    private var player: ExoPlayer? = null
    private var activeView: PlayerView? = null
    private var activeOwner: SurfaceOwner? = null
    private var fullscreenClaimed: Boolean = false

    private var activeChannelKeyInternal: String? = null
    private var requestedStreamUrl: String? = null
    private var activeStreamUrl: String? = null
    private var fallbackStreamUrl: String = ""
    private var activeTitle: String = ""
    @Volatile
    private var sessionActive: Boolean = true
    private var triedFallback: Boolean = false
    private var wasPlayingBeforeBackground: Boolean = false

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

    private val sessionListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val playing = player?.isPlaying == true
            _isBuffering.value = playbackState == Player.STATE_BUFFERING && !playing
            if (playbackState == Player.STATE_READY) {
                _errorMessage.value = null
                _isBuffering.value = false
            }
        }

        override fun onRenderedFirstFrame() {
            _isBuffering.value = false
        }

        override fun onIsPlayingChanged(playing: Boolean) {
            _isPlaying.value = playing
            if (playing) {
                _isBuffering.value = false
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val currentPlayer = player ?: return
            val primaryUrl = requestedStreamUrl.orEmpty()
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

        return ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(liveLoadControl)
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
     * If the same channel is already tuned and healthy, does NOT reconnect or rebuffer.
     */
    fun ensurePlaying(
        channelKey: String,
        streamUrl: String,
        fallbackUrl: String = "",
        title: String = "",
        muted: Boolean = false,
        preferredAudioLanguage: String = "und"
    ): ExoPlayer? {
        if (!sessionActive || streamUrl.isBlank()) return null
        val exo = getOrCreatePlayer(preferredAudioLanguage)

        val isSameChannel = (channelKey.isNotBlank() && activeChannelKeyInternal == channelKey) ||
            (requestedStreamUrl == streamUrl || activeStreamUrl == streamUrl)
        val isHealthy = exo.playerError == null &&
            exo.playbackState != Player.STATE_IDLE &&
            exo.playbackState != Player.STATE_ENDED

        exo.volume = if (muted) 0f else 1f

        if (isSameChannel && isHealthy) {
            activeTitle = title.ifBlank { activeTitle }
            if (fallbackUrl.isNotBlank()) fallbackStreamUrl = fallbackUrl
            _errorMessage.value = null
            _isBuffering.value = exo.playbackState == Player.STATE_BUFFERING && !exo.isPlaying
            _isPlaying.value = exo.isPlaying
            if (!exo.playWhenReady) {
                exo.playWhenReady = true
            }
            if (!exo.isPlaying && exo.playbackState == Player.STATE_READY) {
                exo.play()
            }
            return exo
        }

        activeChannelKeyInternal = channelKey.ifBlank { streamUrl }
        requestedStreamUrl = streamUrl
        activeStreamUrl = streamUrl
        fallbackStreamUrl = fallbackUrl
        activeTitle = title
        triedFallback = false
        _activeChannelKey.value = activeChannelKeyInternal
        _errorMessage.value = null
        _isBuffering.value = true

        Media3LivePlayback.play(exo, streamUrl, title)
        return exo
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
        player?.volume = if (muted) 0f else 1f
    }

    fun pauseForBackground() {
        val exo = player ?: return
        wasPlayingBeforeBackground = exo.playWhenReady || exo.isPlaying
        exo.playWhenReady = false
        exo.pause()
    }

    fun resumeFromBackground(shouldResume: Boolean) {
        val exo = player ?: return
        if (shouldResume && wasPlayingBeforeBackground && activeStreamUrl != null) {
            wasPlayingBeforeBackground = false
            exo.playWhenReady = true
            exo.play()
        }
    }

    /**
     * Stops playback, releases the underlying [ExoPlayer], and frees the IPTV connection slot.
     */
    fun stopAndRelease() {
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
        _activeChannelKey.value = null
        _isBuffering.value = false
        _isPlaying.value = false
        _errorMessage.value = null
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
}
