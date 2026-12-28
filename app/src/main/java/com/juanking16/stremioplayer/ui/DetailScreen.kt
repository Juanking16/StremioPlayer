package com.juanking16.stremioplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
fun DetailScreen(detail: MainViewModel.DetailState, state: MainViewModel.UiState, vm: MainViewModel) {
    val item = detail.item
    val visibleStreams = if (state.showTorrentSources) detail.streams else detail.streams.filter { it.isDirect }
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Brand.Background).systemBarsPadding().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Box(modifier = Modifier.fillMaxWidth().height(360.dp)) {
                item.poster?.let { poster ->
                    AsyncImage(model = poster, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xF0080808)))))
                Text(
                    "←",
                    color = Color.White,
                    fontSize = 22.sp,
                    modifier = Modifier.align(Alignment.TopStart).clickable { vm.goBack() }.padding(12.dp)
                )
                Column(
                    modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text(item.name, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
                    item.year?.let { Text(it, color = Brand.Muted, fontSize = 12.sp) }
                    val playEnabled = if (item.isSeries) {
                        detail.selectedEpisode != null && visibleStreams.isNotEmpty() && !detail.loadingStreams
                    } else {
                        visibleStreams.isNotEmpty() && !detail.loadingStreams
                    }
                    Button(
                        onClick = vm::playBest,
                        enabled = playEnabled,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                    ) {
                        Text(
                            detail.selectedEpisode?.let { "▶  REPRODUCIR S${it.season}:E${it.number}" } ?: "▶  REPRODUCIR"
                        )
                    }
                    if (detail.loadingStreams) Text("Buscando fuentes…", color = Brand.Muted, fontSize = 11.sp)
                }
            }
        }
        item.description?.takeIf { it.isNotBlank() }?.let { description ->
            item { Text(description, color = Color.White, fontSize = 13.sp) }
        }
        if (item.genres.isNotEmpty()) {
            item { Text(item.genres.joinToString(" · "), color = Brand.AccentSoft, fontSize = 12.sp) }
        }
        if (item.isSeries) {
            item { SectionTitle("TEMPORADAS Y EPISODIOS") }
            if (detail.loadingEpisodes) {
                item { LoadingBlock("Cargando episodios…") }
            } else if (detail.episodes.isEmpty()) {
                item { MessageBlock("El complemento no devolvió episodios para este título.") }
            } else {
                val seasons = detail.episodes.map { it.season }.distinct().sorted()
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(seasons) { season ->
                            Button(
                                onClick = { vm.selectSeason(season) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (detail.selectedSeason == season) Brand.Accent else Brand.SurfaceSoft
                                )
                            ) { Text("Temporada $season", color = Color.White) }
                        }
                    }
                }
                val episodes = detail.episodes.filter { it.season == detail.selectedSeason }.sortedBy { it.number }
                items(episodes) { episode ->
                    val selected = detail.selectedEpisode?.id == episode.id
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .background(if (selected) Color(0xFF2A2140) else Brand.SurfaceSoft, RoundedCornerShape(10.dp))
                            .clickable { vm.selectEpisode(episode) }
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (episode.thumbnail != null) {
                                AsyncImage(
                                    model = episode.thumbnail,
                                    contentDescription = null,
                                    modifier = Modifier.width(112.dp).height(66.dp),
                                    contentScale = ContentScale.Crop
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("${episode.number}. ${episode.title}", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                episode.overview?.takeIf { it.isNotBlank() }?.let {
                                    Text(it, color = Brand.Muted, fontSize = 10.sp, maxLines = 2)
                                }
                            }
                            Text(if (selected) "✓" else "▶", color = Brand.Accent)
                        }
                        if (selected) {
                            if (detail.loadingStreams) {
                                Text("Buscando fuentes del capítulo…", color = Brand.Muted, fontSize = 11.sp)
                            } else {
                                Button(
                                    onClick = vm::playBest,
                                    enabled = visibleStreams.isNotEmpty(),
                                    colors = ButtonDefaults.buttonColors(containerColor = Brand.Accent),
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("▶  Reproducir capítulo") }
                            }
                        }
                    }
                }
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(if (detail.selectedEpisode != null) "FUENTES DEL EPISODIO" else "FUENTES DISPONIBLES")
                Text(if (detail.loadingStreams) "Buscando…" else "${visibleStreams.size} fuentes", color = Brand.Muted, fontSize = 11.sp)
            }
        }
        if (visibleStreams.isEmpty() && !detail.loadingStreams) {
            item { MessageBlock("No se encontraron fuentes compatibles.") }
        }
        items(visibleStreams) { source ->
            Column(
                modifier = Modifier.fillMaxWidth().background(Brand.SurfaceSoft, RoundedCornerShape(10.dp)).padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(source.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(source.addonName, color = Brand.Muted, fontSize = 11.sp)
                Button(
                    onClick = { vm.playSource(source) },
                    enabled = source.isDirect || (source.isTorrent && state.showTorrentSources),
                    colors = ButtonDefaults.buttonColors(containerColor = Brand.Accent),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (source.isDirect) "▶  Reproducir" else "▶  Reproducir (torrent progresivo)") }
            }
        }
        state.status?.let { message -> item { MessageBlock(message) } }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
