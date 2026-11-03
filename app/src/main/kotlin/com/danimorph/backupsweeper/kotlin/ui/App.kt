package com.danimorph.backupsweeper.kotlin.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.danimorph.backupsweeper.kotlin.ui.theme.BackupSweeperTheme
import com.danimorph.backupsweeper.kotlin.ui.widgets.AppTones
import com.danimorph.backupsweeper.kotlin.ui.widgets.AppTones.bar
import com.danimorph.backupsweeper.kotlin.ui.widgets.AppTones.page

/**
 * Push/pop navigation mirroring Flutter's `Navigator.push` /
 * `pop(context, result)`: screens are pushed as composable lambdas, stay
 * composed while covered (state preserved, like kept routes), and communicate
 * results back through callbacks captured at push time.
 */
class AppNavigator {
    val stack: SnapshotStateList<@Composable () -> Unit> = mutableStateListOf()

    fun push(content: @Composable () -> Unit) {
        stack.add(content)
    }

    fun pop() {
        if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
    }
}

@Composable
fun BackupSweeperApp() {
    val navigator = remember { AppNavigator() }
    val historyVersion = remember { mutableIntStateOf(0) }
    val rulesVersion = remember { mutableIntStateOf(0) }

    // Pushed screens pop on system back; with an empty stack the activity
    // finishes (same as Flutter's default route behavior).
    BackHandler(enabled = navigator.stack.isNotEmpty()) { navigator.pop() }

    BackupSweeperTheme {
        Box(modifier = Modifier.fillMaxSize()) {
            RootScreen(historyVersion = historyVersion, rulesVersion = rulesVersion, navigator = navigator)
            navigator.stack.forEachIndexed { index, content ->
                key(index) {
                    KeepAlive(visible = index == navigator.stack.lastIndex) {
                        content()
                    }
                }
            }
        }
    }
}

/** Root shell with bottom navigation between the Rules and History tabs. */
@Composable
private fun RootScreen(
    historyVersion: MutableIntState,
    rulesVersion: MutableIntState,
    navigator: AppNavigator,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.page,
        bottomBar = {
            NavigationBar(
                // Distinct tonal plane, a step above the content cards.
                containerColor = MaterialTheme.colorScheme.bar,
            ) {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = {
                        Icon(
                            if (tab == 0) Icons.Rounded.CleaningServices else Icons.Outlined.CleaningServices,
                            contentDescription = null,
                        )
                    },
                    label = { Text("Rules") },
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = {
                        Icon(
                            if (tab == 1) Icons.Filled.History else Icons.Rounded.History,
                            contentDescription = null,
                        )
                    },
                    label = { Text("History") },
                )
            }
        },
    ) { padding ->
        // The tabs must respect the scaffold's padding — otherwise they draw
        // behind the bottom NavigationBar and the FAB docks underneath it.
        Box(Modifier.fillMaxSize().padding(padding)) {
            // Both tabs stay composed (IndexedStack analog) so their state
            // survives tab switches.
            KeepAlive(visible = tab == 0) {
                HomeScreen(
                    navigator = navigator,
                    onHistoryChanged = { historyVersion.intValue++ },
                    rulesVersion = rulesVersion,
                )
            }
            KeepAlive(visible = tab == 1) {
                HistoryScreen(historyVersion = historyVersion)
            }
        }
    }
}

/**
 * Keeps [content] composed while hidden (mirroring Flutter's IndexedStack and
 * route stack): the hidden content is laid out 1px and moved far off-screen so
 * it preserves state without drawing or receiving touches.
 */
@Composable
fun KeepAlive(visible: Boolean, content: @Composable () -> Unit) {
    Box(
        if (visible) {
            Modifier.fillMaxSize()
        } else {
            Modifier.size(1.dp).absoluteOffset(x = (-10000).dp)
        }
    ) {
        content()
    }
}

/** Runs [block] every time the lifecycle reaches ON_RESUME — the port of the
 * WidgetsBindingObserver used to re-check storage access after the user
 * returns from the system settings page. */
@Composable
fun OnResumeEffect(key: Any? = Unit, block: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, key) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) block()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}
