package com.juanking16.stremioplayer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.juanking16.stremioplayer.ui.DetailScreen
import com.juanking16.stremioplayer.ui.HomeScreen
import com.juanking16.stremioplayer.ui.JuanxianTheme
import com.juanking16.stremioplayer.ui.PlayerScreen
import com.juanking16.stremioplayer.ui.SettingsScreen

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = false
        setContent { JuanxianTheme { AppRoot() } }
    }

    override fun onDestroy() {
        if (isFinishing) TorrentEngine.shutdown()
        super.onDestroy()
    }
}

@Composable
private fun AppRoot(vm: MainViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    BackHandler(
        enabled = state.screen != MainViewModel.Screen.Home || state.browse != null || state.results != null
    ) { vm.goBack() }
    when (state.screen) {
        MainViewModel.Screen.Home -> HomeScreen(state, vm)
        MainViewModel.Screen.Detail -> state.detail?.let { DetailScreen(it, state, vm) }
        MainViewModel.Screen.Settings -> SettingsScreen(state, vm)
        MainViewModel.Screen.Player -> state.playback?.let { PlayerScreen(it, state.autoPlay, vm) }
    }
}
