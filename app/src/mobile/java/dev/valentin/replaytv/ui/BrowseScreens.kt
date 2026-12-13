package dev.valentin.replaytv.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.valentin.replaytv.ReplayTvApp
import dev.valentin.replaytv.model.CatalogItem
import dev.valentin.replaytv.model.CatalogRow
import dev.valentin.replaytv.model.Channel
import dev.valentin.replaytv.model.searchKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.withContext

/** Rubrique d'une chaîne ou d'un thème : rangées de cartes. */
@Composable
fun BrowseScreen(key: Any, load: suspend () -> List<CatalogRow>, onOpen: (CatalogItem) -> Unit, memory: ScreenMemory) {
    LaunchedEffect(key) { memory.loadRows(load) }
    LoadedRows(memory, empty = "Rien à afficher ici.") { CardRows(it, onOpen, memory) }
}

/**
 * Collection d'épisodes : une liste verticale, plus lisible qu'une rangée sur un écran étroit,
 * avec le titre de chaque rubrique (saison, partie…) au-dessus de ses épisodes.
 */
@Composable
fun CollectionScreen(key: Any, load: suspend () -> List<CatalogRow>, onOpen: (CatalogItem) -> Unit, memory: ScreenMemory) {
    LaunchedEffect(key) { memory.loadRows(load) }
    LoadedRows(memory, empty = "Aucun épisode disponible.") { rows ->
        LazyColumn(state = memory.column, contentPadding = PaddingValues(bottom = 24.dp), modifier = Modifier.fillMaxSize()) {
            rows.forEachIndexed { index, row ->
                if (rows.size > 1 || row.title.isNotBlank()) {
                    item(key = "title-$index") {
                        Text(
                            row.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = ScreenPadding, end = ScreenPadding, top = if (index == 0) 4.dp else 16.dp, bottom = 4.dp),
                        )
                    }
                }
                items(row.items, key = { "$index-${it.url}" }) { item -> ItemListRow(item, onOpen) }
            }
        }
    }
}

/**
 * Les replays d'une chaîne : rangées par rubrique, et un champ qui filtre les programmes chargés
 * (correspondance « contient », sans tenir compte des accents).
 */
@OptIn(FlowPreview::class)
@Composable
fun ChannelScreen(channel: Channel, load: suspend () -> List<CatalogRow>, onOpen: (CatalogItem) -> Unit, memory: ScreenMemory) {
    var query by memory::query
    var results by remember(channel) { mutableStateOf<List<CatalogItem>?>(null) }

    LaunchedEffect(channel) { memory.loadRows(load) }

    val rows = (memory.rows as? LoadState.Loaded)?.value
    val index = remember(rows) {
        rows.orEmpty().flatMap { it.items }.distinctBy { it.url }.map { it to "${it.title} ${it.subtitle.orEmpty()}".searchKey() }
    }
    LaunchedEffect(index) {
        snapshotFlow { query.trim().searchKey() }
            .distinctUntilChanged()
            .debounce(150)
            .collectLatest { key ->
                results = if (key.isEmpty()) null else withContext(Dispatchers.Default) { index.filter { key in it.second }.map { it.first } }
            }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SearchField(query, { query = it }, placeholder = "Filtrer les programmes de ${channel.label}")
        LoadedRows(memory, empty = "Aucun programme en replay.") { loaded ->
            val matches = results
            when {
                query.isBlank() -> CardRows(loaded, onOpen, memory)
                matches == null -> Message("Recherche…")
                matches.isEmpty() -> Message("Aucun programme ne contient « ${query.trim()} ».")
                else -> CardGrid(matches, onOpen, memory.grid)
            }
        }
    }
}

/**
 * Recherche dans toutes les chaînes ; elle part après une courte pause dans la saisie, ou tout de
 * suite avec la touche Rechercher du clavier.
 */
@OptIn(FlowPreview::class)
@Composable
fun SearchScreen(app: ReplayTvApp, onOpen: (CatalogItem) -> Unit, memory: ScreenMemory) {
    var query by memory::query
    val submitted = remember { MutableSharedFlow<String>(extraBufferCapacity = 1) }
    val focus = remember { FocusRequester() }

    // Première visite : le clavier s'ouvre directement dans le champ.
    LaunchedEffect(Unit) {
        if (memory.searchedQuery == null) runCatching { focus.requestFocus() }
    }

    LaunchedEffect(Unit) {
        merge(snapshotFlow { query.trim() }.debounce(SEARCH_DEBOUNCE_MS), submitted)
            .distinctUntilChanged()
            .collectLatest { text -> GlobalSearch.run(app, text, memory) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SearchField(
            query,
            { query = it },
            placeholder = "Programme, série, émission…",
            onSearch = { submitted.tryEmit(query.trim()) },
            modifier = Modifier.focusRequester(focus),
        )
        val results = memory.searchResults
        val status = GlobalSearch.statusLine(results)
        when {
            query.trim().length < GlobalSearch.MIN_QUERY_LENGTH ->
                Message("Tapez au moins ${GlobalSearch.MIN_QUERY_LENGTH} lettres : la recherche porte sur TF1+, France TV, M6+ et Arte.")
            status != null -> Message(status)
        }
        val rows = GlobalSearch.rows(results)
        if (rows.isNotEmpty()) CardRows(rows, onOpen, memory)
    }
}

private const val SEARCH_DEBOUNCE_MS = 700L

@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: () -> Unit = {},
) {
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) { Icon(Icons.Filled.Clear, contentDescription = "Effacer") }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
            onSearch()
            focusManager.clearFocus()
        }),
        modifier = modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 8.dp),
    )
}
