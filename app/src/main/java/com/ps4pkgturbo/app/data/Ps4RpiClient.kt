package com.ps4pkgturbo.app.data

import com.ps4pkgturbo.app.core.NetworkUtils
import com.ps4pkgturbo.app.core.RpiTaskState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

data class RpiInstallResult(
    val success: Boolean,
    val taskId: Int? = null,
    val title: String? = null,
    val message: String,
    val errorCode: Int? = null
)

/**
 * Client for the PS4 Remote Package Installer (RPI) HTTP API (default port 12800).
 * Supports queuing direct HTTP PKG URLs, polling task progress, and pause/resume/stop controls.
 */
object Ps4RpiClient {

    suspend fun testConnection(ps4Ip: String, rpiPort: Int): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val reachable = NetworkUtils.isPortOpen(ps4Ip.trim(), rpiPort, timeoutMs = 2000)
            if (!reachable) {
                throw IllegalStateException("Cannot reach $ps4Ip:$rpiPort. Make sure PS4 Remote Package Installer is open.")
            }
            // Send lightweight probe to /api/is_exists (standard RPI endpoint)
            val body = JSONObject().put("title_id", "CUSA00001")
            val response = postJson("http://${ps4Ip.trim()}:$rpiPort/api/is_exists", body, readTimeoutMs = 3500)
            val json = runCatching { JSONObject(response) }.getOrNull()
            if (json != null && json.has("status")) {
                "PS4 RPI connected on $ps4Ip:$rpiPort"
            } else {
                "Port $rpiPort reachable on $ps4Ip"
            }
        }
    }

    suspend fun installPackages(
        ps4Ip: String,
        rpiPort: Int,
        packageUrls: List<String>
    ): RpiInstallResult = withContext(Dispatchers.IO) {
        if (packageUrls.isEmpty()) {
            return@withContext RpiInstallResult(false, message = "No package URLs provided.")
        }

        val payload = JSONObject().apply {
            put("type", "direct")
            put("packages", JSONArray().apply {
                packageUrls.forEach { put(it) }
            })
        }

        try {
            val raw = postJson(
                url = "http://${ps4Ip.trim()}:$rpiPort/api/install",
                payload = payload,
                connectTimeoutMs = 5000,
                readTimeoutMs = 15000
            )
            parseInstallResponse(raw)
        } catch (e: Exception) {
            RpiInstallResult(
                success = false,
                message = e.message ?: "Failed to connect to PS4 RPI ($ps4Ip:$rpiPort)"
            )
        }
    }

    suspend fun getTaskProgress(
        ps4Ip: String,
        rpiPort: Int,
        taskId: Int
    ): Result<RpiTaskState> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().put("task_id", taskId)
            val raw = postJson("http://${ps4Ip.trim()}:$rpiPort/api/get_task_progress", payload, readTimeoutMs = 5000)
            val json = JSONObject(raw)
            val status = json.optString("status", "")
            if (status.equals("fail", ignoreCase = true)) {
                val errCode = if (json.has("error_code")) json.optInt("error_code") else null
                return@runCatching RpiTaskState(
                    taskId = taskId,
                    statusText = json.optString("error", "PS4 task error"),
                    isActive = false,
                    errorCode = errCode
                )
            }
            val length = parseHexOrLong(json.opt("length"))
            val transferred = parseHexOrLong(json.opt("transferred"))
            val restSec = if (json.has("rest_sec")) json.optInt("rest_sec") else null
            val prep = if (json.has("preparing_percent")) json.optInt("preparing_percent") else null
            val isComplete = length > 0L && transferred >= length

            RpiTaskState(
                taskId = taskId,
                statusText = when {
                    isComplete -> "Installed / Complete"
                    prep != null && prep in 0..99 && transferred == 0L -> "Preparing ($prep%)"
                    else -> "Installing on PS4"
                },
                lengthBytes = length,
                transferredBytes = transferred,
                restSeconds = restSec,
                preparingPercent = prep,
                isPaused = false,
                isActive = !isComplete
            )
        }
    }

    suspend fun pauseTask(ps4Ip: String, rpiPort: Int, taskId: Int): Result<Unit> =
        controlTask(ps4Ip, rpiPort, "pause_task", taskId)

    suspend fun resumeTask(ps4Ip: String, rpiPort: Int, taskId: Int): Result<Unit> =
        controlTask(ps4Ip, rpiPort, "resume_task", taskId)

    suspend fun stopTask(ps4Ip: String, rpiPort: Int, taskId: Int): Result<Unit> =
        controlTask(ps4Ip, rpiPort, "stop_task", taskId)

    private suspend fun controlTask(
        ps4Ip: String,
        rpiPort: Int,
        endpoint: String,
        taskId: Int
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().put("task_id", taskId)
            val raw = postJson("http://${ps4Ip.trim()}:$rpiPort/api/$endpoint", payload, readTimeoutMs = 5000)
            val json = runCatching { JSONObject(raw) }.getOrNull()
            if (json?.optString("status").equals("fail", ignoreCase = true)) {
                throw IllegalStateException(json?.optString("error", "PS4 rejected $endpoint") ?: "Failed")
            }
        }
    }

    internal fun parseInstallResponse(raw: String): RpiInstallResult {
        val json = runCatching { JSONObject(raw) }.getOrNull()
            ?: return RpiInstallResult(false, message = "Invalid PS4 response: $raw")

        val status = json.optString("status", "")
        return if (status.equals("success", ignoreCase = true)) {
            val taskId = if (json.has("task_id")) json.optInt("task_id") else null
            val title = json.optString("title").takeIf { it.isNotBlank() }
            RpiInstallResult(
                success = true,
                taskId = taskId,
                title = title,
                message = buildString {
                    append("Sent to PS4!")
                    if (title != null) append(" ($title)")
                    if (taskId != null) append(" • Task #$taskId")
                }
            )
        } else {
            val errCode = if (json.has("error_code")) json.optInt("error_code") else null
            val errMsg = json.optString("error").ifBlank {
                if (errCode != null) "PS4 RPI error code: 0x${errCode.toString(16).uppercase()}"
                else "PS4 rejected request: $raw"
            }
            RpiInstallResult(
                success = false,
                message = errMsg,
                errorCode = errCode
            )
        }
    }

    internal fun parseHexOrLong(value: Any?): Long {
        if (value == null) return 0L
        return when (value) {
            is Number -> value.toLong()
            is String -> {
                val trimmed = value.trim()
                when {
                    trimmed.startsWith("0x", ignoreCase = true) ->
                        trimmed.substring(2).toLongOrNull(16) ?: 0L
                    else -> trimmed.toLongOrNull() ?: 0L
                }
            }
            else -> 0L
        }
    }

    private fun postJson(
        url: String,
        payload: JSONObject,
        connectTimeoutMs: Int = 4000,
        readTimeoutMs: Int = 8000
    ): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let {
                BufferedReader(InputStreamReader(it, StandardCharsets.UTF_8)).use { reader ->
                    reader.readText()
                }
            }.orEmpty()
            if (code !in 200..299 && body.isBlank()) {
                throw IllegalStateException("HTTP $code from PS4 RPI")
            }
            body
        } finally {
            conn.disconnect()
        }
    }
}
