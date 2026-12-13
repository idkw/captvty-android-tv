package dev.valentin.replaytv.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valentin.replaytv.ReplayTvApp
import dev.valentin.replaytv.library.InProgress
import dev.valentin.replaytv.library.Library
import dev.valentin.replaytv.model.CatalogItem
import dev.valentin.replaytv.player.PlaybackPositions
import dev.valentin.replaytv.player.formatClock

/** Collections marquées d'un cœur, de la plus récemment ajoutée à la plus ancienne. */
@Composable
fun FavoritesScreen(app: ReplayTvApp, onOpen: (CatalogItem) -> Unit, memory: ScreenMemory) {
    val favorites by app.library.favorites.collectAsStateWithLifecycle()
    val items = remember(favorites) { favorites.mapNotNull { it.toCollection() } }
    if (items.isEmpty()) {
        Message("Aucun favori. Dans une collection d'épisodes, le cœur en haut à droite l'ajoute ici.")
    } else {
        CardGrid(items, onOpen, memory.grid)
    }
}

/**
 * Vidéos commencées et pas terminées, de la plus récemment regardée à la plus ancienne. Un appui
 * propose de reprendre la lecture, de recommencer ou de retirer la vidéo de la liste.
 */
@Composable
fun InProgressScreen(app: ReplayTvApp, onResume: (InProgress) -> Unit) {
    val context = LocalContext.current
    val positions = remember { PlaybackPositions(context) }
    var entries by remember { mutableStateOf(emptyList<InProgress>()) }
    var selected by remember { mutableStateOf<InProgress?>(null) }

    fun reload() {
        entries = Library.inProgress(app.library.played(), positions::get, positions::updatedAt)
    }

    // Relu à chaque retour à l'écran : la lecture a pu avancer ou se terminer entre-temps.
    LifecycleResumeEffect(Unit) {
        reload()
        onPauseOrDispose { }
    }

    if (entries.isEmpty()) {
        Message("Aucune vidéo en cours. Une vidéo commencée et pas terminée apparaît ici.")
    } else {
        LazyColumn(contentPadding = PaddingValues(vertical = 8.dp), modifier = Modifier.fillMaxSize()) {
            items(entries, key = { it.video.url }) { entry ->
                val total = entry.video.durationSeconds?.let { " / " + formatClock(it * 1000L) }.orEmpty()
                ItemListRow(
                    entry.video,
                    onOpen = { selected = entry },
                    info = "${entry.video.source.label} · reprise à ${formatClock(entry.positionMs)}$total",
                )
            }
        }
    }

    selected?.let { entry ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(entry.video.title) },
            text = { Text("${entry.video.source.label} · arrêté à ${formatClock(entry.positionMs)}") },
            confirmButton = {
                // Boutons empilés : quatre choix ne tiennent pas sur une ligne.
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = {
                        selected = null
                        onResume(entry)
                    }) { Text("Reprendre la lecture") }
                    TextButton(onClick = {
                        positions.clear(entry.video.url)
                        selected = null
                        onResume(entry)
                    }) { Text("Recommencer") }
                    TextButton(onClick = {
                        positions.clear(entry.video.url)
                        app.library.forgetPlayed(entry.video.url)
                        selected = null
                        reload()
                    }) { Text("Retirer de « En cours »") }
                    TextButton(onClick = { selected = null }) { Text("Annuler") }
                }
            },
        )
    }
}
