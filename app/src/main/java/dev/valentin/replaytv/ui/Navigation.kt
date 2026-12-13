package dev.valentin.replaytv.ui

import androidx.compose.runtime.compositionLocalOf
import dev.valentin.replaytv.model.CatalogItem
import dev.valentin.replaytv.model.Channel
import dev.valentin.replaytv.model.Section

/** Écrans de l'application, communs aux versions TV et smartphone ; chacune les dessine à sa façon. */
sealed interface Screen {
    data object Home : Screen
    data class ChannelReplays(val channel: Channel) : Screen
    data object Themes : Screen
    data object Search : Screen
    data class Browse(val section: Section) : Screen
    data class Collection(val item: CatalogItem.Collection) : Screen
    /** [collection] : la collection d'où vient la vidéo, pour proposer les épisodes suivants en fin de lecture. */
    data class Detail(val video: CatalogItem.Video, val autoplay: Boolean = false, val collection: CatalogItem.Collection? = null) : Screen
    data object Favorites : Screen
    data object InProgress : Screen
    data object Downloads : Screen
    data object Accounts : Screen
}

sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>
    data class Loaded<T>(val value: T) : LoadState<T>
    data class Error(val message: String) : LoadState<Nothing>
}

/** URL des vidéos vues jusqu'au bout, fournies par l'écran racine : les cartes y lisent leur coche. */
val LocalWatchedUrls = compositionLocalOf<Set<String>> { emptySet() }
