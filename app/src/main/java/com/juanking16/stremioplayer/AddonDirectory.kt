package com.juanking16.stremioplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private const val DIRECTORY_API = "https://stremio-addons.net/api/v0"
private val directoryHttp = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(25, TimeUnit.SECONDS)
    .build()

private data class DirectoryCategory(val name: String, val slug: String)
private data class DirectoryAddon(
    val uuid: String,
    val slug: String,
    val name: String,
    val description: String,
    val manifestUrl: String,
    val pageUrl: String,
    val configureUrl: String?,
    val stars: Int,
    val nsfw: Boolean,
    val categories: List<DirectoryCategory>,
    val instances: List<DirectoryAddon> = emptyList(),
    val documentation: String? = null,
    val types: List<String> = emptyList(),
    val resources: List<String> = emptyList()
)

@Composable
internal fun AddonDirectoryDialog(
    onDismiss: () -> Unit,
    installedManifestUrls: Set<String>,
    onInstall: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var addons by remember { mutableStateOf<List<DirectoryAddon>>(emptyList()) }
    var categories by remember { mutableStateOf<List<DirectoryCategory>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("") }
    var includeNsfw by remember { mutableStateOf(false) }
    var sortByStars by remember { mutableStateOf(true) }
    var rising by remember { mutableStateOf(false) }
    var cursor by remember { mutableStateOf<String?>(null) }
    var hasMore by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<DirectoryAddon?>(null) }
    var detailLoading by remember { mutableStateOf(false) }

    fun load(reset: Boolean) {
        if (loading) return
        loading = true
        error = ""
        scope.launch {
            try {
                val page = withContext(Dispatchers.IO) {
                    fetchDirectoryPage(query, selectedCategory, includeNsfw, sortByStars, rising, if (reset) null else cursor)
                }
                addons = if (reset) page.first else (addons + page.first).distinctBy { it.uuid }
                cursor = page.second
                hasMore = page.third
            } catch (e: Exception) {
                error = e.message ?: "No se pudo consultar el directorio."
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        try {
            categories = withContext(Dispatchers.IO) { fetchDirectoryCategories() }
            load(true)
        } catch (e: Exception) {
            error = e.message ?: "No se pudo cargar el directorio."
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF090909),
            shape = RoundedCornerShape(0.dp)
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Text("DIRECTORIO DE COMPLEMENTOS", color = Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp)
                        Text("Catálogo público · stremio-addons.net", color = Color(0xFFBDBDBD), fontSize = 11.sp)
                    }
                    TextButton(onClick = onDismiss) { Text("Cerrar", color = Color(0xFFE50914)) }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Buscar complementos") },
                    trailingIcon = {
                        TextButton(onClick = { rising = false; cursor = null; load(true) }) { Text("Buscar") }
                    }
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(selected = selectedCategory.isBlank(), onClick = {
                            selectedCategory = ""; rising = false; load(true)
                        }, label = { Text("Todas") })
                    }
                    items(categories) { category ->
                        FilterChip(selected = selectedCategory == category.slug, onClick = {
                            selectedCategory = category.slug; rising = false; load(true)
                        }, label = { Text(category.name) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !rising && sortByStars, onClick = {
                        rising = false; sortByStars = true; load(true)
                    }, label = { Text("Más populares") })
                    FilterChip(selected = rising, onClick = { rising = true; load(true) }, label = { Text("En crecimiento") })
                    FilterChip(selected = !rising && !sortByStars, onClick = {
                        rising = false; sortByStars = false; load(true)
                    }, label = { Text("Recientes") })
                    Spacer(Modifier.weight(1f))
                    Text("18+", color = Color.White, fontSize = 11.sp)
                    Switch(checked = includeNsfw, onCheckedChange = {
                        includeNsfw = it; load(true)
                    })
                }
                Text("Los resultados se obtienen del directorio oficial de complementos aprobados.", color = Color(0xFF9E9E9E), fontSize = 10.sp)
                Spacer(Modifier.height(8.dp))
                if (error.isNotBlank()) Text(error, color = Color(0xFFFF8A80), fontSize = 12.sp)
                if (loading && addons.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color(0xFFE50914))
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        items(addons, key = { it.uuid }) { addon ->
                            DirectoryAddonCard(
                                addon = addon,
                                installed = installedManifestUrls.contains(addon.manifestUrl),
                                onOpen = {
                                    selected = addon
                                    detailLoading = true
                                    scope.launch {
                                        selected = try {
                                            withContext(Dispatchers.IO) { fetchDirectoryDetail(addon.slug) }
                                        } catch (_: Exception) { addon }
                                        detailLoading = false
                                    }
                                },
                                onInstall = { onInstall(addon.manifestUrl) }
                            )
                        }
                        item {
                            if (hasMore) {
                                Button(
                                    onClick = { load(false) },
                                    enabled = !loading,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE50914))
                                ) { Text(if (loading) "Cargando…" else "Cargar más") }
                            } else if (addons.isNotEmpty()) {
                                Text("No hay más resultados.", color = Color(0xFF888888), modifier = Modifier.padding(12.dp))
                            }
                        }
                    }
                }
                Text(
                    "Datos y atribución: stremio-addons.net",
                    color = Color(0xFFBDBDBD),
                    fontSize = 10.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
                TextButton(onClick = { /* enlace informativo visible; el directorio se acredita aquí */ }) {
                    Text("Directorio público de Stremio Addons", color = Color(0xFFE50914), fontSize = 11.sp)
                }
            }
        }
    }

    selected?.let { addon ->
        Dialog(onDismissRequest = { selected = null }) {
            Surface(color = Color(0xFF181818), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp).heightIn(max = 620.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text(addon.name, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Text(addon.description.ifBlank { "Sin descripción publicada." }, color = Color(0xFFCCCCCC), fontSize = 13.sp)
                    Text("★ ${addon.stars}  ·  ${if (addon.nsfw) "Contenido 18+" else "Contenido general"}", color = Color(0xFFFFD180), fontSize = 12.sp)
                    Text("Categorías: ${addon.categories.joinToString { it.name }.ifBlank { "Sin categoría" }}", color = Color(0xFFBDBDBD), fontSize = 11.sp)
                    Text("Manifiesto: ${addon.manifestUrl}", color = Color(0xFFBDBDBD), fontSize = 10.sp)
                    if (detailLoading) CircularProgressIndicator(color = Color(0xFFE50914))
                    if (addon.types.isNotEmpty()) Text("Tipos: ${addon.types.joinToString()}", color = Color.White, fontSize = 12.sp)
                    if (addon.resources.isNotEmpty()) Text("Recursos: ${addon.resources.joinToString()}", color = Color.White, fontSize = 12.sp)
                    Text(
                        "Capacidades anunciadas en el manifiesto. La disponibilidad real de catálogos y fuentes se valida al instalar.",
                        color = Color(0xFFBDBDBD), fontSize = 11.sp
                    )
                    if (addon.instances.isNotEmpty()) {
                        Text("INSTANCIAS APROBADAS", color = Color.White, fontWeight = FontWeight.Bold)
                        addon.instances.forEach { Text("• ${it.name} — ${it.manifestUrl}", color = Color(0xFFCCCCCC), fontSize = 10.sp) }
                    }
                    addon.documentation?.takeIf { it.isNotBlank() }?.let {
                        Text("DOCUMENTACIÓN", color = Color.White, fontWeight = FontWeight.Bold)
                        Text(it.take(5000), color = Color(0xFFCCCCCC), fontSize = 11.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onInstall(addon.manifestUrl); selected = null }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE50914)), modifier = Modifier.weight(1f)) {
                            Text("Instalar")
                        }
                        OutlinedButton(onClick = { selected = null }, modifier = Modifier.weight(1f)) { Text("Volver") }
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectoryAddonCard(
    addon: DirectoryAddon,
    installed: Boolean,
    onOpen: () -> Unit,
    onInstall: () -> Unit
) {
    Surface(color = Color(0xFF191919), shape = RoundedCornerShape(13.dp), modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(addon.name, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("★ ${addon.stars}", color = Color(0xFFFFD180), fontSize = 11.sp)
            }
            Text(addon.description.ifBlank { "Sin descripción." }, color = Color(0xFFBDBDBD), fontSize = 11.sp, maxLines = 3)
            Text(addon.categories.joinToString(" · ") { it.name }.ifBlank { "Sin categoría" }, color = Color(0xFF888888), fontSize = 10.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (installed) "INSTALADO" else if (addon.nsfw) "18+" else "APROBADO", color = if (installed) Color(0xFF81C784) else Color(0xFFBDBDBD), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onOpen) { Text("Detalles") }
                Button(onClick = onInstall, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE50914))) {
                    Text(if (installed) "Reinstalar" else "Instalar")
                }
            }
        }
    }
}

