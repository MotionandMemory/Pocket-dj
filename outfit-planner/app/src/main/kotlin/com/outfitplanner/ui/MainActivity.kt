package com.outfitplanner.ui

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.outfitplanner.OutfitApp
import com.outfitplanner.R
import com.outfitplanner.core.AppState
import com.outfitplanner.core.undo
import com.outfitplanner.outfits
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

const val EXTRA_ITEM = "item"

class MainActivity : ComponentActivity() {
    private var openItem by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT), SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT))
        if (savedInstanceState == null) openItem = intent.getStringExtra(EXTRA_ITEM)
        setContent { OutfitTheme { OutfitsUi(openItem) { openItem = null } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openItem = intent.getStringExtra(EXTRA_ITEM)
    }
}

/** What screens may do: change the wardrobe and show a short message. */
class Doing(private val app: OutfitApp, private val scope: CoroutineScope, private val messages: SnackbarHostState) {
    /** With a [message], also offers Undo. */
    fun change(message: String? = null, edit: (AppState) -> AppState) {
        scope.launch {
            app.change(edit)
            if (message == null) return@launch
            messages.currentSnackbarData?.dismiss()
            val answer = messages.showSnackbar(message, "Undo", duration = SnackbarDuration.Long)
            if (answer == SnackbarResult.ActionPerformed) app.change { it.undo() }
        }
    }

    fun say(message: String) {
        scope.launch { messages.showSnackbar(message) }
    }
}

enum class Tab(val label: String, val icon: Int) {
    Today("Today", R.drawable.ic_today),
    Closet("Closet", R.drawable.ic_hanger),
    Dirty("Dirty pile", R.drawable.ic_basket),
    Favorites("Favorites", R.drawable.ic_heart),
}

private const val NEW = "new"
private const val SETTINGS = "settings"
private const val EDIT = "edit:"

@Composable
fun OutfitsUi(openItem: String? = null, startTab: Tab = Tab.Today, onOpened: () -> Unit = {}) {
    val app = LocalContext.current.outfits
    val state by app.repository.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val messages = remember { SnackbarHostState() }
    val does = remember { Doing(app, scope, messages) }
    var tab by rememberSaveable { mutableStateOf(startTab) }
    // The page over the tabs, if any.
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    var visit by rememberSaveable { mutableIntStateOf(0) }
    fun go(to: String) { visit++; page = to }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { scope.launch { app.updatePlace(); app.prepareToday() } }
    LaunchedEffect(openItem) { if (openItem != null) { tab = Tab.Today; page = null } }
    BackHandler(page != null || tab != Tab.Today) { if (page != null) page = null else tab = Tab.Today }

    Scaffold(
        topBar = {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (page != null) IconButton({ page = null }) { Icon(painterResource(R.drawable.ic_back), "Back") }
                Spacer(Modifier.weight(1f))
                if (page == null) IconButton({ page = SETTINGS }) { Icon(painterResource(R.drawable.ic_settings), "Settings") }
            }
        },
        bottomBar = {
            if (page == null) NavigationBar(containerColor = androidx.compose.ui.graphics.Color.White) {
                Tab.entries.forEach {
                    NavigationBarItem(tab == it, { tab = it }, { Icon(painterResource(it.icon), null) }, label = { Text(it.label) })
                }
            }
        },
        snackbarHost = { SnackbarHost(messages) },
    ) { edges ->
        Box(Modifier.padding(edges).consumeWindowInsets(edges).imePadding()) {
            val here = page
            when {
                here == SETTINGS -> SettingsScreen(does)
                here == NEW -> ItemScreen(null, visit) { page = null; tab = Tab.Closet }
                here != null -> ItemScreen(here.removePrefix(EDIT), visit) { page = null }
                tab == Tab.Today -> TodayScreen(state, does, openItem, onOpened, { go(EDIT + it) }, { go(NEW) })
                tab == Tab.Closet -> ClosetScreen(state, { go(EDIT + it) }, { go(NEW) })
                tab == Tab.Dirty -> DirtyScreen(state, does)
                else -> FavoritesScreen(state, does) { tab = Tab.Today }
            }
        }
    }
}
