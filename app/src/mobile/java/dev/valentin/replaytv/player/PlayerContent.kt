package dev.valentin.replaytv.player

import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import dev.valentin.replaytv.ui.theme.ReplayTvTheme

private const val SEEK_STEP_MS = 10_000L

/** Les tailles de sous-titres de la TV, réduites pour un écran de téléphone. */
private const val PHONE_SUBTITLE_SCALE = 0.6f

/**
 * Lecteur sur smartphone, en plein écran et en paysage : un appui affiche ou masque les contrôles,
 * un double appui à gauche ou à droite recule ou avance de 10 s, la barre se fait glisser.
 */
@Composable
fun PlayerContent(player: ExoPlayer, ui: PlayerUiState, title: String, onTick: () -> Unit, actions: PlayerActions) {
    ReplayTvTheme {
        PlayerTicker(player, ui, onTick)
        ImmersiveMode()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { if (ui.controlsVisible && ui.isPlaying) ui.controlsVisible = false else ui.showControls() },
                        onDoubleTap = { offset ->
                            if (!ui.ended) actions.seekBy(if (offset.x < size.width / 2) -SEEK_STEP_MS else SEEK_STEP_MS)
                        },
                    )
                },
        ) {
            AndroidView(
                factory = { context ->
                    PlayerView(context).apply {
                        this.player = player
                        useController = false
                        // Les sous-titres sont rendus par la surcouche Compose, en bas au centre.
                        subtitleView?.visibility = android.view.View.GONE
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )

            Subtitles(ui, modifier = Modifier.align(Alignment.BottomCenter))

            AnimatedVisibility(visible = ui.controlsVisible, enter = fadeIn(), exit = fadeOut()) {
                Controls(ui, title, actions)
            }

            // Menu ouvert : un appui en dehors le ferme (il recouvre le bouton qui l'a ouvert).
            if (ui.menuOpen && !ui.confirmRestart) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) { detectTapGestures { ui.menuOpen = false } },
                )
            }
            AnimatedVisibility(visible = ui.menuOpen && !ui.confirmRestart, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.CenterEnd)) {
                TrackMenu(ui, actions)
            }
        }

        if (ui.confirmRestart) {
            AlertDialog(
                onDismissRequest = { actions.confirmRestart(false) },
                title = { Text("Revenir au début de l'épisode ?") },
                text = { Text("La lecture reprendra à 0:00 et la position actuelle (${formatClock(ui.positionMs)}) sera oubliée.") },
                confirmButton = { TextButton(onClick = { actions.confirmRestart(true) }) { Text("Revenir au début") } },
                dismissButton = { TextButton(onClick = { actions.confirmRestart(false) }) { Text("Annuler") } },
            )
        }
    }
}

/** Masque les barres d'état et de navigation pendant la lecture ; un glissement depuis le bord les rappelle. */
@Composable
private fun ImmersiveMode() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as Activity).window
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

@Composable
private fun Subtitles(ui: PlayerUiState, modifier: Modifier) {
    if (ui.cues.isEmpty()) return
    val size = PlayerPrefs.SUBTITLE_SIZE_SP[ui.subtitleSizeIndex] * PHONE_SUBTITLE_SCALE
    Column(
        modifier = modifier
            .padding(bottom = if (ui.controlsVisible) 96.dp else 24.dp)
            .padding(horizontal = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        ui.cues.forEach { cue ->
            Text(
                cue,
                color = Color.White,
                fontSize = size.sp,
                lineHeight = (size * 1.25f).sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
private fun Controls(ui: PlayerUiState, title: String, actions: PlayerActions) {
    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))) {
        // En haut : retour, titre, menu (début, sous-titres, audio).
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent)))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            IconButton(onClick = actions::close) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quitter la vidéo", tint = Color.White) }
            Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            IconButton(onClick = { if (ui.menuOpen) ui.menuOpen = false else actions.openMenu() }) {
                Icon(Icons.Filled.Settings, contentDescription = "Sous-titres, audio et retour au début", tint = Color.White)
            }
        }

        if (ui.resumedFromMs > 0 && ui.positionMs < ui.resumedFromMs + 10_000) {
            Text(
                "Reprise à ${formatClock(ui.resumedFromMs)}",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(start = 16.dp, top = 64.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }

        // Au centre : état, écran de fin, ou boutons de lecture.
        Box(modifier = Modifier.align(Alignment.Center)) {
            when {
                ui.error != null -> StatusBadge("Lecture impossible : ${ui.error}")
                ui.ended -> EndScreen(ui, actions)
                else -> CenterButtons(ui, actions)
            }
        }

        // En bas : position et barre de progression.
        if (!ui.ended) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))))
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                TimeBar(ui, actions)
            }
        }
    }
}

