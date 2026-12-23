package com.example.livetv.backend

import org.json.JSONObject
import java.net.URLEncoder

data class GuideProgram(
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val description: String
)

/** Proprietary guide adapter based on the /api/guide and /api/epg calls observed in the APK. */
class BlackoutGuideRepository(private val transport: BlackoutTransport) {
    /** Returns null when the service is not marked guide_fix or backend says ready=false. */
    fun getCorrectedGuide(
        serviceId: String,
        username: String,
        password: String,
        streamId: String,
        limit: Int,
        servicePass: String,
        serviceHasGuideFix: Boolean
    ): List<GuideProgram>? {
        if (!serviceHasGuideFix) return null
        val body = JSONObject()
            .put("svc", serviceId)
            .put("u", username)
            .put("p", password)
            .put("sid", streamId)
            .put("n", limit)
            .toString()
        val envelope = transport.proxyRequest("POST", "/api/guide", servicePass = servicePass, body = body)
        val status = envelope.optInt("status", 200)
        if (status == 401 || status == 403) {
            throw IllegalStateException("Blackout guide API HTTP $status")
        }
        val rawBody = envelope.optString("body").ifBlank { "{}" }
        val result = JSONObject(rawBody)
        if (!result.optBoolean("ready")) return null
        val now = System.currentTimeMillis()
        return result.optJSONArray("items")?.let { array ->
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val start = item.optLong("start")
                    val end = item.optLong("end")
                    if (start > 0 && end >= now && end >= start) {
                        add(GuideProgram(item.optString("title"), start, end, item.optString("desc")))
                    }
                }
            }.sortedBy { it.startMillis }.take(limit)
        } ?: emptyList()
    }

    /** Public/global name-based EPG fallback. */
    fun getNameMatchedGuide(channelName: String, limit: Int, servicePass: String): List<GuideProgram> {
        val encoded = URLEncoder.encode(channelName, Charsets.UTF_8.name())
        val envelope = transport.proxyRequest("GET", "/api/epg?name=$encoded&n=$limit", servicePass = servicePass)
        val status = envelope.optInt("status", 200)
        if (status == 401 || status == 403) {
            throw IllegalStateException("Blackout EPG API HTTP $status")
        }
        val rawBody = envelope.optString("body").ifBlank { "{}" }
        val result = JSONObject(rawBody)
        return result.optJSONArray("items")?.let { array ->
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val start = item.optLong("start")
                    val end = item.optLong("end")
                    if (start > 0 && end > 0) {
                        add(GuideProgram(item.optString("title"), start, end, item.optString("desc")))
                    }
                }
            }.sortedBy { it.startMillis }.take(limit)
        } ?: emptyList()
    }
}
