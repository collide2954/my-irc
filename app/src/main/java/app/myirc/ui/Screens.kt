package app.myirc.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.myirc.IrcRepo
import app.myirc.data.NetworkConfig
import app.myirc.data.Presets
import app.myirc.irc.Status

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScreenScaffold(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}, content: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.SemiBold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { actions() },
            )
        },
        content = content,
    )
}

@Composable
private fun SectionTitle(t: String) =
    Text(t, Modifier.padding(top = 20.dp, bottom = 6.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

@Composable
private fun SwitchRow(title: String, sub: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onChange)
    }
}

// ------------------------------------------------------------------ settings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(repo: IrcRepo, onBack: () -> Unit) {
    val s = repo.settings
    ScreenScaffold("Settings", onBack) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            SectionTitle("Appearance")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((k, label) in listOf("system" to "System", "light" to "Light", "dark" to "Dark", "amoled" to "AMOLED")) {
                    FilterChip(selected = s.theme == k, onClick = { repo.updateSettings(s.copy(theme = k)) }, label = { Text(label) })
                }
            }
            SwitchRow("Dynamic colour", "Use your wallpaper colours (Android 12+)", s.dynamicColor) { repo.updateSettings(s.copy(dynamicColor = it)) }
            SwitchRow("Cozy layout", "Avatars and grouped messages. Off = dense IRC-style lines", s.cozyLayout) { repo.updateSettings(s.copy(cozyLayout = it)) }
            SwitchRow("Coloured nicknames", null, s.nickColors) { repo.updateSettings(s.copy(nickColors = it)) }
            SwitchRow("Monospace font", null, s.monospace) { repo.updateSettings(s.copy(monospace = it)) }
            SwitchRow("24-hour time", null, s.use24h) { repo.updateSettings(s.copy(use24h = it)) }
            Text("Text size  ${(s.fontScale * 100).toInt()}%", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge)
            Slider(s.fontScale, { repo.updateSettings(s.copy(fontScale = it)) }, valueRange = 0.8f..1.5f)

            SectionTitle("Chat")
            SwitchRow("Show joins, parts and quits", null, s.showJoinPart) { repo.updateSettings(s.copy(showJoinPart = it)) }
            SwitchRow("Link previews", "Fetches linked pages to show a title and image. The site sees your IP address.", s.linkPreviews) {
                repo.updateSettings(s.copy(linkPreviews = it))
            }
            SwitchRow("Show server MOTD", null, s.showMotd) { repo.updateSettings(s.copy(showMotd = it)) }
            OutlinedTextField(
                s.highlightWords, { repo.updateSettings(s.copy(highlightWords = it)) },
                label = { Text("Extra highlight words (comma separated)") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(14.dp),
            )
            OutlinedTextField(
                s.quitMessage, { repo.updateSettings(s.copy(quitMessage = it)) },
                label = { Text("Quit message") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(14.dp),
            )

            SectionTitle("Away")
            SwitchRow("Auto-away", "Mark me away 2 minutes after the screen turns off", s.autoAway) { repo.updateSettings(s.copy(autoAway = it)) }
            if (s.autoAway) OutlinedTextField(
                s.autoAwayMessage, { repo.updateSettings(s.copy(autoAwayMessage = it)) },
                label = { Text("Away message") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp), shape = RoundedCornerShape(14.dp),
            )

            SectionTitle("Aliases")
            OutlinedTextField(
                s.aliases, { repo.updateSettings(s.copy(aliases = it)) },
                label = { Text("One per line: name=/command \$1 \$2- \$*") }, minLines = 3,
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
            )

            SectionTitle("Background")
            SwitchRow("Notifications", "Private messages and mentions", s.notifications) { repo.updateSettings(s.copy(notifications = it)) }
            SwitchRow("Notification sound", null, s.notifySound) { repo.updateSettings(s.copy(notifySound = it)) }
            SwitchRow("Notification vibration", null, s.notifyVibrate) { repo.updateSettings(s.copy(notifyVibrate = it)) }
            SwitchRow("Hold wake lock while connected", "Keeps connections alive when the screen is off. Uses more battery.", s.wakeLock) {
                repo.updateSettings(s.copy(wakeLock = it))
            }
            SwitchRow("Start on boot", "Reconnect automatically after restarting your phone", s.startOnBoot) {
                repo.updateSettings(s.copy(startOnBoot = it))
            }
            SectionTitle("Backup")
            BackupSection(repo)
            Spacer(Modifier.height(16.dp))
            Text("MyIRC 1.0", color = MaterialTheme.colorScheme.outline, style = MaterialTheme.typography.labelMedium)
        }
    }
}

