package com.yky.pico.gallery.transfer

import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class TransferableFile(
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val openStream: () -> InputStream?
) {
    companion object {
        fun fromFile(file: File, mimeType: String, displayName: String = file.name): TransferableFile {
            return TransferableFile(
                displayName = displayName,
                mimeType = mimeType,
                sizeBytes = file.length(),
                openStream = { if (file.exists()) FileInputStream(file) else null }
            )
        }
    }
}

/**
 * Zero-dependency embedded HTTP/1.1 LAN transfer server for instant Phone QR Scan & Download.
 *
 * Serves:
 *  - GET /             -> Cloud Crystal dark mobile gallery landing page with preview & direct save
 *  - GET /file/{idx}   -> Full attachment stream with Content-Disposition & Range support
 *  - GET /thumb/{idx}  -> Inline media stream for browser <img>/<video> preview
 *  - GET /health       -> 200 OK JSON status
 */
class LanQrTransferServer {

    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var executor: ExecutorService? = null

    @Volatile
    private var files: List<TransferableFile> = emptyList()

    val port: Int
        get() = serverSocket?.localPort ?: -1

    val isRunning: Boolean
        get() = running.get()

    fun start(
        transferFiles: List<TransferableFile>,
        requestedPort: Int = 0,
        hostOverride: String? = null
    ): String {
        stop()
        files = transferFiles

        val socket = ServerSocket(requestedPort, 32, InetAddress.getByName("0.0.0.0"))
        socket.reuseAddress = true
        serverSocket = socket
        running.set(true)

        val pool = Executors.newCachedThreadPool { r ->
            Thread(r, "pico-qr-http").apply { isDaemon = true }
        }
        executor = pool

        pool.execute {
            while (running.get() && !socket.isClosed) {
                try {
                    val client = socket.accept()
                    pool.execute { handleClient(client) }
                } catch (_: Throwable) {
                    if (!running.get()) break
                }
            }
        }

        val host = hostOverride ?: detectLocalLanIp() ?: "127.0.0.1"
        return "http://$host:${socket.localPort}/"
    }

    fun updateFiles(transferFiles: List<TransferableFile>) {
        files = transferFiles
    }

    fun stop() {
        running.set(false)
        try {
            serverSocket?.close()
        } catch (_: Throwable) {
        }
        serverSocket = null
        try {
            executor?.shutdownNow()
        } catch (_: Throwable) {
        }
        executor = null
    }

