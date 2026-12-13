package dev.valentin.replaytv.player

/**
 * Commandes du lecteur appelées par la surcouche tactile (smartphone). La version TV passe par les
 * touches de la télécommande, traitées directement par [PlayerActivity].
 */
interface PlayerActions {
    fun togglePlayPause()

    /** Saut immédiat de [deltaMs] (négatif pour reculer). */
    fun seekBy(deltaMs: Long)

    /** Glisser sur la barre : la vidéo affiche l'image visée, la lecture reprend au relâchement. */
    fun scrubTo(positionMs: Long)
    fun endScrub()

    fun openMenu()

    /** Applique la ligne [index] du menu (sous-titres, audio, retour au début). */
    fun chooseMenuItem(index: Int)

    /** Réponse à « Revenir au début de l'épisode ? ». */
    fun confirmRestart(accepted: Boolean)

    /** Écran de fin : 0 = revoir depuis le début, puis un épisode suivant par case. */
    fun chooseUpNext(index: Int)

    fun close()
}
