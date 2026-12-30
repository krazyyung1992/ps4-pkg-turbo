package com.ps4pkgturbo.app.server

import android.content.ContentResolver
import android.net.Uri
import com.ps4pkgturbo.app.core.HttpFileSource
import com.ps4pkgturbo.app.core.OpenedRange
import com.ps4pkgturbo.app.core.PkgItem
import java.io.Closeable
import java.io.FileInputStream
import java.io.IOException

/**
 * High-speed [HttpFileSource] backed by an Android ContentResolver URI.
 * Uses a seekable [java.nio.channels.FileChannel] whenever available for zero-overhead Range seeks.
 */
class AndroidUriFileSource(
    private val contentResolver: ContentResolver,
    private val item: PkgItem
) : HttpFileSource {

    override val id: String get() = item.id
    override val displayName: String get() = item.displayName
    override val safeUrlName: String get() = item.safeUrlName
    override val sizeBytes: Long get() = item.sizeBytes

    override fun openRange(offset: Long): OpenedRange {
        val uri = Uri.parse(item.uriString)
        val pfd = runCatching { contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
        if (pfd != null) {
            try {
                val fis = FileInputStream(pfd.fileDescriptor)
                val channel = fis.channel
                if (offset > 0L) {
                    channel.position(offset)
                }
                return OpenedRange.ChannelRange(
                    channel = channel,
                    closer = Closeable {
                        runCatching { fis.close() }
                        runCatching { pfd.close() }
                    }
                )
            } catch (_: Exception) {
                runCatching { pfd.close() }
            }
        }

        // Fallback for non-seekable document providers
        val stream = contentResolver.openInputStream(uri)
            ?: throw IOException("Unable to open stream for ${item.displayName}")
        if (offset > 0L) {
            var remaining = offset
            val discard = ByteArray(64 * 1024)
            while (remaining > 0L) {
                val skipped = stream.skip(remaining)
                if (skipped > 0L) {
                    remaining -= skipped
                } else {
                    val read = stream.read(discard, 0, minOf(remaining, discard.size.toLong()).toInt())
                    if (read <= 0) break
                    remaining -= read
                }
            }
        }
        return OpenedRange.StreamRange(stream)
    }
}
