# Contrat NixTV ↔ NixTV Home (version 1)

NixTV Home (`tv.nixtv.launcher`) affiche en haut de l’accueil des rangées fournies par NixTV
(`tv.nextv.app`) :

- **Chaînes favorites** : logo, programme en cours, horaires, barre d’avancement ;
- **En direct** : matchs en cours ou à venir ;
- **Reprendre** : films et épisodes commencés, avec l’affiche et l’avancement.

Le lanceur lit ces rangées dans un **ContentProvider exporté en lecture seule** que NixTV doit
ajouter. Côté lanceur, tout est déjà en place et testé (`NixTvSource`, `FakeNixProvider` dans les
tests). Sans ce fournisseur, que NixTV soit absent ou trop ancien, les rangées ne s’affichent pas
et rien ne plante.

## Règle de sécurité (dépôt public)

Le fournisseur ne donne **jamais** d’adresse de flux, d’identifiant, de mot de passe ni d’adresse
de playlist. Il donne seulement des noms, des titres, des horaires, l’avancement, des images et
un **identifiant opaque** (`target`) que seul NixTV sait transformer en flux.

Le lanceur refuse aussi toute image `http://`, toute adresse avec `user:mdp@` et toute adresse
contenant `username=`, `password=`, `pass=` ou `token=`.

## Autorité et adresses

| Adresse | Contenu |
|---|---|
| `content://tv.nextv.app.launcher/info` | 1 ligne : `version` (= 1). Facultative. |
| `content://tv.nextv.app.launcher/channels` | chaînes favorites (20 au plus) |
| `content://tv.nextv.app.launcher/live` | matchs en direct ou à venir (20 au plus) |
| `content://tv.nextv.app.launcher/resume` | films / épisodes commencés (20 au plus) |
| `content://tv.nextv.app.launcher/image/…` | images servies par `openFile` (logos, affiches) |

## Colonnes

Les colonnes `title` et `target` sont obligatoires ; une ligne sans l’une d’elles est ignorée.
Les autres sont facultatives.

| Colonne | Type | Chaîne | Match | Film / épisode |
|---|---|---|---|---|
| `_id` | long | oui | oui | oui |
| `kind` | texte | `chaine` | `match` | `film` ou `episode` |
| `title` | texte | nom de la chaîne | « Lyon – Marseille » | titre |
| `subtitle` | texte | programme en cours | compétition | « S02 E05 · Titre » |
| `description` | texte | résumé du programme | — | résumé |
| `next` | texte | programme suivant | chaîne qui diffuse | — |
| `image` | texte | logo | logo compétition / chaîne | affiche (2:3) |
| `backdrop` | texte | — | image large facultative | image large facultative |
| `start_ms` / `end_ms` | long | horaires du programme | horaires du match | — |
| `position_ms` / `duration_ms` | long | — | — | avancement |
| `target` | texte | `chaine:1234` | `chaine:1234` | `film:987`, `episode:55` |

`image` et `backdrop` contiennent de préférence une adresse
`content://tv.nextv.app.launcher/image/…` servie par `openFile` à partir du cache d’images de
NixTV. Depuis NixTV Home 1.0.1, `backdrop` est affichée **nette**, en grand en haut à droite (image
16:9, idéalement 1280×720 ou plus) ; sans elle, l’image est floutée. Une adresse `https://` publique est aussi acceptée : le lanceur la télécharge et la garde
7 jours en cache.

## Changements

Après chaque changement (favori ajouté, nouveau programme, position de lecture enregistrée),
NixTV appelle :

```kotlin
context.contentResolver.notifyChange(Uri.parse("content://tv.nextv.app.launcher"), null)
```

Le lanceur regroupe les notifications rapprochées (400 ms) et relit les trois rangées. Il n’écoute
que quand l’accueil est affiché. L’avancement des programmes est recalculé chaque minute sans
relire NixTV.

## Ouverture dans NixTV

Un clic sur une carte lance l’activité de lancement TV de `tv.nextv.app`, avec les flags
`NEW_TASK | CLEAR_TOP | SINGLE_TOP` et ces extras :

| Extra | Valeur |
|---|---|
| `nixtv_ouvrir_type` | `chaine`, `match`, `film` ou `episode` (= `kind`) |
| `nixtv_ouvrir_id` | la valeur de `target` |
| `nixtv_depuis` | `tv.nixtv.launcher` |