private fun fetchDirectoryCategories(): List<DirectoryCategory> {
    val json = directoryGet("$DIRECTORY_API/categories")
    val array = json.optJSONArray("categories") ?: JSONArray()
    return (0 until array.length()).mapNotNull { i ->
        val item = array.optJSONObject(i) ?: return@mapNotNull null
        DirectoryCategory(item.optString("name"), item.optString("slug"))
    }.filter { it.name.isNotBlank() && it.slug.isNotBlank() }
}

private fun fetchDirectoryPage(
    query: String,
    category: String,
    includeNsfw: Boolean,
    stars: Boolean,
    rising: Boolean,
    cursor: String?
): Triple<List<DirectoryAddon>, String?, Boolean> {
    val params = mutableListOf<String>()
    if (query.isNotBlank() && !rising) params += "search=" + enc(query)
    if (category.isNotBlank()) params += "category=" + enc(category)
    if (!includeNsfw) params += "nsfw=exclude"
    if (rising) params += "limit=30"
    else {
        params += "limit=30"
        params += "sort_by=" + if (stars) "stars" else "createdAt"
        params += "order=desc"
        if (cursor != null) params += "cursor=" + enc(cursor)
    }
    val endpoint = if (rising) "$DIRECTORY_API/rising" else "$DIRECTORY_API/addons"
    val json = directoryGet(endpoint + "?" + params.joinToString("&"))
    val array = json.optJSONArray("addons") ?: JSONArray()
    val rows = (0 until array.length()).mapNotNull { i -> parseDirectoryAddon(array.optJSONObject(i)) }
    val pagination = json.optJSONObject("pagination")
    val next = pagination?.optString("nextCursor")?.takeIf { it.isNotBlank() && it != "null" }
    return Triple(rows, next, next != null)
}

