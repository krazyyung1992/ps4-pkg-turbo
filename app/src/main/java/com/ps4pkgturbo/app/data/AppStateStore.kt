package com.ps4pkgturbo.app.data

import android.content.Context
import android.content.SharedPreferences
import com.ps4pkgturbo.app.core.AppSettings
import com.ps4pkgturbo.app.core.NetworkIface
import com.ps4pkgturbo.app.core.NetworkUtils
import com.ps4pkgturbo.app.core.PkgItem
import com.ps4pkgturbo.app.core.RpiTaskState
import com.ps4pkgturbo.app.core.ServerState
import com.ps4pkgturbo.app.server.AndroidUriFileSource
import com.ps4pkgturbo.app.server.PkgHttpServer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

class AppStateStore(private val context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("ps4_pkg_turbo_prefs", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _files = MutableStateFlow(loadFiles())
    val files: StateFlow<List<PkgItem>> = _files.asStateFlow()

    private val _interfaces = MutableStateFlow(NetworkUtils.listLocalIpv4Interfaces())
    val interfaces: StateFlow<List<NetworkIface>> = _interfaces.asStateFlow()

    private val _rpiTask = MutableStateFlow(RpiTaskState())
    val rpiTask: StateFlow<RpiTaskState> = _rpiTask.asStateFlow()

    val httpServer = PkgHttpServer(
        fileLookup = { id ->
            val item = _files.value.firstOrNull { it.id == id } ?: return@PkgHttpServer null
            AndroidUriFileSource(context.contentResolver, item)
        },
        allFilesProvider = {
            _files.value.map { AndroidUriFileSource(context.contentResolver, it) }
        }
    )

    val serverState: StateFlow<ServerState> = httpServer.state

    fun refreshInterfaces(): String {
        val list = NetworkUtils.listLocalIpv4Interfaces()
        _interfaces.value = list
        val best = NetworkUtils.pickBestIp(list, _settings.value.selectedIpOverride)
        if (httpServer.isRunning) {
            httpServer.updateDisplayIp(best)
        }
        return best
    }

    fun currentBestIp(): String =
        NetworkUtils.pickBestIp(_interfaces.value, _settings.value.selectedIpOverride)

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        saveSettings(updated)
        if (httpServer.isRunning) {
            val ip = NetworkUtils.pickBestIp(_interfaces.value, updated.selectedIpOverride)
            httpServer.updateDisplayIp(ip)
        }
    }

    fun addFiles(newItems: List<PkgItem>) {
        if (newItems.isEmpty()) return
        _files.update { existing ->
            val existingUris = existing.mapTo(mutableSetOf()) { it.uriString }
            val filtered = newItems.filterNot { it.uriString in existingUris }
            (existing + filtered).also(::saveFiles)
        }
    }

    fun removeFile(id: String) {
        _files.update { existing ->
            existing.filterNot { it.id == id }.also(::saveFiles)
        }
    }

    fun clearFiles() {
        _files.value = emptyList()
        saveFiles(emptyList())
    }

    fun updateRpiTask(state: RpiTaskState) {
        _rpiTask.value = state
    }

    private fun loadSettings(): AppSettings = AppSettings(
        ps4Ip = prefs.getString("ps4_ip", "").orEmpty(),
        rpiPort = prefs.getInt("rpi_port", 12800),
        httpPort = prefs.getInt("http_port", 8080),
        bufferSizeKb = prefs.getInt("buffer_kb", 512),
        maxConnections = prefs.getInt("max_conn", 4),
        highPerfWifiLock = prefs.getBoolean("wifi_lock", true),
        keepScreenAwake = prefs.getBoolean("keep_awake", true),
        selectedIpOverride = prefs.getString("ip_override", null)
    )

    private fun saveSettings(s: AppSettings) {
        prefs.edit()
            .putString("ps4_ip", s.ps4Ip)
            .putInt("rpi_port", s.rpiPort)
            .putInt("http_port", s.httpPort)
            .putInt("buffer_kb", s.bufferSizeKb)
            .putInt("max_conn", s.maxConnections)
            .putBoolean("wifi_lock", s.highPerfWifiLock)
            .putBoolean("keep_awake", s.keepScreenAwake)
            .putString("ip_override", s.selectedIpOverride)
            .apply()
    }

    private fun loadFiles(): List<PkgItem> {
        val raw = prefs.getString("pkg_queue", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        PkgItem(
                            id = o.getString("id"),
                            uriString = o.getString("uri"),
                            displayName = o.getString("name"),
                            safeUrlName = o.getString("safeName"),
                            sizeBytes = o.getLong("size"),
                            contentId = o.optString("contentId").takeIf { it.isNotBlank() },
                            titleId = o.optString("titleId").takeIf { it.isNotBlank() },
                            isValidPs4Pkg = o.optBoolean("validPkg", true),
                            addedAtMs = o.optLong("addedAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveFiles(items: List<PkgItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("uri", item.uriString)
                put("name", item.displayName)
                put("safeName", item.safeUrlName)
                put("size", item.sizeBytes)
                put("contentId", item.contentId.orEmpty())
                put("titleId", item.titleId.orEmpty())
                put("validPkg", item.isValidPs4Pkg)
                put("addedAt", item.addedAtMs)
            })
        }
        prefs.edit().putString("pkg_queue", arr.toString()).apply()
    }
}
