package com.ps4pkgturbo.app.core

import java.nio.charset.StandardCharsets

/**
 * Inspects the first 128 bytes of a PKG file to verify the PS4 PKG magic header (\x7FCNT)
 * and extract the Content ID / Title ID when available.
 */
object PkgHeaderParser {
    private val PS4_MAGIC = byteArrayOf(0x7F, 0x43, 0x4E, 0x54) // "\x7FCNT"
    private const val CONTENT_ID_OFFSET = 0x40
    private const val CONTENT_ID_LENGTH = 36
    private val TITLE_ID_REGEX = Regex("[A-Z]{4}[0-9]{5}")

    fun parse(headerBytes: ByteArray): PkgHeaderInfo {
        if (headerBytes.size < 4) {
            return PkgHeaderInfo(isValidPs4Pkg = false, contentId = null, titleId = null)
        }
        val magicMatch = PS4_MAGIC.indices.all { i -> headerBytes[i] == PS4_MAGIC[i] }
        if (!magicMatch) {
            return PkgHeaderInfo(isValidPs4Pkg = false, contentId = null, titleId = null)
        }

        val contentId = if (headerBytes.size >= CONTENT_ID_OFFSET + CONTENT_ID_LENGTH) {
            val raw = String(headerBytes, CONTENT_ID_OFFSET, CONTENT_ID_LENGTH, StandardCharsets.US_ASCII)
            val cleaned = raw.substringBefore('\u0000').trim()
            cleaned.takeIf { it.isNotEmpty() && it.all { ch -> ch.code in 0x20..0x7E } }
        } else {
            null
        }

        val titleId = contentId?.let { TITLE_ID_REGEX.find(it)?.value }
        return PkgHeaderInfo(
            isValidPs4Pkg = true,
            contentId = contentId,
            titleId = titleId
        )
    }
}
