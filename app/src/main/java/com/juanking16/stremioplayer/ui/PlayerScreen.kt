package com.juanking16.stremioplayer.ui

import android.app.Activity
import android.content.res.Configuration
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.juanking16.stremioplayer.MainViewModel

@Composable
fun PlayerScreen(playback: MainViewModel.PlaybackState, autoPlay: Boolean, vm: MainViewModel) {
    val context = LocalContext.current
    val view = LocalView.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var manualFullscreen by rememberSaveable { mutableStateOf(false) }
    val immersive = landscape || manualFullscreen
    var showSources by rememberSaveable { mutableStateOf(false) }
    var controllerVisible by remember { mutableStateOf(true) }
    var playbackError by remember(playback.url) { mutableStateOf<String?>(null) }

    DisposableEffect(immersive) {
        val window = (context as Activity).window
        val controller = WindowInsetsControllerCompat(window, view)
        if (immersive) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }
    DisposableEffect(Unit) {
        val window = (context as Activity).window
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    val player = remember(playback.url, playback.headers) {
        val renderers = DefaultRenderersFactory(context).setEnableDecoderFallback(true)
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(20_000)
            .setReadTimeoutMs(30_000)
            .setDefaultRequestProperties(playback.headers)
        val mediaSourceFactory = DefaultMediaSourceFactory(DefaultDataSource.Factory(context, httpFactory))
        ExoPlayer.Builder(context, renderers).setMediaSourceFactory(mediaSourceFactory).build().apply {
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    val detail = error.cause?.message?.takeIf { it.isNotBlank() }
                        ?: error.message?.takeIf { it.isNotBlank() }
                        ?: "El dispositivo no pudo abrir o decodificar esta fuente."
                    playbackError = "${error.errorCodeName}: $detail"
                }
            })
            val lowerUrl = playback.url.substringBefore("?").lowercase()
            val mediaItem = MediaItem.Builder().setUri(playback.url).apply {
                when {
                    lowerUrl.endsWith(".m3u8") -> setMimeType(MimeTypes.APPLICATION_M3U8)
                    lowerUrl.endsWith(".mpd") -> setMimeType(MimeTypes.APPLICATION_MPD)
                }
            }.build()
            setMediaItem(mediaItem)
            setHandleAudioBecomingNoisy(true)
            prepare()
            playWhenReady = autoPlay
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    useController = true
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    setKeepContentOnPlayerReset(true)
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    setFullscreenButtonClickListener { manualFullscreen = !manualFullscreen }
                    setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { visibility ->
                        controllerVisible = visibility == android.view.View.VISIBLE
                    })
                    this.player = player
                }
            },
            update = { it.player = player },
            modifier = Modifier.fillMaxSize()
        )
        if (!controllerVisible) {
            Row(
                modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter)
                    .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
                    .padding(start = 8.dp, end = 8.dp, top = 28.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("←", color = Color.White, fontSize = 22.sp, modifier = Modifier.clickable { vm.closePlayer() }.padding(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(playback.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, fontSize = 14.sp)
                    playback.sources.getOrNull(playback.sourceIndex)?.let {
                        Text(it.addonName, color = Brand.Muted, fontSize = 11.sp, maxLines = 1)
                    }
                }
                if (playback.sources.size > 1) {
                    Text(
                        "Fuentes",
                        color = Brand.Accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { showSources = true }.padding(8.dp)
                    )
                }
            }
        }
        playbackError?.let { message ->
            Text(message, color = Brand.ErrorSoft, fontSize = 12.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp))
        }
    }

    if (showSources) {
        Dialog(onDismissRequest = { showSources = false }) {
            Surface(color = Brand.Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Column(
                    modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("FUENTES", color = Brand.Accent, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 1.5.sp)
                    playback.sources.forEachIndexed { index, source ->
                        Column(
                            modifier = Modifier.fillMaxWidth()
                                .background(if (index == playback.sourceIndex) Color(0xFF2A2140) else Brand.SurfaceSoft, RoundedCornerShape(10.dp))
                                .clickable { showSources = false; vm.playSource(source) }
                                .padding(10.dp)
                        ) {
                            Text(source.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(source.addonName, color = Brand.Muted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}
