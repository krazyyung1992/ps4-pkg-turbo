package com.ps4pkgturbo.app

import com.ps4pkgturbo.app.core.LocalFileSource
import com.ps4pkgturbo.app.server.PkgHttpServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

class PkgHttpServerTest {

    private lateinit var tempFile: File
    private lateinit var payload: ByteArray
    private lateinit var server: PkgHttpServer
    private var port: Int = 0

    @Before
    fun setUp() {
        tempFile = File.createTempFile("ps4_test_", ".pkg")
        payload = ByteArray(256) { i -> (i % 251).toByte() }
        tempFile.writeBytes(payload)

        val source = LocalFileSource(id = "pkg1", file = tempFile, displayName = "Test Game [v1].pkg")
        server = PkgHttpServer(
            fileLookup = { if (it == "pkg1") source else null },
            allFilesProvider = { listOf(source) }
        )
        port = server.start(
            port = 0,
            displayIp = "127.0.0.1",
            bufferSizeKb = 64,
            maxConnections = 4,
            bindAddress = InetAddress.getByName("127.0.0.1")
        ).getOrThrow()
    }

    @After
    fun tearDown() {
        server.stop()
        tempFile.delete()
    }

    @Test
    fun fullGet_returnsExactPayload() {
        val conn = (URL("http://127.0.0.1:$port/pkg/pkg1/Test_Game_v1_.pkg").openConnection() as HttpURLConnection)
        try {
            assertEquals(200, conn.responseCode)
            assertEquals("bytes", conn.getHeaderField("Accept-Ranges"))
            assertEquals(payload.size.toString(), conn.getHeaderField("Content-Length"))
            val body = conn.inputStream.readBytes()
            assertArrayEquals(payload, body)
        } finally {
            conn.disconnect()
        }
    }

    @Test
    fun rangeRequest_returns206PartialContent() {
        val conn = (URL("http://127.0.0.1:$port/pkg/pkg1/Test_Game_v1_.pkg").openConnection() as HttpURLConnection)
        conn.setRequestProperty("Range", "bytes=10-29")
        try {
            assertEquals(206, conn.responseCode)
            assertEquals("bytes 10-29/256", conn.getHeaderField("Content-Range"))
            assertEquals("20", conn.getHeaderField("Content-Length"))
            val body = conn.inputStream.readBytes()
            assertArrayEquals(payload.copyOfRange(10, 30), body)
        } finally {
            conn.disconnect()
        }
    }

    @Test
    fun rangeOutOfBounds_returns416() {
        val conn = (URL("http://127.0.0.1:$port/pkg/pkg1/Test_Game_v1_.pkg").openConnection() as HttpURLConnection)
        conn.setRequestProperty("Range", "bytes=999-1020")
        try {
            assertEquals(416, conn.responseCode)
        } finally {
            conn.disconnect()
        }
    }

    @Test
    fun headRequest_returnsHeadersWithoutBody() {
        val conn = (URL("http://127.0.0.1:$port/pkg/pkg1/Test_Game_v1_.pkg").openConnection() as HttpURLConnection)
        conn.requestMethod = "HEAD"
        try {
            assertEquals(200, conn.responseCode)
            assertEquals(payload.size.toString(), conn.getHeaderField("Content-Length"))
            assertEquals(0, conn.inputStream.readBytes().size)
        } finally {
            conn.disconnect()
        }
    }

    @Test
    fun portalAndApiEndpoints_returnFileMetadata() {
        val html = URL("http://127.0.0.1:$port/").readText()
        assertTrue(html.contains("PS4 PKG Turbo"))
        assertTrue(html.contains("Test Game [v1].pkg"))

        val json = URL("http://127.0.0.1:$port/api/files").readText()
        assertTrue(json.contains("\"id\":\"pkg1\""))
        assertTrue(json.contains("\"size\":256"))

        val health = URL("http://127.0.0.1:$port/health").readText()
        assertTrue(health.contains("\"status\":\"ok\""))
    }
}
