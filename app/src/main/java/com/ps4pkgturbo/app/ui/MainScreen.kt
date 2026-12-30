package com.ps4pkgturbo.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ps4pkgturbo.app.core.AppSettings
import com.ps4pkgturbo.app.core.FormatUtils
import com.ps4pkgturbo.app.core.NetworkIface
import com.ps4pkgturbo.app.core.PkgItem
import com.ps4pkgturbo.app.core.RpiTaskState
import com.ps4pkgturbo.app.core.ServerState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: MainViewModel,
    onPickPkgFiles: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val files by viewModel.files.collectAsState()
    val interfaces by viewModel.interfaces.collectAsState()
    val serverState by viewModel.serverState.collectAsState()
    val rpiTask by viewModel.rpiTask.collectAsState()
    val uiState by viewModel.uiState.collectAsState()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        containerColor = BgDeep,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BgDeep,
                    titleContentColor = TextPrimary
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = TurboCyan,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "PS4 PKG Turbo",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                            Text(
                                text = if (serverState.isRunning) {
                                    "LIVE • ${serverState.baseUrl}"
                                } else {
                                    "Server stopped • Ready"
                                },
                                fontSize = 11.sp,
                                color = if (serverState.isRunning) StatusGreen else TextMuted
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refreshNetwork() }) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh network",
                            tint = TextMuted
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = SurfaceCard,
                tonalElevation = 0.dp
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Rounded.Send, contentDescription = null) },
                    label = { Text("Send (RPI)") },
                    colors = navColors()
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                    label = { Text("Direct Links") },
                    colors = navColors()
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                    label = { Text("Settings") },
                    colors = navColors()
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            AnimatedVisibility(visible = uiState.statusBanner != null) {
                val msg = uiState.statusBanner.orEmpty()
                val bg = if (uiState.statusIsError) Color(0xFF3A161B) else Color(0xFF102A2E)
                val accent = if (uiState.statusIsError) StatusRed else TurboCyan
                Surface(
                    color = bg,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (uiState.statusIsError) Icons.Rounded.Warning else Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = msg,
                            color = TextPrimary,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { viewModel.dismissBanner() },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss",
                                tint = TextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> SendTabContent(
                    context = context,
                    settings = settings,
                    files = files,
                    interfaces = interfaces,
                    serverState = serverState,
                    rpiTask = rpiTask,
                    uiState = uiState,
                    onPickPkgFiles = onPickPkgFiles,
                    viewModel = viewModel
                )

                1 -> DirectLinksTabContent(
                    context = context,
                    files = files,
                    serverState = serverState,
                    portalUrl = viewModel.buildPortalUrl(),
                    onToggleServer = viewModel::toggleServer,
                    urlForItem = viewModel::buildDownloadUrl
                )

                2 -> SettingsTabContent(
                    settings = settings,
                    serverRunning = serverState.isRunning,
                    viewModel = viewModel
                )
            }
        }
    }
}

@Composable
private fun SendTabContent(
    context: Context,
    settings: AppSettings,
    files: List<PkgItem>,
    interfaces: List<NetworkIface>,
    serverState: ServerState,
    rpiTask: RpiTaskState,
    uiState: MainUiState,
    onPickPkgFiles: () -> Unit,
    viewModel: MainViewModel
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ServerAndPs4Card(
                context = context,
                settings = settings,
                interfaces = interfaces,
                serverState = serverState,
                portalUrl = viewModel.buildPortalUrl(),
                uiState = uiState,
                onToggleServer = viewModel::toggleServer,
                onSelectIp = viewModel::selectIpOverride,
                onPs4IpChange = viewModel::updatePs4Ip,
                onScanPs4 = viewModel::scanForPs4,
                onTestPs4 = viewModel::testPs4Connection
            )
        }

        if (serverState.activeConnections > 0 || serverState.totalBytesSent > 0L || rpiTask.taskId != null) {
            item {
                LiveTelemetryCard(
                    serverState = serverState,
                    rpiTask = rpiTask,
                    onPause = viewModel::pauseRpiTask,
                    onResume = viewModel::resumeRpiTask,
                    onStop = viewModel::stopRpiTask
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onPickPkgFiles,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, TurboCyan.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = TurboCyan)
                    Spacer(Modifier.width(6.dp))
                    Text("Add PKG", color = TurboCyan, fontWeight = FontWeight.SemiBold)
                }

                Button(
                    onClick = viewModel::sendAllToPs4,
                    enabled = files.isNotEmpty() && !uiState.isSending,
                    modifier = Modifier.weight(1.35f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PsBlue)
                ) {
                    if (uiState.isSending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (files.size > 1) "Send All (${files.size})" else "Send to PS4",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "PKG Queue (${files.size})",
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
                if (files.isNotEmpty()) {
                    TextButton(onClick = viewModel::clearFiles) {
                        Text("Clear All", color = TextMuted, fontSize = 12.sp)
                    }
                }
            }
        }

        if (files.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = TurboCyan.copy(alpha = 0.7f),
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "No PKG files selected",
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Tap \"Add PKG\" to select game, update, or DLC .pkg files from your phone storage.",
                            color = TextMuted,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        } else {
            items(files, key = { it.id }) { item ->
                PkgQueueCard(
                    item = item,
                    onSend = { viewModel.sendSingleToPs4(item) },
                    onCopyLink = {
                        copyToClipboard(context, "PKG URL", viewModel.buildDownloadUrl(item))
                    },
                    onRemove = { viewModel.removeFile(item.id) }
                )
            }
        }
    }
}

