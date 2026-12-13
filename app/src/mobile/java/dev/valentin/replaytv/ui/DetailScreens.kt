package dev.valentin.replaytv.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.valentin.replaytv.ReplayTvApp
import dev.valentin.replaytv.download.DownloadStatus
import dev.valentin.replaytv.drm.DrmStream
import dev.valentin.replaytv.model.CatalogItem
import dev.valentin.replaytv.model.formatDuration
import dev.valentin.replaytv.player.PlaybackPositions
import dev.valentin.replaytv.player.formatClock
import dev.valentin.replaytv.ytdlp.MediaInfo
import kotlinx.coroutines.launch

/** Fiche d'une vidéo France TV / Arte : analysée par yt-dlp, lisible en streaming ou téléchargeable. */
@Composable
fun DetailScreen(
    app: ReplayTvApp,
    video: CatalogItem.Video,
    collection: CatalogItem.Collection?,
    onPlay: (uri: String, title: String, resumeKey: String) -> Unit,
    autoplay: Boolean = false,
) {
    var info by remember(video.url) { mutableStateOf<LoadState<MediaInfo>>(LoadState.Loading) }
    val downloads by app.downloads.entries.collectAsStateWithLifecycle()
    val entry = downloads.firstOrNull { it.meta.sourceUrl == video.url }

    LaunchedEffect(video.url) {
        info = runCatching { app.ytDlp.probe(video.url) }.fold(
            onSuccess = { LoadState.Loaded(it) },
            onFailure = { LoadState.Error(it.message?.lines()?.lastOrNull { l -> l.isNotBlank() } ?: it.toString()) },
        )
    }

    val media = (info as? LoadState.Loaded)?.value
    val resumeAtMs = rememberResumePosition(video.url)
    val context = LocalContext.current
    val positions = remember { PlaybackPositions(context) }
    val canStream = media?.streamUrl != null && !media.hasDrm
    val downloaded = entry?.takeIf { it.status is DownloadStatus.Done }
    val enqueue = rememberDownloadStarter { app.downloads.enqueue(video, media) }

    fun playStream() {
        val m = media ?: return
        val url = m.streamUrl ?: return
        app.onPlaybackStarted(video, collection)
        onPlay(url, m.title, video.url)
    }

    fun playFile() {
        val done = downloaded ?: return
        app.onPlaybackStarted(video, collection)
        onPlay(done.file.toURI().toString(), done.meta.title, video.url)
    }

    // Reprise depuis « En cours » : lecture lancée seule, une fois (fichier téléchargé en priorité).
    var autoplayDone by remember(video.url) { mutableStateOf(!autoplay) }
    LaunchedEffect(media, entry?.status) {
        if (autoplayDone) return@LaunchedEffect
        when {
            downloaded != null -> { autoplayDone = true; playFile() }
            canStream -> { autoplayDone = true; playStream() }
            info is LoadState.Error || media != null -> autoplayDone = true
        }
    }

    DetailLayout(
        imageUrl = media?.thumbnailUrl ?: video.imageUrl,
        video = video,
        title = media?.title ?: video.title,
        durationSeconds = media?.durationSeconds ?: video.durationSeconds,
        description = media?.description,
    ) {
        val status = when (val s = info) {
            LoadState.Loading -> "Analyse de la vidéo…"
            is LoadState.Error -> "Impossible d'analyser la vidéo : ${s.message}"
            is LoadState.Loaded -> when {
                s.value.hasDrm -> "Cette vidéo est protégée par DRM : ni lecture ni téléchargement possibles."
                s.value.streamUrl == null -> "Pas de flux détecté : lecture directe indisponible, téléchargement possible."
                else -> null
            }
        }
        status?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = if (info is LoadState.Error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) }
        if (info is LoadState.Loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

        when {
            downloaded != null -> PlayButton(if (resumeAtMs > 0) "Reprendre le fichier à ${formatClock(resumeAtMs)}" else "Lire le fichier téléchargé", enabled = true, onClick = ::playFile)
            else -> PlayButton(if (resumeAtMs > 0) "Reprendre à ${formatClock(resumeAtMs)}" else "Lire", enabled = canStream, onClick = ::playStream)
        }
        if (resumeAtMs > 0) {
            OutlinedButton(
                onClick = {
                    positions.clear(video.url)
                    if (downloaded != null) playFile() else playStream()
                },
                enabled = downloaded != null || canStream,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Recommencer depuis le début") }
        }

        when (val s = entry?.status) {
            null -> OutlinedButton(onClick = enqueue, enabled = media != null && !media.hasDrm, modifier = Modifier.fillMaxWidth()) { Text("Télécharger") }
            DownloadStatus.Queued -> OutlinedButton(onClick = { app.downloads.cancel(entry) }, modifier = Modifier.fillMaxWidth()) { Text("En attente · annuler") }
            is DownloadStatus.Running -> {
                LinearProgressIndicator(progress = { s.progress / 100f }, modifier = Modifier.fillMaxWidth())
                OutlinedButton(onClick = { app.downloads.cancel(entry) }, modifier = Modifier.fillMaxWidth()) { Text("Téléchargement ${s.progress.toInt()} % · annuler") }
            }
            DownloadStatus.Done -> Unit
            is DownloadStatus.Failed -> {
                Text(s.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, maxLines = 4, overflow = TextOverflow.Ellipsis)
                OutlinedButton(onClick = {
                    app.downloads.delete(entry)
                    enqueue()
                }, modifier = Modifier.fillMaxWidth()) { Text("Échec du téléchargement · réessayer") }
            }
        }
    }
}

/**
 * Fiche d'une vidéo TF1+ / M6+ : métadonnées du catalogue, flux et licence demandés à la chaîne
 * au moment de lire, avec le compte enregistré.
 */
@Composable
fun DrmDetailScreen(
    app: ReplayTvApp,
    video: CatalogItem.Video,
    collection: CatalogItem.Collection?,
    onPlay: (stream: DrmStream, title: String, resumeKey: String) -> Unit,
    onAccounts: () -> Unit,
    autoplay: Boolean = false,
) {
    val configured by app.accounts.configured.collectAsStateWithLifecycle()
    val hasAccount = video.source in configured
    var resolving by remember(video.url) { mutableStateOf(false) }
    var error by remember(video.url) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val resumeAtMs = rememberResumePosition(video.url)
    val context = LocalContext.current
    val positions = remember { PlaybackPositions(context) }

    fun play() {
        if (resolving) return
        resolving = true
        error = null
        scope.launch {
            runCatching { app.drm.stream(video) }.fold(
                onSuccess = {
                    app.onPlaybackStarted(video, collection)
                    onPlay(it, video.title, video.url)
                },
                onFailure = { error = it.message ?: it.toString() },
            )
            resolving = false
        }
    }

    var autoplayDone by remember(video.url) { mutableStateOf(!autoplay) }
    LaunchedEffect(video.url, hasAccount) {
        if (!autoplayDone && hasAccount) {
            autoplayDone = true
            play()
        }
    }

    DetailLayout(
        imageUrl = video.imageUrl,
        video = video,
        title = video.title,
        durationSeconds = video.durationSeconds,
        description = video.description,
    ) {
        if (!hasAccount) {
            Text(
                "Cette vidéo exige un compte ${video.source.label} (gratuit). Renseignez-le pour la lire.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onAccounts, modifier = Modifier.fillMaxWidth()) { Text("Configurer le compte ${video.source.label}") }
            return@DetailLayout
        }
        if (resolving) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        PlayButton(if (resumeAtMs > 0) "Reprendre à ${formatClock(resumeAtMs)}" else "Lire", enabled = !resolving, onClick = ::play)
        if (resumeAtMs > 0) {
            OutlinedButton(
                onClick = {
                    positions.clear(video.url)
                    play()
                },
                enabled = !resolving,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Recommencer depuis le début") }
        }
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, maxLines = 4, overflow = TextOverflow.Ellipsis) }
        Text(
            "Vidéo protégée par DRM : lecture en streaming avec votre compte ${video.source.label}, sans téléchargement.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Image en haut, puis titre, informations, boutons ([actions]) et description, le tout défilant. */
@Composable
private fun DetailLayout(
    imageUrl: String?,
    video: CatalogItem.Video,
    title: String,
    durationSeconds: Int?,
    description: String?,
    actions: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        AsyncImage(
            model = imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
        )
        Column(
            modifier = Modifier.padding(ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column {
                Text(title, style = MaterialTheme.typography.headlineSmall)
                video.subtitle?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                formatDuration(durationSeconds)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            actions()
            description?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun PlayButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().height(48.dp)) {
        Icon(Icons.Filled.PlayArrow, contentDescription = null)
        Text(label, modifier = Modifier.padding(start = 8.dp))
    }
}

/** Position de reprise de la vidéo, relue à chaque retour du lecteur. */
@Composable
private fun rememberResumePosition(url: String): Long {
    val context = LocalContext.current
    val positions = remember { PlaybackPositions(context) }
    var resumeAtMs by remember(url) { mutableLongStateOf(positions.get(url)) }
    LifecycleResumeEffect(url) {
        resumeAtMs = positions.get(url)
        onPauseOrDispose { }
    }
    return resumeAtMs
}

/**
 * Lance un téléchargement en demandant d'abord, depuis Android 13, l'autorisation d'afficher sa
 * progression dans les notifications. Le téléchargement part même si elle est refusée.
 */
@Composable
private fun rememberDownloadStarter(start: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { start() }
    return {
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) else start()
    }
}
