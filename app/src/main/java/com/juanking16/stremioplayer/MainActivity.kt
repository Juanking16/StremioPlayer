package com.juanking16.stremioplayer

import android.content.Context
import android.os.Bundle
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private val Background = Color(0xFF080808)
private val Panel = Color(0xFF181818)
private val Purple = Color(0xFFE50914)
private val PurpleDeep = Color(0xFF831010)
private val SurfaceSoft = Color(0xFF202020)
private val Muted = Color(0xFFB3B3B3)
private val White = Color.White
private val http = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(25, TimeUnit.SECONDS)
    .build()

private data class CatalogRef(val type: String, val id: String, val name: String)
private data class Addon(
    val baseUrl: String,
    val manifestUrl: String,
    val id: String,
    val name: String,
    val catalogs: List<CatalogRef>,
    val streamTypes: List<String>,
    val streamIdPrefixes: List<String>
)
private data class CatalogItem(val type: String, val id: String, val name: String, val poster: String?, val description: String? = null, val year: String? = null, val genres: List<String> = emptyList(), val sourceCatalogName: String? = null)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { StremioPlayerApp() } }
    }
}

@Composable
private fun StremioPlayerApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var addons by remember { mutableStateOf(loadAddons(context)) }
    var addonUrl by remember { mutableStateOf("") }
    var selectedAddon by remember { mutableStateOf<Addon?>(null) }
    var selectedCatalog by remember { mutableStateOf<CatalogRef?>(null) }
    var catalogItems by remember { mutableStateOf<List<CatalogItem>>(emptyList()) }
    var catalogSources by remember { mutableStateOf<Map<String, Addon>>(emptyMap()) }
    var metaItems by remember { mutableStateOf<List<CatalogItem>>(emptyList()) }
    var selectedItem by remember { mutableStateOf<CatalogItem?>(null) }
    var streams by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var playingUrl by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("Añade la URL del manifiesto de un complemento.") }
    var loading by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var activeSection by remember { mutableStateOf("Todo") }
    var showSettings by remember { mutableStateOf(false) }
    val preferences = remember { context.getSharedPreferences("stremioplayer_settings", Context.MODE_PRIVATE) }
    var autoPlay by remember { mutableStateOf(preferences.getBoolean("auto_play", true)) }
    var showTorrentSources by remember { mutableStateOf(preferences.getBoolean("show_torrent_sources", true)) }

    fun launchTask(task: suspend () -> Unit) {
        scope.launch {
            loading = true
            try { task() } catch (e: Exception) {
                status = e.message ?: "No se pudo completar la operación."
            } finally { loading = false }
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Background) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Box(modifier = Modifier.background(Brush.linearGradient(listOf(Purple, PurpleDeep)), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 9.dp)) {
                        Text("S", color = White, fontSize = 20.sp, fontWeight = FontWeight.Black)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text("NETFLIX", color = Purple, fontSize = 21.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Black)
                        Text("STREMIO PLAYER", color = Muted, fontSize = 8.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Button(onClick = { showSettings = !showSettings }, colors = ButtonDefaults.buttonColors(containerColor = SurfaceSoft), border = BorderStroke(1.dp, Color(0xFF393044))) {
                    Text(if (showSettings) "✕" else "⚙", color = White, fontSize = 17.sp)
                }
            }
            Box(modifier = Modifier.fillMaxWidth().height(300.dp).background(Panel, RoundedCornerShape(4.dp))) {
                val featured = selectedItem ?: metaItems.firstOrNull()
                featured?.poster?.let { poster ->
                    AsyncImage(model = poster, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xEE080808)))))
                Column(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("STREMIOPLAYER ORIGINAL", color = Color(0xFFE50914), fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Black)
                    Text(featured?.name ?: "Películas y series", color = White, fontSize = 27.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2)
                    Text(featured?.description?.takeIf { it.isNotBlank() } ?: "Descubre contenido de tus complementos.", color = White, fontSize = 12.sp, maxLines = 2)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { featured?.let { selectedItem = it } }, enabled = featured != null, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)) { Text("▶  Explorar") }
                        Text("${addons.size} complementos", color = White, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterVertically))
                    }
                }
            }
            if (showSettings) {
                Column(modifier = Modifier.fillMaxWidth().background(SurfaceSoft, RoundedCornerShape(18.dp)).border(1.dp, Color(0xFF393044), RoundedCornerShape(18.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Ajustes de reproducción", color = White, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Reproducción automática", color = White)
                            Text("Iniciar el vídeo al abrir el reproductor", color = Muted, fontSize = 11.sp)
                        }
                        Switch(checked = autoPlay, onCheckedChange = {
                            autoPlay = it
                            preferences.edit().putBoolean("auto_play", it).apply()
                        })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Mostrar fuentes torrent", color = White)
                            Text("Mostrar fuentes que requieren descarga torrent", color = Muted, fontSize = 11.sp)
                        }
                        Switch(checked = showTorrentSources, onCheckedChange = {
                            showTorrentSources = it
                            preferences.edit().putBoolean("show_torrent_sources", it).apply()
                        })
                    }
                }
            }

            if (showSettings) {
                SectionTitle("GESTIONAR COMPLEMENTOS")
                OutlinedTextField(
                    value = addonUrl,
                    onValueChange = { addonUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("URL del manifiesto") },
                    placeholder = { Text("https://servidor/manifest.json") },
                    singleLine = true
                )
                Button(
                    onClick = {
                        val input = addonUrl.trim()
                        if (input.isBlank()) {
                            status = "Escribe la URL del manifiesto."
                        } else launchTask {
                            val addon = withContext(Dispatchers.IO) { installAddon(input) }
                            if (addons.any { it.id == addon.id || it.manifestUrl == addon.manifestUrl }) {
                                status = "Ese complemento ya está instalado."
                            } else {
                                addons = addons + addon
                                saveAddons(context, addons)
                                addonUrl = ""
                                status = "Complemento instalado: ${addon.name}"
                            }
                        }
                    },
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Purple)
                ) { Text(if (loading) "Consultando…" else "Validar e instalar") }
    
                if (addons.isEmpty()) {
                    Text("Todavía no has instalado complementos.", color = Muted)
                } else {
                    addons.forEach { addon ->
                        Column(
                            modifier = Modifier.fillMaxWidth().background(SurfaceSoft, RoundedCornerShape(18.dp)).border(1.dp, Color(0xFF393044), RoundedCornerShape(18.dp)).padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(addon.name, color = White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            Text("ID: ${addon.id}", color = Muted, fontSize = 11.sp)
                            Text(addon.manifestUrl, color = Muted, fontSize = 11.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        selectedAddon = addon
                                        selectedCatalog = null
                                        selectedItem = null
                                        streams = emptyList()
                                        launchTask {
                                            val catalogs = withContext(Dispatchers.IO) { loadCatalogItems(addon) }
                                            catalogItems = catalogs
                                            metaItems = emptyList()
                                            status = if (catalogs.isEmpty()) "El complemento no publicó catálogos compatibles." else "Catálogos cargados desde ${addon.name}."
                                        }
                                    },
                                    enabled = !loading,
                                    colors = ButtonDefaults.buttonColors(containerColor = Purple)
                                ) { Text("Explorar") }
                                Button(
                                    onClick = {
                                        addons = addons.filterNot { it.manifestUrl == addon.manifestUrl }
                                        saveAddons(context, addons)
                                        if (selectedAddon?.manifestUrl == addon.manifestUrl) {
                                            selectedAddon = null
                                            catalogItems = emptyList()
                                            metaItems = emptyList()
                                            streams = emptyList()
                                        }
                                        status = "Complemento eliminado."
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF393142))
                                ) { Text("Eliminar") }
                            }
                        }
                    }
                }
    
    
            }
            SectionTitle("DESCUBRE")
            Button(onClick = {
                if (addons.isEmpty()) status = "Instala al menos un complemento."
                else launchTask {
                    val loaded = withContext(Dispatchers.IO) {
                        addons.flatMap { addon -> addon.catalogs.map { catalog ->
                            addon to CatalogItem(catalog.type, catalog.id, catalog.name, null)
                        } }
                    }
                    catalogItems = loaded.map { it.second }
                    catalogSources = loaded.associate { (addon, item) -> "${addon.id}|${item.type}|${item.id}|${item.name}" to addon }
                    selectedAddon = null
                    selectedCatalog = null
                    metaItems = emptyList()
                    status = "Catálogos detectados: ${loaded.size} en ${addons.size} complementos."
                }
            }, enabled = !loading && addons.isNotEmpty(), colors = ButtonDefaults.buttonColors(containerColor = Purple), modifier = Modifier.fillMaxWidth()) {
                Text("Explorar catálogos de todos los complementos")
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Todo", "Películas", "Series", "Anime").forEach { section ->
                    Button(onClick = { activeSection = section }, colors = ButtonDefaults.buttonColors(containerColor = if (activeSection == section) Purple else Panel), modifier = Modifier.weight(1f)) {
                        Text(section, color = White, fontSize = 10.sp)
                    }
                }
            }
            if (catalogItems.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(catalogItems) { item ->
                        Button(
                            onClick = {
                                selectedCatalog = CatalogRef(item.type, item.id, item.name)
                                selectedAddon = addons.firstOrNull { it.catalogs.any { c -> c.id == item.id && c.type == item.type && c.name == item.name } }
                                    ?: catalogSources["${addons.firstOrNull { a -> a.catalogs.any { c -> c.id == item.id && c.type == item.type && c.name == item.name } }?.id.orEmpty()}|${item.type}|${item.id}|${item.name}"]
                                selectedItem = null
                                streams = emptyList()
                                launchTask {
                                    val source = selectedAddon ?: error("No se pudo identificar el complemento de este catálogo.")
                                    val result = withContext(Dispatchers.IO) { loadMetaItems(source, item) }
                                    metaItems = result
                                    status = "Títulos encontrados: ${result.size}"
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = if (selectedCatalog?.id == item.id) Purple else Panel)
                        ) { Text(item.name, color = White, maxLines = 1) }
                    }
                }
            } else {
                Text("Abre Ajustes para instalar o gestionar complementos.", color = Muted)
            }

            SectionTitle("BUSCAR EN TODOS LOS COMPLEMENTOS")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = searchQuery, onValueChange = { searchQuery = it }, modifier = Modifier.weight(1f), label = { Text("Película, serie o anime") }, singleLine = true)
                Button(onClick = {
                    val query = searchQuery.trim()
                    if (query.isBlank()) status = "Escribe un título para buscar."
                    else if (addons.isEmpty()) status = "Instala al menos un complemento."
                    else launchTask {
                        val result = withContext(Dispatchers.IO) { searchAcrossAddons(addons, query, activeSection) }
                        metaItems = result
                        selectedItem = null
                        streams = emptyList()
                        status = "Se encontraron " + result.size + " títulos en los catálogos consultados."
                    }
                }, enabled = !loading, colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Text("Buscar") }
            }
            val visibleItems = metaItems.filter { item ->
                when (activeSection) {
                    "Películas" -> item.type == "movie"
                    "Series" -> item.type == "series" && !isAnimeItem(item)
                    "Anime" -> isAnimeItem(item)
                    else -> true
                }
            }
            if (visibleItems.isNotEmpty()) {
                SectionTitle(when (activeSection) {
                    "Películas" -> "PELÍCULAS"
                    "Series" -> "SERIES"
                    "Anime" -> "ANIME"
                    else -> "RECOMENDADOS PARA TI"
                })
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(visibleItems) { item ->
                        Column(
                            modifier = Modifier.width(132.dp).clickable {
                                selectedItem = item
                                launchTask {
                                    val compatible = addons.filter { supportsStream(it, item) }
                                    val found = withContext(Dispatchers.IO) {
                                        compatible.flatMap { sourceAddon ->
                                            runCatching { loadStreams(sourceAddon, item).map { stream ->
                                                JSONObject(stream.toString()).put("_addonName", sourceAddon.name)
                                            } }.getOrElse { emptyList() }
                                        }
                                    }
                                    streams = found
                                    status = if (found.isEmpty()) "No hay fuentes para ${item.name}. El catálogo puede no tener proveedor de reproducción compatible." else "Fuentes encontradas: ${found.size}"
                                }
                            },
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AsyncImage(model = item.poster, contentDescription = "Portada de ${item.name}", modifier = Modifier.fillMaxWidth().height(195.dp).background(Panel, RoundedCornerShape(4.dp)), contentScale = ContentScale.Crop)
                            Text(item.name, color = White, fontWeight = FontWeight.SemiBold, maxLines = 2, fontSize = 12.sp)
                            item.year?.takeIf { it.isNotBlank() }?.let { Text(it, color = Muted, fontSize = 10.sp) }
                        }
                    }
                }
            } else if (metaItems.isEmpty()) {
                Text("Selecciona un catálogo para cargar películas y series.", color = Muted, fontSize = 12.sp)
            }
            if (selectedItem != null) {
                SectionTitle("DETALLES")
                Box(modifier = Modifier.fillMaxWidth().height(250.dp).background(Panel, RoundedCornerShape(18.dp)).border(1.dp, Color(0xFF49365F), RoundedCornerShape(18.dp))) {
                    selectedItem!!.poster?.let { poster ->
                        AsyncImage(model = poster, contentDescription = null, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.28f }, contentScale = ContentScale.Crop)
                    }
                    Column(modifier = Modifier.fillMaxSize().background(Color(0x990B0912), RoundedCornerShape(14.dp)).padding(16.dp), verticalArrangement = Arrangement.Bottom) {
                        Text(selectedItem!!.name, color = White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        selectedItem!!.year?.let { Text(it, color = Muted, fontSize = 12.sp) }
                        selectedItem!!.description?.takeIf { it.isNotBlank() }?.let { Text(it, color = White, fontSize = 12.sp, maxLines = 4) }
                        selectedItem!!.genres.takeIf { it.isNotEmpty() }?.let { Text(it.joinToString(" · "), color = Purple, fontSize = 12.sp) }
                    }
                }
            }

            if (selectedItem != null) {
                SectionTitle("FUENTES DISPONIBLES")
                streams.forEachIndexed { index, stream ->
                    val title = stream.optString("title", stream.optString("name", "Fuente ${index + 1}"))
                    val url = stream.optString("url", "")
                    val infoHash = stream.optString("infoHash", "")
                    Column(
                        modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(title, color = White, fontWeight = FontWeight.SemiBold)
                        Text(stream.optString("_addonName", stream.optString("name", "Complemento")), color = Muted, fontSize = 12.sp)
                        if (url.startsWith("http://") || url.startsWith("https://")) {
                            Button(
                                onClick = { playingUrl = url },
                                colors = ButtonDefaults.buttonColors(containerColor = Purple)
                            ) { Text("Reproducir") }
                        } else if (infoHash.isNotBlank() && showTorrentSources) {
                            Button(
                                onClick = {
                                    launchTask {
                                        status = "Conectando con la red torrent y descargando el archivo…"
                                        val file = TorrentEngine.downloadAndWait(context, stream)
                                        playingUrl = Uri.fromFile(file).toString()
                                        status = "Descarga completada. Reproduciendo " + file.name
                                    }
                                },
                                enabled = !loading,
                                colors = ButtonDefaults.buttonColors(containerColor = Purple)
                            ) { Text("Descargar y reproducir") }
                            Text("El archivo se descarga en el almacenamiento privado y se reproduce al terminar.", color = Muted, fontSize = 12.sp)
                        } else {
                            Text("Fuente sin URL directa compatible.", color = Muted, fontSize = 12.sp)
                        }
                    }
                }
            }

            if (playingUrl != null) {
                SectionTitle("REPRODUCTOR")
                Box(modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).padding(8.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        selectedItem?.poster?.let { poster ->
                            AsyncImage(model = poster, contentDescription = "Portada de fondo", modifier = Modifier.fillMaxWidth().height(110.dp).graphicsLayer { alpha = 0.72f }, contentScale = ContentScale.Crop)
                        }
                        selectedItem?.let { Text(it.name, color = White, fontWeight = FontWeight.Bold) }
                        VideoPlayer(url = playingUrl!!, autoPlay = autoPlay)
                    }
                }
                Button(onClick = { playingUrl = null }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF393142))) {
                    Text("Cerrar reproductor")
                }
            }

            Text(status, color = Muted, fontSize = 12.sp)
            Text("STREMIOPLAYER · EXPERIENCIA CINEMATOGRÁFICA 0.5.0", color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun SectionTitle(value: String) {
    Spacer(Modifier.height(6.dp))
    Text(value, color = Color(0xFFE50914), fontSize = 11.sp, letterSpacing = 1.7.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun VideoPlayer(url: String, autoPlay: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var playbackError by remember(url) { mutableStateOf<String?>(null) }
    val player = remember(url) {
        val renderers = DefaultRenderersFactory(context).setEnableDecoderFallback(true)
        ExoPlayer.Builder(context, renderers).build().apply {
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    playbackError = "Error ${error.errorCodeName}: ${error.message ?: "No se pudo decodificar el vídeo"}"
                }
            })
            setMediaItem(MediaItem.fromUri(url))
            prepare()
            playWhenReady = autoPlay
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AndroidView(
            factory = { viewContext -> PlayerView(viewContext).apply {
                this.player = player
                useController = true
                setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                setKeepContentOnPlayerReset(true)
                setShutterBackgroundColor(android.graphics.Color.BLACK)
            } },
            modifier = Modifier.fillMaxWidth().height(220.dp)
        )
        playbackError?.let { Text(it, color = Color(0xFFFF8A8A), fontSize = 12.sp) }
    }
}

private fun installAddon(input: String): Addon {
    val parsed = Uri.parse(input)
    require(parsed.scheme == "https" || parsed.scheme == "http") { "La URL debe comenzar con https:// o http://." }
    val manifestUrl = if (input.trimEnd('/').endsWith("manifest.json")) input.trimEnd('/') else input.trimEnd('/') + "/manifest.json"
    val baseUrl = manifestUrl.substringBeforeLast("/")
    val request = Request.Builder().url(manifestUrl).get().build()
    val body = http.newCall(request).execute().use { response ->
        if (!response.isSuccessful) error("El servidor respondió HTTP ${response.code}.")
        response.body?.string() ?: error("El manifiesto llegó vacío.")
    }
    val json = JSONObject(body)
    val id = json.optString("id").ifBlank { error("El manifiesto no contiene un ID válido.") }
    val name = json.optString("name").ifBlank { id }
    val catalogs = mutableListOf<CatalogRef>()
    val array = json.optJSONArray("catalogs") ?: JSONArray()
    for (i in 0 until array.length()) {
        val item = array.optJSONObject(i) ?: continue
        val type = item.optString("type")
        val catalogId = item.optString("id")
        if (type.isNotBlank() && catalogId.isNotBlank()) {
            catalogs += CatalogRef(type, catalogId, item.optString("name").ifBlank { catalogId })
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
            val types = resource.optJSONArray("types").toStringList().ifEmpty { manifestTypes }
            val prefixes = resource.optJSONArray("idPrefixes").toStringList().ifEmpty { manifestPrefixes }
            streamTypes += types
            streamPrefixes += prefixes
        }
    }
    return Addon(baseUrl, manifestUrl, id, name, catalogs, streamTypes.distinct(), streamPrefixes.distinct())
}

private fun loadCatalogItems(addon: Addon): List<CatalogItem> =
    addon.catalogs.map { CatalogItem(it.type, it.id, it.name, null) }

private fun loadMetaItems(addon: Addon, catalog: CatalogItem): List<CatalogItem> =
    loadPagedMetas(addon, catalog.type, catalog.id, null, catalog.name)

private fun loadPagedMetas(addon: Addon, type: String, catalogId: String, query: String?, catalogName: String): List<CatalogItem> {
    val encodedId = Uri.encode(catalogId)
    val encodedQuery = query?.let { "/search=" + Uri.encode(it) } ?: ""
    val firstUrl = addon.baseUrl + "/catalog/" + type + "/" + encodedId + encodedQuery + ".json"
    val firstMetas = fetchJson(firstUrl).optJSONArray("metas") ?: JSONArray()
    if (firstMetas.length() == 0) return emptyList()
    val results = linkedMapOf<String, CatalogItem>()
    fun addPage(array: JSONArray) {
        for (i in 0 until array.length()) {
            val meta = array.optJSONObject(i) ?: continue
            val id = meta.optString("id")
            if (id.isBlank()) continue
            val itemType = meta.optString("type", type)
            results[itemType + "|" + id] = CatalogItem(
                itemType, id, meta.optString("name", "Sin título"),
                meta.optString("poster").takeIf { it.startsWith("https://") || it.startsWith("http://") },
                meta.optString("description").takeIf { it.isNotBlank() },
                meta.optString("releaseInfo").takeIf { it.isNotBlank() } ?: meta.optString("year").takeIf { it.isNotBlank() },
                meta.optJSONArray("genres").toStringList(), catalogName
            )
        }
    }
    addPage(firstMetas)
    val pageSize = firstMetas.length().coerceAtLeast(1)
    for (page in 1..9) {
        val url = firstUrl + "?skip=" + (page * pageSize)
        val next = runCatching { fetchJson(url).optJSONArray("metas") ?: JSONArray() }.getOrElse { break }
        if (next.length() == 0) break
        val before = results.size
        addPage(next)
        if (results.size == before || next.length() < pageSize) break
    }
    return results.values.toList()
}

private fun searchAcrossAddons(addons: List<Addon>, query: String, section: String): List<CatalogItem> {
    val terms = linkedSetOf(query)
    if (query.equals("kingman", true)) terms.add("Kingsman")
    val types = when (section) {
        "Películas" -> setOf("movie")
        "Series" -> setOf("series")
        "Anime" -> setOf("series", "anime")
        else -> setOf("movie", "series", "anime")
    }
    val results = linkedMapOf<String, CatalogItem>()
    addons.forEach { addon ->
        addon.catalogs.filter { it.type in types }.forEach { catalog ->
            terms.forEach { term ->
                runCatching { loadPagedMetas(addon, catalog.type, catalog.id, term, catalog.name) }
                    .getOrDefault(emptyList()).forEach { item ->
                        val categorized = if (section == "Anime") item.copy(sourceCatalogName = "Anime · " + (item.sourceCatalogName ?: catalog.name)) else item
                        results[categorized.type + "|" + categorized.id] = categorized
                    }
            }
        }
    }
    return results.values.toList()
}

private fun isAnimeItem(item: CatalogItem): Boolean =
    item.type == "anime" ||
        item.genres.any { it.contains("anime", true) || it.contains("animation", true) } ||
        item.sourceCatalogName.orEmpty().let { it.contains("anime", true) || it.contains("animé", true) }

private fun loadSearchItems(addon: Addon, catalog: CatalogRef, query: String): List<CatalogItem> {
    val catalogId = Uri.encode(catalog.id)
    val encodedQuery = Uri.encode(query)
    val url = "${addon.baseUrl}/catalog/${catalog.type}/${catalogId}/search=${encodedQuery}.json"
    val json = fetchJson(url)
    val metas = json.optJSONArray("metas") ?: JSONArray()
    return (0 until metas.length()).mapNotNull { index ->
        val meta = metas.optJSONObject(index) ?: return@mapNotNull null
        val id = meta.optString("id")
        if (id.isBlank()) return@mapNotNull null
        CatalogItem(
            meta.optString("type", catalog.type),
            id,
            meta.optString("name", "Sin título"),
            meta.optString("poster").takeIf { it.startsWith("https://") || it.startsWith("http://") },
            meta.optString("description").takeIf { it.isNotBlank() },
            meta.optString("releaseInfo").takeIf { it.isNotBlank() } ?: meta.optString("year").takeIf { it.isNotBlank() },
            meta.optJSONArray("genres").toStringList()
        )
    }
}

private fun supportsStream(addon: Addon, item: CatalogItem): Boolean =
    item.type in addon.streamTypes && (addon.streamIdPrefixes.isEmpty() || addon.streamIdPrefixes.any { item.id.startsWith(it) })

private fun JSONArray?.toStringList(): List<String> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf(String::isNotBlank) }