@Composable
private fun ServerAndPs4Card(
    context: Context,
    settings: AppSettings,
    interfaces: List<NetworkIface>,
    serverState: ServerState,
    portalUrl: String,
    uiState: MainUiState,
    onToggleServer: () -> Unit,
    onSelectIp: (String?) -> Unit,
    onPs4IpChange: (String) -> Unit,
    onScanPs4: () -> Unit,
    onTestPs4: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (serverState.isRunning) StatusGreen.copy(alpha = 0.45f) else BorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (serverState.isRunning) StatusGreen else TextMuted)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (serverState.isRunning) "HTTP Server Running" else "HTTP Server Off",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }

                Button(
                    onClick = onToggleServer,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (serverState.isRunning) StatusRed.copy(alpha = 0.85f) else StatusGreen
                    )
                ) {
                    Icon(
                        Icons.Rounded.PowerSettingsNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (serverState.isRunning) "Stop" else "Start",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Surface(
                color = SurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { copyToClipboard(context, "Server URL", portalUrl) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Phone Server URL", color = TextMuted, fontSize = 11.sp)
                        Text(
                            text = portalUrl,
                            color = TurboCyan,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = "Copy",
                        tint = TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (interfaces.size > 1) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    interfaces.forEach { iface ->
                        val isSelected = settings.selectedIpOverride == iface.ipAddress ||
                            (settings.selectedIpOverride == null && interfaces.first().ipAddress == iface.ipAddress)
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectIp(iface.ipAddress) },
                            label = { Text("${iface.label}: ${iface.ipAddress}", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PsBlue.copy(alpha = 0.25f),
                                selectedLabelColor = TurboCyan
                            )
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = "PS4 IP Address (Remote Package Installer • Port ${settings.rpiPort})",
                color = TextMuted,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = settings.ps4Ip,
                    onValueChange = onPs4IpChange,
                    placeholder = { Text("192.168.1.50", color = TextMuted.copy(alpha = 0.6f)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TurboCyan,
                        unfocusedBorderColor = BorderSubtle,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                )

                OutlinedButton(
                    onClick = onScanPs4,
                    enabled = !uiState.isScanning,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    if (uiState.isScanning) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = TurboCyan)
                    } else {
                        Icon(Icons.Rounded.WifiFind, contentDescription = "Scan PS4", tint = TurboCyan, modifier = Modifier.size(18.dp))
                    }
                }

                OutlinedButton(
                    onClick = onTestPs4,
                    enabled = !uiState.isTesting,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Text(if (uiState.isTesting) "..." else "Test", color = TextPrimary, fontSize = 12.sp)
                }
            }

            if (uiState.discoveredPs4Ips.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    uiState.discoveredPs4Ips.forEach { ip ->
                        FilterChip(
                            selected = settings.ps4Ip == ip,
                            onClick = { onPs4IpChange(ip) },
                            label = { Text("Found: $ip", fontSize = 11.sp) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveTelemetryCard(
    serverState: ServerState,
    rpiTask: RpiTaskState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, TurboCyan.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = FormatUtils.formatSpeed(serverState.speedBytesPerSec),
                    color = TurboCyan,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 24.sp
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Peak: ${FormatUtils.formatSpeed(serverState.peakSpeedBytesPerSec)}",
                        color = TextMuted,
                        fontSize = 11.sp
                    )
                    Text(
                        text = "ETA: ${FormatUtils.formatEta(serverState.etaSeconds)}",
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            serverState.currentFileName?.let { name ->
                Spacer(Modifier.height(6.dp))
                Text(
                    text = name,
                    color = TextPrimary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { serverState.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = TurboCyan,
                    trackColor = SurfaceElevated
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${FormatUtils.formatBytes(serverState.currentFileBytesSent)} / ${FormatUtils.formatBytes(serverState.currentFileTotalBytes)}",
                        color = TextMuted,
                        fontSize = 11.sp
                    )
                    Text(
                        text = "Active conn: ${serverState.activeConnections}",
                        color = if (serverState.activeConnections > 0) StatusGreen else TextMuted,
                        fontSize = 11.sp
                    )
                }
            }

            if (rpiTask.taskId != null) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    color = SurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "PS4 Task #${rpiTask.taskId} • ${rpiTask.statusText}",
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Row {
                                if (rpiTask.isPaused) {
                                    IconButton(onClick = onResume, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume", tint = StatusGreen)
                                    }
                                } else if (rpiTask.isActive) {
                                    IconButton(onClick = onPause, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Rounded.Pause, contentDescription = "Pause", tint = StatusAmber)
                                    }
                                }
                                IconButton(onClick = onStop, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Rounded.Stop, contentDescription = "Stop", tint = StatusRed)
                                }
                            }
                        }
                        if (rpiTask.lengthBytes > 0L) {
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { rpiTask.progressFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = StatusGreen,
                                trackColor = BgDeep
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${(rpiTask.progressFraction * 100).toInt()}% • ${FormatUtils.formatBytes(rpiTask.transferredBytes)} / ${FormatUtils.formatBytes(rpiTask.lengthBytes)}",
                                color = TextMuted,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PkgQueueCard(
    item: PkgItem,
    onSend: () -> Unit,
    onCopyLink: () -> Unit,
    onRemove: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.displayName,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = FormatUtils.formatBytes(item.sizeBytes),
                            color = TurboCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        item.titleId?.let { tid ->
                            Surface(
                                color = PsBlue.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = tid,
                                    color = Color(0xFF93C5FD),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (!item.isValidPs4Pkg) {
                            Surface(
                                color = StatusAmber.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "Not PS4 Magic",
                                    color = StatusAmber,
                                    fontSize = 10.sp,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    item.contentId?.let { cid ->
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = cid,
                            color = TextMuted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = "Remove",
                        tint = TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onCopyLink,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(vertical = 6.dp),
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp), tint = TextPrimary)
                    Spacer(Modifier.width(5.dp))
                    Text("Copy Link", color = TextPrimary, fontSize = 12.sp)
                }
                Button(
                    onClick = onSend,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PsBlue)
                ) {
                    Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Send to PS4", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun DirectLinksTabContent(
    context: Context,
    files: List<PkgItem>,
    serverState: ServerState,
    portalUrl: String,
    onToggleServer: () -> Unit,
    urlForItem: (PkgItem) -> String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceCard),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, BorderSubtle),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Direct HTTP Portal Mode",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Open this link in PS4 Browser, PS4-Xplorer, or PC DirectPackageInstaller",
                    color = TextMuted,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(14.dp))
                QrCodeCard(content = portalUrl, size = 170.dp)
                Spacer(Modifier.height(14.dp))
                Text(
                    text = portalUrl,
                    color = TurboCyan,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onToggleServer,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (serverState.isRunning) StatusRed else StatusGreen
                        )
                    ) {
                        Text(if (serverState.isRunning) "Stop Server" else "Start Server", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { copyToClipboard(context, "Portal URL", portalUrl) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp), tint = TurboCyan)
                        Spacer(Modifier.width(4.dp))
                        Text("Copy URL", color = TurboCyan)
                    }
                }
            }
        }

        if (files.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("All Direct PKG Links", color = TextPrimary, fontWeight = FontWeight.Bold)
                        Row {
                            IconButton(onClick = {
                                val all = files.joinToString("\n") { urlForItem(it) }
                                copyToClipboard(context, "All PKG Links", all)
                            }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy all", tint = TurboCyan)
                            }
                            IconButton(onClick = {
                                val all = files.joinToString("\n") { "${it.displayName}\n${urlForItem(it)}" }
                                shareText(context, all)
                            }) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share all", tint = TextPrimary)
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    files.forEach { file ->
                        val url = urlForItem(file)
                        Surface(
                            color = SurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable { copyToClipboard(context, file.displayName, url) }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "${file.displayName} (${FormatUtils.formatBytes(file.sizeBytes)})",
                                    color = TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = url,
                                    color = TurboCyan,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Tip: JSON API available at $portalUrl/api/files",
                        color = TextMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsTabContent(
    settings: AppSettings,
    serverRunning: Boolean,
    viewModel: MainViewModel
) {
    var httpPortInput by remember(settings.httpPort) { mutableStateOf(settings.httpPort.toString()) }
    var rpiPortInput by remember(settings.rpiPort) { mutableStateOf(settings.rpiPort.toString()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceCard),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, BorderSubtle),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Server & Transfer Tuning", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = httpPortInput,
                        onValueChange = {
                            httpPortInput = it
                            viewModel.updateHttpPort(it)
                        },
                        label = { Text("HTTP Port") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = fieldColors()
                    )
                    OutlinedTextField(
                        value = rpiPortInput,
                        onValueChange = {
                            rpiPortInput = it
                            viewModel.updateRpiPort(it)
                        },
                        label = { Text("PS4 RPI Port") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = fieldColors()
                    )
                }

                Text("Streaming Buffer Size (Higher = faster on 5 GHz Wi-Fi)", color = TextMuted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(128, 256, 512, 1024).forEach { kb ->
                        val label = if (kb >= 1024) "1 MB" else "${kb} KB"
                        FilterChip(
                            selected = settings.bufferSizeKb == kb,
                            onClick = { viewModel.updateBufferSizeKb(kb) },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }

                Text("Max Simultaneous Connections", color = TextMuted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2, 4, 8).forEach { count ->
                        FilterChip(
                            selected = settings.maxConnections == count,
                            onClick = { viewModel.updateMaxConnections(count) },
                            label = { Text("$count", fontSize = 11.sp) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("High-Perf Wi-Fi Lock", color = TextPrimary, fontSize = 14.sp)
                        Text("Prevents Wi-Fi speed throttling during transfer", color = TextMuted, fontSize = 11.sp)
                    }
                    Switch(
                        checked = settings.highPerfWifiLock,
                        onCheckedChange = viewModel::updateHighPerfWifiLock,
                        colors = SwitchDefaults.colors(checkedTrackColor = PsBlue)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Keep Screen Awake", color = TextPrimary, fontSize = 14.sp)
                        Text("While server is active on this screen", color = TextMuted, fontSize = 11.sp)
                    }
                    Switch(
                        checked = settings.keepScreenAwake,
                        onCheckedChange = viewModel::updateKeepScreenAwake,
                        colors = SwitchDefaults.colors(checkedTrackColor = PsBlue)
                    )
                }

                if (serverRunning) {
                    Button(
                        onClick = viewModel::restartServerIfRunning,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PsBlue)
                    ) {
                        Text("Apply & Restart Server")
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceCard),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, TurboCyan.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Max Speed Guide (Best Tips)", color = TurboCyan, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                TipLine("1. PS4 ko router se LAN cable (Ethernet) se jodo — Wi-Fi se 3x–5x faster speed milti hai.")
                TipLine("2. Phone ko 5 GHz Wi-Fi band par rakho (2.4 GHz sirf ~5–8 MB/s dega).")
                TipLine("3. Router nahi hai? Phone ka 5 GHz Hotspot on karke PS4 connect karo (no internet needed!).")
                TipLine("4. PS4 par Remote Package Installer open rakhna aur screen band na hone dena.")
                TipLine("5. Android Battery Optimization mein is app ko 'Unrestricted' set karo taaki badi 30–50 GB files beech mein na ruken.")
            }
        }
    }
}

@Composable
private fun TipLine(text: String) {
    Text(text = text, color = TextPrimary.copy(alpha = 0.9f), fontSize = 12.sp, lineHeight = 18.sp)
}

@Composable
private fun navColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = TurboCyan,
    selectedTextColor = TurboCyan,
    indicatorColor = PsBlue.copy(alpha = 0.25f),
    unselectedIconColor = TextMuted,
    unselectedTextColor = TextMuted
)

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = TurboCyan,
    unfocusedBorderColor = BorderSubtle,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedLabelColor = TurboCyan,
    unfocusedLabelColor = TextMuted
)

private fun copyToClipboard(context: Context, label: String, value: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, value))
    Toast.makeText(context, "Copied $label", Toast.LENGTH_SHORT).show()
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Share PKG Links"))
}