// ------------------------------------------------------------------ network editor

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun NetworkEditorScreen(repo: IrcRepo, arg: String, onDone: () -> Unit) {
    // arg: "new", "new:<presetIndex>" or an existing network id
    val existing = repo.networkById(arg)?.config
    val preset = arg.removePrefix("new:").toIntOrNull()?.let { Presets.getOrNull(it) }
    val deep = if (arg == "new") repo.pendingDeepLink else null
    val init = existing ?: deep ?: NetworkConfig(
        name = preset?.name ?: "", host = preset?.host ?: "", port = preset?.port ?: 6697, tls = preset?.tls ?: true,
        nick = randomNick(), autoJoin = preset?.channels ?: emptyList(),
    )
    var name by remember { mutableStateOf(init.name) }
    var host by remember { mutableStateOf(init.host) }
    var port by remember { mutableStateOf(init.port.toString()) }
    var tls by remember { mutableStateOf(init.tls) }
    var trustAll by remember { mutableStateOf(init.trustAllCerts) }
    var nick by remember { mutableStateOf(init.nick) }
    var alt by remember { mutableStateOf(init.altNick) }
    var user by remember { mutableStateOf(init.username) }
    var real by remember { mutableStateOf(init.realName) }
    var spass by remember { mutableStateOf(init.serverPassword) }
    var saslUser by remember { mutableStateOf(init.saslUser) }
    var saslPass by remember { mutableStateOf(init.saslPassword) }
    var nsPass by remember { mutableStateOf(init.nickServPassword) }
    var chans by remember { mutableStateOf(init.autoJoin.joinToString(", ")) }
    var cmds by remember { mutableStateOf(init.onConnect.joinToString("\n")) }
    var auto by remember { mutableStateOf(init.autoConnect) }
    var error by remember { mutableStateOf<String?>(null) }

    fun build() = init.copy(
        name = name.trim().ifBlank { host.trim() }, host = host.trim(), port = port.toIntOrNull() ?: 0, tls = tls, trustAllCerts = trustAll,
        nick = nick.trim(), altNick = alt.trim(), username = user.trim(), realName = real.trim(), serverPassword = spass,
        saslUser = saslUser.trim(), saslPassword = saslPass, nickServPassword = nsPass,
        autoJoin = parseChannels(chans), onConnect = parseLines(cmds), autoConnect = auto,
    )

    fun field(label: String, v: String, set: (String) -> Unit, pw: Boolean = false, kb: KeyboardType = KeyboardType.Text) = @Composable {
        OutlinedTextField(
            v, set, label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            visualTransformation = if (pw) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (pw) KeyboardType.Password else kb),
        )
    }

    ScreenScaffold(if (existing == null) "Add network" else "Edit network", {
        repo.pendingDeepLink = null; onDone()
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            if (existing == null) {
                SectionTitle("Quick start")
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (p in Presets) FilterChip(
                        selected = host == p.host,
                        onClick = { name = p.name; host = p.host; port = p.port.toString(); tls = p.tls; chans = p.channels.joinToString(", ") },
                        label = { Text(p.name) },
                    )
                }
            }
            SectionTitle("Server")
            field("Display name", name, { name = it })()
            field("Host", host, { host = it }, kb = KeyboardType.Uri)()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { field("Port", port, { port = it.filter(Char::isDigit) }, kb = KeyboardType.Number)() }
            }
            SwitchRow("Use TLS / SSL", null, tls) { tls = it; if (it && port == "6667") port = "6697" else if (!it && port == "6697") port = "6667" }
            if (tls) SwitchRow("Accept untrusted certificates", "Only for self-signed servers. Not secure.", trustAll) { trustAll = it }
            field("Server password (optional)", spass, { spass = it }, pw = true)()

            SectionTitle("Identity")
            field("Nickname", nick, { nick = it })()
            field("Alternative nickname", alt, { alt = it })()
            field("Username (optional)", user, { user = it })()
            field("Real name (optional)", real, { real = it })()

            SectionTitle("Authentication")
            field("SASL account (defaults to nickname)", saslUser, { saslUser = it })()
            field("SASL password", saslPass, { saslPass = it }, pw = true)()
            field("NickServ password (if no SASL)", nsPass, { nsPass = it }, pw = true)()

            SectionTitle("On connect")
            field("Auto-join channels", chans, { chans = it })()
            OutlinedTextField(
                cmds, { cmds = it }, label = { Text("Commands to run (one per line)") }, minLines = 2, shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            SwitchRow("Connect automatically on launch", null, auto) { auto = it }

            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 12.dp)) }
            Button(
                onClick = {
                    val cfg = build()
                    val err = validateNetwork(cfg)
                    if (err != null) { error = err; return@Button }
                    if (existing == null) {
                        val n = repo.addNetwork(cfg); repo.select(n.server)
                    } else {
                        val n = repo.networkById(cfg.id)
                        val reconnect = n != null && n.wantConnected &&
                            (existing.host != cfg.host || existing.port != cfg.port || existing.tls != cfg.tls || existing.nick != cfg.nick)
                        repo.updateNetwork(cfg)
                        if (reconnect) n?.runCommand(n.server, "reconnect", true)
                    }
                    repo.pendingDeepLink = null
                    onDone()
                },
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp).height(52.dp),
            ) { Text(if (existing == null) "Add and connect" else "Save") }
        }
    }
}