private fun loadStreams(addon: Addon, item: CatalogItem): List<JSONObject> {
    val url = "${addon.baseUrl}/stream/${item.type}/${Uri.encode(item.id, ":")}.json"
    val json = fetchJson(url)
    val array = json.optJSONArray("streams") ?: JSONArray()
    return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
}

private fun fetchJson(url: String): JSONObject {
    val request = Request.Builder().url(url).get().build()
    val body = http.newCall(request).execute().use { response ->
        if (!response.isSuccessful) error("Error HTTP ${response.code} al consultar el complemento.")
        response.body?.string() ?: error("Respuesta vacía del complemento.")
    }
    return JSONObject(body)
}

private fun loadAddons(context: Context): List<Addon> {
    val stored = context.getSharedPreferences("stremioplayer", Context.MODE_PRIVATE)
        .getString("addons", "[]") ?: "[]"
    val array = JSONArray(stored)
    return (0 until array.length()).mapNotNull { index ->
        runCatching {
            val item = array.getJSONObject(index)
            val catalogsJson = item.optJSONArray("catalogs") ?: JSONArray()
            val catalogs = (0 until catalogsJson.length()).mapNotNull { i ->
                val c = catalogsJson.optJSONObject(i) ?: return@mapNotNull null
                CatalogRef(c.optString("type"), c.optString("id"), c.optString("name"))
            }
            Addon(item.getString("baseUrl"), item.getString("manifestUrl"), item.getString("id"), item.getString("name"), catalogs, item.optJSONArray("streamTypes").toStringList(), item.optJSONArray("streamIdPrefixes").toStringList())
        }.getOrNull()
    }
}

private fun saveAddons(context: Context, addons: List<Addon>) {
    val array = JSONArray()
    addons.forEach { addon ->
        val catalogs = JSONArray()
        addon.catalogs.forEach { c ->
            catalogs.put(JSONObject().put("type", c.type).put("id", c.id).put("name", c.name))
        }
        array.put(JSONObject()
            .put("baseUrl", addon.baseUrl)
            .put("manifestUrl", addon.manifestUrl)
            .put("id", addon.id)
            .put("name", addon.name)
            .put("catalogs", catalogs)
            .put("streamTypes", JSONArray(addon.streamTypes))
            .put("streamIdPrefixes", JSONArray(addon.streamIdPrefixes)))
    }
    context.getSharedPreferences("stremioplayer", Context.MODE_PRIVATE)
        .edit().putString("addons", array.toString()).apply()
}
