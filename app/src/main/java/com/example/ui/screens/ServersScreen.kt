package com.example.ui.screens

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ServerEntryEntity
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CrystalLavender
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusRose
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.VoidObsidian

@Composable
fun ServersScreen(
    servers: List<ServerEntryEntity>,
    pingingIds: Set<String>,
    selectedServerAddress: String,
    onBack: () -> Unit,
    onPingServer: (ServerEntryEntity) -> Unit,
    onPingAll: () -> Unit,
    onSelectTargetServer: (String) -> Unit,
    onSaveServer: (id: String?, name: String, address: String) -> Unit,
    onDeleteServer: (ServerEntryEntity) -> Unit,
    onCopiedMessage: (String) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var editingServer by remember { mutableStateOf<ServerEntryEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var topMenuOpen by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidObsidian),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
        ) {
            Spacer(Modifier.height(8.dp))

            // Clean Minimal Top Bar with Back Arrow + 3-dot Menu
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                    Text(
                        text = "Servers",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }

                Box {
                    IconButton(
                        onClick = { topMenuOpen = true },
                        modifier = Modifier.testTag("servers_more_menu"),
                    ) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Server options")
                    }
                    DropdownMenu(
                        expanded = topMenuOpen,
                        onDismissRequest = { topMenuOpen = false },
                        containerColor = SurfaceElevated,
                    ) {
                        DropdownMenuItem(
                            text = { Text("Add Server") },
                            leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                            onClick = {
                                topMenuOpen = false
                                showAddDialog = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Ping All Servers") },
                            leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                            onClick = {
                                topMenuOpen = false
                                onPingAll()
                            },
                        )
                    }
                }
            }

            if (servers.isEmpty()) {
                Box(Modifier.padding(20.dp)) {
                    EmptyStateCard(
                        icon = Icons.Rounded.Dns,
                        title = "No servers saved",
                        description = "Add a Minecraft Java server from the 3-dot menu to check live player counts.",
                        actionLabel = "Add Server",
                        onAction = { showAddDialog = true },
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
                ) {
                    items(servers, key = { it.id }) { server ->
                        val isPinging = pingingIds.contains(server.id)
                        val isTarget = server.address.equals(selectedServerAddress, ignoreCase = true)
                        CleanServerRow(
                            server = server,
                            isPinging = isPinging,
                            isTarget = isTarget,
                            onPing = { onPingServer(server) },
                            onSelectTarget = { onSelectTargetServer(server.address) },
                            onCopy = {
                                clipboard.setText(AnnotatedString(server.address))
                                onCopiedMessage("Copied ${server.address}")
                            },
                            onEdit = { editingServer = server },
                            onDelete = { onDeleteServer(server) },
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            color = BorderHairline.copy(alpha = 0.35f),
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog || editingServer != null) {
        ServerEditorDialog(
            initial = editingServer,
            onDismiss = {
                showAddDialog = false
                editingServer = null
            },
            onSave = { name, address ->
                onSaveServer(editingServer?.id, name, address)
                showAddDialog = false
                editingServer = null
            },
        )
    }
}

@Composable
private fun CleanServerRow(
    server: ServerEntryEntity,
    isPinging: Boolean,
    isTarget: Boolean,
    onPing: () -> Unit,
    onSelectTarget: () -> Unit,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var rowMenuOpen by remember { mutableStateOf(false) }

    val faviconBitmap = remember(server.faviconBase64) {
        val raw = server.faviconBase64 ?: return@remember null
        val base64Part = raw.substringAfter("base64,", raw)
        runCatching {
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceCard),
            contentAlignment = Alignment.Center,
        ) {
            if (faviconBitmap != null) {
                Image(
                    bitmap = faviconBitmap,
                    contentDescription = "${server.name} icon",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(Icons.Rounded.Dns, contentDescription = null, tint = CrystalLavender.copy(alpha = 0.7f))
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = server.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (isTarget) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Launch target",
                        tint = RoyalViolet,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            Text(
                text = server.address,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (server.motd.isNotBlank()) {
                Text(
                    text = server.motd,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Minimal Status Indicator
        when {
            isPinging -> CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = RoyalViolet,
            )
            server.isOnline == true -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(StatusEmerald))
                Text(
                    text = "${server.playersOnline}",
                    style = MaterialTheme.typography.labelSmall,
                    color = StatusEmerald,
                )
            }
            server.isOnline == false -> Box(Modifier.size(7.dp).clip(CircleShape).background(StatusRose))
        }

        Box {
            IconButton(onClick = { rowMenuOpen = true }) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Server actions",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DropdownMenu(
                expanded = rowMenuOpen,
                onDismissRequest = { rowMenuOpen = false },
                containerColor = SurfaceElevated,
            ) {
                DropdownMenuItem(
                    text = { Text("Refresh Status") },
                    leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                    onClick = {
                        rowMenuOpen = false
                        onPing()
                    },
                )
                DropdownMenuItem(
                    text = { Text(if (isTarget) "Launch Target ✓" else "Set Launch Target") },
                    leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                    onClick = {
                        rowMenuOpen = false
                        onSelectTarget()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Copy Address") },
                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                    onClick = {
                        rowMenuOpen = false
                        onCopy()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Edit") },
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                    onClick = {
                        rowMenuOpen = false
                        onEdit()
                    },
                )
                HorizontalDivider(color = BorderHairline.copy(alpha = 0.6f))
                DropdownMenuItem(
                    text = { Text("Delete", color = StatusRose) },
                    leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = StatusRose) },
                    onClick = {
                        rowMenuOpen = false
                        onDelete()
                    },
                )
            }
        }
    }
}

@Composable
private fun ServerEditorDialog(
    initial: ServerEntryEntity?,
    onDismiss: () -> Unit,
    onSave: (name: String, address: String) -> Unit,
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var address by remember(initial) { mutableStateOf(initial?.address.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceCard,
        title = { Text(if (initial == null) "Add Server" else "Edit Server") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Server Name") },
                    placeholder = { Text("My Survival SMP") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Address") },
                    placeholder = { Text("mc.hypixel.net") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("server_address_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, address) },
                enabled = address.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = RoyalViolet, contentColor = VoidObsidian),
                modifier = Modifier.testTag("save_server_button"),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
