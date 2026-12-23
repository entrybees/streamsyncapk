package com.example.livetv.data

import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import org.json.JSONArray
import org.json.JSONObject

/** Standard Xtream Codes live catalog adapter; credentials are supplied by the host app. */
class XtreamLiveRepository(
    private val serverUrl: String,
    private val username: String,
    private val password: String,
    private val http: OkHttpClient = OkHttpClient()
) {
    fun categories(): List<LiveCategory> = get("get_live_categories").toObjects().map {
        LiveCategory(it.optString("category_id"), it.optString("category_name"))
    }

    fun channels(): List<LiveChannel> = get("get_live_streams").toObjects().map { item ->
        LiveChannel(
            id = item.optString("stream_id"),
            name = item.optString("name"),
            iconUrl = item.optString("stream_icon").takeIf(String::isNotBlank),
            categoryId = item.optString("category_id").takeIf(String::isNotBlank),
            hasArchive = item.optInt("tv_archive") == 1,
            archiveDurationDays = item.optInt("tv_archive_duration")
        )
    }

    fun liveUrls(channel: LiveChannel): List<String> {
        val root = serverUrl.trimEnd('/')
        val user = URLEncoder.encode(username, Charsets.UTF_8.name())
        val pass = URLEncoder.encode(password, Charsets.UTF_8.name())
        return listOf("$root/live/$user/$pass/${channel.id}.ts", "$root/live/$user/$pass/${channel.id}.m3u8")
    }

    private fun get(action: String): JSONArray {
        val root = serverUrl.trimEnd('/')
        val url = "$root/player_api.php?username=${URLEncoder.encode(username, "UTF-8")}" +
            "&password=${URLEncoder.encode(password, "UTF-8")}&action=$action"
        val request = Request.Builder().url(url).get().build()
        http.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "Provider HTTP ${response.code}" }
            return JSONArray(response.body?.string() ?: "[]")
        }
    }

    private fun JSONArray.toObjects(): List<JSONObject> = buildList {
        for (i in 0 until length()) optJSONObject(i)?.let(::add)
    }
}
