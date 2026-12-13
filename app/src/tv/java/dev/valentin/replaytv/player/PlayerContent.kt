package dev.valentin.replaytv.player

import androidx.compose.runtime.Composable
import androidx.media3.exoplayer.ExoPlayer
import dev.valentin.replaytv.ui.theme.ReplayTvTheme

/** Surcouche du lecteur sur TV : tout passe par la télécommande, [actions] ne sert pas. */
@Composable
fun PlayerContent(player: ExoPlayer, ui: PlayerUiState, title: String, onTick: () -> Unit, @Suppress("UNUSED_PARAMETER") actions: PlayerActions) {
    ReplayTvTheme {
        PlayerScreen(player = player, ui = ui, title = title, onTick = onTick)
    }
}
