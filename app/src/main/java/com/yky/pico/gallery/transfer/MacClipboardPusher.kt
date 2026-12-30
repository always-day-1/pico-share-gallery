package com.yky.pico.gallery.transfer

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class MacPushResult(
    val succeededCount: Int,
    val totalCount: Int,
    val message: String,
    val isSuccess: Boolean
)

data class MacHealthInfo(
    val reachable: Boolean,
    val adbReady: Boolean = false,
    val adbScreenshotSupported: Boolean = false,
    val adbDeviceCount: Int = 0,
    val platform: String = "",
    val screenshotMode: String = "auto",
    val message: String = ""
)

data class MacTriggerScreenshotResult(
    val success: Boolean,
    val method: String = "",
    val latencyMs: Long = 0L,
    val message: String = ""
)

interface MacBridgeClient {
    fun getEndpointUrl(): String
    fun setEndpointUrl(url: String)
    suspend fun checkHealth(endpointUrl: String = getEndpointUrl()): MacHealthInfo
    suspend fun triggerMacScreenshot(
        endpointUrl: String = getEndpointUrl(),
        mode: String = "auto"
    ): MacTriggerScreenshotResult

    suspend fun pushFiles(
        files: List<TransferableFile>,
        endpointUrl: String = getEndpointUrl(),
        onFileProgress: (Int, Int) -> Unit = { _, _ -> }
    ): MacPushResult
}

class MacClipboardPusher(private val context: Context) : MacBridgeClient {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun getEndpointUrl(): String {
        return prefs.getString(KEY_ENDPOINT_URL, DEFAULT_ENDPOINT_URL) ?: DEFAULT_ENDPOINT_URL
    }

    override fun setEndpointUrl(url: String) {
        val cleaned = url.trim().trimEnd('/')
        prefs.edit().putString(KEY_ENDPOINT_URL, cleaned.ifBlank { DEFAULT_ENDPOINT_URL }).apply()
    }

    override suspend fun checkHealth(endpointUrl: String): MacHealthInfo =
        withContext(Dispatchers.IO) {
            val base = endpointUrl.trim().trimEnd('/')
            if (base.isBlank()) {
                return@withContext MacHealthInfo(
                    reachable = false,
                    message = "未配置 Mac 接收端地址"
                )
            }
            try {
                val conn = (URL("$base/health").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 1500
                    readTimeout = 1800
                }
                try {
                    val code = conn.responseCode
                    val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                        ?.bufferedReader()?.readText().orEmpty()
                    if (code !in 200..299) {
                        return@withContext MacHealthInfo(
                            reachable = false,
                            message = "HTTP $code: $body"
                        )
                    }
                    parseHealthJson(body, base)
                } finally {
                    conn.disconnect()
                }
            } catch (t: Throwable) {
                MacHealthInfo(
                    reachable = false,
                    message = t.message ?: "无法连接到 $base"
                )
            }
        }

    suspend fun pingHealth(endpointUrl: String = getEndpointUrl()): Result<String> {
        val info = checkHealth(endpointUrl)
        return if (info.reachable) {
            val adbHint = if (info.adbReady && info.adbScreenshotSupported) {
                " · ADB 截屏就绪"
            } else {
                " · 仅剪贴板（ADB 未就绪）"
            }
            Result.success("${info.message}$adbHint")
        } else {
            Result.failure(IllegalStateException(info.message))
        }
    }

    override suspend fun triggerMacScreenshot(
        endpointUrl: String,
        mode: String
    ): MacTriggerScreenshotResult = withContext(Dispatchers.IO) {
        val base = endpointUrl.trim().trimEnd('/')
        if (base.isBlank()) {
            return@withContext MacTriggerScreenshotResult(false, message = "未配置 Mac 接收端地址")
        }
        try {
            val payload = JSONObject().put("mode", mode).toString().toByteArray(Charsets.UTF_8)
            val conn = (URL("$base/trigger-screenshot").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 1500
                readTimeout = 9000
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setFixedLengthStreamingMode(payload.size)
            }
            try {
                conn.outputStream.use { out ->
                    out.write(payload)
                    out.flush()
                }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.readText().orEmpty()
                parseTriggerResponse(code, body)
            } finally {
                conn.disconnect()
            }
        } catch (t: Throwable) {
            MacTriggerScreenshotResult(
                success = false,
                message = t.message ?: "Mac 截屏触发请求失败"
            )
        }
    }