@Composable
private fun CenterButtons(ui: PlayerUiState, actions: PlayerActions) {
    Row(horizontalArrangement = Arrangement.spacedBy(48.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(onClick = { actions.seekBy(-SEEK_STEP_MS) }, size = 56) { SeekLabel("−10") }
        RoundButton(onClick = actions::togglePlayPause, size = 76) {
            when {
                ui.isBuffering && ui.seekTargetMs == null -> CircularProgressIndicator(color = Color.White, modifier = Modifier.size(40.dp))
                ui.isPlaying -> PauseGlyph()
                else -> Icon(Icons.Filled.PlayArrow, contentDescription = "Lecture", tint = Color.White, modifier = Modifier.size(48.dp))
            }
        }
        RoundButton(onClick = { actions.seekBy(SEEK_STEP_MS) }, size = 56) { SeekLabel("+10") }
    }
}

@Composable
private fun RoundButton(onClick: () -> Unit, size: Int, content: @Composable BoxScope.() -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(onClick = onClick),
        content = content,
    )
}

@Composable
private fun SeekLabel(text: String) {
    Text(text, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
}

@Composable
private fun PauseGlyph() {
    Canvas(modifier = Modifier.size(40.dp)) {
        val barWidth = size.width * 0.16f
        val barHeight = size.height * 0.6f
        val top = (size.height - barHeight) / 2
        val gap = size.width * 0.14f
        val left1 = size.width / 2 - gap / 2 - barWidth / 2
        val left2 = size.width / 2 + gap / 2 + barWidth / 2
        drawLine(Color.White, Offset(left1, top), Offset(left1, top + barHeight), strokeWidth = barWidth, cap = StrokeCap.Round)
        drawLine(Color.White, Offset(left2, top), Offset(left2, top + barHeight), strokeWidth = barWidth, cap = StrokeCap.Round)
    }
}

@Composable
private fun TimeBar(ui: PlayerUiState, actions: PlayerActions) {
    val duration = ui.durationMs.coerceAtLeast(1)
    val shown = ui.seekTargetMs ?: ui.positionMs
    Slider(
        value = (shown.toFloat() / duration).coerceIn(0f, 1f),
        onValueChange = { actions.scrubTo((it * duration).toLong()) },
        onValueChangeFinished = actions::endScrub,
        enabled = ui.durationMs > 0,
        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = MaterialTheme.colorScheme.primary, inactiveTrackColor = Color.White.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth().height(32.dp),
    )
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            formatClock(shown),
            color = if (ui.seekTargetMs != null) MaterialTheme.colorScheme.primary else Color.White,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.weight(1f))
        Text(formatClock(ui.durationMs), color = Color.White, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun StatusBadge(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = Color.White,
        modifier = Modifier
            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            .padding(horizontal = 20.dp, vertical = 12.dp),
    )
}

/** Fin de la vidéo : « Revoir » puis les épisodes suivants, à toucher. */
@Composable
private fun EndScreen(ui: PlayerUiState, actions: PlayerActions) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(14.dp))
            .padding(16.dp),
    ) {
        Text(if (ui.upNext.isEmpty()) "Terminé" else "À suivre", style = MaterialTheme.typography.titleMedium, color = Color.White)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            UpNextTile(title = "Revoir", subtitle = "depuis le début", onClick = { actions.chooseUpNext(0) }) {
                Box(modifier = Modifier.fillMaxSize().background(Color(0xFF1E2838)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
                }
            }
            ui.upNext.forEachIndexed { index, video ->
                UpNextTile(title = video.title, subtitle = video.subtitle, onClick = { actions.chooseUpNext(index + 1) }) {
                    AsyncImage(model = video.imageUrl, contentDescription = video.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
        }
    }
}

@Composable
private fun UpNextTile(title: String, subtitle: String?, onClick: () -> Unit, image: @Composable () -> Unit) {
    Column(modifier = Modifier.width(150.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(8.dp)),
        ) { image() }
        Spacer(Modifier.height(6.dp))
        Text(title, style = MaterialTheme.typography.bodySmall, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
        subtitle?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

/** Menu à droite : retour au début, sous-titres, taille, versions audio. */
@Composable
private fun TrackMenu(ui: PlayerUiState, actions: PlayerActions) {
    val rows = remember(ui.menuItems) {
        buildList {
            var lastSection: String? = null
            ui.menuItems.forEachIndexed { index, item ->
                if (item.section != lastSection) {
                    lastSection = item.section
                    add(item.section to -1)
                }
                add(item.label to index)
            }
        }
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxHeight()
            .width(300.dp)
            .background(Color(0xF0141C2B))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(vertical = 12.dp),
    ) {
        items(rows.size) { rowIndex ->
            val (label, itemIndex) = rows[rowIndex]
            if (itemIndex < 0) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 20.dp, top = if (rowIndex == 0) 0.dp else 14.dp, bottom = 4.dp),
                )
            } else {
                val item = ui.menuItems[itemIndex]
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = item.kind != MenuItem.Kind.INFO) { actions.chooseMenuItem(itemIndex) }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                ) {
                    Text(
                        when (item.kind) {
                            MenuItem.Kind.ACTION -> "↺"
                            MenuItem.Kind.INFO -> " "
                            MenuItem.Kind.CHOICE -> if (item.selected) "●" else "○"
                        },
                        color = if (item.selected) MaterialTheme.colorScheme.primary else Color.White,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        label,
                        color = if (item.kind == MenuItem.Kind.INFO) Color.White.copy(alpha = 0.6f) else Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
