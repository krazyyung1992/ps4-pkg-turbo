package com.ps4pkgturbo.app

import com.ps4pkgturbo.app.data.Ps4RpiClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Ps4RpiClientTest {

    @Test
    fun parseInstallResponse_handlesSuccess() {
        val raw = """{"status":"success","task_id":42,"title":"My Homebrew"}"""
        val res = Ps4RpiClient.parseInstallResponse(raw)
        assertTrue(res.success)
        assertEquals(42, res.taskId)
        assertEquals("My Homebrew", res.title)
    }

    @Test
    fun parseInstallResponse_handlesFailWithErrorCode() {
        val raw = """{"status":"fail","error_code":2157510677}"""
        val res = Ps4RpiClient.parseInstallResponse(raw)
        assertFalse(res.success)
        assertTrue(res.message.contains("0x", ignoreCase = true))
    }

    @Test
    fun parseHexOrLong_supportsDecimalAndHex() {
        assertEquals(1024L, Ps4RpiClient.parseHexOrLong(1024))
        assertEquals(4096L, Ps4RpiClient.parseHexOrLong("0x1000"))
        assertEquals(9999999999L, Ps4RpiClient.parseHexOrLong("9999999999"))
    }
}
