package com.juanking16.stremioplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.juanking16.stremioplayer.MainViewModel

@Composable
fun SettingsScreen(state: MainViewModel.UiState, vm: MainViewModel) {
    var addonUrl by rememberSaveable { mutableStateOf("") }
    Column(
        modifier = Modifier.fillMaxSize().background(Brand.Background).systemBarsPadding()
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("←", color = Color.White, fontSize = 22.sp, modifier = Modifier.clickable { vm.goBack() }.padding(8.dp))
            Text("AJUSTES", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
        }

        SectionTitle("REPRODUCCIÓN")
        SettingSwitch(
            title = "Reproducción automática",
            subtitle = "Iniciar el vídeo al abrir el reproductor",
            checked = state.autoPlay,
            onChange = vm::setAutoPlay
        )
        SettingSwitch(
            title = "Mostrar fuentes torrent",
            subtitle = "Incluir fuentes que se reproducen por torrent progresivo",
            checked = state.showTorrentSources,
            onChange = vm::setShowTorrentSources
        )

        SectionTitle("COMPLEMENTOS")
        OutlinedTextField(
            value = addonUrl,
            onValueChange = { addonUrl = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("URL del manifiesto") },
            placeholder = { Text("https://servidor/manifest.json") },
            singleLine = true
        )
        Button(
            onClick = { vm.installAddon(addonUrl); addonUrl = "" },
            enabled = !state.installing,
            colors = ButtonDefaults.buttonColors(containerColor = Brand.Accent),
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (state.installing) "Consultando…" else "Validar e instalar") }
        if (state.addons.isEmpty()) {
            MessageBlock("Todavía no has instalado complementos.")
        }
        state.addons.forEach { addon ->
            Column(
                modifier = Modifier.fillMaxWidth().background(Brand.SurfaceSoft, RoundedCornerShape(14.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(addon.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text("ID: ${addon.id}", color = Brand.Muted, fontSize = 11.sp)
                Text(addon.manifestUrl, color = Brand.Muted, fontSize = 11.sp)
                Button(
                    onClick = { vm.removeAddon(addon) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF393142))
                ) { Text("Eliminar") }
            }
        }

        SectionTitle("ACERCA DE")
        Text("${Brand.NAME} v${Brand.VERSION}", color = Color.White, fontWeight = FontWeight.SemiBold)
        Text(
            "Cliente de complementos Stremio con reproducción directa y torrent progresivo. Usa solo contenido que tengas derecho a reproducir.",
            color = Brand.Muted,
            fontSize = 12.sp
        )
        state.status?.let { MessageBlock(it) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White)
            Text(subtitle, color = Brand.Muted, fontSize = 11.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
