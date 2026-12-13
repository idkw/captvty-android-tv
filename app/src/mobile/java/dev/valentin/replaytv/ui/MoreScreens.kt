package dev.valentin.replaytv.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valentin.replaytv.BuildConfig
import dev.valentin.replaytv.ReplayTvApp
import dev.valentin.replaytv.download.DownloadEntry
import dev.valentin.replaytv.download.DownloadStatus
import dev.valentin.replaytv.download.toVideo
import dev.valentin.replaytv.drm.Credentials
import dev.valentin.replaytv.model.Section
import dev.valentin.replaytv.model.Sections
import dev.valentin.replaytv.model.Source
import dev.valentin.replaytv.model.formatDuration
import dev.valentin.replaytv.ytdlp.YtDlp
import kotlinx.coroutines.launch

/** Onglet « Plus » : ce qui sert moins souvent que les chaînes et la recherche. */
@Composable
fun MoreScreen(app: ReplayTvApp, onThemes: () -> Unit, onDownloads: () -> Unit, onAccounts: () -> Unit) {
    val downloads by app.downloads.entries.collectAsStateWithLifecycle()
    val ytState by app.ytDlp.state.collectAsStateWithLifecycle()
    val active = downloads.count { it.isActive }
    val done = downloads.size - active

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        MenuRow("Par thème", "Documentaires, séries, films… pour chaque chaîne", onThemes)
        MenuRow(
            "Téléchargements",
            when {
                active > 0 -> "$active en cours · $done terminé(s)"
                done > 0 -> "$done vidéo(s) disponible(s) hors connexion"
                else -> "Aucun téléchargement"
            },
            onDownloads,
        )
        MenuRow("Comptes", "TF1+ et M6+, pour lire leurs vidéos", onAccounts)
        MenuRow("Version ${BuildConfig.VERSION_NAME}", "Rechercher une mise à jour") { app.updates.check(manual = true) }
        // Le moteur de téléchargement ne se signale qu'en cas de panne.
        (ytState as? YtDlp.State.Failed)?.message?.let { Message("Moteur de téléchargement indisponible : $it", error = true) }
    }
}

@Composable
private fun MenuRow(title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        modifier = Modifier.clickable(onClick = onClick),
    )
    HorizontalDivider()
}

/** Navigation par thème (documentaires, séries…) pour chaque source, en complément des chaînes. */
@Composable
fun ThemesScreen(onSection: (Section) -> Unit) {
    val groups = listOf(
        Source.FRANCE_TV to Sections.franceTv,
        Source.ARTE to Sections.arte,
        Source.TF1 to Sections.tf1,
        Source.M6 to Sections.m6,
    )
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), modifier = Modifier.fillMaxSize()) {
        groups.forEach { (source, sections) ->
            item(key = source.name) {
                Text(
                    source.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = ScreenPadding, top = 16.dp, bottom = 4.dp),
                )
            }
            items(sections, key = { "${source.name}-${it.code}" }) { section ->
                ListItem(headlineContent = { Text(section.label) }, modifier = Modifier.clickable { onSection(section) })
            }
        }
    }
}

@Composable
fun DownloadsScreen(app: ReplayTvApp, onPlay: (uri: String, title: String, resumeKey: String) -> Unit) {
    val entries by app.downloads.entries.collectAsStateWithLifecycle()
    if (entries.isEmpty()) {
        Message("Aucun téléchargement pour l'instant. Le bouton « Télécharger » d'une fiche France TV ou Arte garde la vidéo sur le téléphone, pour la regarder sans connexion.")
        return
    }
    LazyColumn(contentPadding = PaddingValues(vertical = 8.dp), modifier = Modifier.fillMaxSize()) {
        items(entries, key = { it.meta.id }) { entry ->
            DownloadRow(app, entry, onPlay)
            HorizontalDivider()
        }
    }
}

@Composable
private fun DownloadRow(app: ReplayTvApp, entry: DownloadEntry, onPlay: (String, String, String) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 8.dp)) {
        Text(entry.meta.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            listOfNotNull(entry.meta.source, formatDuration(entry.meta.durationSeconds), statusLabel(entry)).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = if (entry.status is DownloadStatus.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.End)) {
            when (entry.status) {
                DownloadStatus.Done -> {
                    TextButton(onClick = { app.downloads.delete(entry) }) { Text("Supprimer") }
                    TextButton(onClick = {
                        entry.toVideo()?.let { app.onPlaybackStarted(it, collection = null) }
                        onPlay(entry.file.toURI().toString(), entry.meta.title, entry.meta.sourceUrl)
                    }) { Text("Lire") }
                }
                is DownloadStatus.Failed -> TextButton(onClick = { app.downloads.delete(entry) }) { Text("Retirer") }
                else -> TextButton(onClick = { app.downloads.cancel(entry) }) { Text("Annuler") }
            }
        }
    }
}

private fun statusLabel(entry: DownloadEntry): String = when (val s = entry.status) {
    DownloadStatus.Queued -> "en attente"
    is DownloadStatus.Running -> buildString {
        append("${s.progress.toInt()} %")
        if (s.etaSeconds > 0) append(", reste ${formatDuration(s.etaSeconds.toInt()) ?: "${s.etaSeconds} s"}")
    }
    DownloadStatus.Done -> "${entry.file.length() / (1024 * 1024)} Mo"
    is DownloadStatus.Failed -> "échec : ${s.message}"
}

/** Comptes TF1+ / M6+, vérifiés auprès de la chaîne avant d'être enregistrés. */
@Composable
fun AccountsScreen(app: ReplayTvApp) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Text(
            "Les comptes gratuits suffisent pour les replays gratuits. Ils sont chiffrés sur le téléphone et servent uniquement à obtenir les licences de lecture.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AccountForm(app, Source.TF1)
        AccountForm(app, Source.M6)
    }
}

@Composable
private fun AccountForm(app: ReplayTvApp, source: Source) {
    val configured by app.accounts.configured.collectAsStateWithLifecycle()
    val saved = remember(configured) { app.accounts.get(source) }
    var login by remember(saved) { mutableStateOf(saved?.login.orEmpty()) }
    var password by remember(saved) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    val scope = rememberCoroutineScope()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(source.label, style = MaterialTheme.typography.titleLarge)
        Text(
            saved?.let { "Connecté : ${it.login}" } ?: "Aucun compte enregistré",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = login,
            onValueChange = { login = it },
            label = { Text("Adresse e-mail") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text(if (saved != null) "Nouveau mot de passe" else "Mot de passe") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = !busy && login.isNotBlank() && password.isNotEmpty(),
                onClick = {
                    busy = true
                    message = null
                    scope.launch {
                        message = runCatching { app.drm.saveAccount(source, Credentials(login.trim(), password)) }.fold(
                            onSuccess = { "Connexion réussie, compte enregistré." to false },
                            onFailure = { (it.message ?: it.toString()) to true },
                        )
                        busy = false
                    }
                },
            ) { Text(if (busy) "Vérification…" else "Vérifier et enregistrer") }
            if (saved != null) {
                OutlinedButton(enabled = !busy, onClick = { app.drm.removeAccount(source); message = null }) { Text("Supprimer") }
            }
        }
        message?.let { (text, isError) ->
            Text(text, style = MaterialTheme.typography.bodySmall, color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        }
    }
}
