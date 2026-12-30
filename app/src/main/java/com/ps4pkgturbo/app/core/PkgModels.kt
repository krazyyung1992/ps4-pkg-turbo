package com.ps4pkgturbo.app.core

import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.nio.channels.FileChannel

data class PkgHeaderInfo(
    val isValidPs4Pkg: Boolean,
    val contentId: String?,
    val titleId: String?
)

data class PkgItem(
    val id: String,
    val uriString: String,
    val displayName: String,
    val safeUrlName: String,
    val sizeBytes: Long,
    val contentId: String? = null,
    val titleId: String? = null,
    val isValidPs4Pkg: Boolean = true,
    val addedAtMs: Long = System.currentTimeMillis()
)

data class NetworkIface(
    val interfaceName: String,
    val ipAddress: String,
    val label: String,
    val priority: Int
)

data class FileTransferProgress(
    val fileId: String,
    val fileName: String,
    val bytesSent: Long,
    val totalBytes: Long,
    val activeConnections: Int
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (bytesSent.toDouble() / totalBytes.toDouble()).coerceIn(0.0, 1.0).toFloat() else 0f
}

data class ServerState(
    val isRunning: Boolean = false,
    val port: Int = 8080,
    val activeIp: String = "0.0.0.0",
    val activeConnections: Int = 0,
    val speedBytesPerSec: Long = 0L,
    val peakSpeedBytesPerSec: Long = 0L,
    val totalBytesSent: Long = 0L,
    val currentFileId: String? = null,
    val currentFileName: String? = null,
    val currentFileBytesSent: Long = 0L,
    val currentFileTotalBytes: Long = 0L,
    val lastError: String? = null
) {
    val baseUrl: String
        get() = "http://$activeIp:$port"

    val etaSeconds: Long?
        get() {
            val remaining = (currentFileTotalBytes - currentFileBytesSent).coerceAtLeast(0L)
            return if (speedBytesPerSec > 1024L && remaining > 0L) remaining / speedBytesPerSec else null
        }

    val progressFraction: Float
        get() = if (currentFileTotalBytes > 0L) {
            (currentFileBytesSent.toDouble() / currentFileTotalBytes.toDouble()).coerceIn(0.0, 1.0).toFloat()
        } else {
            0f
        }
}

data class RpiTaskState(
    val taskId: Int? = null,
    val title: String? = null,
    val statusText: String = "Idle",
    val lengthBytes: Long = 0L,
    val transferredBytes: Long = 0L,
    val restSeconds: Int? = null,
    val preparingPercent: Int? = null,
    val isPaused: Boolean = false,
    val isActive: Boolean = false,
    val errorCode: Int? = null
) {
    val progressFraction: Float
        get() = if (lengthBytes > 0L) {
            (transferredBytes.toDouble() / lengthBytes.toDouble()).coerceIn(0.0, 1.0).toFloat()
        } else {
            0f
        }
}

data class AppSettings(
    val ps4Ip: String = "",
    val rpiPort: Int = 12800,
    val httpPort: Int = 8080,
    val bufferSizeKb: Int = 512,
    val maxConnections: Int = 4,
    val highPerfWifiLock: Boolean = true,
    val keepScreenAwake: Boolean = true,
    val selectedIpOverride: String? = null
)

/**
 * Abstraction for reading PKG byte ranges from either a regular [File]
 * or an Android Storage Access Framework (content://) URI.
 */
interface HttpFileSource {
    val id: String
    val displayName: String
    val safeUrlName: String
    val sizeBytes: Long

    /**
     * Opens a random-access channel or stream positioned at [offset].
     * Implementations should prefer [FileChannel] for fast kernel-assisted transfers.
     */
    fun openRange(offset: Long): OpenedRange
}

sealed class OpenedRange : Closeable {
    data class ChannelRange(
        val channel: FileChannel,
        private val closer: Closeable
    ) : OpenedRange() {
        override fun close() {
            runCatching { channel.close() }
            runCatching { closer.close() }
        }
    }

    data class StreamRange(
        val stream: InputStream,
        private val closer: Closeable = stream
    ) : OpenedRange() {
        override fun close() {
            runCatching { stream.close() }
            runCatching { closer.close() }
        }
    }
}

class LocalFileSource(
    override val id: String,
    private val file: File,
    override val displayName: String = file.name,
    override val safeUrlName: String = FormatUtils.sanitizeUrlFileName(displayName)
) : HttpFileSource {
    override val sizeBytes: Long
        get() = file.length()

    override fun openRange(offset: Long): OpenedRange {
        val raf = java.io.RandomAccessFile(file, "r")
        raf.seek(offset)
        return OpenedRange.ChannelRange(raf.channel, raf)
    }
}
