package dev.valentin.replaytv.ui

import dev.valentin.replaytv.ReplayTvApp
import dev.valentin.replaytv.model.CatalogItem
import dev.valentin.replaytv.model.CatalogRow
import dev.valentin.replaytv.model.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Recherche dans toutes les chaînes, commune aux versions TV et smartphone : chaque source est
 * interrogée en parallèle (moteur de recherche de la chaîne, ou liste préchargée pour M6+) et ses
 * résultats sont publiés dans [ScreenMemory.searchResults] dès qu'ils arrivent.
 */
object GlobalSearch {
    val SOURCES = listOf(Source.TF1, Source.FRANCE_TV, Source.M6, Source.ARTE)
    const val MIN_QUERY_LENGTH = 2

    /** Lance la recherche de [text], sauf si c'est déjà celle affichée et qu'aucune lecture n'a eu lieu depuis. */
    suspend fun run(app: ReplayTvApp, text: String, memory: ScreenMemory) {
        if (text == memory.searchedQuery && !memory.needsReload) return
        memory.needsReload = false
        memory.searchedQuery = text
        if (text.length < MIN_QUERY_LENGTH) {
            memory.searchResults = emptyMap()
            return
        }
        memory.searchResults = SOURCES.associateWith { LoadState.Loading }
        coroutineScope {
            SOURCES.forEach { source ->
                launch {
                    // Hors du fil principal : réponses à analyser, et pour TF1+ parfois la découverte
                    // des requêtes du site, qui bloquait l'application.
                    val result = runCatching { withContext(Dispatchers.Default) { app.catalog.search(source, text) } }.fold(
                        onSuccess = { LoadState.Loaded(it) },
                        onFailure = { LoadState.Error(it.message ?: it.toString()) },
                    )
                    memory.searchResults = memory.searchResults + (source to result)
                }
            }
        }
    }

    /** Une rangée par source qui a des résultats, dans l'ordre de [SOURCES]. */
    fun rows(results: Map<Source, LoadState<List<CatalogItem>>>): List<CatalogRow> = SOURCES.mapNotNull { source ->
        val items = (results[source] as? LoadState.Loaded)?.value?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        CatalogRow("${source.label} · ${countLabel(items.size)}", items)
    }

    fun countLabel(count: Int): String = if (count == 1) "1 résultat" else "$count résultats"

    /** Sources encore en cours, en échec ou sans résultat ; null quand il n'y a rien à signaler. */
    fun statusLine(results: Map<Source, LoadState<List<CatalogItem>>>): String? {
        if (results.isEmpty()) return null
        val loading = SOURCES.filter { results[it] is LoadState.Loading }.map { it.label }
        val failed = SOURCES.filter { results[it] is LoadState.Error }.map { it.label }
        val empty = SOURCES.filter { (results[it] as? LoadState.Loaded)?.value?.isEmpty() == true }.map { it.label }
        val parts = buildList {
            if (loading.isNotEmpty()) add("Recherche en cours : ${loading.joinToString()}")
            if (failed.isNotEmpty()) add("Indisponible : ${failed.joinToString()}")
            if (empty.isNotEmpty()) add("Aucun résultat : ${empty.joinToString()}")
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }
}
