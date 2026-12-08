package com.auratv.launcher.nixtv

/** Heure utilisée pour l'avancement des programmes (remplaçable dans les tests). */
object NixClock {
    @JvmStatic var now: () -> Long = { System.currentTimeMillis() }
}

/** Un élément d'une rangée NixTV (chaîne, film, épisode ou match). Aucune adresse de flux. */
data class NixItem(
    val id: Long,
    val kind: String,
    val title: String,
    val subtitle: String = "",
    val description: String = "",
    val next: String = "",
    val image: String = "",
    val backdrop: String = "",
    val startMs: Long = 0L,
    val endMs: Long = 0L,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val target: String,
    /** Aperçu vidéo local (contrat v2), ou "". */
    val preview: String = "",
) {
    /** Clé stable pour les caches de cartes. */
    val key: String get() = "$kind:$target"

    val isChannel get() = kind == NixTvContract.KIND_CHANNEL
    val isMatch get() = kind == NixTvContract.KIND_MATCH
    val isVod get() = kind == NixTvContract.KIND_MOVIE || kind == NixTvContract.KIND_EPISODE

    /**
     * Avancement entre 0 et 1, ou null s'il est inconnu : programme / match d'après l'heure,
     * film / épisode d'après la position enregistrée.
     */
    fun progress(nowMs: Long): Float? = when {
        isVod -> if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else null
        endMs > startMs && startMs > 0 -> ((nowMs - startMs).toFloat() / (endMs - startMs)).coerceIn(0f, 1f)
        else -> null
    }

    /** Le match ou le programme est en cours à [nowMs]. */
    fun isLive(nowMs: Long) = startMs in 1..nowMs && (endMs == 0L || nowMs < endMs)

    /** Minutes restantes (programme, match, film), ou null. */
    fun minutesLeft(nowMs: Long): Long? = when {
        isVod -> if (durationMs > positionMs && durationMs > 0) (durationMs - positionMs + 59_999) / 60_000 else null
        endMs > nowMs && startMs in 1..nowMs -> (endMs - nowMs + 59_999) / 60_000
        else -> null
    }
}

/** Ce que NixTV propose en ce moment. Vide = rangées masquées. */
data class NixSnapshot(
    val channels: List<NixItem> = emptyList(),
    val resume: List<NixItem> = emptyList(),
    val live: List<NixItem> = emptyList(),
    /** Chaînes regardées dernièrement, hors favorites (contrat v3). */
    val recent: List<NixItem> = emptyList(),
    /** Le fournisseur de NixTV a répondu (même sans rien à montrer). */
    val connected: Boolean = false,
) {
    val isEmpty get() = channels.isEmpty() && resume.isEmpty() && live.isEmpty() && recent.isEmpty()

    /** Première fin de programme ou de match après [nowMs] (Long.MAX_VALUE s'il n'y en a pas). */
    fun nextEndAfter(nowMs: Long): Long =
        (channels.asSequence() + recent.asSequence() + live.asSequence()).map { it.endMs }.filter { it > nowMs }.minOrNull() ?: Long.MAX_VALUE

    companion object { val EMPTY = NixSnapshot() }
}