    override suspend fun pushFiles(
        files: List<TransferableFile>,
        endpointUrl: String,
        onFileProgress: (Int, Int) -> Unit
    ): MacPushResult = withContext(Dispatchers.IO) {
        if (files.isEmpty()) {
            return@withContext MacPushResult(0, 0, "未选择媒体文件", false)
        }
        val base = endpointUrl.trim().trimEnd('/')
        var success = 0
        var lastError: String? = null

        files.forEachIndexed { idx, file ->
            onFileProgress(idx + 1, files.size)
            val result = uploadSingle(base, file)
            if (result.isSuccess) {
                success++
            } else {
                lastError = result.exceptionOrNull()?.message
            }
        }

        if (success == files.size) {
            MacPushResult(
                succeededCount = success,
                totalCount = files.size,
                message = "已推至 Mac 剪贴板与桌面 ($success/${files.size})，直接 Cmd+V 即可粘贴！",
                isSuccess = true
            )
        } else {
            MacPushResult(
                succeededCount = success,
                totalCount = files.size,
                message = "推送失败 ($success/${files.size})：${lastError ?: "请确认 Mac 已运行接收脚本及 adb reverse"}",
                isSuccess = false
            )
        }
    }

    private fun uploadSingle(baseUrl: String, file: TransferableFile): Result<Unit> = runCatching {
        val encodedName = URLEncoder.encode(file.displayName, "UTF-8").replace("+", "%20")
        val conn = (URL("$baseUrl/upload").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 4000
            readTimeout = 30_000
            setRequestProperty("Content-Type", file.mimeType)
            setRequestProperty("X-Filename", encodedName)
            setRequestProperty("X-Mime-Type", file.mimeType)
            setRequestProperty("X-Copy-Clipboard", "true")
            if (file.sizeBytes > 0L) {
                setFixedLengthStreamingMode(file.sizeBytes)
            } else {
                setChunkedStreamingMode(64 * 1024)
            }
        }

        try {
            val input: InputStream = file.openStream() ?: error("无法读取源文件 ${file.displayName}")
            input.use { src ->
                conn.outputStream.use { dst ->
                    src.copyTo(dst, bufferSize = 64 * 1024)
                    dst.flush()
                }
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = conn.errorStream?.bufferedReader()?.readText().orEmpty()
                error("Mac 接收端返回 HTTP $code $errBody")
            }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val DEFAULT_ENDPOINT_URL = "http://127.0.0.1:18765"
        private const val PREFS_NAME = "pico_gallery_transfer_settings"
        private const val KEY_ENDPOINT_URL = "mac_receiver_url"

        internal fun parseHealthJson(body: String, baseUrl: String): MacHealthInfo {
            return try {
                val json = JSONObject(body)
                val ok = json.optBoolean("ok", true)
                val adbReady = json.optBoolean("adb_ready", false)
                val adbSupported = json.optBoolean("adb_screenshot_supported", adbReady)
                val deviceCount = json.optInt("adb_device_count", if (adbReady) 1 else 0)
                val platform = json.optString("platform", "")
                val mode = json.optString("screenshot_mode", "auto")
                MacHealthInfo(
                    reachable = ok,
                    adbReady = adbReady,
                    adbScreenshotSupported = adbSupported,
                    adbDeviceCount = deviceCount,
                    platform = platform,
                    screenshotMode = mode,
                    message = if (ok) "已连接 Mac 接收端 ($baseUrl)" else "Mac 接收端返回异常"
                )
            } catch (_: Throwable) {
                MacHealthInfo(
                    reachable = true,
                    adbReady = false,
                    adbScreenshotSupported = false,
                    message = "已连接旧版 Mac 接收端 ($baseUrl)"
                )
            }
        }

        internal fun parseTriggerResponse(statusCode: Int, body: String): MacTriggerScreenshotResult {
            return try {
                val json = JSONObject(body)
                val ok = statusCode in 200..299 && json.optBoolean("ok", false)
                MacTriggerScreenshotResult(
                    success = ok,
                    method = json.optString("method", ""),
                    latencyMs = json.optLong("latency_ms", 0L),
                    message = json.optString(
                        "message",
                        if (ok) "已触发 Mac ADB 原生截屏" else "HTTP $statusCode"
                    )
                )
            } catch (_: Throwable) {
                MacTriggerScreenshotResult(
                    success = statusCode in 200..299,
                    message = if (statusCode in 200..299) "已触发 Mac ADB 原生截屏" else "HTTP $statusCode: $body"
                )
            }
        }
    }
}
