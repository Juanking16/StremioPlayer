package com.juanking16.stremioplayer

import org.json.JSONArray
import org.json.JSONObject

data class CatalogExtra(
    val name: String,
    val options: List<String> = emptyList(),
    val required: Boolean = false
)

data class CatalogRef(
    val type: String,
    val id: String,
    val name: String,
    val extras: List<CatalogExtra> = emptyList()
) {
    val supportsSearch: Boolean
        get() = extras.any { it.name.equals("search", ignoreCase = true) }
}

data class Addon(
    val baseUrl: String,
    val manifestUrl: String,
    val id: String,
    val name: String,
    val catalogs: List<CatalogRef>,
    val streamTypes: List<String>,
    val streamIdPrefixes: List<String>
)

data class CatalogItem(
    val type: String,
    val id: String,
    val name: String,
    val poster: String?,
    val description: String? = null,
    val year: String? = null,
    val genres: List<String> = emptyList(),
    val sourceCatalogName: String? = null,
    val sourceAddonId: String? = null,
    val isAnime: Boolean = false
) {
    val isSeries: Boolean
        get() = type.equals("series", ignoreCase = true) || type.equals("anime", ignoreCase = true)
}

data class EpisodeItem(
    val id: String,
    val title: String,
    val season: Int,
    val number: Int,
    val thumbnail: String? = null,
    val overview: String? = null
)

data class StreamSource(
    val title: String,
    val addonName: String,
    val url: String?,
    val infoHash: String?,
    val fileIdx: Int,
    val headers: Map<String, String>,
    val raw: JSONObject
) {
    val isDirect: Boolean
        get() = url != null && (url.startsWith("https://") || url.startsWith("http://"))
    val isTorrent: Boolean
        get() = !infoHash.isNullOrBlank()

    companion object {
        fun from(json: JSONObject, addonName: String): StreamSource {
            val headers = json.optJSONObject("behaviorHints")
                ?.optJSONObject("proxyHeaders")
                ?.optJSONObject("request")
                ?.toStringMap()
                ?: json.optJSONObject("headers")?.toStringMap()
                ?: emptyMap()
            return StreamSource(
                title = json.optString("title").ifBlank { json.optString("name", "Fuente") },
                addonName = addonName,
                url = json.optString("url").takeIf { it.isNotBlank() },
                infoHash = json.optString("infoHash").takeIf { it.isNotBlank() },
                fileIdx = json.optInt("fileIdx", -1),
                headers = headers,
                raw = json
            )
        }
    }
}

data class CatalogEntry(val addon: Addon, val catalog: CatalogRef)

data class GroupedItems(
    val movies: List<CatalogItem> = emptyList(),
    val series: List<CatalogItem> = emptyList(),
    val anime: List<CatalogItem> = emptyList()
) {
    val total: Int get() = movies.size + series.size + anime.size
    val isEmpty: Boolean get() = total == 0
}

fun JSONObject?.toStringMap(): Map<String, String> {
    if (this == null) return emptyMap()
    return keys().asSequence()
        .mapNotNull { key -> optString(key).takeIf { it.isNotBlank() }?.let { key to it } }
        .toMap()
}

fun JSONArray?.toStringList(): List<String> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { optString(it).takeIf(String::isNotBlank) }
}
