package com.ps4pkgturbo.app

import com.ps4pkgturbo.app.core.PkgHeaderParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class PkgHeaderParserTest {

    @Test
    fun parse_validPs4Header_extractsContentAndTitleId() {
        val header = ByteArray(128)
        header[0] = 0x7F
        header[1] = 0x43 // C
        header[2] = 0x4E // N
        header[3] = 0x54 // T

        val contentId = "EP9000-CUSA00001_00-SAMPLEGAME000001"
        val cidBytes = contentId.toByteArray(StandardCharsets.US_ASCII)
        System.arraycopy(cidBytes, 0, header, 0x40, cidBytes.size)

        val info = PkgHeaderParser.parse(header)
        assertTrue(info.isValidPs4Pkg)
        assertEquals(contentId, info.contentId)
        assertEquals("CUSA00001", info.titleId)
    }

    @Test
    fun parse_invalidMagic_returnsFalse() {
        val header = ByteArray(64) { 0x41 }
        val info = PkgHeaderParser.parse(header)
        assertFalse(info.isValidPs4Pkg)
        assertNull(info.contentId)
        assertNull(info.titleId)
    }
}
