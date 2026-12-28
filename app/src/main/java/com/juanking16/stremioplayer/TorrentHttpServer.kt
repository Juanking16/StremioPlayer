package com.juanking16.stremioplayer

import fi.iki.elonen.NanoHTTPD
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile

class TorrentHttpServer private constructor() : NanoHTTPD("127.0.0.1", 0) {

    companion object {
        @Volatile
        private var instance: TorrentHttpServer? = null

        fun ensureStarted(): TorrentHttpServer {
            instance?.let { if (it.isAlive) return it }
            return synchronized(this) {
                val existing = instance
                if (existing != null && existing.isAlive) {
                    existing
                } else {
                    TorrentHttpServer().also {
                        it.start(SOCKET_READ_TIMEOUT, true)
                        instance = it
                    }
                }
            }
        }
    }

    fun urlFor(torrent: TorrentEngine.ActiveTorrent): String =
        "http://127.0.0.1:$listeningPort/t/${torrent.hash}/${torrent.fileIndex}"

    override fun serve(session: IHTTPSession): Response {
        if (session.method != Method.GET && session.method != Method.HEAD) {
            return newFixedLengthResponse(Response.Status.METHOD_NOT_ALLOWED, MIME_PLAINTEXT, "Método no permitido")
        }
        val parts = session.uri.trim('/').split("/")
        if (parts.size != 3 || parts[0] != "t") {
            return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "No encontrado")
        }
        val torrent = TorrentEngine.get(parts[1])
            ?: return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Torrent no activo")

        val total = torrent.fileSize
        val rangeHeader = session.headers["range"]
        var start = 0L
        var end = total - 1
        var partial = false
        if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
            val spec = rangeHeader.removePrefix("bytes=").substringBefore(",")
            start = spec.substringBefore("-").toLongOrNull() ?: 0L
            end = spec.substringAfter("-", "").toLongOrNull() ?: (total - 1)
            partial = true
        }
        if (start >= total || start < 0) {
            return newFixedLengthResponse(Response.Status.RANGE_NOT_SATISFIABLE, MIME_PLAINTEXT, "").apply {
                addHeader("Content-Range", "bytes */$total")
            }
        }
        end = end.coerceAtMost(total - 1)
        val length = end - start + 1
        val status = if (partial) Response.Status.PARTIAL_CONTENT else Response.Status.OK
        return newFixedLengthResponse(status, mimeFor(torrent.file.name), TorrentInputStream(torrent, start, length), length).apply {
            addHeader("Accept-Ranges", "bytes")
            if (partial) addHeader("Content-Range", "bytes $start-$end/$total")
        }
    }

    private fun mimeFor(name: String): String {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".mp4") || lower.endsWith(".m4v") -> "video/mp4"
            lower.endsWith(".mkv") -> "video/x-matroska"
            lower.endsWith(".webm") -> "video/webm"
            lower.endsWith(".avi") -> "video/x-msvideo"
            else -> "application/octet-stream"
        }
    }

    private class TorrentInputStream(
        private val torrent: TorrentEngine.ActiveTorrent,
        start: Long,
        private var remaining: Long
    ) : InputStream() {

        private var raf: RandomAccessFile? = null
        private var position = start

        override fun read(): Int {
            val buffer = ByteArray(1)
            val count = read(buffer, 0, 1)
            return if (count <= 0) -1 else buffer[0].toInt() and 0xFF
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (remaining <= 0L) return -1
            val toRead = minOf(length.toLong(), remaining, 64L * 1024L).toInt()
            TorrentEngine.awaitRange(torrent, position, toRead.toLong())
            val handle = raf ?: RandomAccessFile(torrent.file, "r").also { raf = it }
            handle.seek(position)
            val count = handle.read(buffer, offset, toRead)
            if (count > 0) {
                position += count
                remaining -= count
            }
            return count
        }

        override fun close() {
            runCatching { raf?.close() }
        }
    }
}
