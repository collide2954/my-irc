package app.myirc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myirc.IrcRepo
import app.myirc.irc.BufferKind
import app.myirc.irc.BufferState
import app.myirc.irc.NetworkState
import app.myirc.irc.Status

@Composable
fun statusColor(s: Status): Color = when (s) {
    Status.CONNECTED -> Color(0xFF34D399)
    Status.CONNECTING, Status.REGISTERING -> Color(0xFFFBBF24)
    Status.WAITING -> Color(0xFFFB923C)
    Status.DISCONNECTED -> MaterialTheme.colorScheme.outline
}

@Composable
fun DrawerContent(repo: IrcRepo, nav: (String) -> Unit, close: () -> Unit) {
    var joinFor by remember { mutableStateOf<NetworkState?>(null) }
    var removeFor by remember { mutableStateOf<NetworkState?>(null) }
    var expanded by remember { mutableStateOf(setOf<String>()) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("MyIRC", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            IconButton(onClick = { close(); nav("edit:new") }) { Icon(Icons.Default.Add, "Add network") }
            IconButton(onClick = { close(); nav("settings") }) { Icon(Icons.Default.Settings, "Settings") }
        }
        if (repo.networks.isEmpty()) {
            Text(
                "No networks yet. Tap + to add one.",
                Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
            for (net in repo.networks) {
                item(key = "h-" + net.config.id) {
                    NetworkHeader(net, nav, close, onJoin = { joinFor = net }, onRemove = { removeFor = net }, repo = repo)
                }
                val all = net.buffers.toList()
                items(all.filter { !it.detached }, key = { it.key }) { b ->
                    BufferRow(b, selected = repo.activeKey == b.key) { repo.select(b); close() }
                }
                val detached = all.filter { it.detached }
                if (detached.isNotEmpty()) {
                    val open = net.config.id in expanded
                    item(key = "dh-" + net.config.id) {
                        DetachedHeader(detached.size, detached.sumOf { it.mentions }, open) {
                            expanded = if (open) expanded - net.config.id else expanded + net.config.id
                        }
                    }
                    if (open) items(detached, key = { it.key }) { b ->
                        BufferRow(b, selected = repo.activeKey == b.key, indent = true) { repo.select(b); close() }
                    }
                }
            }
        }
    }

    joinFor?.let { net ->
        var text by remember { mutableStateOf("#") }
        AlertDialog(
            onDismissRequest = { joinFor = null },
            title = { Text("Join channel") },
            text = {
                OutlinedTextField(
                    text, { text = it }, singleLine = true, label = { Text("Channel (and key)") },
                    shape = RoundedCornerShape(14.dp),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (text.trim().length > 1) net.runCommand(net.server, "join ${text.trim()}", false)
                    joinFor = null; close()
                }) { Text("Join") }
            },
            dismissButton = { TextButton(onClick = { joinFor = null }) { Text("Cancel") } },
        )
    }
    removeFor?.let { net ->
        AlertDialog(
            onDismissRequest = { removeFor = null },
            title = { Text("Remove ${net.displayName}?") },
            text = { Text("The connection and its saved settings will be deleted.") },
            confirmButton = { TextButton(onClick = { repo.removeNetwork(net); removeFor = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { removeFor = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun NetworkHeader(
    net: NetworkState, nav: (String) -> Unit, close: () -> Unit,
    onJoin: () -> Unit, onRemove: () -> Unit, repo: IrcRepo,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(statusColor(net.status)))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                net.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val sub = when (net.status) {
                Status.CONNECTED -> net.nick + if (net.away) " · away" else ""
                else -> net.statusText.ifBlank { "Disconnected" }
            }
            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Network menu") }
            DropdownMenu(menu, { menu = false }) {
                if (net.status == Status.DISCONNECTED) {
                    DropdownMenuItem(text = { Text("Connect") }, onClick = { menu = false; net.connect() })
                } else {
                    DropdownMenuItem(text = { Text("Disconnect") }, onClick = { menu = false; net.disconnect() })
                }
                if (net.status == Status.CONNECTED) {
                    DropdownMenuItem(text = { Text("Join channel…") }, onClick = { menu = false; onJoin() })
                    DropdownMenuItem(text = { Text("Browse channels") }, onClick = {
                        menu = false; close(); net.runCommand(net.server, "list", true); nav("list:${net.config.id}")
                    })
                }
                DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; close(); nav("edit:${net.config.id}") })
                DropdownMenuItem(text = { Text("Remove") }, onClick = { menu = false; onRemove() })
            }
        }
    }
}

@Composable
private fun BufferRow(b: BufferState, selected: Boolean, indent: Boolean = false, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dim = (b.kind == BufferKind.CHANNEL && !b.joined)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = if (indent) 28.dp else 12.dp, end = 12.dp, top = 1.dp, bottom = 1.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) cs.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (b.kind) {
            BufferKind.SERVER -> Icon(Icons.Default.Dns, null, Modifier.size(20.dp), tint = cs.onSurfaceVariant)
            BufferKind.CHANNEL -> Icon(Icons.Default.Tag, null, Modifier.size(20.dp), tint = if (dim) cs.outline else cs.onSurfaceVariant)
            BufferKind.QUERY -> Avatar(b.name, 22.dp)
        }
        Spacer(Modifier.width(12.dp))
        val label = when (b.kind) {
            BufferKind.SERVER -> "Server"
            BufferKind.CHANNEL -> b.name.trimStart('#', '&')
            BufferKind.QUERY -> b.name
        }
        Text(
            label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (b.unread > 0) FontWeight.Bold else FontWeight.Normal,
            color = when {
                selected -> cs.onSecondaryContainer
                dim -> cs.outline
                b.unread > 0 -> cs.onSurface
                else -> cs.onSurfaceVariant
            },
        )
        if (b.unread > 0 && !selected) Badge(if (b.detached) b.mentions.coerceAtLeast(1) else b.unread, b.mentions > 0)
    }
}

@Composable
private fun DetachedHeader(count: Int, mentions: Int, open: Boolean, onToggle: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 1.dp).clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onToggle).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null,
            Modifier.size(20.dp), tint = cs.onSurfaceVariant,
        )
        Spacer(Modifier.width(12.dp))
        Text("Detached · $count", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
        if (mentions > 0) Badge(mentions, true)
    }
}

@Composable
fun Badge(count: Int, hot: Boolean) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(if (hot) cs.tertiary else cs.primary)
            .padding(horizontal = 7.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (count > 99) "99+" else count.toString(), fontSize = 11.sp, fontWeight = FontWeight.Bold,
            color = if (hot) cs.onTertiary else cs.onPrimary,
        )
    }
}

@Composable
fun Avatar(nick: String, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val c = app.myirc.irc.nickColor(nick, isDark())
    Box(
        modifier.size(size).clip(CircleShape).background(c.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            nick.trimStart('@', '+', '~', '&', '%', '#').take(1).uppercase(),
            color = c, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.46f).sp,
        )
    }
}

@Composable
fun isDark(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f
