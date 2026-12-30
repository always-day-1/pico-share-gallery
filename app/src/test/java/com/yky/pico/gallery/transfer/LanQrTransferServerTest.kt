package com.yky.pico.gallery.transfer

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LanQrTransferServerTest {

    @Test
    fun servesLandingHtmlHealthFullDownloadAndRangeRequestsEndToEnd() {
        val payload = "PICO-SPATIAL-GALLERY-BINARY-PAYLOAD-0123456789".toByteArray(StandardCharsets.UTF_8)
        val server = LanQrTransferServer()
        try {
            val baseUrl = server.start(
                transferFiles = listOf(
                    TransferableFile(
                        displayName = "空间照片_测试.jpg",
                        mimeType = "image/jpeg",
                        sizeBytes = payload.size.toLong(),
                        openStream = { ByteArrayInputStream(payload) }
                    )
                ),
                requestedPort = 0,
                hostOverride = "127.0.0.1"
            )
            assertTrue(server.isRunning)
            assertTrue(server.port > 0)

            // 1. Landing HTML
            val rootConn = URL(baseUrl).openConnection() as HttpURLConnection
            assertEquals(200, rootConn.responseCode)
            val html = rootConn.inputStream.bufferedReader().readText()
            assertTrue(html.contains("PICO 空间相册+"))
            assertTrue(html.contains("空间照片_测试.jpg"))
            assertTrue(html.contains("/file/0"))
            rootConn.disconnect()

            // 2. Health endpoint
            val healthConn = URL("${baseUrl}health").openConnection() as HttpURLConnection
            assertEquals(200, healthConn.responseCode)
            val health = healthConn.inputStream.bufferedReader().readText()
            assertTrue(health.contains("\"ok\":true"))
            healthConn.disconnect()

            // 3. Full file download
            val fileConn = URL("${baseUrl}file/0").openConnection() as HttpURLConnection
            assertEquals(200, fileConn.responseCode)
            assertEquals("image/jpeg", fileConn.contentType)
            assertTrue(fileConn.getHeaderField("Content-Disposition").contains("attachment"))
            val downloaded = fileConn.inputStream.readBytes()
            assertArrayEquals(payload, downloaded)
            fileConn.disconnect()

            // 4. Partial Range download (206)
            val rangeConn = (URL("${baseUrl}file/0").openConnection() as HttpURLConnection).apply {
                setRequestProperty("Range", "bytes=0-11")
            }
            assertEquals(206, rangeConn.responseCode)
            val slice = rangeConn.inputStream.readBytes()
            assertEquals("PICO-SPATIAL", String(slice, StandardCharsets.UTF_8))
            rangeConn.disconnect()

            // 5. Missing file returns 404
            val notFoundConn = URL("${baseUrl}file/99").openConnection() as HttpURLConnection
            assertEquals(404, notFoundConn.responseCode)
            notFoundConn.disconnect()
        } finally {
            server.stop()
        }
    }

    @Test
    fun generatesValidHighContrastQrBitmap() {
        val bmp = QrCodeGenerator.generateBitmap("http://192.168.1.88:54321/", sizePx = 256)
        assertNotNull(bmp)
        assertEquals(256, bmp!!.width)
        assertEquals(256, bmp.height)
    }

    @Test
    fun pushesFileToMockMacClipboardReceiver() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val receivedHeader = AtomicReference<String>("")
        val mockSocket = ServerSocket(0)
        val mockPort = mockSocket.localPort
        val serverThread = Thread {
            try {
                mockSocket.accept().use { client ->
                    val reader = BufferedReader(InputStreamReader(client.getInputStream()))
                    val firstLine = reader.readLine()
                    val headerBuf = StringBuilder(firstLine).append('\n')
                    var contentLen = 0
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        headerBuf.append(line).append('\n')
                        if (line.lowercase().startsWith("content-length:")) {
                            contentLen = line.substringAfter(':').trim().toInt()
                        }
                    }
                    val bodyChars = CharArray(contentLen)
                    var read = 0
                    while (read < contentLen) {
                        val n = reader.read(bodyChars, read, contentLen - read)
                        if (n <= 0) break
                        read += n
                    }
                    headerBuf.append("BODY=").append(String(bodyChars, 0, read))
                    receivedHeader.set(headerBuf.toString())

                    val resp = """{"ok":true}"""
                    val rawResp = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${resp.length}\r\nConnection: close\r\n\r\n$resp"
                    client.getOutputStream().write(rawResp.toByteArray(StandardCharsets.UTF_8))
                    client.getOutputStream().flush()
                }
            } catch (_: Throwable) {
            }
        }.apply { isDaemon = true; start() }

        try {
            val pusher = MacClipboardPusher(context)
            val bodyBytes = "MAC-CLIPBOARD-TEST".toByteArray(StandardCharsets.UTF_8)
            val res = pusher.pushFiles(
                files = listOf(
                    TransferableFile(
                        displayName = "pico_photo.jpg",
                        mimeType = "image/jpeg",
                        sizeBytes = bodyBytes.size.toLong(),
                        openStream = { ByteArrayInputStream(bodyBytes) }
                    )
                ),
                endpointUrl = "http://127.0.0.1:$mockPort"
            )
            serverThread.join(3000)
            assertTrue(res.isSuccess)
            assertEquals(1, res.succeededCount)
            val captured = receivedHeader.get()
            assertTrue(captured.contains("POST /upload"))
            assertTrue(captured.contains("X-Filename: pico_photo.jpg"))
            assertTrue(captured.contains("X-Copy-Clipboard: true"))
            assertTrue(captured.contains("BODY=MAC-CLIPBOARD-TEST"))
        } finally {
            mockSocket.close()
        }
    }
}
