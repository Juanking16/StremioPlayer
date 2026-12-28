package com.juanking16.stremioplayer

import android.content.Context
import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.TorrentFlags
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.Locale

object TorrentEngine {
    private val session = SessionManager()
    private val lock = Any()

    private fun ensureStarted() {
        synchronized(lock) {
            if (!session.isRunning) session.start()
        }
    }

    suspend fun downloadAndWait(context: Context, stream: JSONObject): File =
        withContext(Dispatchers.IO) {
            ensureStarted()
            val hash = stream.optString("infoHash").trim().lowercase(Locale.US)
            require(hash.matches(Regex("^[a-f0-9]{40}$"))) {
                "El complemento no entregó un infoHash v1 válido."
            }
            val magnet = stream.optString("url").takeIf { it.startsWith("magnet:") }
                ?: buildMagnet(stream, hash)
            val root = File(context.filesDir, "torrent-media").apply { mkdirs() }
            val dir = File(root, hash).apply { mkdirs() }
            session.download(magnet, dir, TorrentFlags.SEQUENTIAL_DOWNLOAD.or(TorrentFlags.AUTO_MANAGED))

            val deadline = System.currentTimeMillis() + 3L * 60L * 60L * 1000L
            var foundMetadata = false
            while (System.currentTimeMillis() < deadline) {
                val handle = session.getTorrentHandles().firstOrNull {
                    runCatching { it.infoHash().toHex().equals(hash, true) }.getOrDefault(false)
                }
                if (handle != null) {
                    val info = runCatching { handle.torrentFile() }.getOrNull()
                    if (info != null) {
                        foundMetadata = true
                        val files = info.files()
                        val requested = stream.optInt("fileIdx", -1)
                        val index = if (requested in 0 until info.numFiles()) requested else {
                            (0 until info.numFiles())
                                .filter { isVideo(files.fileName(it)) }
                                .maxByOrNull { files.fileSize(it) } ?: -1
                        }
                        require(index >= 0) { "El torrent no contiene un archivo de vídeo compatible." }
                        val output = File(dir, files.fileName(index))
                        val status = runCatching { handle.status(true) }.getOrNull()
                        if (status != null && status.isFinished() && output.isFile) {
                            return@withContext output
                        }
                        if (status != null && status.isPaused()) {
                            throw IllegalStateException("La descarga torrent se pausó. Comprueba el espacio disponible.")
                        }
                    }
                }
                Thread.sleep(1000)
            }
            if (!foundMetadata) {
                throw IllegalStateException("No se pudo obtener la metadata torrent. Puede que no haya seeders o trackers activos.")
            }
            throw IllegalStateException("La descarga no terminó dentro del límite de espera. Comprueba la conexión y los seeders.")
        }

    private fun buildMagnet(stream: JSONObject, hash: String): String {
        val title = stream.optString("title").ifBlank { stream.optString("name", "Stremio media") }
        val magnet = StringBuilder("magnet:?xt=urn:btih:$hash")
        magnet.append("&dn=").append(URLEncoder.encode(title, "UTF-8"))
        val sources = stream.optJSONArray("sources")
        if (sources != null) for (i in 0 until sources.length()) {
            val source = sources.optString(i)
            val tracker = when {
                source.startsWith("tracker:") -> source.removePrefix("tracker:")
                source.startsWith("udp://") || source.startsWith("http://") || source.startsWith("https://") -> source
                else -> ""
            }
            if (tracker.isNotBlank()) magnet.append("&tr=").append(URLEncoder.encode(tracker, "UTF-8"))
        }
        return magnet.toString()
    }

    private fun isVideo(path: String): Boolean {
        val value = path.lowercase(Locale.US)
        return listOf(".mp4", ".mkv", ".avi", ".mov", ".webm", ".m4v", ".mpeg", ".mpg").any(value::endsWith)
    }
}
