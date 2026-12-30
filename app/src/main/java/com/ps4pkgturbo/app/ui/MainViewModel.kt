package com.ps4pkgturbo.app.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ps4pkgturbo.app.Ps4PkgTurboApp
import com.ps4pkgturbo.app.core.AppSettings
import com.ps4pkgturbo.app.core.FormatUtils
import com.ps4pkgturbo.app.core.NetworkIface
import com.ps4pkgturbo.app.core.NetworkUtils
import com.ps4pkgturbo.app.core.PkgHeaderParser
import com.ps4pkgturbo.app.core.PkgItem
import com.ps4pkgturbo.app.core.RpiTaskState
import com.ps4pkgturbo.app.core.ServerState
import com.ps4pkgturbo.app.data.Ps4RpiClient
import com.ps4pkgturbo.app.service.TransferForegroundService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class MainUiState(
    val isScanning: Boolean = false,
    val isSending: Boolean = false,
    val isTesting: Boolean = false,
    val discoveredPs4Ips: List<String> = emptyList(),
    val statusBanner: String? = null,
    val statusIsError: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val store = (application as Ps4PkgTurboApp).store

    val settings: StateFlow<AppSettings> = store.settings
    val files: StateFlow<List<PkgItem>> = store.files
    val interfaces: StateFlow<List<NetworkIface>> = store.interfaces
    val serverState: StateFlow<ServerState> = store.serverState
    val rpiTask: StateFlow<RpiTaskState> = store.rpiTask

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var pollJob: Job? = null

    fun refreshNetwork() {
        val ip = store.refreshInterfaces()
        setBanner("Network refreshed: $ip", isError = false)
    }

    fun selectIpOverride(ip: String?) {
        store.updateSettings { it.copy(selectedIpOverride = ip) }
        val active = store.currentBestIp()
        setBanner("Active server IP set to $active", isError = false)
    }

    fun toggleServer() {
        val ctx = getApplication<Application>()
        if (store.httpServer.isRunning) {
            TransferForegroundService.stop(ctx)
            setBanner("Server stopped", isError = false)
        } else {
            val port = settings.value.httpPort
            if (!FormatUtils.isValidPort(port)) {
                setBanner("Invalid HTTP port: $port", isError = true)
                return
            }
            store.refreshInterfaces()
            TransferForegroundService.start(ctx)
            setBanner("Starting high-speed server on port $port...", isError = false)
        }
    }

    fun restartServerIfRunning() {
        if (store.httpServer.isRunning) {
            val ctx = getApplication<Application>()
            TransferForegroundService.start(ctx)
            setBanner("Server restarted with new settings", isError = false)
        }
    }

    fun updatePs4Ip(ip: String) {
        store.updateSettings { it.copy(ps4Ip = ip.trim()) }
    }

    fun updateRpiPort(portText: String) {
        val port = portText.toIntOrNull() ?: return
        if (FormatUtils.isValidPort(port)) {
            store.updateSettings { it.copy(rpiPort = port) }
        }
    }

    fun updateHttpPort(portText: String) {
        val port = portText.toIntOrNull() ?: return
        if (FormatUtils.isValidPort(port)) {
            store.updateSettings { it.copy(httpPort = port) }
        }
    }

    fun updateBufferSizeKb(kb: Int) {
        store.updateSettings { it.copy(bufferSizeKb = kb) }
    }

    fun updateMaxConnections(count: Int) {
        store.updateSettings { it.copy(maxConnections = count) }
    }

    fun updateHighPerfWifiLock(enabled: Boolean) {
        store.updateSettings { it.copy(highPerfWifiLock = enabled) }
    }

    fun updateKeepScreenAwake(enabled: Boolean) {
        store.updateSettings { it.copy(keepScreenAwake = enabled) }
    }

    fun addPickedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val items = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    runCatching {
                        ctx.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                    readPkgMetadata(uri)
                }
            }
            if (items.isNotEmpty()) {
                store.addFiles(items)
                setBanner("Added ${items.size} file(s) to queue", isError = false)
            } else {
                setBanner("Could not read selected file(s)", isError = true)
            }
        }
    }

    private fun readPkgMetadata(uri: Uri): PkgItem? {
        val resolver = getApplication<Application>().contentResolver
        var displayName = "package.pkg"
        var size = -1L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) {
                    cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                }
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    size = cursor.getLong(sizeIdx)
                }
            }
        }

        if (size <= 0L) {
            size = runCatching {
                resolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: 0L
            }.getOrDefault(0L)
        }

        val headerBytes = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                val buf = ByteArray(128)
                var totalRead = 0
                while (totalRead < buf.size) {
                    val r = stream.read(buf, totalRead, buf.size - totalRead)
                    if (r <= 0) break
                    totalRead += r
                }
                buf.copyOf(totalRead)
            } ?: ByteArray(0)
        }.getOrDefault(ByteArray(0))

        val headerInfo = PkgHeaderParser.parse(headerBytes)

        return PkgItem(
            id = UUID.randomUUID().toString().replace("-", "").take(12),
            uriString = uri.toString(),
            displayName = displayName,
            safeUrlName = FormatUtils.sanitizeUrlFileName(displayName),
            sizeBytes = size.coerceAtLeast(0L),
            contentId = headerInfo.contentId,
            titleId = headerInfo.titleId,
            isValidPs4Pkg = headerInfo.isValidPs4Pkg
        )
    }

    fun removeFile(id: String) {
        store.removeFile(id)
    }

    fun clearFiles() {
        store.clearFiles()
        setBanner("Queue cleared", isError = false)
    }

    fun buildDownloadUrl(item: PkgItem): String {
        val state = serverState.value
        val ip = if (state.isRunning) state.activeIp else store.currentBestIp()
        val port = if (state.isRunning) state.port else settings.value.httpPort
        return FormatUtils.buildPackageUrl("http://$ip:$port", item.id, item.safeUrlName)
    }

    fun buildPortalUrl(): String {
        val state = serverState.value
        val ip = if (state.isRunning) state.activeIp else store.currentBestIp()
        val port = if (state.isRunning) state.port else settings.value.httpPort
        return "http://$ip:$port"
    }

    fun scanForPs4() {
        if (_uiState.value.isScanning) return
        val localIp = store.refreshInterfaces()
        val rpiPort = settings.value.rpiPort
        _uiState.update { it.copy(isScanning = true, discoveredPs4Ips = emptyList()) }
        setBanner("Scanning local network for PS4 (port $rpiPort)...", isError = false)

        viewModelScope.launch {
            val found = NetworkUtils.scanForPs4Rpi(localIp, port = rpiPort)
            _uiState.update { it.copy(isScanning = false, discoveredPs4Ips = found) }
            if (found.isNotEmpty()) {
                store.updateSettings { it.copy(ps4Ip = found.first()) }
                setBanner("Found PS4 at ${found.joinToString(", ")}", isError = false)
            } else {
                setBanner("No PS4 found on port $rpiPort. Open Remote Package Installer on PS4 & retry.", isError = true)
            }
        }
    }

    fun testPs4Connection() {
        val ps4Ip = settings.value.ps4Ip.trim()
        if (!FormatUtils.isValidIpv4(ps4Ip)) {
            setBanner("Enter a valid PS4 IPv4 address (e.g. 192.168.1.50)", isError = true)
            return
        }
        _uiState.update { it.copy(isTesting = true) }
        viewModelScope.launch {
            val result = Ps4RpiClient.testConnection(ps4Ip, settings.value.rpiPort)
            _uiState.update { it.copy(isTesting = false) }
            result.onSuccess { msg ->
                setBanner(msg, isError = false)
            }.onFailure { err ->
                setBanner(err.message ?: "Connection failed", isError = true)
            }
        }
    }

    fun sendSingleToPs4(item: PkgItem) {
        sendBatchToPs4(listOf(item))
    }

    fun sendAllToPs4() {
        val list = files.value
        if (list.isEmpty()) {
            setBanner("Add at least one .pkg file first", isError = true)
            return
        }
        sendBatchToPs4(list)
    }

    private fun sendBatchToPs4(items: List<PkgItem>) {
        val ps4Ip = settings.value.ps4Ip.trim()
        if (!FormatUtils.isValidIpv4(ps4Ip)) {
            setBanner("Enter a valid PS4 IP address first (or tap Scan)", isError = true)
            return
        }

        _uiState.update { it.copy(isSending = true) }
        viewModelScope.launch {
            // Auto-start HTTP server if it's currently stopped
            if (!store.httpServer.isRunning) {
                store.refreshInterfaces()
                TransferForegroundService.start(getApplication())
                repeat(15) {
                    if (store.httpServer.isRunning) return@repeat
                    delay(120L)
                }
                if (!store.httpServer.isRunning) {
                    _uiState.update { it.copy(isSending = false) }
                    setBanner("HTTP server failed to start. Check port ${settings.value.httpPort}.", isError = true)
                    return@launch
                }
            }

            val urls = items.map { buildDownloadUrl(it) }
            val result = Ps4RpiClient.installPackages(ps4Ip, settings.value.rpiPort, urls)
            _uiState.update { it.copy(isSending = false) }
            setBanner(result.message, isError = !result.success)

            if (result.success && result.taskId != null) {
                store.updateRpiTask(
                    RpiTaskState(
                        taskId = result.taskId,
                        title = result.title ?: items.firstOrNull()?.displayName,
                        statusText = "Queued on PS4 (Task #${result.taskId})",
                        lengthBytes = items.sumOf { it.sizeBytes },
                        isActive = true
                    )
                )
                startTaskPolling(ps4Ip, settings.value.rpiPort, result.taskId)
            }
        }
    }

    private fun startTaskPolling(ps4Ip: String, rpiPort: Int, taskId: Int) {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            var failures = 0
            while (isActive) {
                delay(2000L)
                val res = Ps4RpiClient.getTaskProgress(ps4Ip, rpiPort, taskId)
                res.onSuccess { taskState ->
                    failures = 0
                    val prevTitle = store.rpiTask.value.title
                    val merged = taskState.copy(title = taskState.title ?: prevTitle)
                    store.updateRpiTask(merged)
                    if (!merged.isActive) {
                        return@launch
                    }
                }.onFailure {
                    failures++
                    if (failures >= 4) {
                        return@launch
                    }
                }
            }
        }
    }

    fun pauseRpiTask() {
        val task = rpiTask.value
        val taskId = task.taskId ?: return
        viewModelScope.launch {
            Ps4RpiClient.pauseTask(settings.value.ps4Ip, settings.value.rpiPort, taskId)
                .onSuccess {
                    store.updateRpiTask(task.copy(isPaused = true, statusText = "Paused"))
                }
                .onFailure { err ->
                    setBanner(err.message ?: "Pause failed", isError = true)
                }
        }
    }

    fun resumeRpiTask() {
        val task = rpiTask.value
        val taskId = task.taskId ?: return
        viewModelScope.launch {
            Ps4RpiClient.resumeTask(settings.value.ps4Ip, settings.value.rpiPort, taskId)
                .onSuccess {
                    store.updateRpiTask(task.copy(isPaused = false, statusText = "Installing on PS4"))
                }
                .onFailure { err ->
                    setBanner(err.message ?: "Resume failed", isError = true)
                }
        }
    }

    fun stopRpiTask() {
        val task = rpiTask.value
        val taskId = task.taskId ?: return
        pollJob?.cancel()
        viewModelScope.launch {
            Ps4RpiClient.stopTask(settings.value.ps4Ip, settings.value.rpiPort, taskId)
                .onSuccess {
                    store.updateRpiTask(RpiTaskState(statusText = "Stopped"))
                    setBanner("Task #$taskId stopped on PS4", isError = false)
                }
                .onFailure { err ->
                    setBanner(err.message ?: "Stop failed", isError = true)
                }
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    private fun setBanner(message: String, isError: Boolean) {
        _uiState.update { it.copy(statusBanner = message, statusIsError = isError) }
    }

    override fun onCleared() {
        pollJob?.cancel()
        super.onCleared()
    }
}
