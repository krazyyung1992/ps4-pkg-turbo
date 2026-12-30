package com.ps4pkgturbo.app

import com.ps4pkgturbo.app.core.FormatUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatUtilsTest {

    @Test
    fun formatBytes_scalesCorrectly() {
        assertEquals("512 B", FormatUtils.formatBytes(512L))
        assertEquals("2.0 KB", FormatUtils.formatBytes(2048L))
        assertEquals("1.5 MB", FormatUtils.formatBytes((1.5 * 1024 * 1024).toLong()))
        assertEquals("2.50 GB", FormatUtils.formatBytes((2.5 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun formatEta_handlesHoursMinutesSeconds() {
        assertEquals("--", FormatUtils.formatEta(null))
        assertEquals("45s", FormatUtils.formatEta(45L))
        assertEquals("2m 05s", FormatUtils.formatEta(125L))
        assertEquals("1h 02m 03s", FormatUtils.formatEta(3723L))
    }

    @Test
    fun sanitizeUrlFileName_removesSpacesAndKeepsPkgExt() {
        assertEquals("My_Game_v1.00_.pkg", FormatUtils.sanitizeUrlFileName("My Game [v1.00].pkg"))
        assertEquals("update_patch.pkg", FormatUtils.sanitizeUrlFileName("update patch"))
    }

    @Test
    fun isValidIpv4_validatesRange() {
        assertTrue(FormatUtils.isValidIpv4("192.168.1.50"))
        assertTrue(FormatUtils.isValidIpv4("10.0.0.1"))
        assertFalse(FormatUtils.isValidIpv4("999.1.1.1"))
        assertFalse(FormatUtils.isValidIpv4("192.168.1"))
        assertFalse(FormatUtils.isValidIpv4("abc.def.ghi.jkl"))
    }
}