// ------------------------------------------------------------------ channel list

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelListScreen(repo: IrcRepo, netId: String, onDone: () -> Unit) {
    val net = repo.networkById(netId)
    if (net == null) { onDone(); return }
    var q by remember { mutableStateOf("") }
    val filtered = remember(net.channelList, q) {
        val f = q.trim()
        if (f.isEmpty()) net.channelList.take(500)
        else net.channelList.filter { it.name.contains(f, true) || it.topic.contains(f, true) }.take(500)
    }
    ScreenScaffold("Channels · ${net.displayName}", onDone) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            OutlinedTextField(
                q, { q = it }, singleLine = true, placeholder = { Text("Search channels") }, shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (net.listing) {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.height(16.dp).padding(end = 0.dp), strokeWidth = 2.dp)
                    Text("  Fetching channel list…", style = MaterialTheme.typography.bodySmall)
                }
            } else if (net.channelList.isEmpty()) {
                Text("No channels loaded. Make sure you are connected.", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(filtered, key = { it.name }) { c ->
                    Column(
                        Modifier.fillMaxWidth().clickable {
                            net.runCommand(net.server, "join ${c.name}", false); onDone()
                        }.padding(horizontal = 20.dp, vertical = 10.dp),
                    ) {
                        Row {
                            Text(c.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${c.users} users", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        if (c.topic.isNotBlank()) Text(
                            c.topic, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@Composable
private fun BackupSection(repo: IrcRepo) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var status by remember { mutableStateOf<String?>(null) }
    val export = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) status = runCatching {
            ctx.contentResolver.openOutputStream(uri)!!.use { it.write(repo.exportBackup().toByteArray()) }
            "Backup saved"
        }.getOrElse { "Could not save backup" }
    }
    val import = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) status = runCatching {
            val text = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
            repo.importBackup(text)?.let { "Restored $it network(s)" } ?: "That file isn't a MyIRC backup"
        }.getOrElse { "Could not read backup" }
    }
    Text("Backups include saved passwords. Keep the file private.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        androidx.compose.material3.FilledTonalButton(onClick = { export.launch("myirc-backup.json") }) { Text("Export") }
        androidx.compose.material3.OutlinedButton(onClick = { import.launch(arrayOf("application/json", "*/*")) }) { Text("Import") }
    }
    status?.let { Text(it, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.primary) }
}