private fun fetchDirectoryDetail(slug: String): DirectoryAddon {
    val json = directoryGet("$DIRECTORY_API/addons/${enc(slug)}")
    return parseDirectoryAddon(json) ?: error("El directorio devolvió un complemento inválido.")
}

private fun parseDirectoryAddon(json: JSONObject?): DirectoryAddon? {
    if (json == null) return null
    val manifest = json.optJSONObject("manifest") ?: JSONObject()
    val cats = json.optJSONArray("categories") ?: JSONArray()
    val categories = (0 until cats.length()).mapNotNull { i ->
        val c = cats.optJSONObject(i) ?: return@mapNotNull null
        DirectoryCategory(c.optString("name"), c.optString("slug"))
    }
    val instancesJson = json.optJSONArray("instances") ?: JSONArray()
    val instances = (0 until instancesJson.length()).mapNotNull { i -> parseDirectoryAddon(instancesJson.optJSONObject(i)) }
    val resourcesJson = manifest.optJSONArray("resources") ?: JSONArray()
    val resources = (0 until resourcesJson.length()).mapNotNull { i ->
        val value = resourcesJson.opt(i)
        when (value) {
            is String -> value
            is JSONObject -> value.optString("name").takeIf { it.isNotBlank() }
            else -> null
        }
    }
    val typesJson = manifest.optJSONArray("types") ?: JSONArray()
    val types = (0 until typesJson.length()).mapNotNull { i -> typesJson.optString(i).takeIf { it.isNotBlank() } }
    val manifestUrl = json.optString("manifestUrl")
    if (manifestUrl.isBlank()) return null
    return DirectoryAddon(
        uuid = json.optString("uuid"),
        slug = json.optString("slug"),
        name = manifest.optString("name").ifBlank { json.optString("slug") },
        description = manifest.optString("description"),
        manifestUrl = manifestUrl,
        pageUrl = json.optString("url"),
        configureUrl = json.optString("configureUrl").takeIf { it.isNotBlank() && it != "null" },
        stars = json.optInt("stars"),
        nsfw = json.optBoolean("nsfw"),
        categories = categories,
        instances = instances,
        documentation = json.optString("documentation").takeIf { it.isNotBlank() && it != "null" },
        types = types,
        resources = resources
    )
}

private fun directoryGet(url: String): JSONObject {
    val request = Request.Builder().url(url).header("Accept", "application/json").get().build()
    val body = directoryHttp.newCall(request).execute().use { response ->
        if (!response.isSuccessful) error("Directorio HTTP ${response.code}.")
        response.body?.string() ?: error("Respuesta vacía del directorio.")
    }
    return JSONObject(body)
}

private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
