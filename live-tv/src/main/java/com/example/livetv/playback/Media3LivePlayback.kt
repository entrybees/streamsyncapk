package com.example.livetv.playback

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.ExoPlayer

/** Hands a selected live URL to the host app's existing Media3 player. */
object Media3LivePlayback {
    fun play(player: ExoPlayer, url: String, title: String) {
        val item = MediaItem.Builder()
            .setUri(Uri.parse(url))
            .setMediaId(title)
            .setMimeType(if (url.substringBefore('?').endsWith(".m3u8", true)) MimeTypes.APPLICATION_M3U8 else null)
            .build()
        player.setMediaItem(item)
        player.prepare()
        player.play()
    }
}
