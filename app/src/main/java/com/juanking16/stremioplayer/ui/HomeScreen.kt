package com.juanking16.stremioplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.juanking16.stremioplayer.MainViewModel

@Composable
fun HomeScreen(state: MainViewModel.UiState, vm: MainViewModel) {
    var section by rememberSaveable { mutableStateOf("Todo") }
    Column(
        modifier = Modifier.fillMaxSize().background(Brand.Background).systemBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Box(
                    modifier = Modifier
                        .background(Brush.linearGradient(listOf(Brand.Accent, Brand.AccentDeep)), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                ) { Text("J", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black) }
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(Brand.NAME, color = Brand.Accent, fontSize = 21.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Black)
                    Text(Brand.TAGLINE, color = Brand.Muted, fontSize = 8.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                }
            }
            Button(
                onClick = vm::openSettings,
                colors = ButtonDefaults.buttonColors(containerColor = Brand.SurfaceSoft),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF393044))
            ) { Text("⚙", color = Color.White, fontSize = 17.sp) }
        }

        val featured = state.rows.movies.firstOrNull()
            ?: state.rows.series.firstOrNull()
            ?: state.rows.anime.firstOrNull()
        Box(modifier = Modifier.fillMaxWidth().height(300.dp).background(Brand.Panel, RoundedCornerShape(6.dp))) {
            featured?.poster?.let { poster ->
                AsyncImage(model = poster, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xEE080808)))))
            Column(
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text("ORIGINAL DE TU BIBLIOTECA", color = Brand.AccentSoft, fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Black)
                Text(featured?.name ?: "Películas, series y anime", color = Color.White, fontSize = 27.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2)
                Text(featured?.description?.takeIf { it.isNotBlank() } ?: "Descubre el contenido de tus complementos.", color = Color.White, fontSize = 12.sp, maxLines = 2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { featured?.let(vm::openDetail) },
                        enabled = featured != null,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                    ) { Text("▶  Explorar") }
                    Text("${state.addons.size} complementos", color = Color.White, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterVertically))
                }
            }
        }

        if (state.addons.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().background(Brand.SurfaceSoft, RoundedCornerShape(14.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Todavía no hay complementos", color = Color.White, fontWeight = FontWeight.SemiBold)
                Text("Instala complementos de Stremio desde Ajustes para llenar tu biblioteca.", color = Brand.Muted, fontSize = 12.sp)
                Button(onClick = vm::openSettings, colors = ButtonDefaults.buttonColors(containerColor = Brand.Accent)) { Text("Abrir Ajustes") }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().background(Brand.Panel, RoundedCornerShape(24.dp)).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            listOf("Todo", "Películas", "Series", "Anime").forEach { name ->
                Box(
                    modifier = Modifier.weight(1f)
                        .background(if (section == name) Brand.Accent else Color.Transparent, RoundedCornerShape(20.dp))
                        .clickable { section = name }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (name == "Todo") "Inicio" else name,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = if (section == name) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = state.query,
                onValueChange = vm::onQueryChange,
                modifier = Modifier.weight(1f),
                label = { Text("Buscar película, serie o anime") },
                singleLine = true
            )
            Button(
                onClick = vm::search,
                enabled = !state.searching && state.addons.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = Brand.Accent)
            ) { Text(if (state.searching) "…" else "Buscar") }
        }

        when {
            state.searching -> LoadingBlock("Buscando en todos los complementos…")
            state.results != null -> {
                val results = state.results!!
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("RESULTADOS · ${results.total} TÍTULOS")
                    Text("Limpiar", color = Brand.Accent, fontSize = 12.sp, modifier = Modifier.clickable { vm.clearSearch() }.padding(4.dp))
                }
                if (results.isEmpty) MessageBlock("Sin resultados. Prueba con otro título o revisa tus complementos.")
                PosterRow("PELÍCULAS", results.movies, vm::openDetail)
                PosterRow("SERIES", results.series, vm::openDetail)
                PosterRow("ANIME", results.anime, vm::openDetail)
            }
            state.browse != null -> {
                val browse = state.browse!!
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle(browse.title.uppercase())
                    Text("Cerrar", color = Brand.Accent, fontSize = 12.sp, modifier = Modifier.clickable { vm.closeBrowse() }.padding(4.dp))
                }
                if (browse.loading) LoadingBlock("Cargando catálogo…")
                else if (browse.items.isEmpty()) MessageBlock("El catálogo no devolvió títulos.")
                else PosterRow("TÍTULOS", browse.items, vm::openDetail)
            }
            else -> {
                if (state.homeLoading) LoadingBlock("Cargando tu biblioteca…")
                when (section) {
                    "Películas" -> PosterRow("PELÍCULAS", state.rows.movies, vm::openDetail)
                    "Series" -> PosterRow("SERIES", state.rows.series, vm::openDetail)
                    "Anime" -> PosterRow("ANIME", state.rows.anime, vm::openDetail)
                    else -> {
                        PosterRow("PELÍCULAS", state.rows.movies, vm::openDetail)
                        PosterRow("SERIES", state.rows.series, vm::openDetail)
                        PosterRow("ANIME", state.rows.anime, vm::openDetail)
                    }
                }
                if (state.rows.isEmpty && !state.homeLoading && state.addons.isNotEmpty()) {
                    MessageBlock("Tus complementos no publicaron catálogos compatibles.")
                }
                if (state.catalogs.isNotEmpty()) {
                    SectionTitle("CATÁLOGOS")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.catalogs) { entry ->
                            Button(
                                onClick = { vm.openCatalog(entry) },
                                colors = ButtonDefaults.buttonColors(containerColor = Brand.Panel)
                            ) { Text(entry.catalog.name, color = Color.White, maxLines = 1) }
                        }
                    }
                }
            }
        }

        state.status?.let { MessageBlock(it) }
        Text("${Brand.NAME} · v${Brand.VERSION}", color = Brand.Muted, fontSize = 11.sp)
    }
}
