package com.juanking16.stremioplayer

import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

object MagnetBuilder {

    fun build(stream: JSONObject, hash: String): String {
        val title = stream.optString("title").ifBlank { stream.optString("name", "Stremio media") }
        val magnet = StringBuilder("magnet:?xt=urn:btih:$hash")
        magnet.append("&dn=").append(URLEncoder.encode(title, "UTF-8"))
        val sources = stream.optJSONArray("sources")
        if (sources != null) for (i in 0 until sources.length()) {
            val source = sources.optString(i)
            val tracker = when {
                source.startsWith("tracker:") -> source.removePrefix("tracker:")
                source.startsWith("udp://") || source.startsWith("http://") || source.startsWith("https://") -> source
                else -> ""
            }
            if (tracker.isNotBlank()) magnet.append("&tr=").append(URLEncoder.encode(tracker, "UTF-8"))
        }
        return magnet.toString()
    }

    fun isVideo(path: String): Boolean {
        val value = path.lowercase(Locale.US)
        return listOf(".mp4", ".mkv", ".avi", ".mov", ".webm", ".m4v", ".mpeg", ".mpg").any(value::endsWith)
    }
}
