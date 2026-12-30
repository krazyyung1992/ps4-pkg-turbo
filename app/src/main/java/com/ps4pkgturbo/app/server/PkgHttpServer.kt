package com.ps4pkgturbo.app.server

import com.ps4pkgturbo.app.core.FormatUtils
import com.ps4pkgturbo.app.core.HttpFileSource
import com.ps4pkgturbo.app.core.OpenedRange
import com.ps4pkgturbo.app.core.ServerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * High-speed HTTP/1.1 range-capable server tuned for large PS4 PKG files (20–50+ GB).
 * Supports HEAD, GET, Range (206 Partial Content), TCP_NODELAY, large socket send buffers,
 * and direct FileChannel or buffered streaming without loading files into RAM.
 */
class PkgHttpServer(
    private val fileLookup: (String) -> HttpFileSource?,
    private val allFilesProvider: () -> List<HttpFileSource>
) {
    private val _state = MutableStateFlow(ServerState())
    val state: StateFlow<ServerState> = _state.asStateFlow()

    @Volatile
    private var serverSocket: ServerSocket? = null
    private var scope: CoroutineScope? = null
    private var acceptJob: Job? = null
    private var monitorJob: Job? = null
    private var executor = Executors.newCachedThreadPool()
    private var connectionSemaphore = Semaphore(4)

    @Volatile
    private var bufferSizeBytes: Int = 512 * 1024

    @Volatile
    private var bindIp: String = "0.0.0.0"

    @Volatile
    private var bindPort: Int = 8080

    private val activeConnections = AtomicInteger(0)
    private val bytesInWindow = AtomicLong(0L)
    private val totalBytesSent = AtomicLong(0L)
    private val peakSpeed = AtomicLong(0L)
    private val currentFileId = AtomicLong(0L)
    private val activeSockets = ConcurrentHashMap.newKeySet<Socket>()

    @Volatile
    private var latestFileId: String? = null

    @Volatile
    private var latestFileName: String? = null

    @Volatile
    private var latestFileBytesSent: Long = 0L

    @Volatile
    private var latestFileTotalBytes: Long = 0L

    val actualPort: Int
        get() = serverSocket?.localPort ?: bindPort

    val isRunning: Boolean
        get() = _state.value.isRunning && serverSocket != null && !(serverSocket?.isClosed ?: true)

    fun start(
        port: Int,
        displayIp: String,
        bufferSizeKb: Int = 512,
        maxConnections: Int = 4,
        bindAddress: InetAddress? = null
    ): Result<Int> = runCatching {
        stop()

        bufferSizeBytes = (bufferSizeKb.coerceIn(64, 2048)) * 1024
        connectionSemaphore = Semaphore(maxConnections.coerceIn(1, 16))
        bindIp = displayIp
        executor = Executors.newCachedThreadPool()

        val socket = ServerSocket()
        socket.reuseAddress = true
        runCatching { socket.receiveBufferSize = 256 * 1024 }
        val address = if (bindAddress != null) {
            InetSocketAddress(bindAddress, port)
        } else {
            InetSocketAddress(port)
        }
        socket.bind(address, 32)
        serverSocket = socket
        bindPort = socket.localPort

        bytesInWindow.set(0L)
        totalBytesSent.set(0L)
        peakSpeed.set(0L)
        latestFileBytesSent = 0L

        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = newScope

        _state.value = ServerState(
            isRunning = true,
            port = bindPort,
            activeIp = displayIp,
            lastError = null
        )

        acceptJob = newScope.launch {
            acceptLoop(socket)
        }
        monitorJob = newScope.launch {
            speedMonitorLoop()
        }
        bindPort
    }.onFailure { err ->
        _state.update {
            it.copy(isRunning = false, lastError = err.message ?: "Failed to start HTTP server")
        }
    }

    fun updateDisplayIp(ip: String) {
        bindIp = ip
        _state.update { it.copy(activeIp = ip) }
    }

    fun stop() {
        acceptJob?.cancel()
        monitorJob?.cancel()
        scope?.cancel()
        acceptJob = null
        monitorJob = null
        scope = null

        val ss = serverSocket
        serverSocket = null
        runCatching { ss?.close() }

        activeSockets.forEach { sock -> runCatching { sock.close() } }
        activeSockets.clear()
        runCatching { executor.shutdownNow() }

        activeConnections.set(0)
        bytesInWindow.set(0L)

        _state.update {
            it.copy(
                isRunning = false,
                activeConnections = 0,
                speedBytesPerSec = 0L
            )
        }
    }

    private fun acceptLoop(socket: ServerSocket) {
        while (!socket.isClosed) {
            val client = try {
                socket.accept()
            } catch (_: SocketException) {
                break
            } catch (_: IOException) {
                break
            }

            if (!connectionSemaphore.tryAcquire()) {
                runCatching {
                    client.getOutputStream().use { out ->
                        writeSimpleResponse(out, 503, "Service Unavailable", "text/plain", "Server busy")
                    }
                }
                runCatching { client.close() }
                continue
            }

            activeSockets.add(client)
            executor.execute {
                try {
                    handleClient(client)
                } finally {
                    activeSockets.remove(client)
                    runCatching { client.close() }
                    connectionSemaphore.release()
                }
            }
        }
    }

    private suspend fun speedMonitorLoop() {
        var lastTimestamp = System.nanoTime()
        var smoothedSpeed = 0.0
        while (scope?.isActive == true) {
            delay(500L)
            val now = System.nanoTime()
            val elapsedSec = ((now - lastTimestamp).coerceAtLeast(1L)) / 1_000_000_000.0
            lastTimestamp = now

            val windowBytes = bytesInWindow.getAndSet(0L)
            val instantSpeed = windowBytes / elapsedSec
            smoothedSpeed = if (windowBytes == 0L && activeConnections.get() == 0) {
                0.0
            } else if (smoothedSpeed == 0.0) {
                instantSpeed
            } else {
                smoothedSpeed * 0.65 + instantSpeed * 0.35
            }

            val speedLong = smoothedSpeed.toLong().coerceAtLeast(0L)
            val peak = peakSpeed.updateAndGet { maxOf(it, speedLong) }

            _state.update {
                it.copy(
                    isRunning = true,
                    activeIp = bindIp,
                    port = bindPort,
                    activeConnections = activeConnections.get(),
                    speedBytesPerSec = speedLong,
                    peakSpeedBytesPerSec = peak,
                    totalBytesSent = totalBytesSent.get(),
                    currentFileId = latestFileId,
                    currentFileName = latestFileName,
                    currentFileBytesSent = latestFileBytesSent,
                    currentFileTotalBytes = latestFileTotalBytes
                )
            }
        }
    }

    private fun handleClient(socket: Socket) {
        runCatching {
            socket.tcpNoDelay = true
            socket.sendBufferSize = maxOf(bufferSizeBytes * 2, 1024 * 1024)
            socket.soTimeout = 30_000
        }

        val input = BufferedInputStream(socket.getInputStream(), 16 * 1024)
        val output = BufferedOutputStream(socket.getOutputStream(), 64 * 1024)

        val requestLine = readAsciiLine(input) ?: return
        val parts = requestLine.split(" ")
        if (parts.size < 2) {
            writeSimpleResponse(output, 400, "Bad Request", "text/plain", "Bad Request")
            return
        }

        val method = parts[0].uppercase()
        val rawPath = parts[1].substringBefore('?')
        val headers = readHeaders(input)

        if (method != "GET" && method != "HEAD") {
            writeSimpleResponse(output, 405, "Method Not Allowed", "text/plain", "Method Not Allowed")
            return
        }

        when {
            rawPath == "/" || rawPath == "/index.html" -> {
                val html = buildPortalHtml()
                writeSimpleResponse(output, 200, "OK", "text/html; charset=utf-8", html, headOnly = method == "HEAD")
            }

            rawPath == "/health" -> {
                writeSimpleResponse(output, 200, "OK", "application/json", """{"status":"ok"}""", headOnly = method == "HEAD")
            }

            rawPath == "/api/files" -> {
                writeSimpleResponse(output, 200, "OK", "application/json; charset=utf-8", buildFilesJson(), headOnly = method == "HEAD")
            }

            rawPath.startsWith("/pkg/") -> {
                val segments = rawPath.removePrefix("/pkg/").split("/")
                val encodedId = segments.firstOrNull().orEmpty()
                val id = runCatching { URLDecoder.decode(encodedId, StandardCharsets.UTF_8.name()) }.getOrDefault(encodedId)
                val source = fileLookup(id)
                if (source == null) {
                    writeSimpleResponse(output, 404, "Not Found", "text/plain", "PKG file not found")
                    return
                }
                serveFileSource(source, headers["range"], method == "HEAD", output)
            }

            else -> {
                writeSimpleResponse(output, 404, "Not Found", "text/plain", "Not Found")
            }
        }
    }

    private fun serveFileSource(
        source: HttpFileSource,
        rangeHeader: String?,
        headOnly: Boolean,
        output: OutputStream
    ) {
        val totalSize = source.sizeBytes
        if (totalSize < 0L) {
            writeSimpleResponse(output, 500, "Internal Server Error", "text/plain", "Unable to read file size")
            return
        }

        val parsedRange = parseRangeHeader(rangeHeader, totalSize)
        if (parsedRange == RangeResult.Invalid) {
            val header = buildString {
                append("HTTP/1.1 416 Range Not Satisfiable\r\n")
                append("Content-Range: bytes */$totalSize\r\n")
                append("Accept-Ranges: bytes\r\n")
                append("Connection: close\r\n")
                append("Content-Length: 0\r\n\r\n")
            }
            output.write(header.toByteArray(StandardCharsets.US_ASCII))
            output.flush()
            return
        }

        val (start, end, isPartial) = when (parsedRange) {
            is RangeResult.Satisfiable -> Triple(parsedRange.start, parsedRange.end, true)
            RangeResult.None -> Triple(0L, (totalSize - 1L).coerceAtLeast(0L), false)
            RangeResult.Invalid -> return
        }

        val contentLength = if (totalSize == 0L) 0L else (end - start + 1L)
        val statusLine = if (isPartial) "HTTP/1.1 206 Partial Content" else "HTTP/1.1 200 OK"
        val headers = buildString {
            append("$statusLine\r\n")
            append("Server: PS4PkgTurbo/1.0\r\n")
            append("Content-Type: application/octet-stream\r\n")
            append("Accept-Ranges: bytes\r\n")
            append("Content-Disposition: attachment; filename=\"${source.safeUrlName}\"\r\n")
            if (isPartial) {
                append("Content-Range: bytes $start-$end/$totalSize\r\n")
            }
            append("Content-Length: $contentLength\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }

        output.write(headers.toByteArray(StandardCharsets.US_ASCII))
        output.flush()

        if (headOnly || contentLength == 0L) {
            return
        }

        val token = currentFileId.incrementAndGet()
        if (latestFileId != source.id) {
            latestFileId = source.id
            latestFileName = source.displayName
            latestFileTotalBytes = totalSize
            latestFileBytesSent = start
        } else {
            latestFileTotalBytes = totalSize
            if (start > latestFileBytesSent) {
                latestFileBytesSent = start
            }
        }

        activeConnections.incrementAndGet()
        try {
            source.openRange(start).use { opened ->
                val buffer = ByteArray(bufferSizeBytes)
                var remaining = contentLength
                var currentOffset = start

                when (opened) {
                    is OpenedRange.ChannelRange -> {
                        val channel = opened.channel
                        val byteBuf = ByteBuffer.wrap(buffer)
                        val outChannel = Channels.newChannel(output)
                        while (remaining > 0L) {
                            byteBuf.clear()
                            val toRead = minOf(remaining, buffer.size.toLong()).toInt()
                            byteBuf.limit(toRead)
                            val read = channel.read(byteBuf)
                            if (read <= 0) break
                            byteBuf.flip()
                            while (byteBuf.hasRemaining()) {
                                outChannel.write(byteBuf)
                            }
                            remaining -= read
                            currentOffset += read
                            recordProgress(source.id, currentOffset, read.toLong(), totalSize, token)
                        }
                    }

                    is OpenedRange.StreamRange -> {
                        val stream = opened.stream
                        while (remaining > 0L) {
                            val toRead = minOf(remaining, buffer.size.toLong()).toInt()
                            val read = stream.read(buffer, 0, toRead)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            remaining -= read
                            currentOffset += read
                            recordProgress(source.id, currentOffset, read.toLong(), totalSize, token)
                        }
                    }
                }
                output.flush()
            }
        } catch (_: SocketException) {
            // Normal when PS4 closes range probe or pauses/cancels transfer
        } catch (_: IOException) {
            // Client disconnected mid-stream
        } finally {
            activeConnections.decrementAndGet()
        }
    }

    private fun recordProgress(
        fileId: String,
        currentOffset: Long,
        delta: Long,
        totalSize: Long,
        @Suppress("UNUSED_PARAMETER") token: Long
    ) {
        bytesInWindow.addAndGet(delta)
        totalBytesSent.addAndGet(delta)
        if (latestFileId == fileId) {
            latestFileTotalBytes = totalSize
            if (currentOffset > latestFileBytesSent) {
                latestFileBytesSent = currentOffset
            }
        }
    }

    private fun buildFilesJson(): String {
        val baseUrl = "http://$bindIp:$bindPort"
        val items = allFilesProvider()
        return buildString {
            append("""{"base_url":"""")
            append(FormatUtils.escapeJson(baseUrl))
            append("""","files":[""")
            items.forEachIndexed { index, file ->
                if (index > 0) append(',')
                val url = FormatUtils.buildPackageUrl(baseUrl, file.id, file.safeUrlName)
                append("""{"id":"""")
                append(FormatUtils.escapeJson(file.id))
                append("""","name":"""")
                append(FormatUtils.escapeJson(file.displayName))
                append("""","size":""")
                append(file.sizeBytes)
                append(""","url":"""")
                append(FormatUtils.escapeJson(url))
                append(""""}""")
            }
            append("]}")
        }
    }

    private fun buildPortalHtml(): String {
        val baseUrl = "http://$bindIp:$bindPort"
        val items = allFilesProvider()
        val rows = if (items.isEmpty()) {
            """<div class="empty">No PKG files added yet. Open PS4 PKG Turbo on your phone and add .pkg files.</div>"""
        } else {
            items.joinToString("\n") { file ->
                val url = FormatUtils.buildPackageUrl(baseUrl, file.id, file.safeUrlName)
                val safeName = FormatUtils.escapeHtml(file.displayName)
                val sizeLabel = FormatUtils.formatBytes(file.sizeBytes)
                """
                <div class="card">
                  <div class="info">
                    <div class="name">$safeName</div>
                    <div class="meta">$sizeLabel</div>
                  </div>
                  <a class="btn" href="${FormatUtils.escapeHtml(url)}">Download</a>
                </div>
                """.trimIndent()
            }
        }

        return """
        <!DOCTYPE html>
        <html lang="en">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1" />
          <title>PS4 PKG Turbo — Direct Links</title>
          <style>
            body { margin: 0; font-family: -apple-system, BlinkMacSystemFont, sans-serif; background: #090D16; color: #F1F5F9; padding: 20px; }
            .wrap { max-width: 720px; margin: 0 auto; }
            h1 { margin: 0 0 6px; font-size: 24px; color: #22D3EE; }
            p { margin: 0 0 20px; color: #94A3B8; font-size: 14px; }
            .card { display: flex; justify-content: space-between; align-items: center; gap: 14px; background: #121A2B; border: 1px solid #1E293B; border-radius: 14px; padding: 16px; margin-bottom: 12px; }
            .info { min-width: 0; }
            .name { font-weight: 600; word-break: break-all; font-size: 15px; }
            .meta { color: #94A3B8; font-size: 13px; margin-top: 4px; }
            .btn { flex-shrink: 0; text-decoration: none; background: #0070D1; color: #fff; font-weight: 600; padding: 10px 18px; border-radius: 10px; font-size: 14px; }
            .empty { background: #121A2B; border: 1px dashed #334155; border-radius: 14px; padding: 24px; text-align: center; color: #94A3B8; }
          </style>
        </head>
        <body>
          <div class="wrap">
            <h1>PS4 PKG Turbo</h1>
            <p>Direct LAN HTTP Server &bull; ${FormatUtils.escapeHtml(baseUrl)}</p>
            $rows
          </div>
        </body>
        </html>
        """.trimIndent()
    }

    private fun writeSimpleResponse(
        output: OutputStream,
        code: Int,
        reason: String,
        contentType: String,
        body: String,
        headOnly: Boolean = false
    ) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $code $reason\r\n")
            append("Server: PS4PkgTurbo/1.0\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(StandardCharsets.US_ASCII))
        if (!headOnly) {
            output.write(bytes)
        }
        output.flush()
    }

    private fun readAsciiLine(input: BufferedInputStream): String? {
        val buffer = ByteArrayOutputStream(128)
        var foundAny = false
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (foundAny) buffer.toString(StandardCharsets.US_ASCII.name()) else null
            }
            foundAny = true
            if (b == '\n'.code) break
            if (b != '\r'.code) buffer.write(b)
            if (buffer.size() > 8192) break
        }
        return buffer.toString(StandardCharsets.US_ASCII.name())
    }

    private fun readHeaders(input: BufferedInputStream): Map<String, String> {
        val headers = mutableMapOf<String, String>()
        while (true) {
            val line = readAsciiLine(input) ?: break
            if (line.isEmpty()) break
            val idx = line.indexOf(':')
            if (idx > 0) {
                headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
            }
        }
        return headers
    }

    sealed class RangeResult {
        data object None : RangeResult()
        data object Invalid : RangeResult()
        data class Satisfiable(val start: Long, val end: Long) : RangeResult()
    }

    companion object {
        fun parseRangeHeader(header: String?, totalSize: Long): RangeResult {
            if (header.isNullOrBlank()) return RangeResult.None
            if (!header.startsWith("bytes=", ignoreCase = true)) return RangeResult.Invalid
            if (totalSize <= 0L) return RangeResult.Invalid

            val spec = header.substringAfter("=").substringBefore(",").trim()
            val dashIdx = spec.indexOf('-')
            if (dashIdx < 0) return RangeResult.Invalid

            val startStr = spec.substring(0, dashIdx).trim()
            val endStr = spec.substring(dashIdx + 1).trim()

            return if (startStr.isEmpty()) {
                val suffix = endStr.toLongOrNull() ?: return RangeResult.Invalid
                if (suffix <= 0L) return RangeResult.Invalid
                val start = (totalSize - suffix).coerceAtLeast(0L)
                RangeResult.Satisfiable(start, totalSize - 1L)
            } else {
                val start = startStr.toLongOrNull() ?: return RangeResult.Invalid
                if (start < 0L || start >= totalSize) return RangeResult.Invalid
                val end = if (endStr.isEmpty()) {
                    totalSize - 1L
                } else {
                    val parsedEnd = endStr.toLongOrNull() ?: return RangeResult.Invalid
                    parsedEnd.coerceAtMost(totalSize - 1L)
                }
                if (end < start) RangeResult.Invalid else RangeResult.Satisfiable(start, end)
            }
        }
    }
}
