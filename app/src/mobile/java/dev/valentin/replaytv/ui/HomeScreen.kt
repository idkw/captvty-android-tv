package dev.valentin.replaytv.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.valentin.replaytv.model.Channel
import dev.valentin.replaytv.model.Channels

/** Accueil : les chaînes, en grille, les principales d'abord. */
@Composable
fun HomeScreen(onChannel: (Channel) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(100.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(start = ScreenPadding, top = 8.dp, end = ScreenPadding, bottom = 24.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Chaînes") }
        items(Channels.main, key = { it.id }) { ChannelTile(it, onChannel) }
        item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Autres chaînes", top = 12) }
        items(Channels.others, key = { it.id }) { ChannelTile(it, onChannel) }
    }
}

@Composable
private fun SectionTitle(text: String, top: Int = 0) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = top.dp))
}

@Composable
private fun ChannelTile(channel: Channel, onChannel: (Channel) -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { onChannel(channel) },
    ) {
        ChannelLogoBox(channel, Modifier.fillMaxWidth().aspectRatio(16f / 10f), textScale = 0.7f)
        Spacer(Modifier.height(4.dp))
        Text(
            channel.label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
