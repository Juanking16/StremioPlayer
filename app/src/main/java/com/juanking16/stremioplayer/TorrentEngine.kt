package com.juanking16.stremioplayer

import android.content.Context
import com.frostwire.jlibtorrent.Priority
import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.TorrentHandle
import com.frostwire.jlibtorrent.TorrentInfo
import com.frostwire.jlibtorrent.swig.torrent_flags_t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object TorrentEngine {

    private val session = SessionManager()
    private val lock = Any()
    private val active = ConcurrentHashMap<String, ActiveTorrent>()

    data class ActiveTorrent(
        val hash: String,
        val handle: TorrentHandle,
        val info: TorrentInfo,
        val fileIndex: Int,
        val file: File,
        val fileOffset: Long,
        val fileSize: Long,
        val pieceSize: Long,
        val dir: File
    )

    private fun ensureStarted() {
        synchronized(lock) {
            if (!session.isRunning) session.start()
        }
    }

    suspend fun start(context: Context, stream: JSONObject): ActiveTorrent =
        withContext(Dispatchers.IO) {
            ensureStarted()
            val hash = stream.optString("infoHash").trim().lowercase(Locale.US)
            require(hash.matches(Regex("^[a-f0-9]{40}$"))) {
                "El complemento no entregó un infoHash v1 válido."
            }
            active[hash]?.let { cached ->
                runCatching { cached.handle.resume() }
                return@withContext cached
            }
            val magnet = stream.optString("url").takeIf { it.startsWith("magnet:") }
                ?: MagnetBuilder.build(stream, hash)
            val root = File(context.filesDir, "torrent-media").apply { mkdirs() }
            val dir = File(root, hash).apply { mkdirs() }
            session.download(magnet, dir, torrent_flags_t())

            val deadline = System.currentTimeMillis() + 120_000
            var handle: TorrentHandle? = null
            var info: TorrentInfo? = null
            while (System.currentTimeMillis() < deadline) {
                currentCoroutineContext().ensureActive()
                val candidate = session.getTorrentHandles().firstOrNull {
                    runCatching { it.infoHash().toHex().equals(hash, true) }.getOrDefault(false)
                }
                if (candidate != null) {
                    val metadata = runCatching { candidate.torrentFile() }.getOrNull()
                    if (metadata != null) {
                        handle = candidate
                        info = metadata
                        break
                    }
                }
                delay(500)
            }
            val resolvedHandle = handle ?: throw IllegalStateException(
                "No se pudo obtener la metadata torrent. Puede que no haya seeders o trackers activos."
            )
            val resolvedInfo = info!!
            val files = resolvedInfo.files()
            val requested = stream.optInt("fileIdx", -1)
            val index = if (requested in 0 until resolvedInfo.numFiles()) requested else {
                (0 until resolvedInfo.numFiles())
                    .filter { MagnetBuilder.isVideo(files.fileName(it)) }
                    .maxByOrNull { files.fileSize(it) } ?: -1
            }
            require(index >= 0) { "El torrent no contiene un archivo de vídeo compatible." }

            val priorities = Array(resolvedInfo.numFiles()) {
                if (it == index) Priority.SEVEN else Priority.IGNORE
            }
            runCatching { resolvedHandle.prioritizeFiles(priorities) }
            runCatching { resolvedHandle.swig().set_sequential_range(0) }

            val torrent = ActiveTorrent(
                hash = hash,
                handle = resolvedHandle,
                info = resolvedInfo,
                fileIndex = index,
                file = File(dir, files.fileName(index)),
                fileOffset = files.fileOffset(index),
                fileSize = files.fileSize(index),
                pieceSize = resolvedInfo.pieceSize(0).toLong().coerceAtLeast(1L),
                dir = dir
            )
            active[hash] = torrent
            torrent
        }

    fun get(hash: String): ActiveTorrent? = active[hash]

    fun requestRange(torrent: ActiveTorrent, offset: Long, length: Long) {
        val (first, last) = pieceRange(torrent, offset, length)
        for (piece in first..last) {
            runCatching { torrent.handle.piecePriority(piece, Priority.SEVEN) }
            runCatching { torrent.handle.setPieceDeadline(piece, 0) }
        }
    }

    @Throws(IOException::class)
    fun awaitRange(torrent: ActiveTorrent, offset: Long, length: Long, timeoutMs: Long = 180_000L) {
        val (first, last) = pieceRange(torrent, offset, length)
        requestRange(torrent, offset, length)
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            var ready = true
            for (piece in first..last) {
                if (!runCatching { torrent.handle.havePiece(piece) }.getOrDefault(false)) {
                    ready = false
                    break
                }
            }
            if (ready) return
            Thread.sleep(120)
        }
        throw IOException("Timeout esperando piezas del torrent. Comprueba los seeders y la conexión.")
    }

    private fun pieceRange(torrent: ActiveTorrent, offset: Long, length: Long): Pair<Int, Int> {
        val maxPiece = (torrent.info.numPieces() - 1).coerceAtLeast(0)
        val first = ((torrent.fileOffset + offset) / torrent.pieceSize).toInt().coerceIn(0, maxPiece)
        val last = ((torrent.fileOffset + offset + length - 1) / torrent.pieceSize).toInt().coerceIn(first, maxPiece)
        return first to last
    }

    fun release(hash: String) {
        active[hash]?.let { runCatching { it.handle.pause() } }
    }

    fun cleanup(context: Context, maxBytes: Long = 2L * 1024L * 1024L * 1024L) {
        val root = File(context.filesDir, "torrent-media")
        val dirs = root.listFiles()?.filter { it.isDirectory && !active.containsKey(it.name) } ?: return
        var total = root.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        dirs.sortedBy { it.lastModified() }.forEach { dir ->
            if (total <= maxBytes) return@forEach
            val size = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            dir.deleteRecursively()
            total -= size
        }
    }

    fun shutdown() {
        synchronized(lock) {
            active.clear()
            runCatching { session.stop() }
        }
    }
}