NixTV doit lire ces extras dans `onCreate` **et** dans `onNewIntent`, de la même façon que
`nixtv_analyse` (`AppContainer.analysisCommand` / `NexTvNavHost`). Il ouvre alors directement le
lecteur sur la chaîne, ou reprend le film à sa position.

## Exemple de fournisseur côté NexTV

Manifeste :

```xml
<provider
    android:name="tv.nextv.launcher.LauncherRowsProvider"
    android:authorities="tv.nextv.app.launcher"
    android:exported="true"
    android:grantUriPermissions="false" />
```

Code (à adapter aux dépôts de NexTV ; commentaires en français) :

```kotlin
/** Rangées de l'accueil NixTV Home : lecture seule, jamais d'adresse de flux ni d'identifiant. */
class LauncherRowsProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? {
        val c = MatrixCursor(COLONNES)
        when (uri.lastPathSegment) {
            "info" -> return MatrixCursor(arrayOf("version")).apply { addRow(arrayOf<Any>(1)) }
            "channels" -> favoris().take(20).forEach { ch ->
                val prog = guide.enCours(ch.id)
                c.addRow(arrayOf(ch.id, "chaine", ch.nom, prog?.titre, prog?.resume, guide.suivant(ch.id)?.titre,
                    imageUri("logo", ch.id), null, prog?.debut, prog?.fin, null, null, "chaine:${ch.id}"))
            }
            "resume" -> lectures.commencees().take(20).forEach { v ->
                c.addRow(arrayOf(v.id, v.type, v.titre, v.sousTitre, v.resume, null,
                    imageUri("affiche", v.id), null, null, null, v.position, v.duree, "${v.type}:${v.id}"))
            }
            "live" -> sport.enDirect().take(20).forEach { m ->
                c.addRow(arrayOf(m.id, "match", m.affiche, m.competition, null, m.chaine,
                    imageUri("logo", m.chaineId), null, m.debut, m.fin, null, null, "chaine:${m.chaineId}"))
            }
            else -> return null
        }
        return c
    }

    /** Images depuis le cache de NixTV (jamais l'adresse d'origine). */
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        require(mode == "r")
        val f = cacheImages.fichierPour(uri.pathSegments) ?: return null
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    // Lecture seule.
    override fun insert(uri: Uri, v: ContentValues?) = throw UnsupportedOperationException()
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = throw UnsupportedOperationException()
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = throw UnsupportedOperationException()
    override fun getType(uri: Uri): String? = null

    companion object {
        val COLONNES = arrayOf("_id", "kind", "title", "subtitle", "description", "next", "image", "backdrop",
            "start_ms", "end_ms", "position_ms", "duration_ms", "target")
        fun imageUri(type: String, id: Any) = "content://tv.nextv.app.launcher/image/$type/$id"
    }
}
```

Test à prévoir côté NexTV : un test Robolectric qui enregistre le fournisseur
(`Robolectric.setupContentProvider`), l’interroge **vraiment** (`contentResolver.query`) et vérifie
les colonnes. Il vérifie aussi qu’aucune valeur ne contient `http://`, `username=`, `password=` ni
l’hôte de la playlist.

## Plus tard : aperçu vidéo au survol (désactivé d’office)

Pas dans cette version : l’abonnement n’autorise qu’**une connexion à la fois**. Un aperçu
couperait donc la lecture en cours sur une autre télé. Piste retenue pour plus tard :

1. Option « Aperçu vidéo au survol », **désactivée par défaut**, avec un avertissement sur la
   connexion unique.
2. Le lanceur n’ouvre jamais le flux lui-même (il n’en connaît pas l’adresse). Il demande à NixTV
   un aperçu, par exemple avec un `SurfaceView` partagé ou un service lié de NixTV
   (`tv.nextv.app.PREVIEW`) qui reçoit la `Surface` et le `target`. NixTV joue alors le flux sans
   le son, en basse définition, et le coupe dès que la sélection bouge ou que l’accueil se ferme.
3. Démarrage seulement après 1,5 s sur la même carte, jamais sur une Fire TV à faible mémoire
   (`isLowRamDevice`), et arrêt immédiat si NixTV signale qu’une lecture est déjà en cours.
