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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.text.Normalizer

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

private data class CatalogExtra(val name: String, val options: List<String> = emptyList(), val required: Boolean = false)
private data class CatalogRef(val type: String, val id: String, val name: String, val extras: List<CatalogExtra> = emptyList())
private data class Addon(
    val baseUrl: String,
    val manifestUrl: String,
    val id: String,
    val name: String,
    val catalogs: List<CatalogRef>,
    val streamTypes: List<String>,
    val streamIdPrefixes: List<String>
)
private data class CatalogItem(val type: String, val id: String, val name: String, val poster: String?, val description: String? = null, val year: String? = null, val genres: List<String> = emptyList(), val sourceCatalogName: String? = null, val sourceAddonId: String? = null)
private data class EpisodeItem(val id: String, val title: String, val season: Int, val number: Int, val thumbnail: String? = null, val overview: String? = null)
private data class DirectoryCategory(val name: String, val slug: String)
private data class DirectoryAddon(
    val uuid: String,
    val name: String,
    val description: String,
    val manifestUrl: String,
    val slug: String,
    val stars: Int,
    val nsfw: Boolean,
    val categories: List<String>,
    val configureUrl: String?,
    val instances: List<DirectoryAddon> = emptyList(),
    val documentation: String? = null
)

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
    var catalogItems by remember { mutableStateOf(catalogItemsFor(addons)) }
    var catalogSources by remember { mutableStateOf<Map<String, Addon>>(emptyMap()) }
    var metaItems by remember { mutableStateOf<List<CatalogItem>>(emptyList()) }
    var selectedItem by remember { mutableStateOf<CatalogItem?>(null) }
    var episodes by remember { mutableStateOf<List<EpisodeItem>>(emptyList()) }
    var selectedEpisode by remember { mutableStateOf<EpisodeItem?>(null) }
    var selectedSeason by remember { mutableStateOf(1) }
    var streams by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var playingUrl by remember { mutableStateOf<String?>(null) }
    var playingHeaders by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var status by remember { mutableStateOf("Añade la URL del manifiesto de un complemento.") }
    var loading by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var directoryAddons by remember { mutableStateOf<List<DirectoryAddon>>(emptyList()) }
    var directoryCategories by remember { mutableStateOf<List<DirectoryCategory>>(emptyList()) }
    var directorySearch by remember { mutableStateOf("") }
    var directoryCategory by remember { mutableStateOf("") }
    var directorySort by remember { mutableStateOf("createdAt") }
    var directoryCursor by remember { mutableStateOf<String?>(null) }
    var directoryHasMore by remember { mutableStateOf(false) }
    var directorySelected by remember { mutableStateOf<DirectoryAddon?>(null) }
    var activeSection by remember { mutableStateOf("Todo") }
    var showSettings by remember { mutableStateOf(false) }
    val preferences = remember { context.getSharedPreferences("stremioplayer_settings", Context.MODE_PRIVATE) }
    var autoPlay by remember { mutableStateOf(preferences.getBoolean("auto_play", true)) }
    var showTorrentSources by remember { mutableStateOf(preferences.getBoolean("show_torrent_sources", true)) }

    LaunchedEffect(Unit) {
        runCatching {
            val loaded = withContext(Dispatchers.IO) { loadDirectoryCategories() to loadDirectoryAddons("", "", "createdAt", null) }
            directoryCategories = loaded.first
            directoryAddons = loaded.second.first
            directoryCursor = loaded.second.second
            directoryHasMore = directoryCursor != null
        }
        if (!preferences.getBoolean("default_addons_seeded", false)) {
            val defaultManifestUrls = listOf(
                "https://eb33844c60da-animeflv-stremio-addon.baby-beamup.club/manifest.json",
                "https://addonlatam.duckdns.org/Gi-Ipl_szz0ltFgZvyLWfWjp/manifest.json"
            )
            val installed = withContext(Dispatchers.IO) {
                defaultManifestUrls.mapNotNull { url -> runCatching { installAddon(url) }.getOrNull() }
            }
            if (installed.isNotEmpty()) {
                val merged = (addons + installed).distinctBy { it.id }
                addons = merged
                saveAddons(context, merged)
                catalogItems = catalogItemsFor(merged)
            }
            if (installed.size == defaultManifestUrls.size) {
                preferences.edit().putBoolean("default_addons_seeded", true).apply()
                status = "Complementos predeterminados instalados."
            } else {
                status = "No se pudieron validar todos los complementos predeterminados. Se volverá a intentar al abrir la app."
            }
        }
    }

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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = {
                            val query = searchQuery.trim()
                            if (query.isBlank()) status = "Escribe un título en el campo de búsqueda."
                            else if (addons.isEmpty()) status = "Instala al menos un complemento."
                            else launchTask {
                                val result = withContext(Dispatchers.IO) { searchAcrossAddons(addons, query, activeSection) }
                                metaItems = result
                                selectedItem = null
                                streams = emptyList()
                                status = "Se encontraron " + result.size + " títulos en los catálogos consultados."
                            }
                        },
                        enabled = !loading,
                        colors = ButtonDefaults.buttonColors(containerColor = Purple)
                    ) { Text("⌕  Buscar", color = White) }
                    Button(onClick = { showSettings = !showSettings }, colors = ButtonDefaults.buttonColors(containerColor = SurfaceSoft), border = BorderStroke(1.dp, Color(0xFF393044))) {
                        Text(if (showSettings) "✕" else "⚙", color = White, fontSize = 17.sp)
                    }
                }
            }
            Box(modifier = Modifier.fillMaxWidth().height(300.dp).background(Panel, RoundedCornerShape(4.dp))) {
                val featured = selectedItem ?: metaItems.firstOrNull()
                featured?.poster?.let { poster ->
                    AsyncImage(model = poster, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xEE080808)))))
                Column(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("STREMIOPLAYER ORIGINAL", color = Color(0xFFFF5252), fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Black)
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
                                catalogItems = catalogItemsFor(addons)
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
                                        catalogItems = catalogItemsFor(addons)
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
            SectionTitle("DIRECTORIO DE COMPLEMENTOS")
            Text("Explora complementos aprobados en stremio-addons.net", color = Muted, fontSize = 11.sp)
            OutlinedTextField(
                value = directorySearch,
                onValueChange = { directorySearch = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Buscar complementos") },
                singleLine = true
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = {
                    launchTask {
                        val result = withContext(Dispatchers.IO) { loadDirectoryAddons(directorySearch.trim(), directoryCategory, directorySort, null) }
                        directoryAddons = result.first
                        directoryCursor = result.second
                        directoryHasMore = result.second != null
                        directorySelected = null
                    }
                }, enabled = !loading, colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Text("Buscar") }
                Button(onClick = {
                    directorySort = if (directorySort == "stars") "createdAt" else "stars"
                    launchTask {
                        val result = withContext(Dispatchers.IO) { loadDirectoryAddons(directorySearch.trim(), directoryCategory, directorySort, null) }
                        directoryAddons = result.first
                        directoryCursor = result.second
                        directoryHasMore = result.second != null
                    }
                }, enabled = !loading, colors = ButtonDefaults.buttonColors(containerColor = SurfaceSoft)) {
                    Text(if (directorySort == "stars") "Más recientes" else "Más populares")
                }
                Button(onClick = {
                    launchTask {
                        val result = withContext(Dispatchers.IO) { loadRisingDirectoryAddons(directoryCategory) }
                        directoryAddons = result
                        directoryCursor = null
                        directoryHasMore = false
                        directorySelected = null
                    }
                }, enabled = !loading, colors = ButtonDefaults.buttonColors(containerColor = SurfaceSoft)) { Text("En crecimiento") }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                item {
                    Button(onClick = {
                        directoryCategory = ""
                        launchTask {
                            val result = withContext(Dispatchers.IO) { loadDirectoryAddons(directorySearch.trim(), "", directorySort, null) }
                            directoryAddons = result.first
                            directoryCursor = result.second
                            directoryHasMore = result.second != null
                        }
                    }, colors = ButtonDefaults.buttonColors(containerColor = if (directoryCategory.isBlank()) Purple else SurfaceSoft)) { Text("Todas") }
                }
                items(directoryCategories) { category ->
                    Button(onClick = {
                        directoryCategory = category.slug
                        launchTask {
                            val result = withContext(Dispatchers.IO) { loadDirectoryAddons(directorySearch.trim(), category.slug, directorySort, null) }
                            directoryAddons = result.first
                            directoryCursor = result.second
                            directoryHasMore = result.second != null
                        }
                    }, colors = ButtonDefaults.buttonColors(containerColor = if (directoryCategory == category.slug) Purple else SurfaceSoft)) {
                        Text(category.name, maxLines = 1)
                    }
                }
            }
            directorySelected?.let { selected ->
                Column(
                    modifier = Modifier.fillMaxWidth().background(SurfaceSoft, RoundedCornerShape(16.dp)).border(1.dp, Color(0xFF393044), RoundedCornerShape(16.dp)).padding(15.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(selected.name, color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(selected.description.ifBlank { "Sin descripción publicada." }, color = Muted, fontSize = 12.sp)
                    Text("★ ${selected.stars}   ·   ${if (selected.nsfw) "18+" else "General"}", color = White, fontSize = 11.sp)
                    Text("Manifiesto: ${selected.manifestUrl}", color = Muted, fontSize = 10.sp)
                    selected.configureUrl?.let { Text("Configuración: $it", color = Muted, fontSize = 10.sp) }
                    selected.documentation?.takeIf { it.isNotBlank() }?.let {
                        Text("DOCUMENTACIÓN", color = Purple, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        Text(it.take(2500), color = Muted, fontSize = 10.sp)
                    }
                    if (selected.instances.isNotEmpty()) {
                        Text("INSTANCIAS APROBADAS", color = Purple, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        selected.instances.forEach { instance ->
                            Text("• ${instance.name}  ·  ★ ${instance.stars}", color = White, fontSize = 11.sp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            launchTask {
                                val installed = withContext(Dispatchers.IO) { installAddon(selected.manifestUrl) }
                                if (addons.any { it.id == installed.id || it.manifestUrl == installed.manifestUrl }) {
                                    status = "El complemento ya estaba instalado."
                                } else {
                                    addons = addons + installed
                                    saveAddons(context, addons)
                                    catalogItems = catalogItemsFor(addons)
                                    status = "Instalado: ${installed.name}. Catálogos: ${installed.catalogs.size}; tipos con streams: ${installed.streamTypes.distinct().joinToString().ifBlank { "ninguno" }}."
                                }
                            }
                        }, enabled = !loading, colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Text("Instalar complemento") }
                        Button(onClick = { directorySelected = null }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF393142))) { Text("Cerrar") }
                    }
                }
            }
            if (directoryAddons.isEmpty()) {
                Text("No hay resultados cargados. Comprueba la conexión o cambia la búsqueda.", color = Muted, fontSize = 12.sp)
            } else {
                directoryAddons.forEach { entry ->
                    Column(
                        modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).border(1.dp, Color(0xFF303030), RoundedCornerShape(14.dp)).padding(13.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(entry.name, color = White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(entry.description.ifBlank { entry.slug }, color = Muted, fontSize = 11.sp, maxLines = 3)
                        Text("★ ${entry.stars}   ·   ${entry.categories.joinToString().ifBlank { "Sin categoría" }}   ·   ${if (entry.nsfw) "18+" else "General"}", color = Muted, fontSize = 10.sp)
                        Text(if (entry.instances.isEmpty()) "Complemento principal" else "${entry.instances.size} instancias aprobadas", color = Muted, fontSize = 10.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                launchTask {
                                    val detail = withContext(Dispatchers.IO) { loadDirectoryAddonDetail(entry.slug) }
                                    directorySelected = detail
                                }
                            }, enabled = !loading, colors = ButtonDefaults.buttonColors(containerColor = SurfaceSoft)) { Text("Detalles") }
                            Button(onClick = {
                                directorySelected = entry
                                launchTask {
                                    val detail = withContext(Dispatchers.IO) { loadDirectoryAddonDetail(entry.slug) }
                                    directorySelected = detail
                                }
                            }, enabled = !loading, colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Text("Instalar") }
                        }
                    }
                }
                if (directoryHasMore && directoryCursor != null) {
                    Button(onClick = {
                        launchTask {
                            val result = withContext(Dispatchers.IO) { loadDirectoryAddons(directorySearch.trim(), directoryCategory, directorySort, directoryCursor) }
                            directoryAddons = directoryAddons + result.first
                            directoryCursor = result.second
                            directoryHasMore = result.second != null
                        }
                    }, enabled = !loading, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = SurfaceSoft)) {
                        Text("Cargar más complementos")
                    }
                }
            }
            Text("Datos del directorio: stremio-addons.net", color = Muted, fontSize = 10.sp, modifier = Modifier.clickable {
                runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse("https://stremio-addons.net"))) }
            })
            SectionTitle("DESCUBRE")
            Button(onClick = {
                if (addons.isEmpty()) status = "Instala al menos un complemento."
                else launchTask {
                    val loaded = withContext(Dispatchers.IO) {
                        addons.flatMap { addon -> addon.catalogs.map { catalog ->
                            addon to CatalogItem(catalog.type, catalog.id, catalog.name, null, sourceCatalogName = catalog.name, sourceAddonId = addon.id)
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
            Row(
                modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(24.dp)).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                listOf("Todo", "Películas", "Series", "Anime").forEach { section ->
                    Box(
                        modifier = Modifier.weight(1f)
                            .background(if (activeSection == section) Purple else Color.Transparent, RoundedCornerShape(20.dp))
                            .clickable { activeSection = section }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (section == "Todo") "Inicio" else section, color = White, fontSize = 10.sp, fontWeight = if (activeSection == section) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                    }
                }
            }
            if (catalogItems.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(catalogItems) { item ->
                        Button(
                            onClick = {
                                selectedCatalog = CatalogRef(item.type, item.id, item.name)
                                selectedAddon = addons.firstOrNull { it.id == item.sourceAddonId }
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
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Película, serie o anime") },
                singleLine = true
            )
            val visibleItems = metaItems.filter { item ->
                when (activeSection) {
                    "Películas" -> item.type.equals("movie", true)
                    "Series" -> item.type.equals("series", true) && !isAnimeItem(item)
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
                            modifier = Modifier.width(148.dp).clickable {
                                selectedItem = item
                                selectedAddon = addons.firstOrNull { it.id == item.sourceAddonId }
                                episodes = emptyList()
                                selectedEpisode = null
                                selectedSeason = 1
                                streams = emptyList()
                                playingUrl = null
                                if (item.type.equals("movie", true)) launchTask {
                                    val found = withContext(Dispatchers.IO) {
                                        addons.filter { supportsStream(it, item) }.flatMap { sourceAddon ->
                                            runCatching { loadStreams(sourceAddon, item).map { stream ->
                                                JSONObject(stream.toString()).put("_addonName", sourceAddon.name)
                                            } }.getOrElse { emptyList() }
                                        }
                                    }
                                    streams = found
                                    status = if (found.isEmpty()) "No hay fuentes para ${item.name}." else "Fuentes encontradas: ${found.size}"
                                } else launchTask {
                                    val source = selectedAddon ?: error("No se pudo identificar el complemento de metadatos de esta serie.")
                                    val foundEpisodes = withContext(Dispatchers.IO) { loadMetaEpisodes(source, item) }
                                    episodes = foundEpisodes
                                    selectedSeason = foundEpisodes.minOfOrNull { it.season } ?: 1
                                    status = if (foundEpisodes.isEmpty()) "El complemento no devolvió episodios para ${item.name}." else "${foundEpisodes.size} episodios disponibles."
                                }
                            },
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AsyncImage(model = item.poster, contentDescription = "Portada de ${item.name}", modifier = Modifier.fillMaxWidth().height(218.dp).background(Panel, RoundedCornerShape(5.dp)), contentScale = ContentScale.Crop)
                            Text(item.name, color = White, fontWeight = FontWeight.SemiBold, maxLines = 2, fontSize = 12.sp)
                            item.year?.takeIf { it.isNotBlank() }?.let { Text(it, color = Muted, fontSize = 10.sp) }
                        }
                    }
                }
            } else if (metaItems.isEmpty()) {
                Text("Selecciona un catálogo para cargar películas y series.", color = Muted, fontSize = 12.sp)
            }
            if (selectedItem != null) {
                val item = selectedItem!!
                Dialog(
                    onDismissRequest = { selectedItem = null; streams = emptyList(); playingUrl = null },
                    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
                ) {
                    Surface(modifier = Modifier.fillMaxSize(), color = Background, shape = RoundedCornerShape(0.dp)) {
                        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(modifier = Modifier.fillMaxWidth().height(360.dp).background(Background, RoundedCornerShape(8.dp))) {
                                item.poster?.let { AsyncImage(model = it, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                                Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xF0080808)))))
                                Text("✕", color = White, fontSize = 20.sp, modifier = Modifier.align(Alignment.TopEnd).clickable { selectedItem = null; streams = emptyList(); playingUrl = null }.padding(12.dp))
                                Column(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                    Text(item.name, color = White, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
                                    item.year?.let { Text(it, color = Muted, fontSize = 12.sp) }
                                    Button(
                                        onClick = {
                                            val first = streams.firstOrNull { it.optString("url").startsWith("http://") || it.optString("url").startsWith("https://") }
                                                ?: streams.firstOrNull { it.optString("infoHash").isNotBlank() && showTorrentSources }
                                            if (first == null) {
                                                status = if (item.type.equals("series", true) || item.type.equals("anime", true)) "Selecciona primero un capítulo." else "No hay fuentes de reproducción disponibles."
                                            } else {
                                                val directUrl = first.optString("url", "")
                                                val hash = first.optString("infoHash", "")
                                                if (directUrl.startsWith("http://") || directUrl.startsWith("https://")) {
                                                    playingHeaders = first.optJSONObject("behaviorHints")?.optJSONObject("proxyHeaders")?.optJSONObject("request")?.toStringMap()
                                                        ?: first.optJSONObject("headers")?.toStringMap()
                                                        ?: emptyMap()
                                                    playingUrl = directUrl
                                                } else if (hash.isNotBlank() && showTorrentSources) {
                                                    launchTask {
                                                        status = "Conectando con la red torrent y descargando…"
                                                        val file = TorrentEngine.downloadAndWait(context, first)
                                                        playingUrl = Uri.fromFile(file).toString()
                                                        status = "Descarga completada: ${file.name}"
                                                    }
                                                } else {
                                                    status = "La fuente seleccionada no tiene un enlace reproducible compatible."
                                                }
                                            }
                                        },
                                        enabled = streams.isNotEmpty() && !loading,
                                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                                    ) {
                                        Text(if (selectedEpisode != null) "▶  REPRODUCIR S${selectedEpisode!!.season}:E${selectedEpisode!!.number}" else "▶  REPRODUCIR")
                                    }
                                }
                            }
                            item.description?.takeIf { it.isNotBlank() }?.let { Text(it, color = White, fontSize = 13.sp) }
                            item.genres.takeIf { it.isNotEmpty() }?.let { Text(it.joinToString(" · "), color = Color(0xFFFF5252), fontSize = 12.sp) }
                            if (item.type.equals("series", true) || item.type.equals("anime", true)) {
                                SectionTitle("CAPÍTULOS")
                                if (episodes.isEmpty() && loading) {
                                    Text("Cargando temporadas y episodios…", color = Muted, fontSize = 12.sp)
                                } else if (episodes.isEmpty()) {
                                    Text("Este complemento no ha publicado la lista de episodios para este título.", color = Muted, fontSize = 12.sp)
                                }
                                val seasons = episodes.map { it.season }.distinct().sorted()
                                val visibleSeason = seasons.firstOrNull { it == selectedSeason } ?: seasons.firstOrNull() ?: 1
                                val seasonEpisodes = episodes.filter { it.season == visibleSeason }.sortedBy { it.number }
                                if (seasons.isNotEmpty()) {
                                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text("TEMPORADAS", color = White, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                                            Text("\${seasons.size} temporadas · \${episodes.size} episodios", color = Muted, fontSize = 11.sp)
                                        }
                                        Text("T$visibleSeason", color = Color(0xFFFF5252), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(seasons) { season ->
                                            val count = episodes.count { it.season == season }
                                            val active = visibleSeason == season
                                            Column(
                                                modifier = Modifier
                                                    .background(if (active) Color(0xFF3A1717) else SurfaceSoft, RoundedCornerShape(10.dp))
                                                    .border(1.dp, if (active) Purple else Color(0xFF303030), RoundedCornerShape(10.dp))
                                                    .clickable { selectedSeason = season }
                                                    .padding(horizontal = 15.dp, vertical = 10.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Text("Temporada $season", color = if (active) White else Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                                Text("$count capítulos", color = if (active) Color(0xFFFF8A8A) else Muted, fontSize = 10.sp)
                                            }
                                        }
                                    }
                                    Text("TEMPORADA $visibleSeason · \${seasonEpisodes.size} CAPÍTULOS", color = Muted, fontSize = 10.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
                                    seasonEpisodes.forEach { episode ->
                                        val episodeSelected = selectedEpisode?.id == episode.id
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(if (episodeSelected) Color(0xFF2B1717) else SurfaceSoft, RoundedCornerShape(12.dp))
                                                .border(1.dp, if (episodeSelected) Purple else Color(0xFF292929), RoundedCornerShape(12.dp))
                                                .clickable {
                                                    selectedEpisode = episode
                                                    streams = emptyList()
                                                    playingUrl = null
                                                    launchTask {
                                                        val episodeItem = CatalogItem("series", episode.id, episode.title, episode.thumbnail, episode.overview, sourceCatalogName = item.sourceCatalogName, sourceAddonId = item.sourceAddonId)
                                                        val found = withContext(Dispatchers.IO) {
                                                            addons.filter { supportsStream(it, episodeItem) }.flatMap { sourceAddon ->
                                                                runCatching { loadStreams(sourceAddon, episodeItem).map { stream ->
                                                                    JSONObject(stream.toString()).put("_addonName", sourceAddon.name)
                                                                } }.getOrElse { emptyList() }
                                                            }
                                                        }
                                                        streams = found
                                                        status = if (found.isEmpty()) "No hay fuentes para \${episode.title}." else "Fuentes encontradas: \${found.size} para \${episode.title}."
                                                    }
                                                }
                                                .padding(9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(11.dp)
                                        ) {
                                            Box(modifier = Modifier.width(116.dp).height(70.dp).background(Color(0xFF101010), RoundedCornerShape(7.dp))) {
                                                if (episode.thumbnail != null) {
                                                    AsyncImage(model = episode.thumbnail, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                                } else {
                                                    Text("▶", color = Muted, modifier = Modifier.align(Alignment.Center))
                                                }
                                                Text(
                                                    "%02d".format(episode.number),
                                                    color = White,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.align(Alignment.BottomStart)
                                                        .background(Color(0xCC000000), RoundedCornerShape(topEnd = 6.dp))
                                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text("E\${episode.number}  \${episode.title}", color = White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 2)
                                                episode.overview?.takeIf { it.isNotBlank() }?.let {
                                                    Text(it, color = Muted, fontSize = 10.sp, maxLines = 2)
                                                }
                                                Text(if (episodeSelected) "SELECCIONADO" else "T\${episode.season} · Episodio \${episode.number}", color = if (episodeSelected) Color(0xFFFF8A8A) else Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                            }
                                            Text(if (episodeSelected) "✓" else "▶", color = if (episodeSelected) Purple else Muted, fontSize = 15.sp)
                                        }
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text(if (selectedEpisode != null) "FUENTES DEL EPISODIO" else "FUENTES DISPONIBLES", color = Color(0xFFFF5252), fontSize = 11.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
                                Text(if (loading) "Buscando…" else "${streams.size} fuentes", color = Muted, fontSize = 11.sp)
                            }
                            if (streams.isEmpty() && !loading) Text(if (selectedEpisode != null) "Selecciona otra fuente o revisa la disponibilidad de este capítulo." else "No se encontraron fuentes compatibles para este título.", color = Muted, fontSize = 12.sp)
                            if (!loading && status.isNotBlank()) Text(status, color = Muted, fontSize = 11.sp)
                            streams.forEachIndexed { index, stream ->
                                val title = stream.optString("title", stream.optString("name", "Fuente ${index + 1}"))
                                val url = stream.optString("url", "")
                                val infoHash = stream.optString("infoHash", "")
                                Column(modifier = Modifier.fillMaxWidth().background(SurfaceSoft, RoundedCornerShape(10.dp)).padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(title, color = White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text(stream.optString("_addonName", stream.optString("name", "Complemento")), color = Muted, fontSize = 11.sp)
                                    if (url.startsWith("http://") || url.startsWith("https://")) {
                                        Button(onClick = {
                                            playingHeaders = stream.optJSONObject("behaviorHints")?.optJSONObject("proxyHeaders")?.optJSONObject("request")?.toStringMap()
                                                ?: stream.optJSONObject("headers")?.toStringMap()
                                                ?: emptyMap()
                                            playingUrl = url
                                        }, colors = ButtonDefaults.buttonColors(containerColor = Purple), modifier = Modifier.fillMaxWidth()) { Text("▶  Reproducir") }
                                    } else if (infoHash.isNotBlank() && showTorrentSources) {
                                        Button(onClick = { launchTask {
                                            status = "Conectando con la red torrent y descargando…"
                                            val file = TorrentEngine.downloadAndWait(context, stream)
                                            playingUrl = Uri.fromFile(file).toString()
                                            status = "Descarga completada: ${file.name}"
                                        } }, enabled = !loading, colors = ButtonDefaults.buttonColors(containerColor = Purple), modifier = Modifier.fillMaxWidth()) { Text("Descargar y reproducir") }
                                    } else Text("Fuente sin URL directa compatible.", color = Muted, fontSize = 11.sp)
                                }
                            }

                        }
                    }
                }
            }

            if (playingUrl != null) {
                Dialog(
                    onDismissRequest = { playingUrl = null },
                    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
                ) {
                    FullscreenVideoPlayer(
                        url = playingUrl!!,
                        autoPlay = autoPlay,
                        headers = playingHeaders,
                        onClose = { playingUrl = null }
                    )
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
private fun FullscreenVideoPlayer(
    url: String,
    autoPlay: Boolean,
    headers: Map<String, String> = emptyMap(),
    onClose: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    var playbackError by remember(url) { mutableStateOf<String?>(null) }
    val player = remember(url, headers) {
        val renderers = DefaultRenderersFactory(context).setEnableDecoderFallback(true)
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(20_000)
            .setReadTimeoutMs(30_000)
            .setDefaultRequestProperties(headers)
        val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
        ExoPlayer.Builder(context, renderers).setMediaSourceFactory(mediaSourceFactory).build().apply {
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    val detail = error.cause?.message?.takeIf { it.isNotBlank() }
                        ?: error.message?.takeIf { it.isNotBlank() }
                        ?: "El dispositivo no pudo abrir o decodificar esta fuente."
                    playbackError = "${error.errorCodeName}: $detail"
                }
            })
            val lowerUrl = url.substringBefore("?").lowercase()
            val mediaItem = MediaItem.Builder().setUri(url).apply {
                when {
                    lowerUrl.endsWith(".m3u8") -> setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8)
                    lowerUrl.endsWith(".mpd") -> setMimeType(androidx.media3.common.MimeTypes.APPLICATION_MPD)
                }
            }.build()
            setMediaItem(mediaItem)
            setHandleAudioBecomingNoisy(true)
            prepare()
            playWhenReady = autoPlay
        }
    }
    DisposableEffect(player, view) {
        val oldVisibility = view.systemUiVisibility
        view.systemUiVisibility = (
            android.view.View.SYSTEM_UI_FLAG_FULLSCREEN or
                android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            )
        onDispose {
            view.systemUiVisibility = oldVisibility
            player.release()
        }
    }
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { viewContext -> PlayerView(viewContext).apply {
                this.player = player
                useController = true
                setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                setKeepContentOnPlayerReset(true)
                setShutterBackgroundColor(android.graphics.Color.BLACK)
                setControllerAutoShow(true)
            } },
            update = { it.player = player },
            modifier = Modifier.fillMaxSize()
        )
        Text(
            "✕",
            color = White,
            fontSize = 20.sp,
            modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)
                .background(Color(0x66000000), RoundedCornerShape(24.dp))
                .clickable(onClick = onClose).padding(horizontal = 13.dp, vertical = 8.dp)
        )
        playbackError?.let {
            Text(it, color = Color(0xFFFF8A8A), fontSize = 12.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp))
        }
    }
}


private const val ADDON_DIRECTORY_API = "https://stremio-addons.net/api/v0"

private fun parseDirectoryAddon(json: JSONObject): DirectoryAddon {
    val categories = json.optJSONArray("categories") ?: JSONArray()
    val categoryNames = (0 until categories.length()).mapNotNull { i ->
        categories.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }
    }
    val instancesJson = json.optJSONArray("instances") ?: JSONArray()
    val instances = (0 until instancesJson.length()).mapNotNull { i ->
        instancesJson.optJSONObject(i)?.let { parseDirectoryAddon(it) }
    }
    return DirectoryAddon(
        uuid = json.optString("uuid"),
        name = json.optJSONObject("manifest")?.optString("name")?.takeIf { it.isNotBlank() } ?: json.optString("slug"),
        description = json.optJSONObject("manifest")?.optString("description").orEmpty(),
        manifestUrl = json.optString("manifestUrl"),
        slug = json.optString("slug"),
        stars = json.optInt("stars"),
        nsfw = json.optBoolean("nsfw"),
        categories = categoryNames,
        configureUrl = json.optString("configureUrl").takeIf { it.isNotBlank() && it != "null" },
        instances = instances
    )
}

private fun loadDirectoryCategories(): List<DirectoryCategory> {
    val json = fetchJson("$ADDON_DIRECTORY_API/categories")
    val array = json.optJSONArray("categories") ?: JSONArray()
    return (0 until array.length()).mapNotNull { i ->
        val item = array.optJSONObject(i) ?: return@mapNotNull null
        val name = item.optString("name")
        val slug = item.optString("slug")
        if (name.isBlank() || slug.isBlank() || slug.equals("nsfw", true)) null else DirectoryCategory(name, slug)
    }
}

private fun loadDirectoryAddons(search: String, category: String, sort: String, cursor: String?): Pair<List<DirectoryAddon>, String?> {
    val params = mutableListOf("limit=30", "sort_by=$sort", "order=desc", "nsfw=exclude")
    if (search.isNotBlank()) params += "search=" + Uri.encode(search)
    if (category.isNotBlank()) params += "category=" + Uri.encode(category)
    if (!cursor.isNullOrBlank()) params += "cursor=" + Uri.encode(cursor)
    val json = fetchJson("$ADDON_DIRECTORY_API/addons?" + params.joinToString("&"))
    val array = json.optJSONArray("addons") ?: JSONArray()
    val rows = (0 until array.length()).mapNotNull { i -> array.optJSONObject(i)?.let { parseDirectoryAddon(it) } }
    val pagination = json.optJSONObject("pagination")
    val next = pagination?.optString("nextCursor")?.takeIf { it.isNotBlank() && it != "null" }
    return rows to next
}

private fun loadRisingDirectoryAddons(category: String): List<DirectoryAddon> {
    val params = mutableListOf("limit=30", "nsfw=exclude")
    if (category.isNotBlank()) params += "category=" + Uri.encode(category)
    val json = fetchJson("$ADDON_DIRECTORY_API/rising?" + params.joinToString("&"))
    val array = json.optJSONArray("addons") ?: JSONArray()
    return (0 until array.length()).mapNotNull { i -> array.optJSONObject(i)?.let { parseDirectoryAddon(it) } }
}

private fun loadDirectoryAddonDetail(slug: String): DirectoryAddon {
    val json = fetchJson("$ADDON_DIRECTORY_API/addons/" + Uri.encode(slug))
    return parseDirectoryAddon(json).copy(documentation = json.optString("documentation").takeIf { it.isNotBlank() && it != "null" })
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
            val extrasJson = item.optJSONArray("extra") ?: JSONArray()
            val extras = (0 until extrasJson.length()).mapNotNull { index ->
                val extra = extrasJson.optJSONObject(index) ?: return@mapNotNull null
                CatalogExtra(extra.optString("name"), extra.optJSONArray("options").toStringList(), extra.optBoolean("isRequired", false))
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
            val types = resource.optJSONArray("types").toStringList().ifEmpty { manifestTypes }
            val prefixes = resource.optJSONArray("idPrefixes").toStringList().ifEmpty { manifestPrefixes }
            streamTypes += types
            streamPrefixes += prefixes
        }
    }
    return Addon(baseUrl, manifestUrl, id, name, catalogs, streamTypes.distinct(), streamPrefixes.distinct())
}

private fun loadCatalogItems(addon: Addon): List<CatalogItem> =
    addon.catalogs.map { CatalogItem(it.type, it.id, it.name, null, sourceCatalogName = it.name, sourceAddonId = addon.id) }

private fun catalogItemsFor(addons: List<Addon>): List<CatalogItem> =
    addons.flatMap { addon -> loadCatalogItems(addon) }

private fun loadMetaItems(addon: Addon, catalog: CatalogItem): List<CatalogItem> =
    loadPagedMetas(addon, catalog.type, catalog.id, null, catalog.name)

private fun loadMetaEpisodes(addon: Addon, item: CatalogItem): List<EpisodeItem> {
    val type = if (item.type.equals("anime", true)) "anime" else "series"
    val detail = fetchJson("${addon.baseUrl}/meta/$type/${Uri.encode(item.id, ":")}.json")
        .optJSONObject("meta") ?: return emptyList()
    val videos = detail.optJSONArray("videos") ?: JSONArray()
    return (0 until videos.length()).mapNotNull { index ->
        val video = videos.optJSONObject(index) ?: return@mapNotNull null
        val id = video.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val season = video.optInt("season", 1)
        val number = video.optInt("episode", index + 1)
        EpisodeItem(
            id = id,
            title = video.optString("title").ifBlank { "Episodio $number" },
            season = season,
            number = number,
            thumbnail = video.optString("thumbnail").takeIf { it.startsWith("https://") || it.startsWith("http://") },
            overview = video.optString("overview").takeIf { it.isNotBlank() }
        )
    }.sortedWith(compareBy<EpisodeItem> { it.season }.thenBy { it.number })
}

private fun loadPagedMetas(addon: Addon, type: String, catalogId: String, query: String?, catalogName: String, maxPages: Int = 99): List<CatalogItem> {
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
                meta.optJSONArray("genres").toStringList(), catalogName, addon.id
            )
        }
    }
    addPage(firstMetas)
    val pageSize = firstMetas.length().coerceAtLeast(1)
    for (page in 1..maxPages.coerceAtLeast(1)) {
        val url = firstUrl + "?skip=" + (page * pageSize)
        val next = try { fetchJson(url).optJSONArray("metas") ?: JSONArray() } catch (_: Exception) { break }
        if (next.length() == 0) break
        val before = results.size
        addPage(next)
        if (results.size == before || next.length() < pageSize) break
    }
    return results.values.toList()
}

private fun isAnimeCatalog(catalog: CatalogRef): Boolean =
    catalog.type.contains("anime", true) || catalog.name.contains("anime", true) ||
        catalog.name.contains("animé", true) || catalog.id.contains("anime", true) ||
        catalog.name.contains("animeav", true) || catalog.id.contains("animeav", true) ||
        catalog.name.contains("animes", true) || catalog.id.contains("animes", true)

private fun normalizeSearchText(value: String): String =
    Normalizer.normalize(value.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .filter { it.isLetterOrDigit() }

private fun editDistance(left: String, right: String): Int {
    if (left.isEmpty()) return right.length
    if (right.isEmpty()) return left.length
    var previous = IntArray(right.length + 1) { it }
    for (i in left.indices) {
        val current = IntArray(right.length + 1)
        current[0] = i + 1
        for (j in right.indices) {
            val cost = if (left[i] == right[j]) 0 else 1
            current[j + 1] = minOf(current[j] + 1, previous[j + 1] + 1, previous[j] + cost)
        }
        previous = current
    }
    return previous[right.length]
}

private fun titleSimilarity(query: String, title: String): Double {
    val q = normalizeSearchText(query)
    val t = normalizeSearchText(title)
    if (q.isBlank() || t.isBlank()) return 0.0
    return 1.0 - editDistance(q, t).toDouble() / maxOf(q.length, t.length)
}

private fun searchAcrossAddons(addons: List<Addon>, query: String, section: String): List<CatalogItem> {
    fun searchTerm(term: String): List<CatalogItem> {
        val results = linkedMapOf<String, CatalogItem>()
        addons.forEach { addon ->
            addon.catalogs.forEach catalogLoop@ { catalog ->
                val animeCatalog = isAnimeCatalog(catalog)
                val shouldSearch = when (section) {
                    "Películas" -> catalog.type.equals("movie", true)
                    "Series" -> catalog.type.equals("series", true)
                    "Anime" -> animeCatalog || catalog.type.equals("series", true) ||
                        catalog.type.equals("movie", true) || catalog.type.equals("anime", true)
                    else -> catalog.type.equals("movie", true) || catalog.type.equals("series", true) ||
                        catalog.type.equals("anime", true) || animeCatalog
                }
                if (!shouldSearch) return@catalogLoop
                runCatching { loadPagedMetas(addon, catalog.type, catalog.id, term, catalog.name) }
                    .getOrDefault(emptyList()).forEach { item ->
                        val tagged = if (animeCatalog) item.copy(sourceCatalogName = "Anime · " + (item.sourceCatalogName ?: catalog.name)) else item
                        if (section != "Anime" || isAnimeItem(tagged)) results[addon.id + "|" + tagged.type + "|" + tagged.id] = tagged
                    }
            }
        }
        return results.values.toList()
    }

    val normalizedQuery = normalizeSearchText(query)
    val queryVariants = linkedSetOf(query.trim())
    val punctuationFree = query.replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ").trim()
    if (punctuationFree.isNotBlank()) queryVariants += punctuationFree
    val firstWord = punctuationFree.split(" ").firstOrNull().orEmpty()
    if (firstWord.length >= 4 && !firstWord.equals(query, true)) queryVariants += firstWord

    val endpointMatches = linkedMapOf<String, CatalogItem>()
    queryVariants.forEach { term ->
        searchTerm(term).forEach { item ->
            endpointMatches[item.sourceAddonId + "|" + item.type + "|" + item.id] = item
        }
    }
    if (endpointMatches.isNotEmpty()) return endpointMatches.values.toList()

    // Fallback for addons without functional search endpoints: inspect deeper pages.
    val localMatches = linkedMapOf<String, CatalogItem>()
    addons.forEach { addon ->
        addon.catalogs.forEach catalogLoop@ { catalog ->
            val animeCatalog = isAnimeCatalog(catalog)
            val eligible = when (section) {
                "Películas" -> catalog.type.equals("movie", true)
                "Series" -> catalog.type.equals("series", true)
                "Anime" -> animeCatalog || catalog.type.equals("series", true) || catalog.type.equals("movie", true) || catalog.type.equals("anime", true)
                else -> catalog.type.equals("movie", true) || catalog.type.equals("series", true) || catalog.type.equals("anime", true) || animeCatalog
            }
            if (!eligible) return@catalogLoop
            val items = runCatching { loadPagedMetas(addon, catalog.type, catalog.id, null, catalog.name, maxPages = 24) }
                .getOrDefault(emptyList())
            items.forEach { item ->
                val tagged = if (animeCatalog) item.copy(sourceCatalogName = "Anime · " + (item.sourceCatalogName ?: catalog.name)) else item
                val normalizedTitle = normalizeSearchText(tagged.name)
                val matches = normalizedTitle.contains(normalizedQuery) ||
                    normalizedQuery.contains(normalizedTitle) ||
                    (query.length >= 5 && titleSimilarity(query, tagged.name) >= 0.72)
                if (matches && (section != "Anime" || isAnimeItem(tagged))) {
                    localMatches[addon.id + "|" + tagged.type + "|" + tagged.id] = tagged
                }
            }
        }
    }
    if (localMatches.isNotEmpty()) return localMatches.values.toList()

    if (query.length < 5) return emptyList()
    val prefixLength = (query.length - 3).coerceAtLeast(3)
    return searchTerm(query.take(prefixLength))
        .map { it to titleSimilarity(query, it.name) }
        .filter { (_, score) -> score >= 0.58 }
        .sortedByDescending { it.second }
        .map { it.first }
}

private fun isAnimeItem(item: CatalogItem): Boolean =
    item.type.equals("anime", true) || item.genres.any { it.contains("anime", true) || it.contains("animation", true) } ||
        item.sourceCatalogName.orEmpty().let { it.contains("anime", true) || it.contains("animé", true) || it.contains("animeav", true) || it.contains("animes", true) }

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

private fun JSONObject?.toStringMap(): Map<String, String> {
    if (this == null) return emptyMap()
    return keys().asSequence().mapNotNull { key -> optString(key).takeIf { it.isNotBlank() }?.let { key to it } }.toMap()
}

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
                val extrasJson = c.optJSONArray("extras") ?: JSONArray()
                val extras = (0 until extrasJson.length()).mapNotNull { extraIndex ->
                    val extra = extrasJson.optJSONObject(extraIndex) ?: return@mapNotNull null
                    CatalogExtra(extra.optString("name"), extra.optJSONArray("options").toStringList(), extra.optBoolean("required", false))
                }
                CatalogRef(c.optString("type"), c.optString("id"), c.optString("name"), extras)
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
            val extras = JSONArray()
            c.extras.forEach { extra -> extras.put(JSONObject().put("name", extra.name).put("options", JSONArray(extra.options)).put("required", extra.required)) }
            catalogs.put(JSONObject().put("type", c.type).put("id", c.id).put("name", c.name).put("extras", extras))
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