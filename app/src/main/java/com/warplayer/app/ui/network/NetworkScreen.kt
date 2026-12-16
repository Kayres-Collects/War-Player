package com.warplayer.app.ui.network

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.warplayer.app.data.local.db.MediaItemEntity
import com.warplayer.app.data.local.db.MediaSourceType
import com.warplayer.app.data.local.db.MediaType
import com.warplayer.app.data.local.db.NetworkProtocol
import com.warplayer.app.data.local.db.NetworkServerEntity
import com.warplayer.app.data.network.MediaExtensionHelper
import com.warplayer.app.data.network.NetworkBrowser
import com.warplayer.app.data.network.RemoteEntry
import com.warplayer.app.data.repository.WarPlayerRepository
import com.warplayer.app.ui.components.formatFileSize
import com.warplayer.app.ui.theme.AccentOrange
import com.warplayer.app.ui.theme.BgDark
import com.warplayer.app.ui.theme.DangerRed
import com.warplayer.app.ui.theme.SurfaceCard
import com.warplayer.app.ui.theme.SurfaceDark
import com.warplayer.app.ui.theme.TextPrimary
import com.warplayer.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkScreen(
    repository: WarPlayerRepository,
    networkBrowser: NetworkBrowser,
    onPlayNetworkItem: (MediaItemEntity) -> Unit
) {
    val scope = rememberCoroutineScope()
    val servers by repository.observeNetworkServers().collectAsState(initial = emptyList())

    var activeServer by remember { mutableStateOf<NetworkServerEntity?>(null) }
    var currentPath by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<RemoteEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var showAddServer by remember { mutableStateOf(false) }
    var quickUrl by remember { mutableStateOf("") }

    LaunchedEffect(activeServer, currentPath) {
        val srv = activeServer ?: return@LaunchedEffect
        isLoading = true
        errorMsg = null
        val res = networkBrowser.listDirectory(srv, currentPath)
        res.onSuccess { entries = it }
            .onFailure { errorMsg = it.message ?: "Connection failed" }
        isLoading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
    ) {
        TopAppBar(
            title = {
                Text(
                    text = activeServer?.name ?: "Network & Streams",
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            },
            navigationIcon = {
                if (activeServer != null) {
                    IconButton(onClick = {
                        if (currentPath.contains('/')) {
                            currentPath = currentPath.substringBeforeLast('/')
                        } else if (currentPath.isNotEmpty()) {
                            currentPath = ""
                        } else {
                            activeServer = null
                            entries = emptyList()
                            errorMsg = null
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                }
            },
            actions = {
                if (activeServer == null) {
                    IconButton(onClick = { showAddServer = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Add Server", tint = AccentOrange)
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceDark)
        )

        if (activeServer == null) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(SurfaceCard)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Play Direct Stream URL", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                        OutlinedTextField(
                            value = quickUrl,
                            onValueChange = { quickUrl = it },
                            placeholder = { Text("https://... (.mp4, .m3u8, .mpd, .mp3)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                val url = quickUrl.trim()
                                if (url.isNotEmpty()) {
                                    val type = MediaExtensionHelper.detectMediaType(url) ?: MediaType.VIDEO
                                    onPlayNetworkItem(
                                        MediaItemEntity(
                                            id = "stream_${url.hashCode()}",
                                            title = url.substringAfterLast('/').ifBlank { "Network Stream" },
                                            uri = url,
                                            mediaType = type,
                                            sourceType = MediaSourceType.NETWORK,
                                            folderName = "Stream"
                                        )
                                    )
                                }
                            },
                            enabled = quickUrl.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.PlayArrow, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Stream Now")
                        }
                    }
                }

                item {
                    Text(
                        "Saved Servers (SMB / WebDAV / FTP)",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }

                if (servers.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.Cloud, null, tint = TextSecondary, modifier = Modifier.size(48.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("No servers added yet", color = TextPrimary)
                            Text("Tap + to connect SMB shares, WebDAV, or FTP servers.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else {
                    items(servers, key = { it.id }) { srv ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceCard)
                                .clickable {
                                    if (srv.protocol == NetworkProtocol.HTTP_STREAM) {
                                        val url = srv.shareOrPath.ifBlank { srv.host }
                                        val type = MediaExtensionHelper.detectMediaType(url) ?: MediaType.VIDEO
                                        onPlayNetworkItem(
                                            MediaItemEntity(
                                                id = "net_srv_${srv.id}",
                                                title = srv.name,
                                                uri = url,
                                                mediaType = type,
                                                sourceType = MediaSourceType.NETWORK,
                                                folderName = srv.name
                                            )
                                        )
                                    } else {
                                        currentPath = ""
                                        activeServer = srv
                                    }
                                }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (srv.protocol == NetworkProtocol.HTTP_STREAM) Icons.Default.Link else Icons.Default.Cloud,
                                contentDescription = null,
                                tint = AccentOrange,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(srv.name, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${srv.protocol.name} • ${srv.host}/${srv.shareOrPath}",
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { scope.launch { repository.deleteNetworkServer(srv) } }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = DangerRed)
                            }
                        }
                    }
                }
            }
        } else {
            val srv = activeServer!!
            if (isLoading) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(color = AccentOrange)
                    Spacer(Modifier.height(10.dp))
                    Text("Connecting to ${srv.name}...", color = TextSecondary)
                }
            } else if (errorMsg != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("Connection Error", color = DangerRed, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(errorMsg!!, color = TextSecondary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(entries, key = { it.path }) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceCard)
                                .clickable {
                                    if (entry.isDirectory) {
                                        currentPath = entry.path
                                    } else {
                                        onPlayNetworkItem(MediaExtensionHelper.toNetworkMediaItem(entry, srv))
                                    }
                                }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = when {
                                    entry.isDirectory -> Icons.Default.Folder
                                    entry.mediaType == MediaType.AUDIO -> Icons.Default.Audiotrack
                                    else -> Icons.Default.Videocam
                                },
                                contentDescription = null,
                                tint = AccentOrange
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.name, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (!entry.isDirectory && entry.sizeBytes > 0) {
                                    Text(formatFileSize(entry.sizeBytes), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddServer) {
        AddNetworkServerDialog(
            onSave = { server ->
                scope.launch { repository.saveNetworkServer(server) }
                showAddServer = false
            },
            onDismiss = { showAddServer = false }
        )
    }
}

@Composable
private fun AddNetworkServerDialog(
    onSave: (NetworkServerEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var protocol by remember { mutableStateOf(NetworkProtocol.SMB) }
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("") }
    var shareOrPath by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Network Server", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NetworkProtocol.entries.forEach { p ->
                        FilterChip(
                            selected = protocol == p,
                            onClick = { protocol = p },
                            label = { Text(if (p == NetworkProtocol.HTTP_STREAM) "URL" else p.name) }
                        )
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Display Name") }, singleLine = true)
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text(if (protocol == NetworkProtocol.HTTP_STREAM) "Stream URL" else "Host / IP") },
                    singleLine = true
                )
                if (protocol != NetworkProtocol.HTTP_STREAM) {
                    OutlinedTextField(value = port, onValueChange = { port = it }, label = { Text("Port (optional)") }, singleLine = true)
                    OutlinedTextField(
                        value = shareOrPath,
                        onValueChange = { shareOrPath = it },
                        label = { Text(if (protocol == NetworkProtocol.SMB) "Share Name" else "Base Path") },
                        singleLine = true
                    )
                    OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username (optional)") }, singleLine = true)
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password (optional)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank() && host.isNotBlank()) {
                        onSave(
                            NetworkServerEntity(
                                name = name.trim(),
                                protocol = protocol,
                                host = host.trim(),
                                port = port.toIntOrNull() ?: 0,
                                shareOrPath = shareOrPath.trim(),
                                username = username.trim(),
                                password = password
                            )
                        )
                    }
                }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
