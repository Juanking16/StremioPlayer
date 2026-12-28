package com.juanking16.stremioplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.juanking16.stremioplayer.CatalogItem

@Composable
fun SectionTitle(text: String) {
    Spacer(Modifier.height(6.dp))
    Text(text, color = Brand.Accent, fontSize = 11.sp, letterSpacing = 1.7.sp, fontWeight = FontWeight.Bold)
}

@Composable
fun PosterCard(item: CatalogItem, onClick: () -> Unit) {
    Column(
        modifier = Modifier.width(148.dp).clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AsyncImage(
            model = item.poster,
            contentDescription = "Portada de ${item.name}",
            modifier = Modifier.fillMaxWidth().height(218.dp).background(Brand.Panel, RoundedCornerShape(6.dp)),
            contentScale = ContentScale.Crop
        )
        Text(item.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 2, fontSize = 12.sp)
        item.year?.takeIf { it.isNotBlank() }?.let { Text(it, color = Brand.Muted, fontSize = 10.sp) }
    }
}

@Composable
fun PosterRow(title: String, items: List<CatalogItem>, onOpen: (CatalogItem) -> Unit) {
    if (items.isEmpty()) return
    SectionTitle(title)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(items) { item -> PosterCard(item) { onOpen(item) } }
    }
}

@Composable
fun LoadingBlock(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
    ) {
        CircularProgressIndicator(
            color = Brand.Accent,
            strokeWidth = 2.dp,
            modifier = Modifier.height(20.dp).width(20.dp)
        )
        Text(text, color = Brand.Muted, fontSize = 12.sp)
    }
}

@Composable
fun MessageBlock(text: String) {
    Text(text, color = Brand.Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
}
