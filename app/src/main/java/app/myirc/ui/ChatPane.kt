package app.myirc.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import app.myirc.irc.firstPreviewUrl
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myirc.IrcRepo
import app.myirc.irc.BufferKind
import app.myirc.irc.BufferState
import app.myirc.irc.ChatMessage
import app.myirc.irc.MsgType
import app.myirc.irc.NetworkState
import app.myirc.irc.NotifyLevel
import app.myirc.irc.Status
import app.myirc.irc.isChat
import app.myirc.irc.nickColor
import app.myirc.irc.renderIrcText
import app.myirc.irc.stripFormatting
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun ChatPane(repo: IrcRepo, nav: (String) -> Unit, openDrawer: (() -> Unit)?) {
    val buffer = repo.activeBuffer()
    if (buffer == null) {
        Welcome(repo, nav, openDrawer)
        return
    }
    key(buffer.key) { ChatScreen(repo, buffer, nav, openDrawer) }
}

@Composable
private fun Welcome(repo: IrcRepo, nav: (String) -> Unit, openDrawer: (() -> Unit)?) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(88.dp).clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Text("#", fontSize = 44.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer) }
        Spacer(Modifier.height(20.dp))
        Text("Welcome to MyIRC", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            "Add a network to start chatting. Pick a popular one or enter your own server.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(24.dp))
        app.myirc.data.Presets.take(3).forEachIndexed { i, p ->
            FilledTonalButton(onClick = { nav("edit:new:$i") }, Modifier.fillMaxWidth(0.8f)) { Text(p.name) }
            Spacer(Modifier.height(8.dp))
        }
        Button(onClick = { nav("edit:new") }, Modifier.fillMaxWidth(0.8f)) {
            Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Custom server")
        }
        if (openDrawer != null) TextButton(onClick = openDrawer) { Text("Open menu") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatScreen(repo: IrcRepo, buffer: BufferState, nav: (String) -> Unit, openDrawer: (() -> Unit)?) {
    val net = buffer.net
    var menu by remember { mutableStateOf(false) }
    var showMembers by remember { mutableStateOf(false) }
    var showTopic by remember { mutableStateOf(false) }
    var showNotify by remember { mutableStateOf(false) }
    var showChanSettings by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var jumpTo by remember { mutableStateOf<Long?>(null) }
    var nickMenu by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf(TextFieldValue(repo.drafts[buffer.key] ?: "")) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    // Opening a buffer marks it read; keep it read while it is visible.
    LaunchedEffect(buffer.messages.size) { if (repo.foreground) buffer.clearUnread() }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                navigationIcon = {
                    if (searching) IconButton(onClick = { searching = false; query = "" }) { Icon(Icons.Default.Close, "Close search") }
                    else if (openDrawer != null) IconButton(onClick = openDrawer) { Icon(Icons.Default.Menu, "Menu") }
                },
                title = {
                    if (searching) SearchField(query, { query = it })
                    else Column(Modifier.clickable(enabled = buffer.topic.isNotBlank()) { showTopic = true }) {
                        Text(
                            if (buffer.kind == BufferKind.SERVER) net.displayName else buffer.name,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        val sub = when {
                            buffer.kind == BufferKind.CHANNEL && buffer.topic.isNotBlank() -> stripFormatting(buffer.topic)
                            buffer.kind == BufferKind.CHANNEL -> "${buffer.members.size} users"
                            buffer.kind == BufferKind.SERVER -> net.statusText.ifBlank { net.config.host }
                            else -> net.displayName
                        }
                        Text(sub, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                actions = {
                    if (!searching) IconButton(onClick = { searching = true }) { Icon(Icons.Default.Search, "Search") }
                    if (buffer.kind == BufferKind.CHANNEL && !searching) {
                        IconButton(onClick = { showMembers = true }) { Icon(Icons.Default.People, "Members") }
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(menu, { menu = false }) {
                            if (buffer.kind == BufferKind.CHANNEL) {
                                if (buffer.detached) DropdownMenuItem(text = { Text("Attach") }, onClick = { menu = false; net.attach(buffer) })
                                else DropdownMenuItem(text = { Text("Detach") }, onClick = { menu = false; net.detach(buffer) })
                            }
                            if (buffer.kind == BufferKind.CHANNEL && buffer.joined) {
                                DropdownMenuItem(text = { Text("Leave channel") }, onClick = { menu = false; net.runCommand(buffer, "part", false) })
                            }
                            if (buffer.kind == BufferKind.CHANNEL && !buffer.joined && net.status == Status.CONNECTED) {
                                DropdownMenuItem(text = { Text("Rejoin") }, onClick = { menu = false; net.runCommand(buffer, "join ${buffer.name}", false) })
                            }
                            if (buffer.kind == BufferKind.QUERY) {
                                DropdownMenuItem(text = { Text("Whois") }, onClick = { menu = false; net.runCommand(buffer, "whois ${buffer.name}", false) })
                            }
                            if (buffer.kind == BufferKind.CHANNEL && buffer.joined) {
                                DropdownMenuItem(text = { Text("Channel settings") }, onClick = {
                                    menu = false; net.requestChannelInfo(buffer); showChanSettings = true
                                })
                            }
                            if (buffer.kind != BufferKind.SERVER) {
                                DropdownMenuItem(
                                    text = { Text("Notifications · " + when (net.notifyLevel(buffer)) {
                                        NotifyLevel.ALL -> "all"; NotifyLevel.MENTIONS -> "mentions"; NotifyLevel.MUTED -> "muted" }) },
                                    onClick = { menu = false; showNotify = true },
                                )
                            }
                            DropdownMenuItem(text = { Text("Clear messages") }, onClick = { menu = false; net.clearBuffer(buffer) })
                            if (buffer.kind != BufferKind.SERVER) {
                                DropdownMenuItem(text = { Text("Close") }, onClick = { menu = false; net.closeBuffer(buffer) })
                            }
                            DropdownMenuItem(text = { Text("Browse channels") }, onClick = {
                                menu = false; net.runCommand(net.server, "list", true); nav("list:${net.config.id}")
                            })
                        }
                    }
                },
            )
        },
    ) { pad ->
        if (searching) {
            SearchResults(buffer, query, Modifier.fillMaxSize().padding(pad).navigationBarsPadding().imePadding()) { hit ->
                jumpTo = net.reveal(buffer, hit)
                searching = false; query = ""
            }
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(pad).navigationBarsPadding().imePadding()) {
            ConnectionBanner(net)
            Box(Modifier.weight(1f)) {
                MessageList(repo, buffer, jumpTo, onJumped = { jumpTo = null }) { nickMenu = it }
            }
            InputBar(repo, buffer, input) { input = it; repo.drafts[buffer.key] = it.text }
        }
    }

    if (showMembers) MembersSheet(buffer, onDismiss = { showMembers = false }, onNick = { showMembers = false; nickMenu = it })
    nickMenu?.let { n ->
        NickSheet(
            nick = n, buffer = buffer, onDismiss = { nickMenu = null },
            onMention = {
                val t = input.text
                val nt = if (t.isBlank()) "$n: " else t.trimEnd() + " $n "
                input = TextFieldValue(nt, androidx.compose.ui.text.TextRange(nt.length)); repo.drafts[buffer.key] = nt
            },
        )
    }
    if (showChanSettings) ChannelSettingsSheet(buffer, net) { showChanSettings = false }
    net.whois?.let { w -> WhoisSheet(w, net, buffer) { net.whois = null } }
    if (showNotify) {
        val current = net.notifyLevel(buffer)
        AlertDialog(
            onDismissRequest = { showNotify = false },
            title = { Text("Notifications for ${buffer.name}") },
            text = {
                Column {
                    for ((lvl, label, sub) in listOf(
                        Triple(NotifyLevel.ALL, "All messages", "Notify for every message"),
                        Triple(NotifyLevel.MENTIONS, "Mentions only", "Only when your nick or a highlight word is used"),
                        Triple(NotifyLevel.MUTED, "Muted", "Never notify or show mention badges"),
                    )) {
                        Row(
                            Modifier.fillMaxWidth().clickable { net.setNotifyLevel(buffer, lvl); showNotify = false }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.RadioButton(selected = current == lvl, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Column { Text(label); Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showNotify = false }) { Text("Close") } },
        )
    }
    if (showTopic) {
        AlertDialog(
            onDismissRequest = { showTopic = false },
            title = { Text(buffer.name) },
            text = { Text(renderIrcText(buffer.topic, MaterialTheme.colorScheme.primary, null)) },
            confirmButton = { TextButton(onClick = { showTopic = false }) { Text("Close") } },
        )
    }
}

@Composable
private fun ConnectionBanner(net: NetworkState) {
    AnimatedVisibility(
        visible = net.status != Status.CONNECTED,
        enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically(),
    ) {
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.tertiaryContainer)
                .clickable(enabled = net.status == Status.DISCONNECTED || net.status == Status.WAITING) {
                    if (net.status == Status.DISCONNECTED) net.connect() else net.retryNow()
                }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (net.status == Status.CONNECTING || net.status == Status.REGISTERING) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onTertiaryContainer)
                Spacer(Modifier.width(10.dp))
            }
            Text(
                when (net.status) {
                    Status.DISCONNECTED -> "Disconnected — tap to connect"
                    Status.WAITING -> "${net.statusText} — tap to retry now"
                    else -> net.statusText
                },
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
    }
}

@Composable
private fun MessageList(repo: IrcRepo, buffer: BufferState, jumpTo: Long?, onJumped: () -> Unit, onNick: (String) -> Unit) {
    val msgs = buffer.messages
    val state = rememberLazyListState()
    val zone = remember { ZoneId.systemDefault() }
    val s = repo.settings
    val timeFmt = remember(s.use24h) {
        DateTimeFormatter.ofPattern(if (s.use24h) "HH:mm" else "h:mm a").withZone(zone)
    }
    val scope = rememberCoroutineScope()
    var flashId by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(jumpTo) {
        val id = jumpTo ?: return@LaunchedEffect
        val i = msgs.indexOfFirst { it.id == id }
        if (i >= 0) {
            state.scrollToItem((msgs.size - 1 - i + 2).coerceAtMost(msgs.size - 1))
            flashId = id
            onJumped()
            kotlinx.coroutines.delay(2200)
            if (flashId == id) flashId = null
        } else onJumped()
    }
    val showJump by remember { derivedStateOf { state.firstVisibleItemIndex > 3 } }

    // Stick to the newest message unless the user scrolled up to read history.
    LaunchedEffect(msgs.lastOrNull()?.id) {
        if (state.firstVisibleItemIndex <= 1) state.scrollToItem(0)
    }

    Box(Modifier.fillMaxSize()) {
        if (msgs.isEmpty()) {
            Text(
                if (buffer.kind == BufferKind.CHANNEL) "No messages yet — say hi 👋" else "Nothing here yet",
                Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(
            state = state, reverseLayout = true, modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            items(count = msgs.size, key = { msgs[msgs.size - 1 - it].id }) { idx ->
                val i = msgs.size - 1 - idx
                val m = msgs[i]
                val older = msgs.getOrNull(i - 1)
                if (older == null || differentDay(older.time, m.time, zone)) {
                    DayDivider(dayLabel(m.time, System.currentTimeMillis(), zone))
                }
                MessageRow(m, grouped = groupsWithPrevious(older, m, zone), time = timeFmt.format(Instant.ofEpochMilli(m.time)), s = s, flash = m.id == flashId, onNick = onNick)
            }
        }
        if (showJump) {
            SmallFloatingActionButton(
                onClick = { scope.launch { state.animateScrollToItem(0) } },
                modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp),
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
            ) { Icon(Icons.Default.KeyboardArrowDown, "Jump to latest") }
        }
    }
}

@Composable
private fun DayDivider(label: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
        Text(
            label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageRow(m: ChatMessage, grouped: Boolean, time: String, s: app.myirc.data.AppSettings, flash: Boolean, onNick: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = isDark()
    val clip = LocalClipboardManager.current
    val fontSize = (15f * s.fontScale).sp
    val family = if (s.monospace) FontFamily.Monospace else FontFamily.Default
    val base = TextStyle(fontSize = fontSize, lineHeight = fontSize * 1.35f, fontFamily = family, color = cs.onSurface)
    val link = cs.primary

    when {
        m.type.isChat -> {
            val sender = m.sender ?: ""
            val nickCol = if (s.nickColors) nickColor(sender, dark) else cs.primary
            val body = remember(m.id, link, m.mention) {
                renderIrcText(
                    m.text, link, null,
                )
            }
            val bg = if (flash) cs.primaryContainer.copy(alpha = 0.7f) else if (m.mention) cs.tertiaryContainer.copy(alpha = if (dark) 0.35f else 0.6f) else Color.Transparent
            var msgMenu by remember { mutableStateOf(false) }
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val rowMod = Modifier.fillMaxWidth().background(bg)
                .combinedClickable(onClick = {}, onLongClick = { msgMenu = true })
            Box {
                DropdownMenu(msgMenu, { msgMenu = false }) {
                    DropdownMenuItem(text = { Text("Copy") }, onClick = { msgMenu = false; clip.setText(AnnotatedString(stripFormatting(m.text))) })
                    DropdownMenuItem(text = { Text("Share") }, onClick = {
                        msgMenu = false
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(android.content.Intent.EXTRA_TEXT, "<$sender> ${stripFormatting(m.text)}")
                        ctx.startActivity(android.content.Intent.createChooser(send, "Share message").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    })
                }
            if (s.cozyLayout) {
                Row(rowMod.padding(horizontal = 12.dp, vertical = if (grouped) 1.dp else 5.dp)) {
                    if (grouped) Spacer(Modifier.width(48.dp)) else {
                        Avatar(sender, 36.dp, Modifier.clickable { onNick(sender) })
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        if (!grouped) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(sender, color = nickCol, fontWeight = FontWeight.Bold, fontSize = fontSize,
                                    modifier = Modifier.clickable { onNick(sender) })
                                Spacer(Modifier.width(8.dp))
                                Text(time, style = MaterialTheme.typography.labelSmall, color = cs.outline)
                            }
                        }
                        when (m.type) {
                            MsgType.ACTION -> Text(
                                buildAnnotatedString { append("* $sender "); append(body) },
                                style = base.copy(fontStyle = FontStyle.Italic),
                            )
                            MsgType.NOTICE -> Text(body, style = base.copy(color = cs.secondary))
                            else -> Text(body, style = base)
                        }
                        if (s.linkPreviews && m.type != MsgType.NOTICE) firstPreviewUrl(m.text)?.let { LinkCard(it) }
                    }
                }
            } else {
                val line = remember(m.id, nickCol, time) {
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = cs.outline, fontSize = fontSize * 0.8f)) { append("$time ") }
                        val label = when (m.type) { MsgType.ACTION -> "* $sender"; MsgType.NOTICE -> "-$sender-"; else -> "<$sender>" }
                        withLink(LinkAnnotation.Clickable("nick", linkInteractionListener = { onNick(sender) })) {
                            withStyle(SpanStyle(color = nickCol, fontWeight = FontWeight.Bold)) { append(label) }
                        }
                        append(' ')
                        append(body)
                    }
                }
                Text(line, rowMod.padding(horizontal = 12.dp, vertical = 2.dp), style = base)
            }
            }
        }
        else -> {
            val (glyph, col) = when (m.type) {
                MsgType.JOIN -> "→" to Color(0xFF34D399)
                MsgType.PART, MsgType.QUIT, MsgType.KICK -> "←" to Color(0xFFF87171)
                MsgType.NICK -> "⇄" to cs.secondary
                MsgType.MODE -> "✱" to cs.tertiary
                MsgType.TOPIC -> "✎" to cs.primary
                MsgType.ERROR -> "!" to cs.error
                else -> "•" to cs.outline
            }
            if (m.type.isEventNoise && !s.showJoinPart) return
            val start = if (s.cozyLayout) 12.dp + 48.dp - 20.dp else 12.dp
            Row(Modifier.fillMaxWidth().padding(start = start, end = 12.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.Top) {
                Text(glyph, color = col, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(20.dp))
                Text(
                    remember(m.id) { renderIrcText(m.text, link, null) },
                    style = TextStyle(
                        fontSize = fontSize * 0.86f, fontFamily = family,
                        color = if (m.type == MsgType.ERROR) cs.error else cs.onSurfaceVariant,
                        fontStyle = if (m.type == MsgType.INFO) FontStyle.Italic else FontStyle.Normal,
                    ),
                    modifier = Modifier.weight(1f),
                )
                if (!s.cozyLayout) Text(time, style = MaterialTheme.typography.labelSmall, color = cs.outline)
            }
        }
    }
}

private val MsgType.isEventNoise get() = this == MsgType.JOIN || this == MsgType.PART || this == MsgType.QUIT || this == MsgType.NICK

@Composable
private fun InputBar(repo: IrcRepo, buffer: BufferState, value: TextFieldValue, onChange: (TextFieldValue) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val recent by remember(buffer) {
        derivedStateOf { buffer.messages.takeLast(60).filter { it.type.isChat }.mapNotNull { it.sender }.reversed().distinct() }
    }
    val suggestions = remember(value.text, buffer.members.size, recent) {
        if (buffer.kind == BufferKind.CHANNEL) nickSuggestions(value.text, buffer.members.values.map { it.nick }, recent)
        else if (buffer.kind == BufferKind.QUERY) nickSuggestions(value.text, listOf(buffer.name), recent)
        else emptyList()
    }
    val cmds = remember(value.text) { commandSuggestions(value.text) }

    fun send() {
        val t = value.text
        if (t.isBlank()) return
        onChange(TextFieldValue(""))
        buffer.net.sendInput(buffer, t)
    }

    Column(Modifier.background(cs.surfaceContainer)) {
        val chips = if (cmds.isNotEmpty()) cmds.map { "/$it" to { applyCommand(it) } } else suggestions.map { it to { applyNick(value.text, it) } }
        AnimatedVisibility(visible = chips.isNotEmpty()) {
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(chips) { (label, apply) ->
                    AssistChip(onClick = { val t = apply(); onChange(TextFieldValue(t, androidx.compose.ui.text.TextRange(t.length))) }, label = { Text(label) })
                }
            }
        }
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom) {
            TextField(
                value = value, onValueChange = onChange,
                modifier = Modifier.weight(1f),
                placeholder = {
                    Text(
                        when (buffer.kind) {
                            BufferKind.SERVER -> "Type a /command"
                            BufferKind.CHANNEL -> "Message ${buffer.name}"
                            BufferKind.QUERY -> "Message ${buffer.name}"
                        }
                    )
                },
                maxLines = 5,
                shape = RoundedCornerShape(26.dp),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                    focusedContainerColor = cs.surfaceContainerHighest, unfocusedContainerColor = cs.surfaceContainerHighest,
                ),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
            )
            Spacer(Modifier.width(8.dp))
            FilledIconButton(onClick = { send() }, enabled = value.text.isNotBlank(), modifier = Modifier.size(52.dp)) {
                Icon(Icons.AutoMirrored.Filled.Send, "Send")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MembersSheet(buffer: BufferState, onDismiss: () -> Unit, onNick: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    val groups = remember(buffer.members.size, q, buffer.members.toMap()) {
        groupMembers(buffer.members.values, buffer.net.knownPrefixChars, q)
    }
    val dark = isDark()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text("${buffer.members.size} members in ${buffer.name}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(q, { q = it }, singleLine = true, placeholder = { Text("Search") },
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))
            LazyColumn(Modifier.height(420.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                for ((p, list) in groups) {
                    item(key = "g$p") {
                        Text(
                            when (p) { "~" -> "Owners"; "&" -> "Admins"; "@" -> "Operators"; "%" -> "Half-ops"; "+" -> "Voiced"; "" -> "Members"; else -> p } + " · ${list.size}",
                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 14.dp, bottom = 4.dp),
                        )
                    }
                    items(list, key = { it.nick }) { m ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onNick(m.nick) }.padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(m.nick, 34.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(m.nick, color = nickColor(m.nick, dark), fontWeight = FontWeight.Medium)
                            if (m.prefixes.isNotEmpty()) {
                                Spacer(Modifier.width(8.dp))
                                Text(m.prefixes, color = MaterialTheme.colorScheme.outline, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NickSheet(nick: String, buffer: BufferState, onDismiss: () -> Unit, onMention: () -> Unit) {
    val net = buffer.net
    val clip = LocalClipboardManager.current
    val isMe = nick.equals(net.nick, true)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(nick, 44.dp); Spacer(Modifier.width(14.dp))
                Text(nick, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            @Composable fun Action(label: String, run: () -> Unit) {
                Text(label, Modifier.fillMaxWidth().clickable { run(); onDismiss() }.padding(horizontal = 20.dp, vertical = 14.dp),
                    style = MaterialTheme.typography.bodyLarge)
            }
            Action("Mention in message") { onMention() }
            if (!isMe) Action("Send private message") { net.runCommand(buffer, "query $nick", false) }
            Action("Whois") { net.runCommand(buffer, "whois $nick", false) }
            Action("Copy nickname") { clip.setText(AnnotatedString(nick)) }
            if (!isMe) {
                if (net.isIgnoredNick(nick)) Action("Stop ignoring") { net.unignore(nick) }
                else Action("Ignore") { net.ignore(nick) }
            }
            if (buffer.kind == BufferKind.CHANNEL && !isMe && buffer.isOp(net.nick)) {
                val target = buffer.members[nick.lowercase()]
                val isOpped = target?.prefixes?.contains('@') == true
                val isVoiced = target?.prefixes?.contains('+') == true
                Action(if (isOpped) "Remove operator" else "Give operator") { net.runCommand(buffer, (if (isOpped) "deop " else "op ") + nick, false) }
                Action(if (isVoiced) "Remove voice" else "Give voice") { net.runCommand(buffer, (if (isVoiced) "devoice " else "voice ") + nick, false) }
                Action("Ban") { net.runCommand(buffer, "ban $nick!*@*", false) }
            }
            if (buffer.kind == BufferKind.CHANNEL && !isMe) {
                Action("Kick") { net.runCommand(buffer, "kick $nick", false) }
            }
        }
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit) {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TextField(
        value, onChange, singleLine = true, placeholder = { Text("Search messages") },
        modifier = Modifier.fillMaxWidth().androidx_focus(focus),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

private fun Modifier.androidx_focus(r: androidx.compose.ui.focus.FocusRequester) = this.focusRequester(r)

@Composable
private fun SearchResults(buffer: BufferState, query: String, modifier: Modifier, onPick: (ChatMessage) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val s = buffer.net.repo.settings
    val results by produceState(emptyList<ChatMessage>(), buffer, query) {
        value = if (query.isBlank()) emptyList() else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            kotlinx.coroutines.delay(150) // debounce typing
            val h = buffer.net.repo.history
            if (buffer.kind == BufferKind.SERVER || h == null) app.myirc.irc.searchMessages(buffer.messages.toList(), query)
            else h.search(buffer.net.config.id, buffer.name, query)
        }
    }
    val zone = remember { ZoneId.systemDefault() }
    val fmt = remember(s.use24h) { DateTimeFormatter.ofPattern(if (s.use24h) "MMM d, HH:mm" else "MMM d, h:mm a").withZone(zone) }
    Box(modifier) {
        when {
            query.isBlank() -> Text("Type to search this conversation", Modifier.align(Alignment.Center), color = cs.onSurfaceVariant)
            results.isEmpty() -> Text("No matches", Modifier.align(Alignment.Center), color = cs.onSurfaceVariant)
            else -> LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                items(results, key = { it.id }) { m ->
                    val plain = stripFormatting(m.text)
                    val body = remember(m.id, query) {
                        buildAnnotatedString {
                            append(plain)
                            for (r in app.myirc.irc.matchRanges(plain, query))
                                addStyle(SpanStyle(background = cs.tertiaryContainer, color = cs.onTertiaryContainer, fontWeight = FontWeight.Bold), r.first, r.last + 1)
                        }
                    }
                    Column(Modifier.fillMaxWidth().clickable { onPick(m) }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Row {
                            Text(m.sender ?: "", fontWeight = FontWeight.Bold, color = nickColor(m.sender ?: "", isDark()))
                            Spacer(Modifier.width(8.dp))
                            Text(fmt.format(Instant.ofEpochMilli(m.time)), style = MaterialTheme.typography.labelSmall, color = cs.outline,
                                modifier = Modifier.align(Alignment.Bottom))
                        }
                        Text(body, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WhoisSheet(w: app.myirc.irc.WhoisInfo, net: NetworkState, buffer: BufferState, onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val clip = LocalClipboardManager.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(w.nick, 52.dp); Spacer(Modifier.width(14.dp))
                Column {
                    Text(w.nick, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (w.realName.isNotBlank()) Text(w.realName, color = cs.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(12.dp))
            fun row(label: String, value: String?) = value?.takeIf { it.isNotBlank() }
            @Composable fun Row2(label: String, value: String?) {
                if (value.isNullOrBlank()) return
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(label, Modifier.width(96.dp), style = MaterialTheme.typography.labelLarge, color = cs.primary)
                    Text(value, Modifier.weight(1f))
                }
            }
            Row2("Host", "${w.user}@${w.host}")
            Row2("Server", w.server)
            Row2("Account", w.account)
            Row2("Idle", w.idleSeconds?.let { formatIdle(it) })
            Row2("Signed on", w.signon?.let { java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it * 1000)) })
            Row2("Away", w.away)
            Row2("Channels", w.channels.joinToString("  "))
            val flags = listOfNotNull(if (w.secure) "Secure connection" else null, if (w.operator) "IRC operator" else null).joinToString(" · ")
            Row2("Status", flags)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { onDismiss(); net.runCommand(buffer, "query ${w.nick}", false) }) { Text("Message") }
                TextButton(onClick = { clip.setText(AnnotatedString("${w.nick}!${w.user}@${w.host}")) }) { Text("Copy mask") }
            }
        }
    }
}

private fun formatIdle(sec: Long): String {
    val d = sec / 86400; val h = sec % 86400 / 3600; val m = sec % 3600 / 60; val s = sec % 60
    return buildString { if (d > 0) append("${d}d "); if (h > 0) append("${h}h "); if (m > 0) append("${m}m "); append("${s}s") }
}

@Composable
private fun LinkCard(url: String) {
    val cs = MaterialTheme.colorScheme
    val preview by produceState<app.myirc.irc.LinkPreview?>(null, url) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.myirc.irc.SharedLinkFetcher.fetch(url) }
    }
    val p = preview ?: return
    val image by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, p.image) {
        val u = p.image ?: return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val bytes = app.myirc.irc.SharedLinkFetcher.fetchImage(u) ?: return@withContext null
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            var sample = 1
            while (o.outWidth / sample > 1000) sample *= 2
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
                ?.asImageBitmap()
        }
    }
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    Column(
        Modifier.padding(top = 6.dp).fillMaxWidth(0.92f).clip(RoundedCornerShape(14.dp))
            .background(cs.surfaceContainerHigh).clickable { runCatching { uri.openUri(url) } },
    ) {
        image?.let {
            androidx.compose.foundation.Image(
                it, null, Modifier.fillMaxWidth().height(150.dp),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
        }
        Column(Modifier.padding(12.dp)) {
            Text(p.site, style = MaterialTheme.typography.labelSmall, color = cs.primary, maxLines = 1)
            Text(p.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            p.description?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ChannelSettingsSheet(buffer: BufferState, net: NetworkState, onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val op = buffer.isOp(net.nick)
    var topic by remember { mutableStateOf(stripFormatting(buffer.topic)) }
    var key by remember(buffer.chanKey) { mutableStateOf(buffer.chanKey ?: "") }
    var limit by remember(buffer.limit) { mutableStateOf(buffer.limit?.toString() ?: "") }
    var newBan by remember { mutableStateOf("") }
    val flags = listOf('n' to "No outside messages", 't' to "Only ops set topic", 'i' to "Invite only", 'm' to "Moderated", 's' to "Secret", 'p' to "Private")
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 20.dp), contentPadding = PaddingValues(bottom = 32.dp)) {
            item {
                Text(buffer.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (!op) Text("You need operator status to change most settings.", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                Text("Topic", style = MaterialTheme.typography.labelLarge, color = cs.primary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(topic, { topic = it }, Modifier.weight(1f), shape = RoundedCornerShape(14.dp), maxLines = 3)
                    TextButton(onClick = { net.runCommand(buffer, "topic $topic", false) }) { Text("Set") }
                }
                Spacer(Modifier.height(12.dp))
                Text("Modes", style = MaterialTheme.typography.labelLarge, color = cs.primary)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((f, label) in flags) FilterChip(
                        selected = f in buffer.modes, enabled = op,
                        onClick = { net.setChannelFlag(buffer, f, f !in buffer.modes) }, label = { Text("+$f  $label") },
                    )
                }
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(key, { key = it }, Modifier.weight(1f), label = { Text("Key") }, singleLine = true, enabled = op, shape = RoundedCornerShape(14.dp))
                    TextButton(enabled = op, onClick = { net.setChannelKey(buffer, key.ifBlank { null }) }) { Text(if (key.isBlank()) "Clear" else "Set") }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(limit, { limit = it.filter(Char::isDigit) }, Modifier.weight(1f), label = { Text("User limit") }, singleLine = true, enabled = op, shape = RoundedCornerShape(14.dp))
                    TextButton(enabled = op, onClick = { net.setChannelLimit(buffer, limit.toIntOrNull()) }) { Text(if (limit.isBlank()) "Clear" else "Set") }
                }
                Spacer(Modifier.height(16.dp))
                Text("Bans · ${buffer.bans.size}", style = MaterialTheme.typography.labelLarge, color = cs.primary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(newBan, { newBan = it }, Modifier.weight(1f), label = { Text("Add ban (nick!user@host)") }, singleLine = true, enabled = op, shape = RoundedCornerShape(14.dp))
                    TextButton(enabled = op && newBan.isNotBlank(), onClick = { net.runCommand(buffer, "ban $newBan", false); newBan = "" }) { Text("Ban") }
                }
            }
            items(buffer.bans, key = { "b" + it.mask }) { e -> MaskRow(e, op) { net.runCommand(buffer, "unban ${e.mask}", false) } }
            if (buffer.quiets.isNotEmpty()) {
                item { Text("Quiets · ${buffer.quiets.size}", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.labelLarge, color = cs.primary) }
                items(buffer.quiets, key = { "q" + it.mask }) { e -> MaskRow(e, op) { net.send("MODE ${buffer.name} -q ${e.mask}") } }
            }
        }
    }
}

@Composable
private fun MaskRow(e: app.myirc.irc.BanEntry, canRemove: Boolean, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(e.mask, fontWeight = FontWeight.Medium)
            val when_ = if (e.time > 0) java.text.DateFormat.getDateInstance().format(java.util.Date(e.time * 1000)) else ""
            Text("by ${e.setBy} $when_".trim(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (canRemove) IconButton(onClick = onRemove) { Icon(Icons.Default.Close, "Remove") }
    }
}
