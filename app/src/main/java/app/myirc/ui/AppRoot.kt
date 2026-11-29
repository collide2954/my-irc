package app.myirc.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.myirc.IrcRepo
import kotlinx.coroutines.launch

@Composable
fun AppRoot(repo: IrcRepo) {
    var screen by rememberSaveable { mutableStateOf("main") }
    LaunchedEffect(repo.pendingDeepLink) { if (repo.pendingDeepLink != null) screen = "edit:new" }
    BackHandler(enabled = screen != "main") { screen = "main" }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Crossfade(targetState = screen, label = "screen") { s ->
            when {
                s == "settings" -> SettingsScreen(repo) { screen = "main" }
                s.startsWith("edit:") -> NetworkEditorScreen(repo, s.removePrefix("edit:")) { screen = "main" }
                s.startsWith("list:") -> ChannelListScreen(repo, s.removePrefix("list:")) { screen = "main" }
                else -> MainScreen(repo) { screen = it }
            }
        }
    }
}

@Composable
private fun MainScreen(repo: IrcRepo, nav: (String) -> Unit) {
    // Make sure something is selected once networks exist.
    val active = repo.activeBuffer()
    LaunchedEffect(repo.networks.size, active) {
        if (active == null) repo.networks.firstOrNull()?.let { repo.select(it.server) }
    }
    val scope = rememberCoroutineScope()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                Surface(Modifier.width(310.dp).fillMaxHeight(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    DrawerContent(repo, nav) { }
                }
                HorizontalDivider(Modifier.fillMaxHeight().width(1.dp))
                Box(Modifier.weight(1f)) { ChatPane(repo, nav, null) }
            }
        } else {
            val drawer = rememberDrawerState(DrawerValue.Closed)
            BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
            ModalNavigationDrawer(
                drawerState = drawer,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.width(320.dp),
                    ) {
                        DrawerContent(repo, nav) { scope.launch { drawer.close() } }
                    }
                },
            ) {
                ChatPane(repo, nav) { scope.launch { drawer.open() } }
            }
        }
    }
}
