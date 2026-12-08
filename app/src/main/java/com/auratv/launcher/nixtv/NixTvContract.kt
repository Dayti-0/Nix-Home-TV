package com.auratv.launcher.nixtv

import android.net.Uri

/**
 * Contrat entre NixTV (appli IPTV, paquet `tv.nextv.app`) et NixTV Home.
 *
 * NixTV expose un ContentProvider exporté, en LECTURE SEULE, à l'autorité [AUTHORITY]. Il ne
 * contient que de quoi afficher les rangées : noms, titres de programmes, horaires, avancement et
 * images. Jamais d'adresse de flux, d'identifiant ni de mot de passe : pour ouvrir un élément, le
 * lanceur renvoie seulement l'identifiant opaque [COL_TARGET] à NixTV, qui retrouve le flux lui-même.
 *
 * Description complète (à recopier côté NexTV) : docs/CONTRAT-NIXTV.md.
 */
object NixTvContract {
    const val PACKAGE = "tv.nextv.app"
    const val AUTHORITY = "tv.nextv.app.launcher"
    /** Version du contrat que ce lanceur sait lire (colonne `version` de [PATH_INFO]). */
    const val VERSION = 3

    val BASE: Uri = Uri.parse("content://$AUTHORITY")

    /** Chaînes favorites avec le programme en cours. */
    const val PATH_CHANNELS = "channels"
    /** Films et épisodes commencés. */
    const val PATH_RESUME = "resume"
    /** Matchs en direct (ou sur le point de commencer). */
    const val PATH_LIVE = "live"
    /**
     * Version 3 : chaînes regardées dernièrement (la plus récente d'abord), sans les favorites,
     * mêmes colonnes que [PATH_CHANNELS]. Un NixTV plus ancien n'en a pas : rangée absente.
     */
    const val PATH_RECENT = "recent"
    /** Une seule ligne : `version` (entier). Facultatif. */
    const val PATH_INFO = "info"

    fun uri(path: String): Uri = BASE.buildUpon().appendPath(path).build()

    // ---- colonnes (toutes facultatives sauf _id, title et target)
    const val COL_ID = "_id"
    /** chaine | film | episode | match */
    const val COL_KIND = "kind"
    /** Chaîne : son nom. Film / épisode : son titre. Match : « Équipe A – Équipe B ». */
    const val COL_TITLE = "title"
    /** Chaîne : programme en cours. Épisode : « S02 E05 · Titre ». Match : compétition. */
    const val COL_SUBTITLE = "subtitle"
    /** Résumé court (programme en cours, film). */
    const val COL_DESCRIPTION = "description"
    /** Chaîne : programme suivant. Match : chaîne qui le diffuse. */
    const val COL_NEXT = "next"
    /** Logo (chaîne) ou affiche (film). `content://tv.nextv.app.launcher/…` de préférence, ou https. */
    const val COL_IMAGE = "image"
    /** Grande image de fond (facultative ; sinon [COL_IMAGE] est floutée). */
    const val COL_BACKDROP = "backdrop"
    /** Début / fin du programme ou du match (millisecondes depuis 1970). */
    const val COL_START = "start_ms"
    const val COL_END = "end_ms"
    /** Film / épisode : position atteinte et durée (millisecondes). */
    const val COL_POSITION = "position_ms"
    const val COL_DURATION = "duration_ms"
    /** Identifiant opaque renvoyé à NixTV pour ouvrir l'élément (ex. « chaine:1234 »). */
    const val COL_TARGET = "target"
    const val COL_VERSION = "version"
    /**
     * Version 2, chaînes : aperçu vidéo servi par NixTV en local (`http://127.0.0.1:port/…?jeton`),
     * jamais l'adresse du fournisseur. Toute autre adresse est ignorée.
     */
    const val COL_PREVIEW = "preview"

    // ---- ouverture dans NixTV (intent explicite vers tv.nextv.app)
    /** « chaine », « film », « episode » ou « match » (= [COL_KIND]). */
    const val EXTRA_OPEN_KIND = "nixtv_ouvrir_type"
    /** La valeur de [COL_TARGET]. */
    const val EXTRA_OPEN_TARGET = "nixtv_ouvrir_id"
    /** Toujours « tv.nixtv.launcher » : NixTV sait que la demande vient du lanceur. */
    const val EXTRA_FROM = "nixtv_depuis"

    const val KIND_CHANNEL = "chaine"
    const val KIND_MOVIE = "film"
    const val KIND_EPISODE = "episode"
    const val KIND_MATCH = "match"
}
