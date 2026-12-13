package dev.valentin.replaytv.player

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay

private const val HIDE_DELAY_MS = 4_000L
private const val TICK_MS = 500L
private const val SAVE_EVERY_TICKS = 10

/** Horloge du lecteur : position/durée rafraîchies, sauvegarde périodique ([onTick]), masquage automatique des contrôles. */
@Composable
fun PlayerTicker(player: ExoPlayer, ui: PlayerUiState, onTick: () -> Unit) {
    LaunchedEffect(player) {
        var ticks = 0
        while (true) {
            ui.positionMs = player.currentPosition
            ui.durationMs = player.duration.coerceAtLeast(0)
            if (++ticks % SAVE_EVERY_TICKS == 0) onTick()
            val idleFor = SystemClock.uptimeMillis() - ui.lastInteractionAt
            if (ui.controlsVisible && ui.isPlaying && ui.seekTargetMs == null && !ui.menuOpen && !ui.ended && idleFor > HIDE_DELAY_MS) {
                ui.controlsVisible = false
            }
            delay(TICK_MS)
        }
    }
}
