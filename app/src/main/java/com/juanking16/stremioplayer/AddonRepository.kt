package com.juanking16.stremioplayer

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class AddonRepository(private val context: Context) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    fun loadAddons(): List<Addon> {
        val stored = context.getSharedPreferences("stremioplayer", Context.MODE_PRIVATE)
            .getString("addons", "[]") ?: "[]"
        val array = JSONArray(stored)
        return (0 until array.length()).mapNotNull { index ->
            runCatching {
                val item = array.getJSONObject(index)
                val catalogsJson = item.optJSONArray("catalogs") ?: JSONArray()
                val catalogs = (0 until catalogsJson.length()).mapNotNull { i ->
                    val c = catalogsJson.optJSONObject(i) ?: return@mapNotNull null
                    val extrasJson = c.optJSONArray("extras") ?: JSONArray()
                    val extras = (0 until extrasJson.length()).mapNotNull { extraIndex ->
                        val extra = extrasJson.optJSONObject(extraIndex) ?: return@mapNotNull null
                        CatalogExtra(
                            extra.optString("name"),
                            extra.optJSONArray("options").toStringList(),
                            extra.optBoolean("required", false)
                        )
                    }
                    CatalogRef(c.optString("type"), c.optString("id"), c.optString("name"), extras)
                }
                Addon(
                    item.getString("baseUrl"),
                    item.getString("manifestUrl"),
                    item.getString("id"),
                    item.getString("name"),
                    catalogs,
                    item.optJSONArray("streamTypes").toStringList(),
                    item.optJSONArray("streamIdPrefixes").toStringList()
                )
            }.getOrNull()
        }
    }

    fun saveAddons(addons: List<Addon>) {
        val array = JSONArray()
        addons.forEach { addon ->
            val catalogs = JSONArray()
            addon.catalogs.forEach { c ->
                val extras = JSONArray()
                c.extras.forEach { extra ->
                    extras.put(
                        JSONObject()
                            .put("name", extra.name)
                            .put("options", JSONArray(extra.options))
                            .put("required", extra.required)
                    )
                }
                catalogs.put(
                    JSONObject()
                        .put("type", c.type)
                        .put("id", c.id)
                        .put("name", c.name)
                        .put("extras", extras)
                )
            }
            array.put(
                JSONObject()
                    .put("baseUrl", addon.baseUrl)
                    .put("manifestUrl", addon.manifestUrl)
                    .put("id", addon.id)
                    .put("name", addon.name)
                    .put("catalogs", catalogs)
                    .put("streamTypes", JSONArray(addon.streamTypes))
                    .put("streamIdPrefixes", JSONArray(addon.streamIdPrefixes))
            )
        }
        context.getSharedPreferences("stremioplayer", Context.MODE_PRIVATE)
            .edit().putString("addons", array.toString()).apply()
    }

    fun installAddon(input: String): Addon {
        val parsed = Uri.parse(input)
        val loopback = parsed.host in listOf("127.0.0.1", "localhost", "10.0.2.2")
        require(parsed.scheme == "https" || (parsed.scheme == "http" && loopback)) {
            "La URL debe ser https:// (o http:// solo para servidores locales)."
        }
        val manifestUrl = if (input.trimEnd('/').endsWith("manifest.json")) input.trimEnd('/')
        else input.trimEnd('/') + "/manifest.json"
        val baseUrl = manifestUrl.substringBeforeLast("/")
        val json = fetchJson(manifestUrl)
        val id = json.optString("id").ifBlank { error("El manifiesto no contiene un ID válido.") }
        val name = json.optString("name").ifBlank { id }
        val catalogs = mutableListOf<CatalogRef>()
        val array = json.optJSONArray("catalogs") ?: JSONArray()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val type = item.optString("type")
            val catalogId = item.optString("id")
            if (type.isNotBlank() && catalogId.isNotBlank()) {
                val extrasJson = item.optJSONArray("extra") ?: JSONArray()
                val extras = (0 until extrasJson.length()).mapNotNull { index ->
                    val extra = extrasJson.optJSONObject(index) ?: return@mapNotNull null
                    CatalogExtra(
                        extra.optString("name"),
                        extra.optJSONArray("options").toStringList(),
                        extra.optBoolean("isRequired", false)
                    )
                }
                catalogs += CatalogRef(type, catalogId, item.optString("name").ifBlank { catalogId }, extras)
            }
        }
        val manifestTypes = json.optJSONArray("types").toStringList()
        val manifestPrefixes = json.optJSONArray("idPrefixes").toStringList()
        val streamTypes = mutableListOf<String>()
        val streamPrefixes = mutableListOf<String>()
        val resources = json.optJSONArray("resources") ?: JSONArray()
        for (i in 0 until resources.length()) {
            val resource = resources.opt(i)
            if (resource is String && resource == "stream") {
                streamTypes += manifestTypes
                streamPrefixes += manifestPrefixes
            } else if (resource is JSONObject && resource.optString("name") == "stream") {
                streamTypes += resource.optJSONArray("types").toStringList().ifEmpty { manifestTypes }
                streamPrefixes += resource.optJSONArray("idPrefixes").toStringList().ifEmpty { manifestPrefixes }
            }
        }
        return Addon(baseUrl, manifestUrl, id, name, catalogs, streamTypes.distinct(), streamPrefixes.distinct())
    }

    fun catalogEntries(addons: List<Addon>): List<CatalogEntry> =
        addons.flatMap { addon -> addon.catalogs.map { CatalogEntry(addon, it) } }

    suspend fun loadCatalogPage(entry: CatalogEntry, maxPages: Int): List<CatalogItem> =
        withContext(Dispatchers.IO) {
            loadPagedMetas(entry.addon, entry.catalog.type, entry.catalog.id, null, entry.catalog.name, maxPages)
        }

    suspend fun homeRows(addons: List<Addon>): GroupedItems = coroutineScope {
        val gate = Semaphore(6)
        val entries = catalogEntries(addons).take(16)
        val pages = entries.map { entry ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    runCatching { loadCatalogPage(entry, maxPages = 1) }.getOrDefault(emptyList())
                }
            }
        }.awaitAll().flatten()
        group(pages).let { grouped ->
            GroupedItems(
                movies = grouped.movies.take(30),
                series = grouped.series.take(30),
                anime = grouped.anime.take(30)
            )
        }
    }

    suspend fun search(addons: List<Addon>, query: String): GroupedItems = coroutineScope {
        val gate = Semaphore(6)
        val tasks = addons.flatMap { addon ->
            addon.catalogs.map { catalog ->
                async(Dispatchers.IO) {
                    gate.withPermit {
                        runCatching {
                            if (catalog.supportsSearch) {
                                loadPagedMetas(addon, catalog.type, catalog.id, query, catalog.name, maxPages = 3)
                            } else {
                                loadPagedMetas(addon, catalog.type, catalog.id, null, catalog.name, maxPages = 4)
                                    .filter { SearchUtils.matches(query, it.name) }
                            }
                        }.getOrDefault(emptyList())
                    }
                }
            }
        }
        group(tasks.awaitAll().flatten())
    }

    suspend fun loadEpisodes(addon: Addon, item: CatalogItem): List<EpisodeItem> =
        withContext(Dispatchers.IO) {
            val type = if (item.type.equals("anime", true)) "anime" else "series"
            val detail = fetchJson("${addon.baseUrl}/meta/$type/${Uri.encode(item.id, ":")}.json")
                .optJSONObject("meta") ?: return@withContext emptyList()
            val videos = detail.optJSONArray("videos") ?: JSONArray()
            (0 until videos.length()).mapNotNull { index ->
                val video = videos.optJSONObject(index) ?: return@mapNotNull null
                val id = video.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val season = video.optInt("season", 1)
                val number = video.optInt("episode", index + 1)
                EpisodeItem(
                    id = id,
                    title = video.optString("title").ifBlank { "Episodio $number" },
                    season = season,
                    number = number,
                    thumbnail = video.optString("thumbnail")
                        .takeIf { it.startsWith("https://") || it.startsWith("http://") },
                    overview = video.optString("overview").takeIf { it.isNotBlank() }
                )
            }.sortedWith(compareBy<EpisodeItem> { it.season }.thenBy { it.number })
        }

    suspend fun loadStreams(addons: List<Addon>, item: CatalogItem): List<StreamSource> = coroutineScope {
        val gate = Semaphore(6)
        val sources = addons.filter { supportsStream(it, item) }.map { addon ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    runCatching {
                        val url = "${addon.baseUrl}/stream/${item.type}/${Uri.encode(item.id, ":")}.json"
                        val array = fetchJson(url).optJSONArray("streams") ?: JSONArray()
                        (0 until array.length()).mapNotNull { i ->
                            array.optJSONObject(i)?.let { StreamSource.from(it, addon.name) }
                        }
                    }.getOrDefault(emptyList())
                }
            }
        }.awaitAll().flatten()
        sources.sortedByDescending { it.isDirect }
    }

    fun supportsStream(addon: Addon, item: CatalogItem): Boolean =
        item.type in addon.streamTypes &&
            (addon.streamIdPrefixes.isEmpty() || addon.streamIdPrefixes.any { item.id.startsWith(it) })

    private fun group(items: List<CatalogItem>): GroupedItems {
        val dedup = linkedMapOf<String, CatalogItem>()
        items.forEach { dedup.putIfAbsent(it.type + "|" + it.id, it) }
        val movies = mutableListOf<CatalogItem>()
        val series = mutableListOf<CatalogItem>()
        val anime = mutableListOf<CatalogItem>()
        dedup.values.forEach { item ->
            when {
                item.isAnime -> anime += item
                item.type.equals("movie", true) -> movies += item
                else -> series += item
            }
        }
        return GroupedItems(movies, series, anime)
    }

    private fun loadPagedMetas(
        addon: Addon,
        type: String,
        catalogId: String,
        query: String?,
        catalogName: String,
        maxPages: Int
    ): List<CatalogItem> {
        val encodedQuery = query?.let { "/search=" + Uri.encode(it) } ?: ""
        val firstUrl = addon.baseUrl + "/catalog/" + type + "/" + Uri.encode(catalogId) + encodedQuery + ".json"
        val firstMetas = fetchJson(firstUrl).optJSONArray("metas") ?: JSONArray()
        if (firstMetas.length() == 0) return emptyList()
        val results = linkedMapOf<String, CatalogItem>()
        fun addPage(array: JSONArray) {
            for (i in 0 until array.length()) {
                val meta = array.optJSONObject(i) ?: continue
                val id = meta.optString("id")
                if (id.isBlank()) continue
                val itemType = meta.optString("type", type)
                val genres = meta.optJSONArray("genres").toStringList()
                results[itemType + "|" + id] = CatalogItem(
                    type = itemType,
                    id = id,
                    name = meta.optString("name", "Sin título"),
                    poster = meta.optString("poster")
                        .takeIf { it.startsWith("https://") || it.startsWith("http://") },
                    description = meta.optString("description").takeIf { it.isNotBlank() },
                    year = meta.optString("releaseInfo").takeIf { it.isNotBlank() }
                        ?: meta.optString("year").takeIf { it.isNotBlank() },
                    genres = genres,
                    sourceCatalogName = catalogName,
                    sourceAddonId = addon.id,
                    isAnime = AnimeClassifier.isAnimeItem(itemType, genres, catalogName, catalogId)
                )
            }
        }
        addPage(firstMetas)
        val pageSize = firstMetas.length().coerceAtLeast(1)
        for (page in 1..maxPages.coerceAtLeast(1)) {
            val url = "$firstUrl?skip=${page * pageSize}"
            val next = try {
                fetchJson(url).optJSONArray("metas") ?: JSONArray()
            } catch (_: Exception) {
                break
            }
            if (next.length() == 0) break
            val before = results.size
            addPage(next)
            if (results.size == before || next.length() < pageSize) break
        }
        return results.values.toList()
    }

    private fun fetchJson(url: String): JSONObject {
        val request = Request.Builder().url(url).get().build()
        val body = http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Error HTTP ${response.code} al consultar el complemento.")
            response.body?.string() ?: error("Respuesta vacía del complemento.")
        }
        return JSONObject(body)
    }
}
