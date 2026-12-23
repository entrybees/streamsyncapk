package com.example.ui.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.model.AutoPlayConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.math.min

data class SpeedTestResult(
    val measuredMbps: Double,
    val sustainableMbps: Double,
    val latencyMs: Long,
    val sourceLabel: String,
    val errorMessage: String? = null
)

/**
 * Estimates sustainable download throughput for the current device using:
 * 1. Passive EWMA samples collected from VOD Media3 playback bandwidth meters.
 * 2. Conservative Android ConnectivityManager link-speed hints when no direct measurement exists.
 * 3. User-triggered manual speed tests against a bounded public CDN payload.
 */
object NetworkSpeedEstimator {

    private const val EWMA_ALPHA = 0.30
    private const val MIN_VALID_SAMPLE_MBPS = 1.0
    private const val MAX_VALID_SAMPLE_MBPS = 2500.0
    private const val SPEED_TEST_BYTES = 15_000_000L // 15 MB bounded probe (time-capped at 4.5s)
    private const val SPEED_TEST_FALLBACK_BYTES = 5_000_000L
    private const val WARMUP_DISCARD_MS = 250L
    private const val MAX_PROBE_DURATION_MS = 4_500L
    const val AUTO_REFRESH_INTERVAL_MS = 24L * 60L * 60L * 1000L // 24 hours
    private const val SUSPICIOUS_DROP_RATIO = 0.50

    private val speedTestUrls = listOf(
        "Cloudflare CDN" to "https://speed.cloudflare.com/__down?bytes=$SPEED_TEST_BYTES",
        "Cloudflare Fallback" to "https://speed.cloudflare.com/__down?bytes=$SPEED_TEST_FALLBACK_BYTES"
    )

    /**
     * Smooths a new passive playback bandwidth sample into the device's running estimate.
     *
     * Because VOD playback is frequently rate-limited by the video's own bitrate, a full
     * ExoPlayer playback buffer, or a single throttled stream host, passive playback throughput
     * is only a LOWER BOUND on real internet capacity. Therefore passive samples may initialize
     * an unmeasured device or smoothly raise an underestimate, but NEVER drag an existing
     * measured speed downward.
     */
    fun recordPassiveSample(
        previousMbps: Double,
        newSampleMbps: Double
    ): Double {
        if (!newSampleMbps.isFinite() || newSampleMbps < MIN_VALID_SAMPLE_MBPS) {
            return previousMbps.coerceAtLeast(0.0)
        }
        val clamped = newSampleMbps.coerceIn(MIN_VALID_SAMPLE_MBPS, MAX_VALID_SAMPLE_MBPS)
        if (previousMbps <= 0.0) {
            // Discount first sample slightly to avoid over-optimistic burst readings
            return (clamped * 0.85).coerceAtLeast(MIN_VALID_SAMPLE_MBPS)
        }
        // Never allow buffer-throttled or low-bitrate VOD playback to poison a real measurement downward
        if (clamped <= previousMbps) {
            return previousMbps
        }
        // Prevent a single burst sample from jumping more than 1.75x in one step
        val boundedSample = clamped.coerceAtMost(previousMbps * 1.75)
        return (previousMbps * (1.0 - EWMA_ALPHA)) + (boundedSample * EWMA_ALPHA)
    }

    /**
     * Returns true when a device should run a quiet background CDN speed refresh
     * (either never measured yet, or last measurement is older than 24 hours).
     */
    fun shouldAutoRefreshSpeed(
        measuredSpeedMbps: Double,
        speedMeasuredAtMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (measuredSpeedMbps <= 0.0 || speedMeasuredAtMs <= 0L) return true
        return (nowMs - speedMeasuredAtMs) >= AUTO_REFRESH_INTERVAL_MS
    }

    /**
     * Resolves an automatic background speed test against the previously known speed.
     * If a background probe reports an abnormally low dip (<50% of previous), runs one
     * confirmation probe so a brief Wi-Fi/CDN hiccup never collapses AutoPlay stream selection.
     * Returns null if the probe failed and the previous measurement should be preserved.
     */
    suspend fun resolveAutoSpeedTestUpdate(
        previousMbps: Double,
        firstResult: SpeedTestResult,
        runConfirmationProbe: suspend () -> SpeedTestResult
    ): SpeedTestResult? {
        if (firstResult.errorMessage != null || firstResult.measuredMbps < MIN_VALID_SAMPLE_MBPS) {
            return null
        }
        if (previousMbps > 0.0 && firstResult.measuredMbps < previousMbps * SUSPICIOUS_DROP_RATIO) {
            val confirmation = runConfirmationProbe()
            if (confirmation.errorMessage == null && confirmation.measuredMbps >= MIN_VALID_SAMPLE_MBPS) {
                return if (confirmation.measuredMbps >= firstResult.measuredMbps) confirmation else firstResult
            }
            // Confirmation probe failed (transient network blip): keep the existing healthy estimate
            return null
        }
        return firstResult
    }