    private fun handleClient(client: Socket) {
        client.use { sock ->
            sock.soTimeout = 15_000
            val reader = BufferedReader(InputStreamReader(sock.getInputStream(), StandardCharsets.ISO_8859_1))
            val out = sock.getOutputStream()

            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) {
                writeTextResponse(out, 400, "Bad Request", "text/plain; charset=utf-8", "Bad Request")
                return
            }

            val method = parts[0].uppercase(Locale.US)
            val rawPath = parts[1].substringBefore('?')

            val headers = HashMap<String, String>()
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase(Locale.US)] =
                        line.substring(colon + 1).trim()
                }
            }

            if (method != "GET" && method != "HEAD") {
                writeTextResponse(out, 405, "Method Not Allowed", "text/plain; charset=utf-8", "Only GET/HEAD allowed")
                return
            }

            when {
                rawPath == "/" || rawPath == "/index.html" -> {
                    val html = buildLandingHtml(files)
                    writeTextResponse(
                        out = out,
                        status = 200,
                        reason = "OK",
                        contentType = "text/html; charset=utf-8",
                        body = html,
                        headOnly = method == "HEAD"
                    )
                }

                rawPath == "/health" -> {
                    writeTextResponse(
                        out = out,
                        status = 200,
                        reason = "OK",
                        contentType = "application/json; charset=utf-8",
                        body = """{"ok":true,"count":${files.size}}""",
                        headOnly = method == "HEAD"
                    )
                }

                rawPath.startsWith("/file/") -> {
                    val index = rawPath.removePrefix("/file/").substringBefore('/').toIntOrNull()
                    serveFile(out, index, asAttachment = true, rangeHeader = headers["range"], headOnly = method == "HEAD")
                }

                rawPath.startsWith("/thumb/") -> {
                    val index = rawPath.removePrefix("/thumb/").substringBefore('/').toIntOrNull()
                    serveFile(out, index, asAttachment = false, rangeHeader = headers["range"], headOnly = method == "HEAD")
                }

                else -> {
                    writeTextResponse(out, 404, "Not Found", "text/plain; charset=utf-8", "Not Found")
                }
            }
        }
    }

    private fun serveFile(
        out: OutputStream,
        index: Int?,
        asAttachment: Boolean,
        rangeHeader: String?,
        headOnly: Boolean
    ) {
        val currentFiles = files
        if (index == null || index !in currentFiles.indices) {
            writeTextResponse(out, 404, "Not Found", "text/plain; charset=utf-8", "File not found")
            return
        }
        val item = currentFiles[index]
        val totalLength = item.sizeBytes.coerceAtLeast(0L)

        var startByte = 0L
        var endByte = (totalLength - 1L).coerceAtLeast(0L)
        var isPartial = false

        if (!rangeHeader.isNullOrBlank() && rangeHeader.startsWith("bytes=") && totalLength > 0L) {
            val rangeSpec = rangeHeader.removePrefix("bytes=").substringBefore(',').trim()
            val dash = rangeSpec.indexOf('-')
            if (dash >= 0) {
                val startStr = rangeSpec.substring(0, dash).trim()
                val endStr = rangeSpec.substring(dash + 1).trim()
                val parsedStart = startStr.toLongOrNull()
                val parsedEnd = endStr.toLongOrNull()
                if (parsedStart != null && parsedStart in 0 until totalLength) {
                    startByte = parsedStart
                    endByte = (parsedEnd ?: (totalLength - 1L)).coerceIn(startByte, totalLength - 1L)
                    isPartial = true
                }
            }
        }

        val contentLength = if (totalLength == 0L) 0L else (endByte - startByte + 1L)
        val encodedName = URLEncoder.encode(item.displayName, "UTF-8").replace("+", "%20")
        val dispositionType = if (asAttachment) "attachment" else "inline"

        val headerText = buildString {
            if (isPartial) {
                append("HTTP/1.1 206 Partial Content\r\n")
                append("Content-Range: bytes $startByte-$endByte/$totalLength\r\n")
            } else {
                append("HTTP/1.1 200 OK\r\n")
            }
            append("Content-Type: ${item.mimeType}\r\n")
            append("Content-Length: $contentLength\r\n")
            append("Accept-Ranges: bytes\r\n")
            append("Content-Disposition: $dispositionType; filename*=UTF-8''$encodedName\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }

        out.write(headerText.toByteArray(StandardCharsets.ISO_8859_1))
        if (headOnly || contentLength == 0L) {
            out.flush()
            return
        }

        val stream = item.openStream()
        if (stream == null) {
            out.flush()
            return
        }

        stream.use { input ->
            if (startByte > 0L) {
                var remainingSkip = startByte
                while (remainingSkip > 0L) {
                    val skipped = input.skip(remainingSkip)
                    if (skipped <= 0L) break
                    remainingSkip -= skipped
                }
            }
            val buffer = ByteArray(32 * 1024)
            var remaining = contentLength
            while (remaining > 0L) {
                val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                val read = input.read(buffer, 0, toRead)
                if (read <= 0) break
                out.write(buffer, 0, read)
                remaining -= read
            }
            out.flush()
        }
    }

    private fun writeTextResponse(
        out: OutputStream,
        status: Int,
        reason: String,
        contentType: String,
        body: String,
        headOnly: Boolean = false
    ) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $status $reason\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(StandardCharsets.ISO_8859_1))
        if (!headOnly) {
            out.write(bytes)
        }
        out.flush()
    }

    private fun buildLandingHtml(items: List<TransferableFile>): String {
        val cards = items.mapIndexed { idx, file ->
            val safeTitle = escapeHtml(file.displayName)
            val sizeText = formatBytes(file.sizeBytes)
            val isVideo = file.mimeType.startsWith("video/", ignoreCase = true)
            val mediaPreview = if (isVideo) {
                """<video src="/thumb/$idx" controls playsinline preload="metadata"></video>"""
            } else {
                """<img src="/thumb/$idx" alt="$safeTitle" loading="lazy" />"""
            }
            """
            <div class="card">
              <div class="media-wrap">$mediaPreview</div>
              <div class="meta">
                <div class="name">$safeTitle</div>
                <div class="sub">${escapeHtml(file.mimeType)} · $sizeText</div>
              </div>
              <a class="btn" href="/file/$idx" download>保存原文件</a>
            </div>
            """.trimIndent()
        }.joinToString("\n")

        return """
        <!doctype html>
        <html lang="zh-CN">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1" />
          <title>PICO 空间相册+ 极速直传</title>
          <style>
            * { box-sizing: border-box; }
            body {
              margin: 0; padding: 20px;
              font-family: -apple-system, BlinkMacSystemFont, "PingFang SC", "Helvetica Neue", sans-serif;
              background: radial-gradient(circle at top left, #1c2c52, #0d1220 70%);
              color: #f5f8ff; min-height: 100vh;
            }
            .header {
              max-width: 720px; margin: 0 auto 20px;
              padding: 18px 20px; border-radius: 24px;
              background: rgba(255,255,255,0.08);
              border: 1px solid rgba(255,255,255,0.18);
              backdrop-filter: blur(20px);
            }
            .header h1 { margin: 0 0 6px; font-size: 20px; }
            .header p { margin: 0; font-size: 13px; color: rgba(255,255,255,0.72); }
            .grid { max-width: 720px; margin: 0 auto; display: grid; gap: 16px; }
            .card {
              border-radius: 22px; overflow: hidden;
              background: rgba(255,255,255,0.08);
              border: 1px solid rgba(255,255,255,0.16);
              padding: 14px;
            }
            .media-wrap img, .media-wrap video {
              width: 100%; max-height: 360px; object-fit: cover;
              border-radius: 14px; display: block; background: #000;
            }
            .meta { margin: 12px 2px; }
            .name { font-size: 15px; font-weight: 600; word-break: break-all; }
            .sub { font-size: 12px; color: rgba(255,255,255,0.68); margin-top: 4px; }
            .btn {
              display: block; text-align: center; text-decoration: none;
              padding: 12px 16px; border-radius: 999px;
              background: linear-gradient(135deg, #3377FF, #4CA1FF);
              color: #fff; font-weight: 600; font-size: 15px;
            }
          </style>
        </head>
        <body>
          <div class="header">
            <h1>PICO 空间相册+ · 局域网直传</h1>
            <p>共 ${items.size} 个媒体文件 · 长按图片或点击按钮即可保存转发微信/飞书/Meta</p>
          </div>
          <div class="grid">$cards</div>
        </body>
        </html>
        """.trimIndent()
    }

    private fun escapeHtml(raw: String): String {
        return raw
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
    }

    private fun formatBytes(bytes: Long): String {
        val mb = 1024.0 * 1024.0
        return when {
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= 1024 -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }

    companion object {
        fun detectLocalLanIp(): String? {
            return try {
                val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                val candidates = mutableListOf<Pair<Int, String>>()
                for (ni in interfaces) {
                    if (!ni.isUp || ni.isLoopback || ni.isVirtual) continue
                    val name = ni.name.lowercase(Locale.US)
                    if (name.startsWith("tun") || name.startsWith("docker") || name.startsWith("lo")) continue
                    val addrs = ni.inetAddresses?.toList().orEmpty()
                    for (addr in addrs) {
                        if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                            val ip = addr.hostAddress ?: continue
                            val priority = when {
                                name.startsWith("wlan") || name.startsWith("wifi") -> 0
                                ip.startsWith("192.168.") -> 1
                                ip.startsWith("10.") -> 2
                                ip.startsWith("172.") -> 3
                                else -> 4
                            }
                            candidates.add(priority to ip)
                        }
                    }
                }
                candidates.minByOrNull { it.first }?.second
            } catch (_: Throwable) {
                null
            }
        }
    }
}
