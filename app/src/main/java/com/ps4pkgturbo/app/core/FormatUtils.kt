package com.ps4pkgturbo.app.core

import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

object FormatUtils {

    fun formatBytes(bytes: Long): String {
        val b = bytes.coerceAtLeast(0L).toDouble()
        return when {
            b >= 1024.0 * 1024.0 * 1024.0 -> String.format(Locale.US, "%.2f GB", b / (1024.0 * 1024.0 * 1024.0))
            b >= 1024.0 * 1024.0 -> String.format(Locale.US, "%.1f MB", b / (1024.0 * 1024.0))
            b >= 1024.0 -> String.format(Locale.US, "%.1f KB", b / 1024.0)
            else -> "$bytes B"
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        val b = bytesPerSec.coerceAtLeast(0L).toDouble()
        return when {
            b >= 1024.0 * 1024.0 -> String.format(Locale.US, "%.1f MB/s", b / (1024.0 * 1024.0))
            b >= 1024.0 -> String.format(Locale.US, "%.0f KB/s", b / 1024.0)
            else -> "0.0 MB/s"
        }
    }

    fun formatEta(seconds: Long?): String {
        if (seconds == null || seconds < 0L) return "--"
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return when {
            h > 0 -> String.format(Locale.US, "%dh %02dm %02ds", h, m, s)
            m > 0 -> String.format(Locale.US, "%dm %02ds", m, s)
            else -> "${s}s"
        }
    }

    /**
     * Produces a URL-safe filename that PS4's Remote Package Installer accepts cleanly
     * without failing on spaces, brackets, or unicode symbols.
     */
    fun sanitizeUrlFileName(originalName: String): String {
        val base = originalName.trim().ifEmpty { "package.pkg" }
        val replaced = base.replace(Regex("[^A-Za-z0-9._-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
        val withExt = if (replaced.lowercase(Locale.US).endsWith(".pkg")) {
            replaced
        } else {
            "$replaced.pkg"
        }
        return if (withExt.length > 100) {
            withExt.take(96) + ".pkg"
        } else {
            withExt
        }
    }

    fun encodePathSegment(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

    fun buildPackageUrl(baseUrl: String, fileId: String, safeUrlName: String): String {
        val cleanBase = baseUrl.trimEnd('/')
        return "$cleanBase/pkg/${encodePathSegment(fileId)}/${encodePathSegment(safeUrlName)}"
    }

    fun isValidIpv4(ip: String): Boolean {
        val parts = ip.trim().split(".")
        if (parts.size != 4) return false
        return parts.all { part ->
            if (part.isEmpty() || part.length > 3) return false
            val num = part.toIntOrNull() ?: return false
            num in 0..255
        }
    }

    fun isValidPort(port: Int): Boolean = port in 1..65535

    fun escapeHtml(text: String): String = buildString(text.length) {
        for (ch in text) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(ch)
            }
        }
    }

    fun escapeJson(text: String): String = buildString(text.length) {
        for (ch in text) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }
}