    /**
     * Returns a conservative baseline speed hint from Android's ConnectivityManager when no
     * playback or speed-test measurement is available yet.
     */
    fun estimateLinkSpeedHintMbps(context: Context): Double {
        return runCatching {
            val cm = context.applicationContext
                .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return 0.0
            val active = cm.activeNetwork ?: return 0.0
            val caps = cm.getNetworkCapabilities(active) ?: return 0.0
            val downstreamKbps = caps.linkDownstreamBandwidthKbps
            if (downstreamKbps <= 0) return 0.0
            val rawMbps = downstreamKbps / 1000.0
            // Android reports theoretical link speed; apply conservative transport discount
            val factor = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> 0.70
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> 0.55
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> 0.40
                else -> 0.45
            }
            (rawMbps * factor).coerceIn(3.0, 400.0)
        }.getOrDefault(0.0)
    }

    /**
     * Computes the effective sustainable speed (Mbps) used for AutoPlay stream eligibility,
     * applying optional user bandwidth cap and safety margin.
     */
    fun computeEffectiveSustainableMbps(
        measuredSpeedMbps: Double,
        linkSpeedHintMbps: Double,
        config: AutoPlayConfig
    ): Double {
        val rawEstimate = when {
            measuredSpeedMbps > 0.0 -> measuredSpeedMbps
            linkSpeedHintMbps > 0.0 -> linkSpeedHintMbps
            else -> 0.0
        }
        val capped = when {
            config.networkBandwidthCapMbps > 0.0 && rawEstimate > 0.0 ->
                min(rawEstimate, config.networkBandwidthCapMbps)
            config.networkBandwidthCapMbps > 0.0 ->
                config.networkBandwidthCapMbps
            else -> rawEstimate
        }
        if (capped <= 0.0) return 0.0
        val marginFactor = (1.0 - (config.networkSafetyMarginPercent.coerceIn(5, 70) / 100.0))
        return (capped * marginFactor).coerceAtLeast(1.0)
    }

    /**
     * Runs an on-demand bounded HTTP throughput test to estimate sustained download speed.
     * Discards initial TCP slow-start warmup bytes so slow-start ramp doesn't under-report
     * fast connections and brief spikes don't inflate results.
     */
    suspend fun runSpeedTest(
        config: AutoPlayConfig,
        baseClient: OkHttpClient = OkHttpClient()
    ): SpeedTestResult = withContext(Dispatchers.IO) {
        val client = baseClient.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .build()

        var lastError: String? = null
        for ((label, url) in speedTestUrls) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("Cache-Control", "no-cache")
                    .build()
                val startNs = System.nanoTime()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        lastError = "HTTP ${response.code}"
                        return@use
                    }
                    val headersNs = System.nanoTime()
                    val latencyMs = ((headersNs - startNs) / 1_000_000L).coerceAtLeast(1L)
                    val body = response.body ?: run {
                        lastError = "Empty test response"
                        return@use
                    }
                    val stream = body.byteStream()
                    val buffer = ByteArray(64 * 1024)
                    var totalBytes = 0L
                    var steadyBytes = 0L
                    var steadyStartNs = 0L
                    val readStartNs = System.nanoTime()
                    val maxDurationNs = TimeUnit.MILLISECONDS.toNanos(MAX_PROBE_DURATION_MS)

                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        val nowNs = System.nanoTime()
                        totalBytes += read
                        val elapsedMs = (nowNs - readStartNs) / 1_000_000L
                        if (elapsedMs >= WARMUP_DISCARD_MS) {
                            if (steadyStartNs == 0L) {
                                steadyStartNs = nowNs
                            } else {
                                steadyBytes += read
                            }
                        }
                        if (nowNs - readStartNs >= maxDurationNs) break
                    }

                    val endNs = System.nanoTime()
                    val measuredMbps = if (steadyStartNs > 0L && steadyBytes > 256_000L && endNs > steadyStartNs) {
                        val sec = (endNs - steadyStartNs) / 1_000_000_000.0
                        ((steadyBytes * 8.0) / (sec * 1_000_000.0))
                    } else if (totalBytes > 0L && endNs > readStartNs) {
                        val sec = (endNs - readStartNs) / 1_000_000_000.0
                        ((totalBytes * 8.0) / (sec * 1_000_000.0))
                    } else {
                        0.0
                    }

                    if (measuredMbps >= MIN_VALID_SAMPLE_MBPS) {
                        val clamped = measuredMbps.coerceIn(MIN_VALID_SAMPLE_MBPS, MAX_VALID_SAMPLE_MBPS)
                        val sustainable = computeEffectiveSustainableMbps(
                            measuredSpeedMbps = clamped,
                            linkSpeedHintMbps = 0.0,
                            config = config
                        )
                        return@withContext SpeedTestResult(
                            measuredMbps = clamped,
                            sustainableMbps = sustainable,
                            latencyMs = latencyMs,
                            sourceLabel = label
                        )
                    } else {
                        lastError = "Insufficient data received"
                    }
                }
            } catch (e: Exception) {
                lastError = e.localizedMessage ?: "Network probe failed"
            }
        }

        SpeedTestResult(
            measuredMbps = 0.0,
            sustainableMbps = 0.0,
            latencyMs = 0L,
            sourceLabel = "Unavailable",
            errorMessage = lastError ?: "Speed test failed. Check your internet connection."
        )
    }
}
