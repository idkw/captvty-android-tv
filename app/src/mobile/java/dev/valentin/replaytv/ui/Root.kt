package dev.valentin.replaytv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valentin.replaytv.ReplayTvApp
import dev.valentin.replaytv.drm.DrmStream
import dev.valentin.replaytv.model.CatalogItem
import dev.valentin.replaytv.player.PlayerActivity

/** Menu « Plus » du smartphone : téléchargements, thèmes, comptes, version. */
data object MoreMenu : Screen

/** Onglets de la barre du bas ; chacun garde sa propre pile d'écrans. */
private enum class Tab(val label: String, val root: Screen, val icon: ImageVector) {
    CHANNELS("Chaînes", Screen.Home, Icons.Filled.Home),
    SEARCH("Recherche", Screen.Search, Icons.Filled.Search),
    IN_PROGRESS("En cours", Screen.InProgress, Icons.Filled.PlayArrow),
    FAVORITES("Favoris", Screen.Favorites, Icons.Filled.Favorite),
    MORE("Plus", MoreMenu, Icons.Filled.Menu),
}

/** Un écran ouvert, avec son état (rangées chargées, défilement), oublié quand l'écran est fermé. */
private class Entry(val screen: Screen) {
    val memory = ScreenMemory()
}

/**
 * Navigation du smartphone : une barre d'onglets en bas, et une pile d'écrans par onglet. Retour
 * ferme l'écran du dessus, puis revient à l'onglet Chaînes, puis quitte l'application.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReplayTvRoot(app: ReplayTvApp) {
    val stacks = remember { Tab.entries.associateWith { mutableStateListOf(Entry(it.root)) } }
    var tab by remember { mutableStateOf(Tab.CHANNELS) }
    val stack: SnapshotStateList<Entry> = stacks.getValue(tab)
    val current = stack.last()
    val context = LocalContext.current

    fun push(screen: Screen) {
        stack.add(Entry(screen))
    }

    fun pop() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    BackHandler(enabled = stack.size > 1 || tab != Tab.CHANNELS) {
        if (stack.size > 1) pop() else tab = Tab.CHANNELS
    }

    fun open(item: CatalogItem, from: CatalogItem.Collection?) = when (item) {
        is CatalogItem.Video -> push(Screen.Detail(item, collection = from))
        is CatalogItem.Collection -> push(Screen.Collection(item))
    }

    // Épisode choisi sur l'écran de fin du lecteur : sa fiche remplace celle de l'épisode terminé
    // et la lecture démarre seule.
    val choice by app.upNext.choice.collectAsStateWithLifecycle()
    LaunchedEffect(choice) {
        val next = choice ?: return@LaunchedEffect
        app.upNext.consumeChoice()
        if (stack.last().screen is Screen.Detail) pop()
        push(Screen.Detail(next.video, autoplay = true, collection = next.collection))
    }

    val watched by app.watched.urls.collectAsStateWithLifecycle()
    val favorites by app.library.favorites.collectAsStateWithLifecycle()

    // Une lecture peut durer : au retour, les listes se rechargent, au cas où la chaîne aurait
    // publié un épisode entre-temps.
    fun markAllForReload() = stacks.values.forEach { entries -> entries.forEach { it.memory.needsReload = true } }

    fun play(uri: String, title: String, resumeKey: String) {
        markAllForReload()
        context.startActivity(PlayerActivity.intent(context, uri, title, resumeKey))
    }

    fun playDrm(stream: DrmStream, title: String, resumeKey: String) {
        markAllForReload()
        context.startActivity(PlayerActivity.intent(context, stream, title, resumeKey))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titleOf(current.screen), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (stack.size > 1) {
                        IconButton(onClick = ::pop) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") }
                    }
                },
                actions = {
                    when (val screen = current.screen) {
                        is Screen.Collection -> {
                            val favorite = favorites.any { it.url == screen.item.url }
                            IconButton(onClick = { app.library.toggleFavorite(screen.item) }) {
                                Icon(
                                    if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                    contentDescription = if (favorite) "Retirer des favoris" else "Ajouter aux favoris",
                                )
                            }
                        }
                        Screen.Home -> IconButton(onClick = { tab = Tab.SEARCH }) {
                            Icon(Icons.Filled.Search, contentDescription = "Rechercher")
                        }
                        else -> Unit
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = item == tab,
                        onClick = {
                            // Toucher l'onglet déjà ouvert revient à sa racine.
                            if (item == tab) stacks.getValue(item).let { while (it.size > 1) it.removeAt(it.lastIndex) }
                            tab = item
                        },
                        icon = { Icon(item.icon, contentDescription = null) },
                        label = { Text(item.label, maxLines = 1) },
                    )
                }
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            CompositionLocalProvider(LocalWatchedUrls provides watched) {
                // Un état neuf par écran ouvert : deux fiches successives ne partagent rien.
                key(current) {
                    Screens(app, current.screen, current.memory, ::push, ::open, ::play, ::playDrm)
                }
            }
        }
    }
    UpdateDialog(app.updates)
    YtDlpRejectedDialog(app.ytDlp)
}

private fun titleOf(screen: Screen): String = when (screen) {
    Screen.Home -> "Replay TV"
    is Screen.ChannelReplays -> screen.channel.label
    Screen.Themes -> "Par thème"
    Screen.Search -> "Rechercher"
    is Screen.Browse -> "${screen.section.source.label} · ${screen.section.label}"
    is Screen.Collection -> screen.item.title
    is Screen.Detail -> screen.video.source.label
    Screen.Favorites -> "Favoris"
    Screen.InProgress -> "En cours"
    Screen.Downloads -> "Téléchargements"
    Screen.Accounts -> "Comptes"
    MoreMenu -> "Plus"
}

@Composable
private fun Screens(
    app: ReplayTvApp,
    current: Screen,
    memory: ScreenMemory,
    push: (Screen) -> Unit,
    open: (CatalogItem, CatalogItem.Collection?) -> Unit,
    play: (String, String, String) -> Unit,
    playDrm: (DrmStream, String, String) -> Unit,
) {
    when (current) {
        Screen.Home -> HomeScreen(onChannel = { push(Screen.ChannelReplays(it)) })

        is Screen.ChannelReplays -> ChannelScreen(
            channel = current.channel,
            load = { app.catalog.channel(current.channel) },
            onOpen = { open(it, null) },
            memory = memory,
        )

        Screen.Themes -> ThemesScreen(onSection = { push(Screen.Browse(it)) })

        Screen.Search -> SearchScreen(app = app, onOpen = { open(it, null) }, memory = memory)

        is Screen.Browse -> BrowseScreen(
            key = current.section,
            load = { app.catalog.section(current.section) },
            onOpen = { open(it, null) },
            memory = memory,
        )

        is Screen.Collection -> CollectionScreen(
            key = current.item,
            load = { app.catalog.collection(current.item) },
            onOpen = { open(it, current.item) },
            memory = memory,
        )

        Screen.Favorites -> FavoritesScreen(app = app, onOpen = { open(it, null) }, memory = memory)

        Screen.InProgress -> InProgressScreen(app = app, onResume = { push(Screen.Detail(it.video, autoplay = true, collection = it.collection)) })

        is Screen.Detail ->
            if (current.video.source.drm) {
                DrmDetailScreen(app = app, video = current.video, collection = current.collection, onPlay = playDrm, onAccounts = { push(Screen.Accounts) }, autoplay = current.autoplay)
            } else {
                DetailScreen(app = app, video = current.video, collection = current.collection, onPlay = play, autoplay = current.autoplay)
            }

        Screen.Downloads -> DownloadsScreen(app = app, onPlay = play)

        Screen.Accounts -> AccountsScreen(app = app)

        MoreMenu -> MoreScreen(
            app = app,
            onThemes = { push(Screen.Themes) },
            onDownloads = { push(Screen.Downloads) },
            onAccounts = { push(Screen.Accounts) },
        )
    }
}
