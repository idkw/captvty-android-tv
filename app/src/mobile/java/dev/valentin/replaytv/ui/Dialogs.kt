package dev.valentin.replaytv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valentin.replaytv.BuildConfig
import dev.valentin.replaytv.update.UpdateManager
import dev.valentin.replaytv.update.UpdateState
import dev.valentin.replaytv.ytdlp.YtDlp

/** Boîte de dialogue de mise à jour, affichée par-dessus l'écran courant quand il y a quelque chose à dire. */
@Composable
fun UpdateDialog(updates: UpdateManager) {
    val state by updates.state.collectAsStateWithLifecycle()
    if (state is UpdateState.Idle || state is UpdateState.Checking) return

    // Retour de l'écran d'autorisation d'installation : vérifier si elle a été accordée.
    LifecycleResumeEffect(Unit) {
        updates.refreshPermission()
        onPauseOrDispose { }
    }

    val s = state
    val title: String
    val body: @Composable () -> Unit
    val buttons: List<Pair<String, () -> Unit>>
    when (s) {
        is UpdateState.Available -> {
            title = "Mise à jour disponible : ${s.info.version}"
            body = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Secondary("Version installée : ${BuildConfig.VERSION_NAME} · ${s.info.assetSize / 1_048_576} Mo à télécharger")
                    if (s.info.notes.isNotBlank()) Text(s.info.notes, style = MaterialTheme.typography.bodyMedium)
                }
            }
            buttons = listOf(
                "Télécharger et installer" to { updates.download(s.info) },
                "Plus tard" to { updates.dismiss() },
                "Ignorer cette version" to { updates.ignore(s.info) },
            )
        }
        is UpdateState.Downloading -> {
            title = "Téléchargement de la version ${s.info.version}…"
            body = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                    Secondary("${(s.progress * 100).toInt()} % de ${s.info.assetSize / 1_048_576} Mo")
                }
            }
            buttons = listOf("Annuler" to { updates.dismiss() })
        }
        is UpdateState.Verifying -> {
            title = "Vérification de l'APK…"
            body = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Secondary("Empreinte SHA-256 annoncée par GitHub et certificat de signature.")
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
            buttons = emptyList()
        }
        is UpdateState.ReadyToInstall -> {
            title = "Version ${s.info.version} prête à installer"
            body = { Secondary("Empreinte et signature vérifiées. L'installateur Android va demander confirmation, puis remplacer l'application.") }
            buttons = listOf("Installer" to { updates.install(s.file) }, "Plus tard" to { updates.dismiss() })
        }
        is UpdateState.NeedsPermission -> {
            title = "Autorisation nécessaire"
            body = { Secondary("Android doit autoriser Replay TV à installer des applications. Le réglage s'ouvre dans les paramètres ; revenez ensuite ici pour installer.") }
            buttons = listOf("Ouvrir les paramètres" to { updates.openInstallPermissionSettings() }, "Plus tard" to { updates.dismiss() })
        }
        is UpdateState.UpToDate -> {
            title = "Vous êtes à jour"
            body = { Secondary("Version installée : ${BuildConfig.VERSION_NAME}.") }
            buttons = listOf("Fermer" to { updates.dismiss() })
        }
        is UpdateState.Failed -> {
            title = "Mise à jour impossible"
            body = { Text(s.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
            buttons = listOf("Fermer" to { updates.dismiss() })
        }
        UpdateState.Idle, UpdateState.Checking -> return
    }

    AlertDialog(
        onDismissRequest = { updates.dismiss() },
        title = { Text(title) },
        text = body,
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                buttons.forEach { (label, action) -> TextButton(onClick = action) { Text(label) } }
            }
        },
    )
}

@Composable
private fun Secondary(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Avertit quand une mise à jour de yt-dlp a été refusée parce que sa signature ou son empreinte n'est pas conforme. */
@Composable
fun YtDlpRejectedDialog(ytDlp: YtDlp) {
    val message by ytDlp.updateRejected.collectAsStateWithLifecycle()
    val text = message ?: return
    AlertDialog(
        onDismissRequest = { ytDlp.dismissUpdateRejected() },
        title = { Text("Mise à jour de yt-dlp refusée") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "La nouvelle version de yt-dlp publiée sur GitHub n'a pas passé les contrôles de sécurité " +
                        "(signature de l'équipe yt-dlp et empreinte SHA-256) : elle n'a pas été installée.",
                )
                Secondary("Détail : $text")
            }
        },
        confirmButton = { TextButton(onClick = { ytDlp.dismissUpdateRejected() }) { Text("OK") } },
    )
}
