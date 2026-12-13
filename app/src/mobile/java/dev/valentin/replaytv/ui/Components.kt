package dev.valentin.replaytv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.valentin.replaytv.model.CatalogItem
import dev.valentin.replaytv.model.CatalogRow
import dev.valentin.replaytv.model.formatDuration

/** Marge latérale des écrans. */
val ScreenPadding = 16.dp

@Composable
fun Message(text: String, error: Boolean = false, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = ScreenPadding, vertical = 8.dp),
    )
}

@Composable
fun LoadingMessage(text: String) {
    Column {
        Message(text)
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenPadding))
    }
}

/** Charge les rangées de [memory] et les affiche, ou l'état du chargement. */
@Composable
fun LoadedRows(memory: ScreenMemory, empty: String, content: @Composable (List<CatalogRow>) -> Unit) {
    when (val s = memory.rows) {
        LoadState.Loading -> LoadingMessage("Chargement…")
        is LoadState.Error -> Message("Erreur : ${s.message}", error = true)
        is LoadState.Loaded -> if (s.value.isEmpty()) Message(empty) else content(s.value)
    }
}

/**
 * Rangées de cartes qui défilent à l'horizontale, une par rubrique. Le défilement de chaque rangée
 * est gardé dans [memory] : au retour d'une fiche, l'écran revient tel qu'on l'a quitté.
 */
@Composable
fun CardRows(rows: List<CatalogRow>, onOpen: (CatalogItem) -> Unit, memory: ScreenMemory) {
    LazyColumn(
        state = memory.column,
        verticalArrangement = Arrangement.spacedBy(20.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(rows, key = { index, row -> "$index-${row.title}" }) { index, row ->
            Column {
                Text(
                    row.title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = ScreenPadding),
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(
                    state = memory.row(index),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(horizontal = ScreenPadding),
                ) {
                    itemsIndexed(row.items, key = { i, item -> "$i-${item.url}" }) { _, item ->
                        ItemCard(item, onOpen, width = 168.dp)
                    }
                }
            }
        }
    }
}

/** Grille de cartes (favoris, résultats d'une recherche), qui s'adapte à la largeur de l'écran. */
@Composable
fun <T : CatalogItem> CardGrid(items: List<T>, onClick: (T) -> Unit, state: LazyGridState) {
    LazyVerticalGrid(
        state = state,
        columns = GridCells.Adaptive(160.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(start = ScreenPadding, top = 8.dp, end = ScreenPadding, bottom = 24.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(items, key = { it.url }) { item ->
            @Suppress("UNCHECKED_CAST")
            ItemCard(item, { onClick(it as T) }, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Vignette 16:9, titre et durée (ou « Collection »). */
@Composable
fun ItemCard(item: CatalogItem, onOpen: (CatalogItem) -> Unit, modifier: Modifier = Modifier, width: Dp? = null) {
    Column(
        modifier = modifier
            .then(if (width != null) Modifier.width(width) else Modifier)
            .clip(RoundedCornerShape(10.dp))
            .clickable { onOpen(item) },
    ) {
        Thumbnail(item, Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        Text(item.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        infoLine(item)?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Ligne de liste : vignette à gauche, titre, sous-titre et durée à droite. Pour les épisodes d'une collection. */
@Composable
fun ItemListRow(item: CatalogItem, onOpen: (CatalogItem) -> Unit, info: String? = infoLine(item), trailing: @Composable () -> Unit = {}) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen(item) }
            .padding(horizontal = ScreenPadding, vertical = 8.dp),
    ) {
        Thumbnail(item, Modifier.width(144.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (item is CatalogItem.Video && item.subtitle != null && item.subtitle != info) {
                Text(
                    item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            info?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        trailing()
    }
}

@Composable
private fun Thumbnail(item: CatalogItem, modifier: Modifier) {
    Box(modifier = modifier.aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp))) {
        AsyncImage(
            model = item.imageUrl,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (item is CatalogItem.Video && item.url in LocalWatchedUrls.current) {
            WatchedBadge(modifier = Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
    }
}

private fun infoLine(item: CatalogItem): String? = when (item) {
    is CatalogItem.Video -> formatDuration(item.durationSeconds) ?: item.subtitle
    is CatalogItem.Collection -> "Collection"
}

/** Coche verte posée sur la vignette d'une vidéo vue jusqu'au bout. */
@Composable
fun WatchedBadge(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(22.dp)) {
        drawCircle(Color(0xFF2E9E4F))
        val check = Path().apply {
            moveTo(size.width * 0.28f, size.height * 0.52f)
            lineTo(size.width * 0.44f, size.height * 0.68f)
            lineTo(size.width * 0.74f, size.height * 0.36f)
        }
        drawPath(check, Color.White, style = Stroke(width = size.width * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
