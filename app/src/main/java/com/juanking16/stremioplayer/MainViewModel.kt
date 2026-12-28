package com.juanking16.stremioplayer

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(app: Application) : AndroidViewModel(app) {

    sealed interface Screen {
        data object Home : Screen
        data object Detail : Screen
        data object Settings : Screen
        data object Player : Screen
    }

    data class DetailState(
        val item: CatalogItem,
        val episodes: List<EpisodeItem> = emptyList(),
        val selectedSeason: Int = 1,
        val selectedEpisode: EpisodeItem? = null,
        val streams: List<StreamSource> = emptyList(),
        val loadingEpisodes: Boolean = false,
        val loadingStreams: Boolean = false
    )

    data class BrowseState(
        val title: String,
        val items: List<CatalogItem> = emptyList(),
        val loading: Boolean = false
    )

    data class PlaybackState(
        val title: String,
        val url: String,
        val headers: Map<String, String>,
        val sources: List<StreamSource>,
        val sourceIndex: Int,
        val torrentHash: String? = null
    )

    data class UiState(
        val screen: Screen = Screen.Home,
        val addons: List<Addon> = emptyList(),
        val catalogs: List<CatalogEntry> = emptyList(),
        val rows: GroupedItems = GroupedItems(),
        val homeLoading: Boolean = false,
        val browse: BrowseState? = null,
        val query: String = "",
        val searching: Boolean = false,
        val results: GroupedItems? = null,
        val detail: DetailState? = null,
        val playback: PlaybackState? = null,
        val autoPlay: Boolean = true,
        val showTorrentSources: Boolean = true,
        val status: String? = null,
        val installing: Boolean = false
    )

    private val repo = AddonRepository(app)
    private val prefs = app.getSharedPreferences("stremioplayer_settings", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(
        UiState(
            autoPlay = prefs.getBoolean("auto_play", true),
            showTorrentSources = prefs.getBoolean("show_torrent_sources", true)
        )
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var playJob: Job? = null

    init {
        val addons = repo.loadAddons()
        _state.update { it.copy(addons = addons, catalogs = repo.catalogEntries(addons)) }
        viewModelScope.launch { runCatching { TorrentEngine.cleanup(getApplication()) } }
        if (addons.isNotEmpty()) refreshHome()
    }

    fun refreshHome() {
        val addons = _state.value.addons
        if (addons.isEmpty()) return
        _state.update { it.copy(homeLoading = true) }
        viewModelScope.launch {
            try {
                val rows = repo.homeRows(addons)
                _state.update { it.copy(rows = rows, homeLoading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(homeLoading = false, status = e.message ?: "No se pudo cargar la biblioteca.") }
            }
        }
    }

    fun installAddon(url: String) {
        val input = url.trim()
        if (input.isBlank()) {
            _state.update { it.copy(status = "Escribe la URL del manifiesto.") }
            return
        }
        _state.update { it.copy(installing = true) }
        viewModelScope.launch {
            try {
                val addon = withContext(Dispatchers.IO) { repo.installAddon(input) }
                val current = _state.value.addons
                if (current.any { it.id == addon.id || it.manifestUrl == addon.manifestUrl }) {
                    _state.update { it.copy(installing = false, status = "Ese complemento ya está instalado.") }
                } else {
                    val updated = current + addon
                    repo.saveAddons(updated)
                    _state.update {
                        it.copy(
                            addons = updated,
                            catalogs = repo.catalogEntries(updated),
                            installing = false,
                            status = "Complemento instalado: ${addon.name}"
                        )
                    }
                    refreshHome()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(installing = false, status = e.message ?: "No se pudo instalar el complemento.") }
            }
        }
    }

    fun removeAddon(addon: Addon) {
        val updated = _state.value.addons.filterNot { it.manifestUrl == addon.manifestUrl }
        repo.saveAddons(updated)
        _state.update {
            it.copy(
                addons = updated,
                catalogs = repo.catalogEntries(updated),
                rows = GroupedItems(),
                browse = null,
                results = null,
                status = "Complemento eliminado."
            )
        }
        refreshHome()
    }

    fun openCatalog(entry: CatalogEntry) {
        _state.update {
            it.copy(browse = BrowseState("${entry.catalog.name} · ${entry.addon.name}", loading = true), results = null)
        }
        viewModelScope.launch {
            try {
                val items = repo.loadCatalogPage(entry, maxPages = 10)
                _state.update { it.copy(browse = it.browse?.copy(items = items, loading = false)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(browse = it.browse?.copy(loading = false), status = e.message ?: "No se pudo cargar el catálogo.")
                }
            }
        }
    }

    fun closeBrowse() {
        _state.update { it.copy(browse = null) }
    }

    fun onQueryChange(query: String) {
        _state.update { it.copy(query = query) }
    }

    fun search() {
        val query = _state.value.query.trim()
        if (query.isBlank()) {
            _state.update { it.copy(status = "Escribe un título para buscar.") }
            return
        }
        val addons = _state.value.addons
        if (addons.isEmpty()) {
            _state.update { it.copy(status = "Instala al menos un complemento en Ajustes.") }
            return
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _state.update { it.copy(searching = true, results = null, browse = null) }
            try {
                val results = repo.search(addons, query)
                _state.update {
                    it.copy(
                        searching = false,
                        results = results,
                        status = "${results.total} títulos encontrados en todos los complementos."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(searching = false, status = e.message ?: "La búsqueda falló.") }
            }
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        _state.update { it.copy(results = null, searching = false) }
    }

    fun openDetail(item: CatalogItem) {
        _state.update { it.copy(screen = Screen.Detail, detail = DetailState(item), status = null) }
        if (item.isSeries) loadEpisodes(item) else loadStreamsFor(item, episode = null)
    }

    private fun loadEpisodes(item: CatalogItem) {
        val addons = _state.value.addons
        val source = addons.firstOrNull { it.id == item.sourceAddonId } ?: addons.firstOrNull()
        if (source == null) {
            _state.update { it.copy(detail = it.detail?.copy(loadingEpisodes = false)) }
            return
        }
        _state.update { it.copy(detail = it.detail?.copy(loadingEpisodes = true)) }
        viewModelScope.launch {
            try {
                val episodes = repo.loadEpisodes(source, item)
                _state.update {
                    it.copy(
                        detail = it.detail?.copy(
                            episodes = episodes,
                            selectedSeason = episodes.minOfOrNull { ep -> ep.season } ?: 1,
                            loadingEpisodes = false
                        ),
                        status = if (episodes.isEmpty()) "El complemento no devolvió episodios para ${item.name}." else null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(detail = it.detail?.copy(loadingEpisodes = false), status = e.message ?: "No se pudieron cargar los episodios.")
                }
            }
        }
    }

    fun selectSeason(season: Int) {
        _state.update { it.copy(detail = it.detail?.copy(selectedSeason = season)) }
    }

    fun selectEpisode(episode: EpisodeItem) {
        val item = _state.value.detail?.item ?: return
        _state.update {
            it.copy(detail = it.detail?.copy(selectedEpisode = episode, streams = emptyList()))
        }
        loadStreamsFor(item, episode)
    }

    private fun loadStreamsFor(item: CatalogItem, episode: EpisodeItem?) {
        val addons = _state.value.addons
        _state.update { it.copy(detail = it.detail?.copy(loadingStreams = true)) }
        viewModelScope.launch {
            try {
                val target = if (episode != null) {
                    CatalogItem(
                        type = "series",
                        id = episode.id,
                        name = episode.title,
                        poster = null,
                        sourceCatalogName = item.sourceCatalogName,
                        sourceAddonId = item.sourceAddonId,
                        isAnime = item.isAnime
                    )
                } else {
                    item
                }
                val streams = repo.loadStreams(addons, target)
                _state.update {
                    it.copy(
                        detail = it.detail?.copy(streams = streams, loadingStreams = false),
                        status = if (streams.isEmpty()) "No hay fuentes para ${target.name}." else null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(detail = it.detail?.copy(loadingStreams = false), status = e.message ?: "No se pudieron cargar las fuentes.")
                }
            }
        }
    }

    fun playBest() {
        val detail = _state.value.detail ?: return
        if (detail.item.isSeries && detail.selectedEpisode == null) {
            _state.update { it.copy(status = "Selecciona primero un capítulo.") }
            return
        }
        val source = detail.streams.firstOrNull { it.isDirect }
            ?: detail.streams.firstOrNull { it.isTorrent && _state.value.showTorrentSources }
        if (source == null) {
            _state.update { it.copy(status = "No hay fuentes de reproducción disponibles.") }
            return
        }
        playSource(source)
    }

    fun playSource(source: StreamSource) {
        playJob?.cancel()
        val detail = _state.value.detail
        val sources = detail?.streams?.takeIf { it.isNotEmpty() } ?: listOf(source)
        val index = sources.indexOf(source).coerceAtLeast(0)
        val title = detail?.selectedEpisode?.let { "${detail.item.name} · S${it.season}:E${it.number}" }
            ?: detail?.item?.name
            ?: source.title
        if (source.isDirect) {
            _state.update {
                it.copy(
                    screen = Screen.Player,
                    playback = PlaybackState(title, source.url!!, source.headers, sources, index),
                    status = null
                )
            }
        } else if (source.isTorrent && _state.value.showTorrentSources) {
            playJob = viewModelScope.launch {
                _state.update { it.copy(status = "Conectando con la red torrent…") }
                try {
                    val torrent = TorrentEngine.start(getApplication(), source.raw)
                    val server = TorrentHttpServer.ensureStarted()
                    val url = server.urlFor(torrent)
                    _state.update {
                        it.copy(
                            screen = Screen.Player,
                            playback = PlaybackState(title, url, emptyMap(), sources, index, torrentHash = torrent.hash),
                            status = null
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(status = e.message ?: "No se pudo iniciar el torrent.") }
                }
            }
        } else {
            _state.update { it.copy(status = "La fuente seleccionada no es compatible.") }
        }
    }

    fun closePlayer() {
        playJob?.cancel()
        _state.value.playback?.torrentHash?.let { TorrentEngine.release(it) }
        _state.update {
            it.copy(screen = if (it.detail != null) Screen.Detail else Screen.Home, playback = null)
        }
    }

    fun openSettings() {
        _state.update { it.copy(screen = Screen.Settings) }
    }

    fun goBack() {
        when (_state.value.screen) {
            Screen.Player -> closePlayer()
            Screen.Detail -> _state.update { it.copy(screen = Screen.Home, detail = null) }
            Screen.Settings -> _state.update { it.copy(screen = Screen.Home) }
            Screen.Home -> when {
                _state.value.browse != null -> closeBrowse()
                _state.value.results != null -> clearSearch()
            }
        }
    }

    fun setAutoPlay(value: Boolean) {
        prefs.edit().putBoolean("auto_play", value).apply()
        _state.update { it.copy(autoPlay = value) }
    }

    fun setShowTorrentSources(value: Boolean) {
        prefs.edit().putBoolean("show_torrent_sources", value).apply()
        _state.update { it.copy(showTorrentSources = value) }
    }

    override fun onCleared() {
        searchJob?.cancel()
        playJob?.cancel()
        TorrentEngine.shutdown()
    }
}
